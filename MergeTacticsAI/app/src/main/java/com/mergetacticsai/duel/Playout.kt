package com.mergetacticsai.duel

import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Доигрывает бой за обоих по многу раз и сравнивает ходы по среднему итогу. Взгляд на пять секунд вперёд без ответов соперника для разбора не годится:
 * проверка (tools/duel/Valid.kt) показала, что после «лучших» по нему ходов выигрывают лишь на 1,6 ± 1,8 % чаще.
 */
class Playout(private val book: CardBook, private val mind: (Long) -> Ai, private val threads: Int = max(1, Runtime.getRuntime().availableProcessors().coerceAtMost(5) - 1)) {
    companion object {
        /** Быстрый игрок для доигрывания: одинаковый у обеих сторон. */
        val FAST = Ai.Level(3.5f, 0, 1, .5f, 1f, 6)
        const val SECS = 22f
    }
    /** Итог хода: [v] — перевес в каплях, по одному числу на каждое продолжение; [mine] и [foe] — сколько здоровья в среднем теряют башни. */
    class Line(val play: Play?, val v: ArrayList<Float> = ArrayList()) { var mine = 0f; var foe = 0f; val mean get() = if (v.isEmpty()) 0f else v.sum() / v.size }

    private class Seat(val d: Duel, val a: Ai, val b: Ai)
    private val local = object : ThreadLocal<Seat>() { override fun initialValue() = Seat(Duel(book), mind(11), mind(12)) }
    private val pool = Executors.newFixedThreadPool(threads) { Thread(it, "duel-playout").apply { isDaemon = true } }
    fun close() { pool.shutdownNow() }

    /** Одно продолжение; [see] получает поле после каждого шага. */
    fun run(s: Duel, p: Play?, seed: Long, secs: Float = SECS, see: ((Duel) -> Unit)? = null): Duel {
        val t = local.get()!!; val d = t.d.copyFrom(s); if (p != null && !p.wait) d.play(0, p.slot, p.x, p.y)
        t.a.reseed(seed * 2 + 1); t.b.reseed(seed * 2 + 2); d.reseed(seed)
        // Ход уже сделан (или пропущен) — свой следующий не раньше чем через секунду. Соперник отвечает, когда успеет.
        var na = d.time + 1f; var nb = d.time + .3f + .7f * t.b.rnd(); val end = d.time + secs
        while (!d.over && d.time < end) { d.step(); see?.invoke(d)
            if (!d.over && d.time >= na) { na = d.time + FAST.every * (.8f + .4f * t.a.rnd()); t.a.decide(d, 0, FAST, null)?.let { d.play(0, it.slot, it.x, it.y) } }
            if (!d.over && d.time >= nb) { nb = d.time + FAST.every * (.8f + .4f * t.b.rnd()); t.b.decide(d, 1, FAST, null)?.let { d.play(1, it.slot, it.x, it.y) } }
        }
        return d
    }

    private fun more(s: Duel, l: List<Line>, from: Int, k: Int, salt: Long) {
        val h0 = s.hp[0] + s.hp[1] + s.hp[2]; val h1 = s.hp[3] + s.hp[4] + s.hp[5]
        val jobs = l.flatMap { x -> (from until from + k).map { q -> x to pool.submit(Callable { val d = run(s, x.play, salt + q); floatArrayOf(local.get()!!.a.value(d, 0).coerceIn(-40f, 40f), h0 - d.hp[0] - d.hp[1] - d.hp[2], h1 - d.hp[3] - d.hp[4] - d.hp[5]) }) } }
        for ((x, f) in jobs) { val r = f.get(); x.v += r[0]; x.mine += r[1]; x.foe += r[2] }
    }

    /**
     * Сравнивает ходы. Сначала понемногу все, потом много — ход игрока ([l] первым) и двух лучших. Продолжения у всех одни и те же, поэтому сравнение честное.
     * Лучший выбирается по первой половине, а разница считается по второй: иначе везение выдавало бы себя за хороший ход.
     */
    fun compare(s: Duel, plays: List<Play?>, first: Int, second: Int, salt: Long): Pair<Line, Line> {
        val l = plays.map { Line(it) }; more(s, l, 0, first, salt)
        val best = l.maxByOrNull { it.mean }!!; val a = Line(plays[0]); val b = Line(best.play)
        if (best === l[0]) { a.v += l[0].v; b.v += l[0].v; return a to b }
        more(s, listOf(a, b), 1000, second, salt); for (x in listOf(a, b)) { x.mine /= x.v.size; x.foe /= x.v.size }
        return a to b
    }
    /** Разница средних и её погрешность. */
    fun gap(a: Line, b: Line): Pair<Float, Float> { val n = a.v.size; val d = FloatArray(n) { b.v[it] - a.v[it] }; val m = d.sum() / n; var q = 0f; for (x in d) q += (x - m) * (x - m); return m to sqrt(q / max(1, n - 1) / n) }
}
