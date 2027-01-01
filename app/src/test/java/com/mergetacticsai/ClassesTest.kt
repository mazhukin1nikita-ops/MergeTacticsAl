package com.mergetacticsai

import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.live.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Единая таблица классов чужих наборов разметки. */
class ClassesTest {
    private fun asset(n: String) = listOf("src/main/assets/$n", "app/src/main/assets/$n").map { File(it) }.first { it.exists() }.readText()
    private val t = Classes(asset("live/classes.txt")); private val book = CardBook(asset("duel/cards.txt") + "\n" + asset("live/cards_extra.txt"))

    @Test fun `номера исходные и все на месте`() { assertEquals(209, t.rows.size); assertEquals(138, t.of("x-bow")!!.id); assertEquals(188, t.of("knight-hero")!!.id); assertEquals(208, t.of("drop")!!.id); assertEquals(18, t.rows.count { it.form == Classes.Form.HERO }); assertEquals(43, t.rows.count { it.form == Classes.Form.EVO }) }
    @Test fun `обычная карта, эволюция и герой - одно войско`() { for ((a, u) in listOf("knight" to "knight", "valkyrie" to "valkyrie", "mini-pekka" to "minipekka", "ice-wizard" to "ice_wizard")) for (f in listOf("", "-hero", "-evolution")) t.of(a + f)?.let { assertEquals(it.name, u, it.unit); assertEquals(a, it.base) }
        for (r in t.rows.filter { it.form == Classes.Form.EVO || it.form == Classes.Form.HERO }) t.of(r.base)?.let { assertEquals(r.name, it.unit, r.unit); assertEquals(r.name, it.card, r.card) } }
    @Test fun `войска и карты таблицы есть в приложении`() { for (r in t.rows) { if (r.unit.isNotEmpty()) assertTrue(r.name + " → " + r.unit, r.unit in Names.UNITS); if (r.card.isNotEmpty()) assertTrue(r.name + " → " + r.card, r.card in book.cardIx) } }
    @Test fun `каждому войску сети - один номер`() { assertEquals(138, t.id("x_bow")); assertEquals(-1, t.id("нет такого")); val l = Names.UNITS.map { t.id(it) }.filter { it >= 0 }; assertEquals(l.size, l.toSet().size); assertTrue("${l.size}", l.size >= 100) }
    // Башня принцессы стоит на кадре набора в точке (116, 689), а в клетках приложения — в (3,5; 25,5).
    @Test fun `место из строки YOLO попадает в клетки приложения`() { val b = Classes.yolo("138 %.6f %.6f 0.1 0.1".format(java.util.Locale.US, 116f / 568, (689f + 16.25f) / 896 - .05f))!!; assertEquals(3.5f, b.x, .1f); assertEquals(25f, b.y, .1f); val c = Classes.yolo(Classes.yolo(b))!!; assertEquals(b.x, c.x, .001f); assertEquals(b.y, c.y, .001f); assertEquals(b.w, c.w, .001f); assertEquals(b.id, c.id) }
    @Test fun `испорченная строка не разбирается`() { for (l in listOf("", "1 2 3", "x 0.5 0.5 0.1 0.1", "5 0.5 0.5 0 0.1", "-1 0.5 0.5 0.1 0.1")) assertNull(l, Classes.yolo(l)) }
    @Test fun `новые войска знает сеть крупного плана и просчёт`() { for (u in listOf("ronin", "minion_giant", "goblinstein")) { assertTrue(u, u in Zoom.NAMES); assertTrue(u, Names.sim(u)!! in book.unitIx) }; assertEquals(107, Zoom.NONE + 1); assertEquals(Names.N, Names.UNITS.size) }
}
