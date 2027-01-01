package com.mergetacticsai

import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.Duel
import com.mergetacticsai.duel.Host
import com.mergetacticsai.live.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** 0.40.0: разметка поля, часы, полосы башен, Кладбище, имена крупным планом, колода из восьми карт, скорость. Кадры rec7 — из боя 28 декабря 22:53, имя соперника закрашено. */
class SightTest {
    private fun asset(n: String) = listOf("src/main/assets/$n", "app/src/main/assets/$n").map { File(it) }.first { it.exists() }
    private val book = CardBook(asset("duel/cards.txt").readText() + "\n" + asset("live/cards_extra.txt").readText())
    private val hog = Host.DECKS.getValue("Хог 2.6").split(' ').map { book.cardIx.getValue(it) }.toIntArray()
    private fun frame(n: String): Frame { val i = Class.forName("javax.imageio.ImageIO").getMethod("read", java.io.InputStream::class.java).invoke(null, javaClass.getResourceAsStream("/frames/live_$n.jpg")); val c = i.javaClass
        val w = c.getMethod("getWidth").invoke(i) as Int; val h = c.getMethod("getHeight").invoke(i) as Int; val px = IntArray(w * h); val t = Int::class.javaPrimitiveType; c.getMethod("getRGB", t, t, t, t, IntArray::class.java, t, t).invoke(i, 0, 0, w, h, px, 0, w); return Frame(w, h, px) }
    private object None : Nets { override fun units(view: ByteArray) = throw IllegalStateException(); override fun cards(n: Int, img: ByteArray) = throw IllegalStateException(); override fun digits(kind: Digits, n: Int, img: ByteArray) = throw IllegalStateException() }
    private val hud = Hud(None, listOf("knight"), arrayOf(FloatArray(128))); private val phone = Geo.guess(540, 1200)
    private fun spot(side: Int, x: Float, y: Float, unit: String, hp: Float = -1f, mark: Int = 1, p: Float = .85f) = Spot(side, x, y, p, FloatArray(Names.N) { -6f }.also { it[Names.UNITS.indexOf(unit)] = 3f }, mark, false, hp)
    private fun read(spots: List<Spot>, t: Float, hp: IntArray = IntArray(6) { -1 }, fill: FloatArray? = null, weak: IntArray? = null, yard: FloatArray? = null, el: Int = 6, hand: IntArray = hog.copyOf(4)) = Reading(spots, 40f + t.toInt(), el, hp, BooleanArray(6) { true }, hand, hog[4], fill = fill, weak = weak, yard = yard)
    private fun brain() = Brain(book, asset("duel/net.txt").readText(), hog, null, Host.RIVALS[3].lv, 3)

    // ── Экран ──
    @Test fun `одна разметка подходит всем аренам`() { for ((n, want) in listOf("rec7_89" to listOf(0, 3), "rec4_85" to listOf(0, 3), "rec5_7" to emptyList(), "rec7_30" to emptyList())) { val (part, up) = hud.bars(frame(n), phone); for (i in intArrayOf(0, 1, 3, 4)) if (n == "rec7_30" || n == "rec5_7") { assertTrue("$n башня $i", up[i]); assertTrue("$n башня $i: ${part[i]}", part[i] > .85f) } } }
    @Test fun `часы без двоеточия — те же часы`() { assertEquals(13f, Hud.clock("247"), 0f); assertEquals(13f, Hud.clock("2:47"), 0f); assertEquals(134f, Hud.clock("046"), 0f); assertEquals(-1f, Hud.clock("99"), 0f); assertEquals(-1f, Hud.clock("271"), 0f) }

