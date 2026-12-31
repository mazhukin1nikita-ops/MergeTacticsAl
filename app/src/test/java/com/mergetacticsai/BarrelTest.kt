package com.mergetacticsai

import com.mergetacticsai.duel.*
import com.mergetacticsai.live.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** Летящая Бочка с гоблинами и свои войска-призраки: проигранный бой 31.12, 01:21. */
class BarrelTest {
    private fun asset(n: String) = listOf("src/main/assets/$n", "app/src/main/assets/$n").map { File(it) }.first { it.exists() }
    private val book = CardBook(asset("duel/cards.txt").readText() + "\n" + asset("live/cards_extra.txt").readText())
    private fun id(k: String) = book.cardIx.getValue(k); private val barrel = id("goblin_barrel"); private val speed = book.cards[barrel].proj
    /** Ответ сети: уверенность 6 в клетках, где на экране бочка ([x], [y] — клетки поля). */
    private fun heat(vararg at: Pair<Float, Float>) = FloatArray(Barrels.W * Barrels.H) { -8f }.also { h -> for ((x, y) in at) { val i = ((x * Geo.GW + Geo.GX) / 8f).toInt(); val j = ((y * Geo.GH + Geo.GY - Geo.VTOP) / 8f).toInt(); h[j * Barrels.W + i] = 6f } }

    // Места бочек сняты с записи: кадры 33, 67, 145 и 167.
    @Test fun `бочку на дуге видит и знает, к какой башне она летит`() { for ((x, y, k) in listOf(Triple(5.9f, 7.5f, .56f), Triple(6.0f, 7.2f, .54f))) { val l = Barrels.read(heat(x to y)); assertEquals(1, l.size); assertEquals(0, l[0].side); assertEquals(k, l[0].done, .08f) }
        for ((x, y, k) in listOf(Triple(12.6f, 9.7f, .66f), Triple(13.8f, 17.6f, .87f))) { val l = Barrels.read(heat(x to y)); assertEquals(1, l.size); assertEquals(1, l[0].side); assertEquals(k, l[0].done, .08f) } }
    @Test fun `две бочки сразу - к обеим башням`() { val l = Barrels.read(heat(4.6f to 14.7f, 13.3f to 14.9f)); assertEquals(setOf(0, 1), l.map { it.side }.toSet()) }
    @Test fun `бочка на земле, у края и над королём - не летящая`() { assertTrue(Barrels.read(heat(8.8f to 1.2f)).isEmpty()); assertTrue(Barrels.read(heat(6f to 20f)).isEmpty()); assertTrue(Barrels.read(heat(1.5f to 8f)).isEmpty()); assertTrue(Barrels.read(null).isEmpty()); assertTrue(Barrels.read(FloatArray(Barrels.W * Barrels.H) { -8f }).isEmpty()) }
    /** Бочка на записях летит 2,7 с, а в просчёте медленнее. Ставим её туда, откуда до башни ей лететь столько же секунд, сколько настоящей. */
    @Test fun `до падения в просчёте столько же, сколько в бою`() { for (k in listOf(.2f, .5f, .8f)) { val g = Barrels.Fly(0, k, 1f, 0f, 0f).ground(speed); val left = Math.hypot((g[0] - 3.5).toDouble(), (g[1] - 25.5).toDouble()).toFloat() / speed; assertEquals((1f - k) / Barrels.PACE, left, .15f) } }

    private val hog = "hog musketeer ice_golem ice_spirit skeletons knight fireball log".split(' ').map { id(it) }.toIntArray()
    private fun brain() = Brain(book, asset("duel/net.txt").readText(), hog, null, Ai.Level(5.5f, 12, 4, 0f, .4f), 3, null)
    private fun spot(x: Float, y: Float, unit: String, side: Int, mark: Int = side) = Spot(side, x, y, .85f, FloatArray(Names.N) { -6f }.also { it[Names.UNITS.indexOf(unit)] = 3f }, mark, false, -1f)
    private fun read(t: Float, l: List<Spot>, air: List<Bolt> = emptyList(), el: Int = 6) = Reading(l, 150f - t, el, IntArray(6) { -1 }, BooleanArray(6) { true }, intArrayOf(id("log"), id("skeletons"), id("fireball"), id("ice_golem")), id("hog"), air = air)
    private fun sides(d: Duel, s: Int, n: String) = (6 until d.n).count { d.side[it] == s && d.hp[it] > 0f && d.u(it).name == n }
    private fun order(k: String, x: Float, y: Float) = Order(0, book.cards[id(k)], x, y, 0f)

