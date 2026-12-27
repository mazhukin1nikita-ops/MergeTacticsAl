package com.mergetacticsai.duel

import kotlin.math.max

/**
 * Оценка положения: маленькая нейросеть, которая по полю, башням, эликсиру и времени говорит, кто победит. Училась на боях ИИ с самим собой
 * (tools/duel/README). Файл весов — assets/duel/net.txt: размеры слоёв, затем числа.
 */
class Net(text: String) {
    companion object {
        const val N = 90
        private const val TANK = 0; private const val SHOT = 1; private const val REST = 2

        /** Признаки положения глазами стороны [s]. Соперник зеркален, поэтому сеть одна на обе стороны. */
        fun features(d: Duel, s: Int, f: FloatArray) {
            f.fill(0f); val b = d.book; val e = 1 - s
            for (k in 0..1) { val w = if (k == 0) s else e
                // Левая башня — левая глазами этой стороны доски, внизу которой стоим мы.
                val l = if (s == 0) w * 3 else w * 3 + 1; val r = if (s == 0) w * 3 + 1 else w * 3
                f[k * 5] = d.hp[l] / 3052f; f[k * 5 + 1] = d.hp[r] / 3052f; f[k * 5 + 2] = if (d.hp[l] > 0f) 1f else 0f; f[k * 5 + 3] = if (d.hp[r] > 0f) 1f else 0f; f[k * 5 + 4] = d.hp[w * 3 + 2] / 4824f
                f[10 + k] = d.elixir[w] / 10f
            }
            f[12] = d.time / 300f; f[13] = if (d.time >= 120f) 1f else 0f; f[14] = if (d.time >= 180f) 1f else 0f; f[15] = (d.crowns[s] - d.crowns[e]) / 3f
            f[16] = max(0f, (d.time - 240f) / 60f)
            for (i in 6 until d.n) { if (d.hp[i] <= 0f) continue; val u = d.u(i); val k = if (d.side[i] == s) 0 else 1
                val x = if (s == 0) d.x[i] else Duel.W - d.x[i]; val y = if (s == 0) d.y[i] else Duel.H - d.y[i]
                val lane = if (x < 9f) 0 else 1; val v = u.worth * (.3f + .7f * ((d.hp[i] + d.shield[i]) / (u.hp + u.shield)).coerceIn(0f, 1f)) / 5f
                if (u.building) { f[66 + k] += v; f[68 + k * 2 + lane] += v; if (u.air) f[72 + k] += v; continue }
                val z = if (y < 10f) 0 else if (y < 16f) 1 else if (y < 22f) 2 else 3
                val c = if (u.bldOnly) TANK else if (u.ranged) SHOT else REST
                f[17 + k * 24 + lane * 12 + z * 3 + c] += v
                if (u.fly) f[74 + k * 2 + lane] += v; if (u.air) f[78 + k * 2 + lane] += v
                if (d.busy[i] && d.aimedAtTower(i)) f[82 + k] += v
                if (u.aoe > 0f) f[84 + k] += v
            }
            for (i in 0 until d.zn) { val c = b.cards[d.zc[i]]; val k = if (d.zs[i] == s) 0 else 1; if (c.type == "grave") f[86 + k] += 1f - d.zt[i] / 9f else f[88 + k] += .5f }
        }
    }
    private val sizes: IntArray; private val w: Array<FloatArray>; private val b: Array<FloatArray>; private val mean = FloatArray(N); private val sd = FloatArray(N)
    /** Сколько логита стоит одна капля эликсира: переводит ответ сети в капли. */
    val drop: Float
    init {
        val t = text.split(Regex("\\s+")).filter { it.isNotEmpty() }; var p = 0
        val l = t[p++].toInt(); sizes = IntArray(l) { t[p++].toInt() }; require(sizes[0] == N) { "Сеть на ${sizes[0]} признаков, а нужно $N" }
        drop = t[p++].toFloat(); for (i in 0 until N) mean[i] = t[p++].toFloat(); for (i in 0 until N) sd[i] = t[p++].toFloat()
        w = Array(l - 1) { q -> FloatArray(sizes[q] * sizes[q + 1]) }; b = Array(l - 1) { q -> FloatArray(sizes[q + 1]) }
        for (q in 0 until l - 1) { for (i in w[q].indices) w[q][i] = t[p++].toFloat(); for (i in b[q].indices) b[q][i] = t[p++].toFloat() }
    }
    private val f = FloatArray(N); private val h = Array(sizes.size) { FloatArray(sizes[it]) }
    /** Логит победы стороны [s]. */
    fun logit(d: Duel, s: Int): Float {
        features(d, s, f); val a = h[0]; for (i in 0 until N) a[i] = (f[i] - mean[i]) * sd[i]
        for (q in w.indices) { val x = h[q]; val y = h[q + 1]; val m = sizes[q]; val k = sizes[q + 1]; val ww = w[q]; System.arraycopy(b[q], 0, y, 0, k)
            // Веса лежат по входам: нулевых признаков много, и их пропускаем.
            for (i in 0 until m) { val v = x[i]; if (v != 0f) { val o = i * k; for (j in 0 until k) y[j] += v * ww[o + j] } }
            if (q < w.size - 1) for (j in 0 until k) if (y[j] < 0f) y[j] = 0f
        }
        return h[w.size][0]
    }
}