    // ── Башни ──
    @Test fun `полоса короля читается`() { val (part, up) = hud.bars(frame("rec7_89"), phone); assertTrue(up[2]); assertEquals(1461 / 4824f, part[2], .03f); assertEquals(2066 / 3052f, part[3], .03f); assertEquals(3007 / 3052f, part[1], .03f); assertFalse(up[0]); assertEquals(-1f, part[5], 0f) }
    private fun towers(vararg z: Triple<Int, Float, Int>): Float { val b = brain(); var t = 0f; for ((v, part, times) in z) repeat(times) { b.see(read(emptyList(), t, IntArray(6) { if (it == 2) v else 3052.takeIf { _ -> it % 3 != 2 } ?: -1 }, FloatArray(6) { if (it == 2) part else if (it % 3 == 2) -1f else 1f }), t); t += .25f }; return b.hp[2] }
    @Test fun `число без последней цифры не роняет короля`() { assertEquals(2261 / 4824f, towers(Triple(2261, .47f, 6), Triple(146, .30f, 1)), .01f); assertEquals(.30f, towers(Triple(2261, .47f, 6), Triple(146, .30f, 8)), .02f) }
    @Test fun `здоровье башни не растёт`() { val b = brain(); var t = 0f; for (k in 0..30) { val part = if (k < 5) 1f else if (k % 3 == 0) .715f else .67f; b.see(read(emptyList(), t, IntArray(6) { if (it % 3 == 2 || it == 3 && k >= 5) -1 else 3052 }, FloatArray(6) { if (it == 3) part else if (it % 3 == 2) -1f else 1f }), t); t += .25f; if (k > 12) assertEquals(.67f, b.hp[3], .035f) } }
    @Test fun `неуверенное число верно, когда его подтверждает полоса`() { val b = brain(); var t = 0f; repeat(4) { b.see(read(emptyList(), t, IntArray(6) { if (it % 3 == 2) -1 else 3052 }, FloatArray(6) { if (it % 3 == 2) -1f else 1f }), t); t += .25f }
        repeat(3) { b.see(read(emptyList(), t, IntArray(6) { if (it % 3 == 2 || it == 3) -1 else 3052 }, FloatArray(6) { if (it == 3) .675f else if (it % 3 == 2) -1f else 1f }, IntArray(6) { if (it == 3) 2066 else -1 }), t); t += .25f }; assertEquals(2066 / 3052f, b.hp[3], .002f) }

    // ── Кладбище ──
    @Test fun `круг Кладбища виден на земле`() { val all = BooleanArray(6) { true }; val p = Proof(); p.check(phone.view(frame("rec7_30")), emptyList(), 3f, 0f, all); assertNull(p.yard); p.check(phone.view(frame("rec7_65")), emptyList(), 80f, 1f, all); val y = p.yard; assertNotNull(y); assertEquals(3.5f, y!![0], 1.2f); assertEquals(26f, y[1], 1.8f)
        p.check(phone.view(frame("rec7_79")), emptyList(), 94f, 2f, all); assertNull(p.yard) }
    @Test fun `по кругу бот списывает Кладбище один раз`() { val b = brain(); var t = 0f; while (t < 6f) { b.see(read(emptyList(), t, yard = if (t in 2f..5f) floatArrayOf(3.5f, 26f) else null), t); b.world(hog.copyOf(4), hog[4]); t += .25f }; assertEquals(listOf("graveyard"), b.memory.order.map { book.cards[it].key }) }

    // ── Имена ──
    private fun sure(name: String?, p: Float) = FloatArray(Zoom.NAMES.size + 1) { Math.log(((1 - p) / Zoom.NAMES.size).toDouble()).toFloat() }.also { it[if (name == null) Zoom.NONE else Zoom.NAMES.indexOf(name)] = Math.log(p.toDouble()).toFloat() }
    @Test fun `подарок убирается, войско получает верное имя`() { val s = spot(1, 2f, 16f, "wall_breaker"); assertNull(Zoom.merge(s, sure(null, .9f))); val r = Zoom.merge(s, sure("bowler", .9f))!!; assertEquals("bowler", Names.UNITS[r.name.indices.maxByOrNull { r.name[it] }!!]); assertEquals(s.x, r.x, 0f); assertEquals(1, r.mark) }
    @Test fun `имена обеих сетей совпадают`() { assertEquals(106, Zoom.NAMES.size); assertTrue(Zoom.NAMES.all { it in Names.UNITS }); assertEquals("archer", Zoom.NAMES[0]) }
    @Test fun `вырезка берётся вокруг войска`() { val f = Frame(540, 1200, IntArray(540 * 1200) { val x = it % 540; val y = it / 540; if (abs(x - phone.sx(5f)) < 20 && abs(y - phone.sy(10f - Zoom.UP)) < 20) 0xFFFF0000.toInt() else 0xFF000000.toInt() }); val c = Zoom.cut(f, phone, listOf(spot(1, 5f, 10f, "knight"))); val at = (36 * 72 + 36) * 3; assertEquals(255, c[at].toInt() and 255); assertEquals(0, c[0].toInt() and 255) }

