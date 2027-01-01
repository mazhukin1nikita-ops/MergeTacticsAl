package com.mergetacticsai.live

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.mergetacticsai.duel.Smash
import com.mergetacticsai.duel.SmashNet
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Модель GolemSmash на телефоне. */
class OrtSmash(model: ByteArray, threads: Int = 2) : SmashNet, AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val opt = OrtSession.SessionOptions().apply { setIntraOpNumThreads(threads) }
    private val s = env.createSession(model, opt)
    private val a = ByteBuffer.allocateDirect(Smash.OBS * 4).order(ByteOrder.nativeOrder()); private val b = arrayOf(BooleanArray(Smash.ACTS))
    override fun run(obs: IntArray, open: ByteArray): FloatArray {
        a.rewind(); val i = a.asIntBuffer(); i.put(obs); i.rewind(); for (k in open.indices) b[0][k] = open[k] != 0.toByte()
        OnnxTensor.createTensor(env, i, longArrayOf(1L, Smash.OBS.toLong())).use { x -> OnnxTensor.createTensor(env, b).use { m ->
            s.run(mapOf("observations" to x, "masks" to m), setOf("first_logp", "tile_logp")).use { r -> val o = FloatArray(7 + 4 * 576)
                (r.get("first_logp").get() as OnnxTensor).getFloatBuffer().get(o, 0, 7); (r.get("tile_logp").get() as OnnxTensor).getFloatBuffer().get(o, 7, 4 * 576); return o } } }
    }
    override fun close() { s.close(); opt.close() }
}

/** Сети на телефоне: ONNX Runtime, обычный процессор. [open] отдаёт файл модели по имени, [setup] — как запускать главную сеть: число потоков, «x» в конце — через XNNPACK. */
class OrtNets(open: (String) -> ByteArray, setup: String = "4") : Nets, AutoCloseable {
    companion object {
        private fun options(setup: String) = OrtSession.SessionOptions().apply { val n = setup.removeSuffix("x").toIntOrNull() ?: 4
            if (setup.endsWith("x")) { setIntraOpNumThreads(1); addConfigEntry("session.intra_op.allow_spinning", "0"); addXnnpack(mapOf("intra_op_num_threads" to n.toString())) } else setIntraOpNumThreads(n) }

        /** Сколько миллисекунд считает сеть на картинке поля при таком запуске. */
        fun clock(model: ByteArray, setup: String): Int { val env = OrtEnvironment.getEnvironment(); val d = ByteBuffer.allocateDirect(Geo.VW * Geo.VH * 3).order(ByteOrder.nativeOrder())
            return options(setup).use { o -> env.createSession(model, o).use { s -> Speed.typical(FloatArray(5) { val t = System.nanoTime(); d.rewind(); OnnxTensor.createTensor(env, d, longArrayOf(1L, Geo.VH.toLong(), Geo.VW.toLong(), 3L), OnnxJavaType.UINT8).use { x -> s.run(mapOf("images" to x)).use { } }; (System.nanoTime() - t) / 1e6f }).toInt() } } }

        /**
         * Подбирает самый быстрый запуск главной сети на этом телефоне: ядра у всех разные, и лишние медленные ядра иногда только мешают.
         * Каждый вариант прогоняется несколько раз на одной картинке, ответы сверяются с первым. [trying] запоминает вариант до пробы: если приложение на нём упадёт, второй раз его не пробуем.
         */
        fun tune(model: ByteArray, cores: Int, skip: Set<String>, trying: (String?) -> Unit, log: (String) -> Unit): String {
            val env = OrtEnvironment.getEnvironment(); val pic = ByteArray(Geo.VW * Geo.VH * 3) { (it * 31 % 251).toByte() }; var first: FloatArray? = null; val out = ArrayList<Pair<String, Float>>()
            for (v in Speed.variants(cores)) { if (v in skip) continue; trying(v)
                runCatching { options(v).use { o -> env.createSession(model, o).use { s -> var ans = FloatArray(0); val ms = FloatArray(5) { val d = ByteBuffer.allocateDirect(pic.size).order(ByteOrder.nativeOrder()); d.put(pic); d.rewind(); val t = System.nanoTime()
                    OnnxTensor.createTensor(env, d, longArrayOf(1L, Geo.VH.toLong(), Geo.VW.toLong(), 3L), OnnxJavaType.UINT8).use { x -> s.run(mapOf("images" to x)).use { r -> val q = (r.get("pres").get() as OnnxTensor).getFloatBuffer(); ans = FloatArray(q.remaining()); q.get(ans) } }; (System.nanoTime() - t) / 1e6f }
                    val f = first; if (f == null) first = ans; if (f == null || Speed.same(f, ans)) out += v to Speed.typical(ms) } } }
                trying(null) }
            log("Скорость зрения: " + out.joinToString(", ") { "${it.first} — ${it.second.toInt()} мс" }); return Speed.best(out) ?: "4"
        }
    }
    private val env = OrtEnvironment.getEnvironment()
    private val opt = options(setup)
    private val one = OrtSession.SessionOptions().apply { setIntraOpNumThreads(1) }; private val plain = OrtSession.SessionOptions().apply { setIntraOpNumThreads(4) }
    /** Что показал замер сжатых сетей на этом телефоне: идёт в запись боя. */ val notes = ArrayList<String>()
    private val unit = env.createSession(open("units.onnx"), opt)
    /** Лёгкая сеть «где войска» и сеть имён крупным планом. */
    private val eye = runCatching { race("где войска", env.createSession(open("find.onnx"), opt), { env.createSession(open("find8.onnx"), plain) }, 1, Geo.VH, Geo.VW, "pres") }.getOrNull()
    private val zoom = runCatching { race("имена", pick(open("names.onnx")), { env.createSession(open("names8.onnx"), plain) }, 6, Zoom.S, Zoom.S, "names") }.getOrNull()
    /**
     * Сжатые копии сетей (int8, tools/data/q8.py) отвечают так же точно, но быстрее ли они — зависит от процессора: без особых команд для восьмибитных чисел
     * выигрыша может не быть. Поэтому при запуске меряем оба варианта и сжатый берём, только если он быстрее хотя бы на 7 %.
     */
    private fun race(title: String, full: OrtSession, small: () -> OrtSession, n: Int, h: Int, w: Int, out: String): OrtSession {
        val q = runCatching(small).getOrNull() ?: return full; val b = ByteArray(n * h * w * 3) { (it * 37 % 253).toByte() }
        fun ms(s: OrtSession): Float { val t = System.nanoTime(); run(s, b, n, h, w) { floats(it, out) }; return (System.nanoTime() - t) / 1e6f }
        // Сети меряем по очереди и сравниваем самые быстрые прогоны: бой 01.01 в 18:21 начался, пока телефон был занят, сжатая сеть имён показала 191 мс вместо 13, и бот весь бой смотрел медленной.
        val win = runCatching { val x = FloatArray(7); val y = FloatArray(7); for (i in 0 until 7) { x[i] = ms(full); y[i] = ms(q) }; val a = Speed.fastest(x); val c = Speed.fastest(y); val k = Speed.best(listOf("a" to a, "b" to c)) == "b"; notes += "%s: обычная %.0f мс, сжатая %.0f мс, беру %s".format(java.util.Locale.US, title, a, c, if (k) "сжатую" else "обычную"); k }.getOrDefault(false)
        return if (win) q.also { full.close() } else full.also { runCatching { q.close() } } }
    /** Сеть имён получает каждый раз разное число вырезок. Быстрый запуск берём, только если на такой пробе он отвечает так же, как обычный. */
    private fun pick(m: ByteArray): OrtSession { val calm = env.createSession(m, plain); val fast = runCatching { env.createSession(m, opt) }.getOrNull() ?: return calm
        val same = runCatching { listOf(1, 5, 2).all { n -> val b = ByteArray(n * Zoom.S * Zoom.S * 3) { (it * 37 % 253).toByte() }; val ask = { s: OrtSession -> run(s, b, n, Zoom.S, Zoom.S) { floats(it, "names") } }; Speed.same(ask(calm), ask(fast)) } }.getOrDefault(false)
        return if (same) fast.also { calm.close() } else calm.also { runCatching { fast.close() } } }
    private val card = env.createSession(open("cards.onnx"), one)
    private val digit = mapOf(Digits.ELIXIR to env.createSession(open("elixir.onnx"), one), Digits.CLOCK to env.createSession(open("clock.onnx"), one), Digits.TOWER to env.createSession(open("tower.onnx"), one))

