package com.mergetacticsai

import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.Duel
import com.mergetacticsai.duel.Host
import com.mergetacticsai.duel.Play
import com.mergetacticsai.duel.Smash
import com.mergetacticsai.duel.SmashNet
import com.mergetacticsai.live.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.41.0: своё войско не считается дважды, список популярных колод, новые войска в сети имён, правила судьи. */
class TwinTest {
    private fun asset(n: String) = listOf("src/main/assets/$n", "app/src/main/assets/$n").map { File(it) }.first { it.exists() }
    private val book = CardBook(asset("duel/cards.txt").readText() + "\n" + asset("live/cards_extra.txt").readText()); private val names = asset("live/smash_names.txt").readText()
    private val decks = Decks(asset("live/decks.txt").readText(), book)
    private fun id(k: String) = book.cardIx.getValue(k)
    private val hog = Host.DECKS.getValue("Хог 2.6").split(' ').map { id(it) }.toIntArray()
    private fun spot(side: Int, x: Float, y: Float, unit: String) = Spot(side, x, y, .85f, FloatArray(Names.N) { -6f }.also { it[Names.UNITS.indexOf(unit)] = 3f }, if (side == 0) 0 else 1, false, -1f)
    private fun read(spots: List<Spot>, hand: IntArray = hog.copyOf(4), el: Int = 6) = Reading(spots, -1f, el, IntArray(6) { -1 }, BooleanArray(6) { true }, hand, hog[4])
    private val calm = object : SmashNet { override fun run(obs: IntArray, open: ByteArray) = FloatArray(7 + 2304) { -8f }.also { it[0] = 0f } }
    private fun brain() = Brain(book, asset("duel/net.txt").readText(), hog, null, Host.RIVALS[3].lv, 3, Smash(book, calm, names, 5))
    private fun count(d: Duel, n: String) = (6 until d.n).count { d.u(it).name == n && d.side[it] == 0 && d.hp[it] > 0f }

    /** Карта ложится на поле через секунду, а глаза видят её раньше ([early]) или позже. */
    private fun land(card: String, unit: String, early: Float): Int { val b = brain(); var t = 0f; repeat(5) { b.see(read(emptyList()), t); b.world(hog.copyOf(4), hog[4]); t += .2f }
        val from = t; b.played(Order(hog.indexOf(id(card)).coerceAtMost(3), book.cards[id(card)], 8.5f, 21.5f, 0f), 1f); var most = 0
        while (t < from + 4f) { t += .2f; val s = if (t >= from + 1f - early) listOf(spot(0, 8.5f, 21.5f, unit)) else emptyList(); b.see(read(s), t); most = maxOf(most, count(b.world(hog.copyOf(4), hog[4]), unit.replaceFirstChar { it.uppercase() })) }; return most }
    @Test fun `своя Пушка на поле одна, даже если глаза увидели её раньше расчёта`() { for (e in listOf(-.4f, 0f, .3f, .6f)) assertEquals("раньше на $e", 1, land("cannon", "cannon", e)) }

    @Test fun `по трём картам угадываются остальные`() { val p = decks.guess(listOf("goblin_hut", "graveyard", "barb_barrel").map { id(it) }); assertTrue(p[id("furnace")] > .6f); assertTrue(p[id("golem")] < .05f); assertTrue(decks.size > 2000)
        val all = decks.guess(emptyList()); assertTrue(all[id("skeletons")] > all[id("barbarian_hut")]) }
    @Test fun `незнакомая колода не сбивает догадку`() { val odd = decks.guess(listOf("golem", "xbow", "balloon", "hog").map { id(it) }); assertTrue(odd.all { it in 0f..1f }); assertTrue(odd[id("skeletons")] > .1f) }
    @Test fun `сеть имён знает Берсерка`() { assertTrue("berserker" in Zoom.NAMES); assertEquals(103, Zoom.NONE); assertTrue("goblin_demolisher" in Zoom.NAMES && "suspicious_bush" in Zoom.NAMES) }

    // ── Судья ходов: выключен, но считает верно ──
    private fun field() = Duel(book).also { it.start(hog, hog, 1); it.elixir[0] = 10f; it.elixir[1] = 0f; it.time = 60f }
    @Test fun `судья по умолчанию выключен`() = assertNull(brain().referee)
    @Test fun `Скелетами воздух не остановить`() { val f = Referee(book); val d = field(); d.seen(book.unitIx.getValue("Minion"), 1, 4f, 18f, 1f, 0f); assertTrue(f.useless(d, book.cards[id("skeletons")], 4f, 20f)); assertFalse(f.useless(d, book.cards[id("musketeer")], 4f, 20f))
        d.seen(book.unitIx.getValue("Knight"), 1, 4f, 18f, 1f, 0f); assertFalse(f.useless(d, book.cards[id("skeletons")], 4f, 20f)) }
    @Test fun `Пушка ставится до того, как Хог дойдёт до моста`() { val f = Referee(book); val d = field(); val hand = intArrayOf(id("cannon"), id("log"), id("hog"), id("skeletons")); assertNull(f.early(d, hand, 5f)); d.seen(book.unitIx.getValue("HogRider"), 1, 3.5f, 13.5f, 1f, 0f); val p: Play? = f.early(d, hand, 5f); assertNotNull(p); assertEquals(0, p!!.slot); assertTrue(p.y in 20f..23f); assertNull(f.early(d, hand, 2f)) }
    @Test fun `Хог не залёживается`() { val f = Referee(book); val d = field(); val hand = intArrayOf(id("cannon"), id("log"), id("hog"), id("skeletons")); f.hand(hand, 10f); assertNull(f.rush(d, hand, 9f, 20f)); val p = f.rush(d, hand, 9f, 50f); assertEquals(2, p!!.slot); assertEquals(17.5f, p.y, .1f); d.seen(book.unitIx.getValue("Knight"), 1, 4f, 20f, 1f, 0f); assertNull(f.rush(d, hand, 9f, 50f)) }
}