    @Test fun `своё войско без сыгранной карты - призрак`() { fun seen(on: Boolean): Int { Brain.ALIBI = on; try { val b = brain(); var t = 0f; while (t < 6f) { b.see(read(t, if (t > 4f) listOf(spot(4f, 25f, "musketeer", 0)) else emptyList()), t); t += .2f }; return sides(b.world(hog.copyOf(4), hog[4]), 0, "Musketeer") } finally { Brain.ALIBI = true } }
        assertEquals("раньше бот верил", 1, seen(false)); assertEquals(0, seen(true)) }
    @Test fun `своё войско, которое бот выставил сам, на месте`() { val b = brain(); var t = 0f; while (t < 9f) { if (abs(t - 4f) < .05f) b.played(order("musketeer", 4.5f, 20.5f), .6f); b.see(read(t, if (t > 4.6f) listOf(spot(4.5f, 20.5f - max0(t - 5.6f), "musketeer", 0)) else emptyList()), t); t += .2f }
        assertEquals(1, sides(b.world(hog.copyOf(4), hog[4]), 0, "Musketeer")); assertTrue(b.tracks.list.first { it.side == 0 }.own) }
    @Test fun `рядом с настоящим второго такого же нет`() { val b = brain(); var t = 0f; while (t < 9f) { if (abs(t - 4f) < .05f) b.played(order("musketeer", 4.5f, 20.5f), .6f); b.see(read(t, if (t > 4.6f) listOf(spot(4.5f, 20.5f - max0(t - 5.6f), "musketeer", 0)) + (if (t > 6f) listOf(spot(14.5f, 25f, "musketeer", 0)) else emptyList()) else emptyList()), t); t += .2f }
        assertEquals(1, sides(b.world(hog.copyOf(4), hog[4]), 0, "Musketeer")) }
    private fun max0(v: Float) = if (v > 0f) v else 0f

    /** Как летит бочка: пять кадров в секунду, 2,7 с от короля до левой башни. */
    private fun fly(b: Brain, from: Float, till: Float, sideOf: Int = 0) { var t = 0f; while (t < till) { val k = (t - from) * Barrels.PACE; b.see(read(t, emptyList(), if (k in .06f..1f) listOf(Barrels.Fly(sideOf, k, 1f, 0f, 0f).ground(speed).let { Bolt(barrel, it[0], it[1]) }) else emptyList(), el = 7), t); t += .2f } }
    @Test fun `за одну бочку эликсир списан один раз, и в просчёте она одна`() { val b = brain(); fly(b, 3f, 4.6f); assertEquals(b.log.toString(), 1, b.log.count { it.startsWith("соперник: Бочка с гоблинами") }); val d = b.world(hog.copyOf(4), hog[4]); assertEquals(1, (0 until d.pn).count { d.ps[it] == 1 && d.pc[it] == barrel }) }
    @Test fun `неподвижный круг - не бочка`() { val b = brain(); var t = 0f; while (t < 6f) { b.see(read(t, emptyList(), if (t > 2f) listOf(Bolt(barrel, 5.2f, 18f)) else emptyList()), t); t += .2f }; assertTrue(b.log.toString(), b.log.none { it.startsWith("соперник:") }) }
    @Test fun `на летящую бочку бот отвечает, пока она в воздухе, а без неё ждёт`() { fun go(on: Boolean): String? { val b = brain(); var t = 0f; while (t < 5.7f) { val k = (t - 3f) * Barrels.PACE; val r = read(t, emptyList(), if (on && k > .06f) listOf(Barrels.Fly(0, k, 1f, 0f, 0f).ground(speed).let { Bolt(barrel, it[0], it[1]) }) else emptyList(), el = (4f + t / 2.8f).toInt()); b.see(r, t)
            if (t > 3.6f) b.decide(r, .7f)?.let { return "${it.card.key} ${it.x.toInt()}" }; t += .2f }; return null }
        val a = go(true); assertNotNull("бочка упала, а бот стоит", a); assertTrue(a, a!!.split(' ')[0] in listOf("log", "fireball", "skeletons", "ice_golem")); assertTrue(a, a.split(' ')[1].toInt() in 1..6); assertNotEquals(a, go(false)) }
}