    // ── Колода соперника ──
    private class In(val unit: String, val x: Float, val y: Float, val from: Float, val to: Float)
    private fun play(till: Float, vararg s: In): Brain { val b = brain(); var t = 0f; while (t < till) { b.see(read(s.filter { t >= it.from && t < it.to }.map { spot(1, it.x, it.y + (t - it.from) * .3f, it.unit) }, t), t); t += .25f }; return b }
    @Test fun `обознались — карта меняется на верную`() { val b = play(9f, In("executioner", 5f, 8f, 1f, 2.2f), In("bowler", 5f, 8.36f, 2.2f, 9f)); assertEquals(b.log.toString(), listOf("bowler"), b.memory.seen.map { book.cards[it].key }) }
    @Test fun `в колоде соперника не больше восьми карт`() { val l = listOf("knight", "musketeer", "valkyrie", "bowler", "giant", "witch", "hunter", "wizard", "pekka", "prince"); val s = l.mapIndexed { i, u -> In(u, 3f + i % 3 * 5f, 6f, 1f + i * 14f, 7f + i * 14f) }; val b = play(150f, *s.toTypedArray()); assertEquals(b.memory.seen.map { book.cards[it].key }.toString(), 8, b.memory.seen.size) }

    // ── Скорость ──
    @Test fun `пауза между касаниями растёт только после промаха`() { val p = Pace(); repeat(25) { p.landed() }; assertEquals(Pace.SHORT, p.gap); assertTrue(p.proven); p.missed(); assertEquals(Pace.SHORT + Pace.STEP, p.gap); assertFalse(p.proven); repeat(20) { p.missed() }; assertEquals(Pace.LONG, p.gap) }
    @Test fun `бот меряет, сколько летит карта`() { val b = brain(); b.see(read(emptyList(), 0f), 0f); val o = Order(0, book.cards[hog[0]], 4f, 20f, 0f); b.played(o, 1f); val e = hog.copyOf(4).also { it[0] = Reading.NONE }; b.see(read(emptyList(), .5f, el = 6, hand = e), .5f); assertEquals(-1f, b.landed, 0f); b.see(read(emptyList(), .9f, el = 6 - o.card.cost, hand = e), .9f); assertEquals("тень и списанный эликсир — ещё не карта", -1f, b.landed, 0f)
        val c = Reading(emptyList(), -1f, 6 - o.card.cost, IntArray(6) { -1 }, BooleanArray(6) { true }, e, hog[4], dials = listOf(Dial(0, 4f, 20f + Brain.PUT_Y, .3f))); b.see(c, 1.8f); assertEquals("легла, когда пошли синие часики", 1.5f, b.landed, .01f) }
    @Test fun `отчёт о времени показывает паузы`() { val t = Times(); for (x in listOf(0f, .2f, .4f, 1.3f, 1.5f)) t.frame(x); t.add(Steps("Хог").also { it.eyes = .1f; it.total = .8f }); val r = t.report(); assertTrue(r, "самая длинная пауза 900" in r); assertTrue(r, "пауз дольше 0,5 с: 1" in r); assertTrue(r, "800" in r) }
}
