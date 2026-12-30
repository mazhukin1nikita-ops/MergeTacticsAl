package com.mergetacticsai

import com.mergetacticsai.duel.*
import com.mergetacticsai.live.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Часики над только что выставленными картами: кадры боя 31.12, 00:03, с тренером. */
class DialTest {
    private fun asset(n: String) = listOf("src/main/assets/$n", "app/src/main/assets/$n").map { File(it) }.first { it.exists() }
    private val book = CardBook(asset("duel/cards.txt").readText() + "\n" + asset("live/cards_extra.txt").readText())
    private fun frame(n: String): Frame { val i = Class.forName("javax.imageio.ImageIO").getMethod("read", java.io.InputStream::class.java).invoke(null, javaClass.getResourceAsStream("/frames/live_$n.jpg")); val c = i.javaClass
        val w = c.getMethod("getWidth").invoke(i) as Int; val h = c.getMethod("getHeight").invoke(i) as Int; val p = IntArray(w * h); c.getMethod("getRGB", Int::class.java, Int::class.java, Int::class.java, Int::class.java, IntArray::class.java, Int::class.java, Int::class.java).invoke(i, 0, 0, w, h, p, 0, w); return Frame(w, h, p) }
    private fun look(n: String) = frame(n).let { Dials.look(it, Geo.guess(it.w, it.h)) }

    @Test fun `видит красные часики и сколько прошло`() { val a = look("b20_57").filter { it.side == 1 }; assertEquals(1, a.size); assertEquals(14.5f, a[0].x, .2f); assertEquals(15f, a[0].y, .3f); assertTrue("${a[0].done}", a[0].done > .8f)
        val b = look("b20_153").filter { it.side == 1 }; assertEquals(1, b.size); assertEquals(9.5f, b[0].x, .2f); assertTrue("${b[0].done}", b[0].done in .4f.. .8f) }
    @Test fun `у Ярости тоже есть часики`() { val a = look("b20_128").filter { it.side == 1 }; assertEquals(1, a.size); assertEquals(3.6f, a[0].x, .3f); assertEquals(20.9f, a[0].y, .4f) }
    @Test fun `на подсвеченной половине поля часиков нет`() = assertTrue(look("b20_9").none { it.side == 1 })
    @Test fun `часики другого размера экрана`() { val f = frame("b20_57"); val w = 720; val h = 1600; val g = Frame(w, h, IntArray(w * h) { f.px[(it / w) * f.h / h * f.w + (it % w) * f.w / w] }); val a = Dials.look(g, Geo.guess(w, h)).filter { it.side == 1 }; assertEquals(1, a.size); assertEquals(14.5f, a[0].x, .2f) }

    private fun brain() = Brain(book, null, "hog musketeer ice_golem ice_spirit skeletons knight fireball log".split(' ').map { book.cardIx.getValue(it) }.toIntArray(), null, Ai.Level(5.5f, 2, 1, 0f, .3f), 3, null)
    private fun spot(x: Float, y: Float, unit: String, side: Int = 1) = Spot(side, x, y, .85f, FloatArray(Names.N) { -6f }.also { it[Names.UNITS.indexOf(unit)] = 3f }, if (side == 1) 1 else -1, false, 1f)
    private fun paid(b: Brain) = b.log.filter { it.startsWith("соперник:") }.map { it.substringAfter(": ").substringBefore(',') }
    private class Drop(val at: Float, val unit: String?, val x: Float, val y: Float, val till: Float = 99f, val clock: Boolean = true)
    /** Бой с частотой телефона: пять кадров в секунду, часики горят 1,4 с. */
    private fun play(b: Brain, till: Float, l: List<Drop>, yard: (Float) -> FloatArray? = { null }) { var t = 0f; while (t < till) { val s = ArrayList<Spot>(); val d = ArrayList<Dial>()
        for (q in l) { if (q.unit != null && t in q.at..q.till) s += spot(q.x, q.y, q.unit); if (q.clock && t in q.at..(q.at + 1.4f)) d += Dial(1, q.x, q.y + Brain.PUT_Y, minOf(1f, t - q.at)) }
        b.see(Reading(s, 60f + t, 5, IntArray(6) { -1 }, BooleanArray(6) { true }, IntArray(4) { it }, 4, yard = yard(t), dials = d), t); t += .2f } }
    private val start = listOf(Drop(1f, "baby_dragon", 4f, 6f, 5f), Drop(4f, "valkyrie", 14f, 6f, 8f))

