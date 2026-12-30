package com.mergetacticsai

import com.mergetacticsai.duel.*
import com.mergetacticsai.live.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Бой 30.12 10:12: чужая колода, «известная» с ошибкой, Ярость вместо Кладбища; и числа, по которым ходит модель. */
class StrangerTest {
    private fun asset(n: String) = listOf("src/main/assets/$n", "app/src/main/assets/$n").map { File(it) }.first { it.exists() }
    private val book = CardBook(asset("duel/cards.txt").readText() + "\n" + asset("live/cards_extra.txt").readText())
    private fun id(k: String) = book.cardIx.getValue(k)
    private val hog = "hog musketeer ice_golem ice_spirit skeletons knight fireball log".split(' ').map { id(it) }.toIntArray()
    private val names = asset("live/smash_names.txt").readText()
    private class Say(val wait: Float) : SmashNet { var seen = IntArray(0); override fun run(obs: IntArray, open: ByteArray): FloatArray { seen = obs.clone(); return FloatArray(7 + 2304).also { it[0] = Math.log(wait.toDouble()).toFloat(); for (i in 1..4) it[i] = Math.log((1f - wait) / 4.0).toFloat() } } }
    private fun brain(net: SmashNet? = null) = Brain(book, null, hog, null, Ai.Level(5.5f, 2, 1, 0f, .3f), 3, net?.let { Smash(book, it, names) })
    private fun spot(side: Int, x: Float, y: Float, unit: String, hp: Float = 1f) = Spot(side, x, y, .85f, FloatArray(Names.N) { -6f }.also { it[Names.UNITS.indexOf(unit)] = 3f }, 1, false, hp)
    private fun read(spots: List<Spot>, el: Int = 5, clock: Float = 60f, yard: FloatArray? = null, air: List<Bolt> = emptyList(), hand: IntArray = hog.copyOf(4)) = Reading(spots, clock, el, IntArray(6) { -1 }, BooleanArray(6) { true }, hand, hog[4], yard = yard, air = air)
    private fun paid(b: Brain) = b.log.filter { it.startsWith("соперник:") }.map { it.substringAfter(": ").substringBefore(',') }

    @Test fun `лиловый круг Ярости — не Кладбище`() {
        fun go(edge: (Float) -> Float): List<String> { val b = brain(); var t = 0f; while (t < 8f) { b.see(read(emptyList(), yard = if (t in 4f..7f) floatArrayOf(4f, 23f, .7f, 0f, .7f * edge(t - 4f), .7f) else null), t); t += .25f }; return paid(b) }
        assertEquals(listOf("Кладбище"), go { 1f }); assertEquals("край круга пустой: это Ярость Дровосека", emptyList<String>(), go { a -> if (a < 1.1f) .85f else .3f }) }

    @Test fun `рассыпавшаяся Армия скелетов — не карта Скелеты`() { val b = brain(); var t = 0f
        while (t < 7f) { val l = ArrayList<Spot>(); if (t > 2f) for (i in 0..4) l += spot(1, 6f + i * 1.1f, 9f + (t - 2f) * 1.2f, "skeleton"); if (t > 4.2f) for (i in 0..1) l += spot(1, 5f - i, 12f + (t - 4.2f) * 1.2f + i, "skeleton"); b.see(read(l), t); t += .25f }
        assertEquals(b.log.toString(), 1, paid(b).size) }

    /** Соперник по очереди выставляет [cards] и убирает. */
    private fun parade(b: Brain, from: Float, cards: List<Pair<String, Float>>): Float { var t = from; for ((u, y) in cards) { var k = 0; while (k < 14) { b.see(read(listOf(spot(1, if (k < 99) 5f else 5f, y + k * .06f, u))), t); t += .25f; k++ }; repeat(24) { b.see(read(emptyList()), t); t += .25f } }; return t }
    private val eight = listOf("bandit", "mother_witch", "bowler", "knight", "battle_ram", "ice_golem", "princess", "valkyrie")
    @Test fun `колода соперника известна, только когда каждую карту видели дважды`() { val b = brain(); val t = parade(b, 0f, eight.map { it to 9f }); assertEquals(b.log.toString(), 8, paid(b).distinct().size); assertFalse(b.log.any { "известна" in it })
        parade(b, t, eight.map { it to 9f }); assertTrue(b.log.toString(), b.log.any { "известна" in it }) }
    @Test fun `незнакомец, которого видели дважды, открывает колоду снова`() { val b = brain(); val t = parade(b, 0f, (eight + eight).map { it to 9f }); assertTrue(b.log.any { "известна" in it }); val n = parade(b, t, listOf("giant_skeleton" to 9f, "giant_skeleton" to 9f))
        assertTrue(b.log.toString(), b.log.any { "лишняя карта" in it }); parade(b, n, listOf("giant_skeleton" to 9f)); assertTrue(b.log.toString(), "Гигантский скелет" in paid(b)) }

