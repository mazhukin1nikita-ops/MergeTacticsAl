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
    private val one = OrtSession.SessionOptions().apply { setIntraOpNumThreads(1) }
    private val unit = env.createSession(open("units.onnx"), opt)
    private val card = env.createSession(open("cards.onnx"), one)
    private val digit = mapOf(Digits.ELIXIR to env.createSession(open("elixir.onnx"), one), Digits.CLOCK to env.createSession(open("clock.onnx"), one), Digits.TOWER to env.createSession(open("tower.onnx"), one))

    private fun <T> run(s: OrtSession, b: ByteArray, n: Int, h: Int, w: Int, f: (OrtSession.Result) -> T): T {
        val d = ByteBuffer.allocateDirect(b.size).order(ByteOrder.nativeOrder()); d.put(b); d.rewind()
        OnnxTensor.createTensor(env, d, longArrayOf(n.toLong(), h.toLong(), w.toLong(), 3L), OnnxJavaType.UINT8).use { t -> s.run(mapOf("images" to t)).use { r -> return f(r) } }
    }
    private fun floats(r: OrtSession.Result, name: String): FloatArray { val q = (r.get(name).get() as OnnxTensor).getFloatBuffer(); val a = FloatArray(q.remaining()); q.get(a); return a }
    private fun rows(a: FloatArray, n: Int) = Array(n) { a.copyOfRange(it * a.size / n, (it + 1) * a.size / n) }

    override fun units(view: ByteArray) = run(unit, view, 1, Geo.VH, Geo.VW) { Seen(floats(it, "pres"), floats(it, "tile_probs"), floats(it, "names")) }
    override fun cards(n: Int, img: ByteArray) = run(card, img, n, 72, 56) { rows(floats(it, "embeddings"), n) }
    override fun digits(kind: Digits, n: Int, img: ByteArray) = run(digit.getValue(kind), img, n, kind.h, kind.w) { rows(floats(it, "probs"), n) }
    override fun close() { unit.close(); card.close(); digit.values.forEach { it.close() }; opt.close(); one.close() }
}
