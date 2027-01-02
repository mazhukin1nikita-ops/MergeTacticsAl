package com.mergetacticsai.live

import com.mergetacticsai.duel.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

/**
 * Чемпион эволюции: маленькая сеть (268 признаков → 160 → 128 → ходы), которая выучилась сама в боях точного симулятора, см. tools/lab/evo. Знает одну колоду,
 * «Хог 2.6» с Рыцарем. Признаки и список ходов обязаны совпадать с feat.rs: порядок менять нельзя.
 */
class Champ(bytes: ByteArray, private val book: CardBook) {
    private val w: FloatArray; /** Сколько ходов знает. */ val acts: Int; private val deck = DECK.map { book.cardIx.getValue(it) }.toIntArray()
    init { val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN); require(b.getInt() == 0x4D414843 && b.getInt() == N) { "сеть чемпиона повреждена" }; acts = b.getInt(); val n = b.getInt(); w = FloatArray(n) { b.getFloat() }; require(acts == MOVES.size && n == N * H1 + H1 + H1 * H2 + H2 + H2 * (acts + 1) + acts + 1) { "сеть чемпиона другой формы" } }

    class Unit(@JvmField val mine: Boolean, @JvmField val x: Float, @JvmField val y: Float, @JvmField val part: Float, @JvmField val u: UnitDef) { val worth get() = u.worth * part }
    /** Сыгранная карта: номер в книге карт, когда легла, цена, здание ли. */ class Played(@JvmField val card: Int, @JvmField val at: Float, @JvmField val cost: Int, @JvmField val building: Boolean)
    /** Поле глазами бота: он внизу, башни — свой король, левая, правая, чужие король, левая, правая. [hand] и [next] — номера карт в книге. */
    class See(@JvmField val el: Float, @JvmField val foe: Float, @JvmField val t: Float, @JvmField val tw: FloatArray, @JvmField val hand: IntArray, @JvmField val next: Int, @JvmField val un: List<Unit>, /** Свои последние ходы: карта и сколько секунд назад решили. */ @JvmField val mine: List<Pair<Int, Float>>, @JvmField val his: List<Played>)

    fun features(v: See): FloatArray { val f = FloatArray(N); fun b(x: Boolean) = if (x) 1f else 0f
        f[0] = v.el / 10f; f[1] = v.foe / 10f; f[2] = v.t / 300f; f[3] = b(v.t >= 120f); f[4] = b(v.t >= 180f); f[5] = b(v.el >= 9.5f)
        for (k in 0..5) f[6 + k] = v.tw[k]; for ((q, k) in intArrayOf(1, 2, 4, 5).withIndex()) f[12 + q] = b(v.tw[k] > 0f)
        for (i in 0..7) { if (deck[i] in v.hand) { f[16 + i] = 1f; if (v.el >= book.cards[deck[i]].cost) f[32 + i] = 1f }; if (v.next == deck[i]) f[24 + i] = 1f }
        for ((c, ago) in v.mine.takeLast(4)) if (ago < 1.9f) { val i = deck.indexOf(c); if (i >= 0) f[40 + i] = 1f }
        val top = Array(2) { arrayOfNulls<Unit>(2) }; val own = arrayOfNulls<Unit>(2); var bl: Unit? = null
        for (u in v.un) { val l = if (u.x >= 9f) 1 else 0; val z = ZONES.indexOfFirst { u.y < it }.let { if (it < 0) 6 else it }; f[48 + (if (u.mine) 0 else 84) + l * 42 + z * 6 + kind(u.u)] += u.worth / 5f
            if (u.mine) { if (!u.u.building && (own[l] == null || u.y < own[l]!!.y)) own[l] = u }
            else if (u.u.building) { if (bl == null || u.y > bl!!.y) bl = u }
            else if (top[l][0] == null || u.y > top[l][0]!!.y) { top[l][1] = top[l][0]; top[l][0] = u } else if (top[l][1] == null || u.y > top[l][1]!!.y) top[l][1] = u }
        for (l in 0..1) { for (k in 0..1) { val u = top[l][k] ?: continue; val o = 216 + l * 16 + k * 8; f[o] = 1f; f[o + 1] = u.x / 18f; f[o + 2] = u.y / 32f; f[o + 3] = u.part * (u.u.hp + u.u.shield) / 4000f; f[o + 4] = u.u.speed / 2.4f; f[o + 5] = b(u.u.bldOnly); f[o + 6] = b(u.u.fly); f[o + 7] = u.u.range / 6f }
            val u = own[l] ?: continue; val o = 248 + l * 6; f[o] = 1f; f[o + 1] = u.x / 18f; f[o + 2] = u.y / 32f; f[o + 3] = u.part * (u.u.hp + u.u.shield) / 4000f; f[o + 4] = b(u.u.bldOnly); f[o + 5] = u.u.range / 6f }
        bl?.let { f[260] = 1f; f[261] = it.x / 18f; f[262] = it.y / 32f }
        val n = v.his.size; val h = v.his.indexOfLast { it.building }; f[263] = if (h < 0) 1f else min(1f, (n - 1 - h) / 8f); f[264] = b(h >= 0); f[265] = v.his.map { it.card }.toSet().size / 8f
        val p = v.his.lastOrNull(); if (p != null) { f[266] = ((v.t - p.at) / 10f).coerceIn(0f, 1f); f[267] = p.cost / 7f } else f[266] = 1f
        return f }
    /** Разряд войска: идёт только на здания, ближний бой, стрелок, летает, мелочь, здание. */
    private fun kind(u: UnitDef) = if (u.building) 5 else if (u.fly) 3 else if (u.bldOnly) 0 else if (u.worth < .9f) 4 else if (u.range > 2f) 2 else 1

    /** Выходы сети: по числу на ход и последним — оценка положения. */
    fun run(f: FloatArray): FloatArray { var p = 0
        fun layer(x: FloatArray, n: Int, relu: Boolean): FloatArray { val y = FloatArray(n); val s = p + x.size * n; for (j in 0 until n) y[j] = w[s + j]; for (i in x.indices) { val v = x[i]; if (v == 0f) continue; val o = p + i * n; for (j in 0 until n) y[j] += v * w[o + j] }; p = s + n; if (relu) for (j in 0 until n) if (y[j] < 0f) y[j] = 0f; return y }
        return layer(layer(layer(f, H1, true), H2, true), acts + 1, false) }

    /** Клетка хода; null — целиться не в кого. */
    fun cell(v: See, i: Int): IntArray? { val m = MOVES[i]; return if (m[1] >= 0) intArrayOf(m[1], m[2]) else aim(v, m[0], m[1]) }
    private fun to(x: Float, y: Float) = intArrayOf(x.coerceIn(0f, 17.9f).toInt(), y.coerceIn(0f, 31.9f).toInt())
    private fun aim(v: See, c: Int, k: Int): IntArray? { val foe = v.un.filter { !it.mine }
        if (c == 6) { when (k) { -1 -> return intArrayOf(3, 6); -2 -> return intArrayOf(14, 6); -3 -> return intArrayOf(3, 9); -4 -> return intArrayOf(14, 9) }; var s0 = 0f; var at: IntArray? = null; fun lead(q: Unit) = q.y + (if (q.u.building) 0f else q.u.speed * .8f)
            for (a in foe) { val x = a.x; val y = lead(a); var s = 0f; for (q in foe) { val dy = lead(q) - y; if ((q.x - x) * (q.x - x) + dy * dy < 6.3f) s += q.worth }
                if (k == -6) { val near = v.tw[4] > 0f && (3.5f - x).pow(2) + (6.5f - y).pow(2) < 12f || v.tw[5] > 0f && (14.5f - x).pow(2) + (6.5f - y).pow(2) < 12f; if (!near) continue; s += 1.5f }; if (s > s0) { s0 = s; at = to(x, y) } }; return at }
        var s0 = 0f; var at: IntArray? = null; for (a in foe) { if (a.u.fly || a.y <= 6f) continue; val y = (a.y + 1.5f + a.u.speed).coerceIn(17f, 31f); if (y - a.y > 10.5f) continue; var s = 0f; for (q in foe) if (!q.u.fly && abs(q.x - a.x) < 2.2f && q.y < y + .5f && y - q.y < 10.5f) s += min(2f, q.worth); if (s > s0) { s0 = s; at = to(a.x, y) } }; return at }

    /** Ход: карта (номер в книге, −1 — способность героя, −2 — ждать), клетка и насколько сеть в нём уверена. */ class Go(@JvmField val card: Int, @JvmField val x: Int, @JvmField val y: Int, @JvmField val p: Float)
    /** Все разрешённые ходы, лучшие первыми. [open] говорит, можно ли карту в клетку. */
    fun moves(v: See, skill: Boolean, open: (Int, Int, Int) -> Boolean): List<Go> { val o = run(features(v)); val l = ArrayList<Go>(); var top = -1e9f; val s = ArrayList<Float>()
        for (i in MOVES.indices) { val m = MOVES[i]; val g: Go = if (i == 0) Go(-2, 0, 0, 0f) else if (i == 1) { if (!skill) continue; Go(-1, 0, 0, 0f) } else { val c = deck[m[0]]; if (c !in v.hand || v.el < book.cards[c].cost) continue; val q = cell(v, i) ?: continue; if (!open(c, q[0], q[1])) continue; Go(c, q[0], q[1], 0f) }; l += g; s += o[i]; top = max(top, o[i]) }
        var z = 0f; for (q in s) z += exp(q - top); return l.mapIndexed { i, g -> Go(g.card, g.x, g.y, exp(s[i] - top) / z) }.sortedByDescending { it.p } }

    companion object { const val N = 268; const val H1 = 160; const val H2 = 128; private val ZONES = floatArrayOf(6.5f, 11f, 15f, 17f, 21f, 25.5f)
        /** Порядок карт у сети. */ val DECK = listOf("hog", "musketeer", "ice_golem", "ice_spirit", "skeletons", "knight", "fireball", "log")
        private fun cells(s: String) = s.split(' ').map { it.split(':').map { q -> q.toInt() } }
        private val HOG = cells("0:18 1:17 2:17 3:17 4:17 5:17 12:17 13:17 14:17 15:17 16:17 17:18 3:21 14:21 6:18 11:18")
        private val TROOP = cells("0:18 1:17 2:17 3:17 4:17 5:17 7:17 10:17 12:17 13:17 14:17 15:17 16:17 17:18 3:19 6:19 8:19 9:19 11:19 14:19 1:21 3:21 5:21 8:21 9:21 12:21 14:21 16:21 3:23 6:23 7:24 10:24 11:23 14:23 0:25 1:27 5:26 12:26 16:27 17:25 6:29 11:29 8:31 9:31 3:29 14:29")
        private val LOG = cells("3:17 14:17 3:21 14:21 3:26 14:26 8:19 9:19 6:23 11:23")
        /** Карта колоды и клетка; отрицательный x — прицел по скоплению. Первые два: ждать и способность. */
        val MOVES: Array<IntArray> = (listOf(intArrayOf(9, 0, 0), intArrayOf(8, 0, 0)) + HOG.map { intArrayOf(0, it[0], it[1]) } + (1..5).flatMap { c -> TROOP.map { intArrayOf(c, it[0], it[1]) } } + (0..5).map { intArrayOf(6, -1 - it, 0) } + LOG.map { intArrayOf(7, it[0], it[1]) } + listOf(intArrayOf(7, -1, 0))).toTypedArray() }
}
