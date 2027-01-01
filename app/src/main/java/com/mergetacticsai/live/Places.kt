package com.mergetacticsai.live

import com.mergetacticsai.duel.*
import kotlin.math.*

/**
 * Книга мест: assets/live/places.bin. Судья сыграл каждую карту колоды в каждую клетку моей половины против 26 атак, в шесть разных мгновений, и посчитал,
 * сколько капель это даёт за двадцать секунд: уцелевшая башня, урон чужой, кто остался жив. Просчёт бота смотрит только на 5,5 секунды и в таких положениях
 * ставил карту на одну-две капли хуже лучшей клетки. Книга не решает, ходить ли и какой картой, она подсказывает только место.
 */
class Places(private val b: ByteArray, private val book: CardBook) {
    private val threats: IntArray; private val cards: IntArray; private val steps: Int; private val from: Int; private val size: Int
    init { var i = 0; val t = b[i++].toInt(); val c = b[i++].toInt(); steps = b[i++].toInt()
        fun word(): String { val n = b[i++].toInt(); return String(b, i, n).also { i += n } }
        threats = IntArray(t) { book.unitIx[word()] ?: -1 }; cards = IntArray(c) { book.cardIx[word()] ?: -1 }; from = i; size = 2 + c * W * H
        require(b.size == from + t * steps * size) { "книга мест повреждена" } }

    /** Главная угроза на поле и место в книге: между какими мгновениями мы сейчас, с какой стороны и насколько положение похоже на книжное. */
    class At(@JvmField val threat: Int, @JvmField val a: Int, @JvmField val w: Float, @JvmField val mirror: Boolean, @JvmField val share: Float)

    private fun ux(t: Int, p: Int) = b[from + (t * steps + p) * size] / 5f
    private fun uy(t: Int, p: Int) = b[from + (t * steps + p) * size + 1] / 4f

    fun find(d: Duel): At? { var all = 0f; var best = -1; var top = 0f
        for (i in 6 until d.n) { if (d.side[i] != 1 || d.hp[i] <= 0f || d.y[i] < 11f) continue; val w = d.u(i).worth; all += w; var g = 0f
            for (j in 6 until d.n) if (d.side[j] == 1 && d.hp[j] > 0f && d.def[j] == d.def[i] && hypot(d.x[j] - d.x[i], d.y[j] - d.y[i]) < 4f) g += d.u(j).worth
            val s = g + d.y[i] * .01f; if (s > top) { top = s; best = i } }
        if (best < 0 || top < 1.5f) return null; val t = threats.indexOf(d.def[best]); if (t < 0) return null
        val right = d.x[best] > Duel.W / 2; val x = if (right) Duel.W - d.x[best] else d.x[best]; val y = d.y[best]; val share = (top / max(all, .1f)).coerceAtMost(1f); if (share < .5f) return null
        var k = -1; for (p in 0 until steps) if (uy(t, p) > 0f && (k < 0 || abs(uy(t, p) - y) < abs(uy(t, k) - y) - .05f)) k = p
        if (k < 0 || abs(uy(t, k) - y) > 2.2f || abs(ux(t, k) - x) > 2.6f) return null
        // Между двумя соседними мгновениями берём среднее по тому, где сейчас войско.
        val n = if (k + 1 < steps && uy(t, k + 1) > uy(t, k) && y > uy(t, k)) k + 1 else if (k > 0 && uy(t, k - 1) in .1f..<uy(t, k) && y < uy(t, k)) k - 1 else k
        val w = if (n == k) 0f else ((y - uy(t, k)) / (uy(t, n) - uy(t, k))).coerceIn(0f, 1f); var mine = 0f
        for (i in 6 until d.n) if (d.side[i] == 0 && d.hp[i] > 0f && d.y[i] > 12f && abs(d.x[i] - d.x[best]) < 7f) mine += d.u(i).worth
        return At(t * 16 + n, k, w, right, share * share / (1f + mine / 5f)) }

    private fun cell(t: Int, p: Int, c: Int, x: Int, y: Int): Float { if (x !in 0 until W || y - TOP !in 0 until H) return Float.NaN; val v = b[from + (t * steps + p) * size + 2 + (c * H + y - TOP) * W + x]; return if (v == (-128).toByte()) Float.NaN else v / 5f }
    /** Сколько капель даст карта в этой клетке; NaN — в книге этого нет. */
    fun value(at: At, card: Int, x: Float, y: Float): Float { val c = cards.indexOf(card); if (c < 0) return Float.NaN; val t = at.threat / 16; val n = at.threat % 16; val cx = (if (at.mirror) Duel.W - x else x).toInt().coerceIn(0, W - 1); val cy = y.toInt()
        val a = cell(t, at.a, c, cx, cy); val z = cell(t, n, c, cx, cy); return if (a.isNaN()) z else if (z.isNaN()) a else a + (z - a) * at.w }
    /** Лучшие клетки карты, не ближе двух клеток друг к другу. */
    fun best(at: At, card: Int, k: Int): List<FloatArray> { val l = ArrayList<FloatArray>(); for (y in TOP + 2 until TOP + H) for (x in 0 until W) { val v = value(at, card, x + .5f, y + .5f); if (!v.isNaN()) l += floatArrayOf(x + .5f, y + .5f, v) }
        l.sortByDescending { it[2] }; val o = ArrayList<FloatArray>(); for (q in l) { if (o.size >= k) break; if (o.none { hypot(it[0] - q[0], it[1] - q[1]) < 2f }) o += q }; return o }
    companion object { const val W = 18; const val H = 17; const val TOP = 15 }
}