    @Test fun `войско без часиков - не новая карта`() { val b = brain(); play(b, 14f, start + Drop(9f, "goblin", 14f, 15f, clock = false)); assertEquals(b.log.toString(), listOf("Дракончик", "Валькирия"), paid(b)) }
    @Test fun `войско с часиками - новая карта, и секунда точная`() { val b = brain(); play(b, 14f, start + Drop(9f, "prince", 14f, 12f)); assertEquals(b.log.toString(), listOf("Дракончик", "Валькирия", "Принц"), paid(b)); assertEquals(9f, b.puts[2].at, .3f) }
    // Бой 31.12: Элитные варвары и через две секунды Дух исцеления на той же клетке. Бот видел одну карту.
    @Test fun `две карты подряд на одной клетке - это две карты`() { val b = brain(); play(b, 14f, start + Drop(9f, "giant", 3.5f, 14.5f) + Drop(11f, null, 3.5f, 14.5f)); assertEquals(4, b.puts.count { it.real }) }
    @Test fun `за карту без имени эликсир тоже списан`() { val b = brain(); val c = brain(); play(b, 14f, start); play(c, 14f, start + Drop(10f, null, 9f, 8f)); assertTrue("${b.rival} ${c.rival}", b.rival - c.rival in 1.5f..6f); assertEquals("на восьмом месте «?»", -1, c.count.line[7]) }
    @Test fun `Ярость узнаём по кругу под часиками`() { val b = brain(); play(b, 14f, start + Drop(9f, null, 4f, 21f)) { t -> if (t in 9.8f..13f) floatArrayOf(4f, 21f, .8f, 3f, .2f, 1f) else null }; assertEquals(b.log.toString(), "Ярость", paid(b).last()) }
    // Рыцарь бота дрался вплотную с Тёмным принцем, и бот списал сопернику ещё и Рыцаря.
    @Test fun `своё войско под чужим значком - не карта соперника`() { val b = brain(); var t = 0f; while (t < 8f) { b.see(Reading(listOf(spot(14f, 14f, "knight", 0), spot(15f, 13f, "dark_prince")) + (if (t > 4f) listOf(spot(14.3f, 13.6f, "knight")) else emptyList()), 60f + t, 5, IntArray(6) { -1 }, BooleanArray(6) { true }, IntArray(4) { it }, 4), t); t += .2f }; assertEquals(b.log.toString(), listOf("Тёмный принц"), paid(b)) }
    @Test fun `копейщики из мешка Гоблина-гиганта - не карта`() { val b = brain(); var t = 0f; while (t < 10f) { b.see(Reading(if (t < 5f) listOf(spot(14f, 12f + t, "goblin_giant")) else listOf(spot(13.6f, 17.2f, "goblin"), spot(14.6f, 17.4f, "goblin")), 60f + t, 5, IntArray(6) { -1 }, BooleanArray(6) { true }, IntArray(4) { it }, 4), t); t += .2f }; assertEquals(b.log.toString(), listOf("Гоблин-гигант"), paid(b)) }

    private fun id(k: String) = book.cardIx.getValue(k)
    /** Семь карт видели, восьмую нет. Невидимая сыграна между четырьмя другими с каждой стороны: по кругу это может быть только она или та, что осталась. */
    @Test fun `невидимую карту называем по кругу`() { val c = Count(book); val deck = "knight hog musketeer fireball log cannon skeletons ice_spirit".split(' ').map { id(it) }
        val l = listOf("knight", "hog", "musketeer", "fireball", "log", "cannon", "skeletons", "ice_spirit", "knight", "hog", "musketeer", "fireball").mapIndexed { i, k -> Shown(id(k), 5f + i * 5f, 9f, 5f) } + listOf("cannon", "skeletons", "ice_spirit", "knight").mapIndexed { i, k -> Shown(id(k), 70f + i * 5f, 9f, 5f) }
        c.run(l, 90f, fresh = listOf(Count.Play(-1, 66f, 3.5f)), seen = deck); assertEquals("log", c.plays.first { it.at == 66f }.let { if (it.card < 0) "?" else book.cards[it.card].key }) }
    @Test fun `дороже, чем было капель, карта стоить не могла`() { val c = Count(book); val e = c.run(listOf(Shown(id("golem"), 5.7f, 9f, 5f)), 6f, fresh = listOf(Count.Play(-1, 5.8f, 3.5f, could = floatArrayOf(1f, .5f, 6f, .5f)))); assertTrue("$e", e in 0f.. .3f); assertEquals(1f, Count(book).let { it.run(emptyList(), 60f, fresh = listOf(Count.Play(-1, 59.9f, 3.5f, could = floatArrayOf(1f, 1f)))); 10f - it.elixir }, .1f) }
}
