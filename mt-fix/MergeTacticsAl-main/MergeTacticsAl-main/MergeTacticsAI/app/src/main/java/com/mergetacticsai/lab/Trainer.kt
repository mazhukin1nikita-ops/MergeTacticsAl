package com.mergetacticsai.lab

import com.mergetacticsai.duel.Net
import java.util.Random
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/** Положения из сыгранных боёв и чем бой кончился. Старые вытесняются новыми. */
class Bank(val size: Int) {
    private val x = arrayOfNulls<FloatArray>(size); private val y = FloatArray(size); private val g = IntArray(size); var n = 0; private set; private var at = 0
    @Synchronized fun add(f: FloatArray, win: Float, game: Int) { x[at] = f; y[at] = win; g[at] = game; at = (at + 1) % size; if (n < size) n++ }
    fun x(i: Int) = x[i]!!; fun y(i: Int) = y[i]
    /** Каждый десятый бой в обучение не идёт: по нему видно, научилась сеть или зазубрила. */
    fun test(i: Int) = g[i] % 10 == 0
}

/** Доучивает сеть оценки на положениях из боёв лаборатории: обычный обратный проход и Adam. Файл сети — того же вида, что assets/duel/net.txt. */
class Trainer(text: String) {
    private val sizes: IntArray; private val drop: Float; private val mean = FloatArray(Net.N); private val sd = FloatArray(Net.N); private val p: Array<FloatArray>
    init { val t = text.split(Regex("\\s+")).filter { it.isNotEmpty() }; var i = 0; val l = t[i++].toInt(); sizes = IntArray(l) { t[i++].toInt() }; require(sizes[0] == Net.N); drop = t[i++].toFloat(); for (k in mean.indices) mean[k] = t[i++].toFloat(); for (k in sd.indices) sd[k] = t[i++].toFloat()
        p = Array((l - 1) * 2) { q -> FloatArray(if (q % 2 == 0) sizes[q / 2] * sizes[q / 2 + 1] else sizes[q / 2 + 1]) { t[i++].toFloat() } } }
    private val h = Array(sizes.size) { FloatArray(sizes[it]) }; private val e = Array(sizes.size) { FloatArray(sizes[it]) }
    private val g = Array(p.size) { FloatArray(p[it].size) }; private val m = Array(p.size) { FloatArray(p[it].size) }; private val v = Array(p.size) { FloatArray(p[it].size) }; private var step = 0

    fun logit(f: FloatArray): Float { val a = h[0]; for (i in a.indices) a[i] = (f[i] - mean[i]) * sd[i]
        for (q in 0 until sizes.size - 1) { val x = h[q]; val y = h[q + 1]; val w = p[q * 2]; System.arraycopy(p[q * 2 + 1], 0, y, 0, y.size); for (i in x.indices) { val c = x[i]; if (c != 0f) { val o = i * y.size; for (j in y.indices) y[j] += c * w[o + j] } }; if (q < sizes.size - 2) for (j in y.indices) if (y[j] < 0f) y[j] = 0f }
        return h.last()[0] }
    private fun back(d: Float) { e.last()[0] = d
        for (q in sizes.size - 2 downTo 0) { val x = h[q]; val dy = e[q + 1]; val w = p[q * 2]; val gw = g[q * 2]; val gb = g[q * 2 + 1]; for (j in dy.indices) gb[j] += dy[j]
            val dx = e[q]; for (i in x.indices) { val o = i * dy.size; val c = x[i]; if (c != 0f) for (j in dy.indices) gw[o + j] += c * dy[j]; if (q > 0) { var s = 0f; if (c > 0f) for (j in dy.indices) s += w[o + j] * dy[j]; dx[i] = s } } } }
    private fun adam(rate: Float, k: Int) { step++; val a = 1f - Math.pow(.9, step.toDouble()).toFloat(); val b = 1f - Math.pow(.999, step.toDouble()).toFloat()
        for (q in p.indices) for (i in p[q].indices) { val z = g[q][i] / k; m[q][i] = .9f * m[q][i] + .1f * z; v[q][i] = .999f * v[q][i] + .001f * z * z; p[q][i] -= rate * (m[q][i] / a) / (sqrt(v[q][i] / b) + 1e-8f); g[q][i] = 0f } }

    /** Средняя ошибка на отложенных боях: меньше — лучше. */
    fun loss(b: Bank): Float { var s = 0.0; var n = 0; for (i in 0 until b.n) if (b.test(i)) { val z = logit(b.x(i)); s += maxOf(z, 0f) - z * b.y(i) + Math.log1p(exp(-abs(z).toDouble())); n++ }; return if (n == 0) 0f else (s / n).toFloat() }

    /** Проходит по банку [epochs] раз. Возвращает ошибку на отложенных боях до и после; [stop] прерывает. */
    fun fit(b: Bank, epochs: Int, rate: Float, seed: Long, stop: () -> Boolean = { false }): FloatArray {
        val before = loss(b); val r = Random(seed); val ix = (0 until b.n).filter { !b.test(it) }.toIntArray(); if (ix.isEmpty()) return floatArrayOf(before, before)
        for (q in 0 until epochs) { for (i in ix.size - 1 downTo 1) { val j = r.nextInt(i + 1); val t = ix[i]; ix[i] = ix[j]; ix[j] = t }
            var k = 0; for (i in ix) { val z = logit(b.x(i)); back((1.0 / (1.0 + exp(-z.toDouble()))).toFloat() - b.y(i)); if (++k == 256) { adam(rate * (1f - .8f * q / epochs), k); k = 0; if (stop()) return floatArrayOf(before, loss(b)) } }; if (k > 0) adam(rate, k) }
        return floatArrayOf(before, loss(b))
    }
    fun text(): String { val o = StringBuilder(); o.append(sizes.size); for (s in sizes) o.append(' ').append(s); o.append('\n').append(drop).append('\n'); fun put(a: FloatArray) { for (i in a.indices) { if (i > 0) o.append(' '); o.append(Math.round(a[i] * 1e5) / 1e5f) }; o.append('\n') }; put(mean); put(sd); for (a in p) put(a); return o.toString() }
}