    @Test fun `списанная карта не съедает дробную часть эликсира`() { val b = brain(); var t = 0f; val rate = 1 / 2.8f; b.see(read(emptyList(), 6, -1f), t); var true0 = 6f
        while (t < 2f) { t += .1f; true0 += .1f * rate; b.see(read(emptyList(), true0.toInt(), -1f), t) }; assertEquals(true0, b.elixir, .08f)
        true0 -= 4f; repeat(3) { t += .1f; true0 += .1f * rate; b.see(read(emptyList(), true0.toInt(), -1f), t) }; assertTrue("${true0 % 1f}", true0 % 1f > .5f); assertEquals(true0, b.elixir, .1f) }

    @Test fun `новое войско соперника высаживается целую секунду, а идущее — уже нет`() { val m = Say(.99f); val b = brain(m); var t = 0f; while (t < 3f) { b.see(read(emptyList()), t); t += .2f }
        repeat(3) { b.see(read(listOf(spot(1, 5f, 9f, "knight"))), t); t += .2f }; b.decide(read(listOf(spot(1, 5f, 9f, "knight"))), 1f)
        fun left(): Int { val o = m.seen; for (r in 0 until o[48]) { val a = 224 + r * 34; if (o[a + 1] == 1 && o[a + 2] == 1) return o[a + 17] }; return -1 }; assertTrue("${left()}", left() in 350..700)
        val c = brain(m); t = 0f; while (t < 3f) { c.see(read(emptyList()), t); t += .2f }; for (k in 0..3) { c.see(read(listOf(spot(1, 5f, 9f + k * .4f, "knight", .5f))), t); t += .2f }; c.decide(read(listOf(spot(1, 5f, 10.2f, "knight", .5f))), 1f); assertTrue("${left()}", left() <= 0) }

    @Test fun `бочка с гоблинами в полёте платится и попадает в просчёт`() { val b = brain(); var t = 0f; while (t < 4f) { b.see(read(emptyList()), t); t += .2f }; val c = id("goblin_barrel")
        b.see(read(emptyList(), air = listOf(Bolt(c, 9f, 5f))), t); assertTrue("одна вспышка — ещё не карта", paid(b).isEmpty()); for (k in 1..5) { t += .2f; b.see(read(emptyList(), air = listOf(Bolt(c, 9f - k * .4f, 5f + k * 1.55f))), t); b.world(hog.copyOf(4), hog[4]) }
        assertEquals(1, paid(b).size); val d = b.world(hog.copyOf(4), hog[4]); assertTrue("бочка летит в просчёте", (0 until d.pn).any { d.ps[it] == 1 && d.pc[it] == c })
        while (t < 9f) { t += .2f; b.see(read(emptyList()), t); b.world(hog.copyOf(4), hog[4]) }; assertEquals("второй раз не платим", 1, paid(b).size) }

