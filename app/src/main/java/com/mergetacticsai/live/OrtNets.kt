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

/** Сети на телефоне: ONNX Runtime, обычный процессор. [open] отдаёт файл модели по имени. */
class OrtNets(open: (String) -> ByteArray, threads: Int = 4) : Nets, AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val opt = OrtSession.SessionOptions().apply { setIntraOpNumThreads(threads) }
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
