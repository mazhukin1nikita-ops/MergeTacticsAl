package com.mergetacticsai

import com.mergetacticsai.duel.*
import com.mergetacticsai.live.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.*

/** Связки, которые проводят Всадника мимо здания, и здания, которые не сходят с места: бой с тренером 1.01, 23:16. */
class PushTest {
    private fun asset(n: String) = listOf("src/main/assets/$n", "app/src/main/assets/$n").map { File(it) }.first { it.exists() }
    private val book = CardBook(asset("duel/cards.txt").readText() + "\n" + asset("live/cards_extra.txt").readText())
    private fun id(k: String) = book.cardIx.getValue(k)
    private val hog = "hog musketeer ice_golem ice_spirit skeletons knight fireball log".split(' ').map { id(it) }.toIntArray()
    private fun brain() = Brain(book, asset("duel/net.txt").readText(), hog, null, Ai.Level(5.5f, 12, 4, 0f, .4f), 3, null)
    private fun spot(x: Float, y: Float, unit: String, side: Int, mark: Int = 1) = Spot(side, x, y, .85f, FloatArray(Names.N) { -6f }.also { it[Names.UNITS.indexOf(unit)] = 3f }, mark, false, 1f)
    private fun read(t: Float, l: List<Spot>, hand: IntArray, el: Int = 10) = Reading(l, 150f - t, el, IntArray(6) { -1 }, BooleanArray(6) { true }, hand, id("log"))

    /** Башня сломалась, и рядом с её местом к нам идёт Рыцарь, которого сеть на первых кадрах ещё зовёт невнятно. */
    private fun fallen(root: Float): List<Triple<String, Float, Float>> { val b = brain(); b.tracks.ROOT = root; var t = 0f
        while (t < 9f) { val k = max(0f, t - 5f); val l = if (t < 2f) emptyList() else if (t < 5f) listOf(spot(9.5f, 10.5f, "inferno_tower", 1)) else listOf(spot(9.5f + k * .4f, 11.2f + k * 1f, "knight", 1).also { it.name[Names.UNITS.indexOf("inferno_tower")] = 1.6f }); b.see(read(t, l, hog.copyOf(4), 2), t); t += .33f }
        return b.tracks.list.filter { it.side == 1 && it.unit >= 0 && it.last > 8f }.map { Triple(Names.UNITS[it.unit], it.x, it.y) } }
    @Test fun `имя сломанного здания не переезжает на Рыцаря`() { val a = fallen(1.4f); assertTrue("$a", a.any { it.first == "knight" }); assertFalse("$a", a.any { it.first == "inferno_tower" }); val b = fallen(0f); assertTrue("раньше переезжало: $b", b.any { it.first == "inferno_tower" }) }

    private fun first(b: Brain, hand: IntArray, from: Float = 0f, till: Float = 14f): Pair<Float, Order>? { var t = from; while (t < till) { b.see(read(t, emptyList(), hand), t); val o = b.decide(read(t, emptyList(), hand), .6f); if (o != null) return t to o; t += .2f }; return null }
    @Test fun `Всадник идёт к самой реке у края`() { val h = intArrayOf(id("hog"), -1, -1, -1); val a = first(brain(), h)!!.second; val b = first(brain().also { it.chain = 32 }, h)!!.second
        assertEquals("hog", a.card.key); assertEquals("hog", b.card.key); assertEquals(17.5f, b.y, .01f); assertTrue("${b.x}", b.x == 16.5f || b.x == 1.5f); assertEquals("та же линия", a.x > 9f, b.x > 9f) }
    @Test fun `связка - сначала Ледяной дух, за ним Всадник`() { val b = brain().also { it.chain = 34 }; val h = intArrayOf(id("hog"), id("ice_spirit"), -1, -1); var o = first(b, h)!!
        // Бот мог сперва сам прокрутить Духа — связка начинается, только когда он выбрал Всадника.
        if (b.linked[0] == 0) { assertEquals("ice_spirit", o.second.card.key); return }
        assertEquals("ice_spirit", o.second.card.key); assertTrue(o.second.x == 13.5f || o.second.x == 4.5f); b.played(o.second, .6f); val n = first(b, intArrayOf(id("hog"), -1, -1, -1), o.first + .2f)!!
        assertEquals("hog", n.second.card.key); assertTrue("Всадник через ${n.first - o.first} с", n.first - o.first in .3f..1f); assertEquals(17.5f, n.second.y, .01f); assertEquals(o.second.x > 9f, n.second.x > 9f); assertEquals(1, b.linked[1]) }
    @Test fun `без эликсира на двоих связки нет`() { val b = brain().also { it.chain = 31 }; val h = intArrayOf(id("hog"), id("knight"), -1, -1); var t = 0f; while (t < 8f) { b.see(read(t, emptyList(), h, 4), t); b.decide(read(t, emptyList(), h, 4), .6f)?.let { assertEquals(0, b.linked[0]); return }; t += .2f } }

    /** Сколько башни снимает Всадник, если здание уже стоит: правая линия, клетка Всадника и столбец здания. */
    private fun run(x: Int, bx: Int, sides: Boolean, unit: String = "inferno_tower"): Float { val d = Duel(book); d.sides = sides; d.start(hog, hog, 1); repeat(40) { d.elixir[0] = 0f; d.elixir[1] = 0f; d.step() }; d.seen(book.cards[id(unit)].squads[0].unit, 1, bx + .5f, 10.5f, 1f, 0f); d.cast(0, book.cards[id("hog")], x + .5f, 17.5f)
        val k = if (x > 8) 4 else 3; val h = d.hp[k]; repeat(120) { d.elixir[0] = 0f; d.elixir[1] = 0f; d.step() }; return (h - max(0f, d.hp[k])) / h }
    @Test fun `здание за центром Всадник с края не замечает`() { for (u in listOf("inferno_tower", "cannon")) { val a = listOf(run(16, 8, true, u), run(16, 9, true, u), run(1, 9, true, u), run(1, 8, true, u), run(16, 8, false, u)); val m = "$u: $a"; assertTrue("справа мимо здания на 8, $m", a[0] > .08f); assertTrue("слева мимо здания на 9, $m", a[2] > .08f); assertTrue("ближнее заметит, $m", a[1] < .05f && a[3] < .05f); assertTrue("раньше просчёт этого не знал, $m", a[4] < .05f) } }
    @Test fun `здание стоит - Всадник идёт с дальнего края`() { fun go(mode: Int): Order { val b = brain().also { it.sides = mode; it.chain = 0 }; var t = 0f; val h = intArrayOf(id("hog"), -1, -1, -1)
            while (t < 16f) { val l = if (t < 3f) emptyList() else listOf(spot(9.5f, 10.5f, "inferno_tower", 1), spot(3.5f, 9.5f, "princess", 1)); b.see(read(t, l, h), t); if (t > 5f) b.decide(read(t, l, h), .6f)?.let { return it }; t += .2f }; fail("бот не пошёл"); throw IllegalStateException() }
        val o = go(2); assertEquals("hog", o.card.key); assertTrue("клетка ${o.x}:${o.y}", o.x < 9f) }
}