    private fun tower(el: Int, hp: IntArray, bars: BooleanArray, fill: FloatArray? = null, clock: Float = -1f) = Reading(emptyList(), clock, el, hp, bars, hog.copyOf(4), hog[4], fill = fill)
    @Test fun `«6» над спящим королём — не здоровье`() { fun go(on: Boolean): Float { Brain.BARE = on; try { val b = brain(); var t = 0f; while (t < 9f) { b.see(tower(6, IntArray(6) { if (it % 3 == 2) (if (it == 5 && t > 2f) 6 else -1) else 4858 }, BooleanArray(6) { it % 3 != 2 }), t); t += .25f }; return b.hp[5] } finally { Brain.BARE = true } }
        assertEquals(1f, go(true), 0f); assertTrue("без правила бот верил, что король при смерти", go(false) < .01f) }
    @Test fun `счёт в дополнительное время не бывает ничьей`() { val b = brain(); var t = 0f; val up = BooleanArray(6) { true }
        fun see(l: Int, r: Int, k: Int, fl: Int, fr: Int, fk: Int, c: Float) { val h = intArrayOf(l, r, k, fl, fr, fk); b.see(tower(5, h, BooleanArray(6) { h[it] > 0 || it % 3 == 2 }, FloatArray(6) { i -> if (h[i] <= 0) -1f else if (i % 3 == 2) h[i] / 7678f else h[i] / 4858f }, c), t); t += .25f }
        repeat(8) { see(4858, 4858, -1, 4858, 4858, -1, 150f) }; repeat(30) { see(-1, 4268, 5602, 4858, -1, 7475, 175f) }; assertEquals(0f, b.hp[0], 0f); assertEquals(0f, b.hp[4], 0f)
        for (k in 5 downTo 1) repeat(3) { see(-1, 4268, k * 200, 3817, -1, 7475, 210f) }; b.ending(intArrayOf(-1, 4268, 200, 3817, -1, 7475), up); b.ending(IntArray(6) { -1 }, BooleanArray(6)); b.ending(IntArray(6) { -1 }, BooleanArray(6)); b.ending(IntArray(6) { -1 }, BooleanArray(6))
        assertArrayEquals(intArrayOf(1, 3), b.crowns()) }
    @Test fun `упала вторая боковая башня — это две короны и не три`() { val b = brain(); var t = 0f
        fun see(h: IntArray, c: Float) { b.see(tower(5, h, BooleanArray(6) { h[it] > 0 || it % 3 == 2 }, FloatArray(6) { i -> if (h[i] <= 0) -1f else if (i % 3 == 2) h[i] / 7728f else h[i] / 4858f }, c), t); t += .25f }
        repeat(8) { see(intArrayOf(4858, 4858, 7170, 4858, 4858, 7728), 150f) }; repeat(30) { see(intArrayOf(2922, -1, 7170, 3400, -1, 5646), 175f) }; for (h in listOf(2800, 2100, 1400, 260)) repeat(2) { see(intArrayOf(2922, -1, 7170, h, -1, 5646), 196f) }
        b.ending(intArrayOf(2922, -1, 7170, -1, -1, 5646), BooleanArray(6) { it != 1 && it != 3 && it != 4 }); repeat(4) { b.ending(intArrayOf(2922, -1, 7170, -1, -1, -1), booleanArrayOf(true, false, true, false, false, false)) }
        assertArrayEquals(intArrayOf(2, 1), b.crowns()) }
    // Бой 30.12 19:00: у бота оставалось 4 % левой башни, у соперника 37 % правой. Обе уехали с экрана вместе с камерой, и бот записал ничью 1:1.
    @Test fun `в дополнительное время падает одна башня, самая слабая`() { val b = brain(); var t = 0f
        fun see(h: IntArray, c: Float) { b.see(tower(5, h, BooleanArray(6) { h[it] > 0 || it % 3 == 2 }, FloatArray(6) { i -> if (h[i] <= 0) -1f else if (i % 3 == 2) 1f else h[i] / 4858f }, c), t); t += .25f }
        repeat(8) { see(intArrayOf(4858, 4858, -1, 4858, 4858, -1), 150f) }; for (h in listOf(3000, 1500, 600, 200)) repeat(4) { see(intArrayOf(h, 3100, -1, 4295, 1800, -1), 238f) }
        b.ending(intArrayOf(-1, 3100, -1, 4295, -1, -1), booleanArrayOf(false, true, true, true, false, true)); repeat(4) { b.ending(intArrayOf(-1, 3100, -1, 4295, -1, -1), booleanArrayOf(false, true, true, true, false, false)) }
        assertArrayEquals(intArrayOf(0, 1), b.crowns()) }
}
