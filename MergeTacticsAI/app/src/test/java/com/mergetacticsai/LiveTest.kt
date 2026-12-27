package com.mergetacticsai

import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.Host
import com.mergetacticsai.live.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** Бот в обычном бою: чтение экрана, слежение, решения. Сами нейросети здесь не запускаются, их ответы подставные. */
class LiveTest {
    private fun asset(n: String) = listOf("src/main/assets/$n", "app/src/main/assets/$n").map { File(it) }.first { it.exists() }
    private val book = CardBook(asset("duel/cards.txt").readText())
    private fun ids(name: String) = Host.DECKS.getValue(name).split(' ').map { book.cardIx.getValue(it) }.toIntArray()
    private fun spot(side: Int, x: Float, y: Float, unit: String, p: Float = .8f) = Spot(side, x, y, p, FloatArray(110) { -6f }.also { it[Names.UNITS.indexOf(unit)] = 3f })
    private fun read(spots: List<Spot>, clock: Float = -1f, el: Int = 5, hp: IntArray = IntArray(6) { -1 }, bars: BooleanArray = BooleanArray(6) { true }) = Reading(spots, clock, el, hp, bars, intArrayOf(0, 1, 2, 3), 4, BooleanArray(4) { true })
    private fun brain(foe: IntArray? = ids("Хог 2.6")) = Brain(book, asset("duel/net.txt").readText(), ids("Мегарыцарь"), foe, Host.RIVALS[3].lv, 3)