    private fun <T> run(s: OrtSession, b: ByteArray, n: Int, h: Int, w: Int, f: (OrtSession.Result) -> T): T {
        val d = ByteBuffer.allocateDirect(b.size).order(ByteOrder.nativeOrder()); d.put(b); d.rewind()
        OnnxTensor.createTensor(env, d, longArrayOf(n.toLong(), h.toLong(), w.toLong(), 3L), OnnxJavaType.UINT8).use { t -> s.run(mapOf("images" to t)).use { r -> return f(r) } }
    }
    private fun floats(r: OrtSession.Result, name: String): FloatArray { val q = (r.get(name).get() as OnnxTensor).getFloatBuffer(); val a = FloatArray(q.remaining()); q.get(a); return a }
    private fun rows(a: FloatArray, n: Int) = Array(n) { a.copyOfRange(it * a.size / n, (it + 1) * a.size / n) }

    override fun units(view: ByteArray) = run(unit, view, 1, Geo.VH, Geo.VW) { Seen(floats(it, "pres"), floats(it, "tile_probs"), floats(it, "names")) }
    override fun find(view: ByteArray) = eye?.let { s -> run(s, view, 1, Geo.VH, Geo.VW) { floats(it, "pres") } }
    private val air = runCatching { env.createSession(open("fly.onnx"), opt) }.getOrNull()
    override fun fly(view: ByteArray) = air?.let { s -> run(s, view, 1, Geo.VH, Geo.VW) { floats(it, "fly") } }
    private val under = runCatching { env.createSession(open("drop.onnx"), plain) }.getOrNull()
    override fun drop(n: Int, img: ByteArray) = under?.let { s -> run(s, img, n, Under.S, Under.S) { rows(floats(it, "cards"), n) } }
    override fun names(n: Int, img: ByteArray) = zoom?.let { s -> run(s, img, n, Zoom.S, Zoom.S) { rows(floats(it, "names"), n) } }
    override fun cards(n: Int, img: ByteArray) = run(card, img, n, 72, 56) { rows(floats(it, "embeddings"), n) }
    override fun digits(kind: Digits, n: Int, img: ByteArray) = run(digit.getValue(kind), img, n, kind.h, kind.w) { rows(floats(it, "probs"), n) }
    override fun close() { unit.close(); eye?.close(); air?.close(); under?.close(); zoom?.close(); card.close(); digit.values.forEach { it.close() }; opt.close(); one.close(); plain.close() }
}
