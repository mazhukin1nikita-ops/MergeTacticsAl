package com.mergetacticsai

import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.Duel
import com.mergetacticsai.duel.Host
import com.mergetacticsai.duel.Smash
import com.mergetacticsai.duel.SmashNet
import com.mergetacticsai.live.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Ошибки боя 29.12 18:58: Король варваров под чужим именем, пушка чужого короля вместо своего войска, Огненный шар в спящего короля. */
class PuddleTest {
    private fun asset(n: String) = listOf("src/main/assets/$n", "app/src/main/assets/$n").map { File(it) }.first { it.exists() }
    private val book = CardBook(asset("duel/cards.txt").readText() + "\n" + asset("live/cards_extra.txt").readText()); private val names = asset("live/smash_names.txt").readText()
    private fun id(k: String) = book.cardIx.getValue(k)
    private val hog = Host.DECKS.getValue("Хог 2.6").split(' ').map { id(it) }.toIntArray()
    private fun spot(side: Int, x: Float, y: Float, unit: String, mark: Int) = Spot(side, x, y, .85f, FloatArray(Names.N) { -6f }.also { it[Names.UNITS.indexOf(unit)] = 3f }, mark, false, -1f)
    private fun read(spots: List<Spot>) = Reading(spots, -1f, 6, IntArray(6) { -1 }, BooleanArray(6) { true }, hog.copyOf(4), hog[4])
    private val calm = object : SmashNet { override fun run(obs: IntArray, open: ByteArray) = FloatArray(7 + 2304) { -8f }.also { it[0] = 0f } }
    private fun brain() = Brain(book, asset("duel/net.txt").readText(), hog, null, Host.RIVALS[3].lv, 3, Smash(book, calm, names, 5))
    private fun count(d: Duel, n: String, s: Int = 0) = (6 until d.n).count { d.u(it).name == n && d.side[it] == s && d.hp[it] > 0f }
    /** Бой идёт десять секунд, потом [sec] секунд на поле видно [spots]. Возвращает, сколько войск [unit] увидит модель. */
    private fun after(unit: String, side: Int, sec: Float, b: Brain = brain(), spots: (Float) -> List<Spot>): Int { var t = 0f; while (t < 10f) { b.see(read(if (t < 1f) listOf(spot(1, 9f, 9f, "knight", 1)) else emptyList()), t); b.world(hog.copyOf(4), hog[4]); t += .2f }
        var most = 0; val from = t; while (t < from + sec) { b.see(read(spots(t - from)), t); most = maxOf(most, count(b.world(hog.copyOf(4), hog[4]), unit, side)); t += .2f }; return most }

    @Test fun `Король варваров известен боту и модели`() {
        assertEquals(7, book.cards[id("barbarian_king")].cost); assertEquals(3520f, book.units[book.unitIx.getValue("BarbarianKing")].hp, 0f); assertEquals("BarbarianKing", Names.sim("barbarian_king"))
        assertTrue("barbarian_king" in Zoom.NAMES); assertTrue(Smash(book, calm, names, 1).knows(id("barbarian_king"))); assertEquals(1, after("BarbarianKing", 1, 2f) { listOf(spot(1, 4f, 14f, "barbarian_king", 1)) }) }
    @Test fun `модель видит всех, кого узнаёт зрение`() { val lost = Zoom.NAMES.filter { it !in setOf("giant_snowball", "phoenix_egg") && Names.sim(it)?.let { u -> book.unitIx[u] } == null }; assertEquals(emptyList<String>(), lost) }
    /** Поле, на котором в клетке ([x], [y]) что-то появилось. */
    private fun view(x: Float = -9f, y: Float = 0f) = ByteArray(Geo.VW * Geo.VH * 3) { 110 }.also { v -> if (x >= 0f) for (b in (Proof.py(y) - 26).toInt()..(Proof.py(y) + 6).toInt()) for (a in (Proof.px(x) - 14).toInt()..(Proof.px(x) + 14).toInt()) if (b in 0 until Geo.VH && a in 0 until Geo.VW) for (c in 0..2) v[(b * Geo.VW + a) * 3 + c] = (if (c == 1) 40 else 200).toByte() }
    @Test fun `пушка чужого короля — не своё войско`() { fun left(x: Float, y: Float): Int { val p = Proof(); val up = BooleanArray(6) { true }; p.check(view(), emptyList(), 1f, 0f, up); return p.check(view(x, y), listOf(spot(0, x, y, "ice_spirit", 0)), 5f, 4f, up).size }
        assertEquals(0, left(8.6f, 2.5f)); assertEquals("в поле такое же войско остаётся", 1, left(8.6f, 12.5f)) }

    @Test fun `заклинание не будит чужого короля`() { val m = Smash(book, calm, names, 1); val d = Duel(book); val deck = intArrayOf(id("fireball"), id("hog"), id("cannon"), id("skeletons"), id("ice_golem"), id("ice_spirit"), id("log"), id("musketeer"))
        d.start(deck, deck, 1); d.time = 60f; fun can(x: Int, y: Int): Boolean { m.view(d, 0, 10f, 5f, emptyList()); return m.open[1 + (31 - y) * 18 + x] != 0.toByte() }
        assertFalse(can(8, 3)); assertFalse(can(6, 3)); assertTrue("по башне можно", can(3, 6)); assertTrue(can(9, 12)); d.awake[1] = true; assertTrue("проснулся — можно", can(8, 3)) }
}