    @Test fun `имена сети и симулятора совпадают`() {
        assertEquals(110, Names.UNITS.size)
        for (u in Names.UNITS) Names.sim(u)?.let { assertTrue("$u → $it", it in book.unitIx) }
        assertEquals(setOf("giant_snowball", "phoenix_egg", "bomb"), Names.UNITS.filter { Names.sim(it) == null }.toSet())
    }
    @Test fun `у каждой карты есть картинка`() { val art = asset("live/cards_vec.txt").readLines().map { it.substringBefore(' ') }.toSet(); val no = book.cards.map { it.key }.filter { Names.art(it) !in art }; assertEquals(emptyList<String>(), no); assertTrue("blank" in art)
        for (l in asset("live/cards_vec.txt").readLines().filter { it.isNotBlank() }) assertEquals(129, l.split(' ').size) }
    @Test fun `каждое войско колод бот может узнать`() { for (n in Host.DECKS.keys) { val b = brain(ids(n)); for (c in ids(n)) for (q in book.cards[c].squads) { val name = book.units[q.unit].name; assertTrue("$n: $name", Names.UNITS.indices.any { b.tracks.allowed[1]!![it] && Names.sim(Names.UNITS[it]).let { s -> s == name || (s == "Musketeer" && name == "ThreeMusk") || (s == "Goblin_Stab" && name == "Goblin") } }) } } }
    @Test fun `часы читаются в обе стороны`() { assertEquals(31f, Hud.clock("2:29"), 0f); assertEquals(180f, Hud.clock("0:00"), 0f); assertEquals(181f, Hud.clock("+1:59"), 0f); assertEquals(-1f, Hud.clock("9:59"), 0f); assertEquals(-1f, Hud.clock("12"), 0f) }
    @Test fun `цифры склеиваются без повторов`() {
        fun col(c: Int, p: Float = .99f) = FloatArray(11) { if (it == c) p else (1 - p) / 10 }
        val (s, c) = Ctc.read(floatArrayOf(*col(4), *col(4), *col(0), *col(1), *col(0), *col(6, .7f), *col(6, .9f), *col(3)), "0123456789"); assertEquals("3052", s); assertEquals(.9f, c, .001f) }
    @Test fun `клетки переводятся в точки экрана`() { val g = Geo.guess(540, 1200); assertEquals(270f, g.sx(9f), .5f); assertTrue(g.sx(0f) > 0f && g.sx(18f) < 540f); assertTrue(g.sy(0f) in 100f..180f && g.sy(32f) in 820f..920f)
        val s = g.slot(0); assertTrue(s[0] in 130f..220f && s[1] in 1000f..1190f); val a = Geo.guess(1080, 1920); assertEquals(1080 * 33.5f / 368, a.sx(0f), 12f); assertEquals(1920 * 79.4f / 652, a.sy(0f), 6f) }
    @Test fun `вырезка берёт нужное место и не выходит за край`() { val f = Frame(40, 40, IntArray(1600) { if (it % 40 < 20) 0xFFFF0000.toInt() else 0xFF0000FF.toInt() }); val b = f.grab(-10f, -10f, 50f, 50f, 6, 6); assertEquals(255, b[0].toInt() and 255); assertEquals(255, b[5 * 3 + 2].toInt() and 255) }
    @Test fun `в руке карты не повторяются`() { val h = Hand("a b c d e f g h".split(' ')); val s = Array(5) { FloatArray(9) { .1f } }; s[1][2] = .9f; s[2][2] = .8f; s[2][3] = .7f; s[3][5] = .9f; s[4][8] = .9f; s[0][1] = .9f
        h.update(s, BooleanArray(5) { it != 3 }); assertArrayEquals(intArrayOf(2, 3, 5, -1), h.slot); assertEquals(1, h.next); assertArrayEquals(booleanArrayOf(true, true, false, false), h.ready) }
    @Test fun `одно войско — один след, пропуск кадра не страшен`() { val t = Tracker { false }; for (i in 0..12) t.update(if (i % 4 == 3) emptyList() else listOf(spot(1, 5f, 8f + i * .3f, "knight")), i * .3f)
        assertEquals(1, t.list.size); assertEquals("knight", Names.UNITS[t.list[0].unit]); assertEquals(11.6f, t.list[0].y, .6f); for (i in 13..18) t.update(emptyList(), i * .3f); assertTrue(t.list.isEmpty()) }
    @Test fun `одиночная ошибка имени не переименовывает войско`() { val t = Tracker { false }; for (i in 0..8) t.update(listOf(spot(1, 5f, 9f, if (i == 5) "giant" else "knight")), i * .3f); assertEquals("knight", Names.UNITS[t.list[0].unit]) }
    @Test fun `карта соперника списывает эликсир один раз`() { val b = brain(); for (i in 0..20) b.see(read(if (i < 5) emptyList() else listOf(spot(1, 4f, 12f, "hog_rider")), 10f + (i * .3f).toInt()), i * .3f)
        assertEquals(1, b.memory.order.size); assertEquals("hog", book.cards[b.memory.order[0]].key); assertTrue("эликсир ${b.rival}", b.rival in 2f..6f) }
    @Test fun `войска попадают в просчёт и исчезают из него`() { val b = brain(); fun go(a: Int, z: Int, l: List<Spot>) { for (i in a..z) { b.see(read(l, 20f + (i * .3f).toInt()), i * .3f); b.world(intArrayOf(0, 1, 2, 3), 4) } }
        go(0, 6, listOf(spot(1, 14f, 20f, "musketeer"))); val d = b.world(intArrayOf(0, 1, 2, 3), 4); assertEquals(1, (6 until d.n).count { d.side[it] == 1 }); val i = (6 until d.n).first { d.side[it] == 1 }; assertTrue(abs(d.x[i] - 14f) + abs(d.y[i] - 20f) < 2f)
        go(7, 18, emptyList()); assertEquals(0, b.world(intArrayOf(0, 1, 2, 3), 4).let { e -> (6 until e.n).count { e.side[it] == 1 } }) }
    @Test fun `башня падает только когда пропала полоса`() { val b = brain(); val hp = intArrayOf(3052, 3052, -1, 3052, 3052, -1); for (i in 0..5) b.see(read(emptyList(), 5f + i, hp = hp), i.toFloat()); val no = intArrayOf(3052, 3052, -1, -1, 3052, -1)
        for (i in 6..9) b.see(read(emptyList(), 5f + i, hp = no), i.toFloat()); assertEquals(1f, b.hp[3], 0f); for (i in 10..14) b.see(read(emptyList(), 5f + i, hp = no, bars = booleanArrayOf(true, true, true, false, true, true)), i.toFloat()); assertEquals(0f, b.hp[3], 0f) }
    @Test fun `бот защищается от всадника и ставит карту на своей половине`() { val b = brain(); var o: Order? = null; for (i in 0..12) { val r = read(listOf(spot(1, 3.5f, 13f + i * .25f, "hog_rider")), 30f + (i * .3f).toInt(), 9, intArrayOf(3052, 3052, -1, 3052, 3052, -1)); b.see(r, i * .3f); if (o == null) o = b.decide(r) }
        assertNotNull("бот должен ответить", o); assertTrue(o!!.y > 15f || o!!.card.anywhere); assertTrue(o!!.card.cost <= 9) }
    @Test fun `не хватает эликсира — не ходит`() { val b = brain(); for (i in 0..8) { val r = read(listOf(spot(1, 3.5f, 14f, "hog_rider")), 30f + (i * .3f).toInt(), 0); b.see(r, i * .3f); assertNull(b.decide(r)) } }
    @Test fun `экран бота хранит колоды и не запускается без разрешений`() { val mem = HashMap<String, String>(); var started: List<String>? = null; var ok = false
        val ph = object : Phone { override val capture get() = ok; override val access get() = true; override val running get() = started != null; override val state get() = "off"; override fun askCapture() {}; override fun askAccess() {}; override fun openGame() {}; override fun share() {}; override fun start(deck: List<String>, foe: List<String>?, level: String) { started = deck }; override fun stop() { started = null }; override fun forgetScreen() {}; override fun log() = listOf("a \"b\""); override fun sight(): Pair<String, String>? = null; override fun score() = IntArray(3); override fun load(k: String) = mem[k] ?: ""; override fun save(k: String, v: String) { mem[k] = v } }
        val h = LiveHost(asset("duel/cards.txt").readText(), ph); org.json.JSONObject(h.receive("init")); assertEquals(LiveHost.BEST, Host.DECKS.entries.first { it.value == h.deck.joinToString(" ") }.key)
        h.receive("start|game"); assertNull(started); ok = true; h.receive("deck|" + Host.DECKS["Хог 2.6"]); h.receive("deck|hog hog"); h.receive("foe|" + Host.DECKS["Голем"]); org.json.JSONObject(h.receive("start")); assertEquals(8, started!!.size); assertEquals("hog", started!![0])
        val g = LiveHost(asset("duel/cards.txt").readText(), ph); assertEquals(h.deck, g.deck); assertEquals("golem", g.foe!![0]); g.receive("foe|"); assertNull(g.foe) }
}
