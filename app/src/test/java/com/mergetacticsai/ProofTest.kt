package com.mergetacticsai

import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.Host
import com.mergetacticsai.live.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** Ошибки из записи боя на праздничной арене. Кадры настоящие (имя соперника закрашено), ответы сети войск подставлены такими, какими она их дала. */
class ProofTest {
    private fun asset(n: String) = listOf("src/main/assets/$n", "app/src/main/assets/$n").map { File(it) }.first { it.exists() }
    private val book = CardBook(asset("duel/cards.txt").readText() + "\n" + asset("live/cards_extra.txt").readText())
    private fun frame(n: String): Frame { val i = Class.forName("javax.imageio.ImageIO").getMethod("read", java.io.InputStream::class.java).invoke(null, javaClass.getResourceAsStream("/frames/live_$n.jpg")); val c = i.javaClass
        val w = c.getMethod("getWidth").invoke(i) as Int; val h = c.getMethod("getHeight").invoke(i) as Int; val px = IntArray(w * h); val t = Int::class.javaPrimitiveType; c.getMethod("getRGB", t, t, t, t, IntArray::class.java, t, t).invoke(i, 0, 0, w, h, px, 0, w); return Frame(w, h, px) }
    private val xmas = Geo(540, 1200, 29.268f, 23.491423f, 6.5880127f, 138.6f, 0f, 0f); private val blue = Geo(540, 1200, 28.9062f, 23.20103f, 9.844208f, 146.88f, 0f, 4.4f); private val cake = Geo(540, 1200, 28.7118f, 23.044998f, 11.593811f, 150.48f, 0f, 0f)
    private object None : Nets { override fun units(view: ByteArray) = throw IllegalStateException(); override fun cards(n: Int, img: ByteArray) = throw IllegalStateException(); override fun digits(kind: Digits, n: Int, img: ByteArray) = throw IllegalStateException() }
    private val hud = Hud(None, listOf("knight"), arrayOf(FloatArray(128)))
    private fun spot(side: Int, x: Float, y: Float, unit: String, p: Float, mark: Int = 1) = Spot(side, x, y, p, FloatArray(Names.N) { -6f }.also { it[Names.UNITS.indexOf(unit)] = 3f }, mark)
    private fun ids(s: String) = s.split(' ').map { book.cardIx.getValue(it) }.toIntArray()
    private val golem = ids("golem fireball zap bomber phoenix mini_pekka elite_barbarians night_witch")
    private fun brain() = Brain(book, asset("duel/net.txt").readText(), golem, null, Host.RIVALS[3].lv, 3)
    private fun read(spots: List<Spot> = emptyList(), clock: Float = -1f, boost: Int = 0, hp: IntArray = IntArray(6) { -1 }, bars: BooleanArray = BooleanArray(6) { true }) = Reading(spots, clock, 5, hp, bars, golem.copyOf(4), golem[4], boost = boost)
    private val all = BooleanArray(6) { true }

    @Test fun `подарок и облик башни — не враги, а клетка с гоблином — враг`() {
        val p = Proof(); val l = listOf(spot(1, 9.5f, 11.4f, "goblin_cage", .85f), spot(1, 17.3f, 16.4f, "inferno_dragon", .48f), spot(1, 14.6f, 4.4f, "fisherman", .68f), spot(1, 10.7f, 16.6f, "mega_minion", .48f))
        var r = p.check(xmas.view(frame("rec5_7")), l, 3f, 0f, all); assertEquals(1, r.size); assertEquals(1, r[0].mark); assertEquals(9.5f, r[0].x, 0f)
        r = p.check(xmas.view(frame("rec5_13")), l, 9f, 6f, all); assertEquals(1, r.size); assertEquals(1, r[0].mark); assertEquals(6, p.dropped) }
    @Test fun `если бот включился посреди боя, рисунок арены всё равно не становится врагом`() {
        val p = Proof(); val t = Tracker { false }; val v = xmas.view(frame("rec5_7")); for (i in 0..40) t.update(p.check(v, listOf(spot(1, 9.5f, 11.4f, "goblin_cage", .85f), spot(1, 17.3f, 16.4f, "inferno_dragon", .5f)), 19f, i * .2f, all), i * .2f)
        assertEquals(listOf("goblin_cage"), t.list.filter { it.firm }.map { Names.UNITS[it.unit] }) }
    @Test fun `красные значки видны над разрядниками и рекрутами`() {
        val b = Proof().find(xmas.view(frame("rec5_115"))).filter { it.side == 1 && it.y > 60 }; assertTrue("значков ${b.size}", b.size >= 6)
        val c = Proof().find(cake.view(frame("b2_61"))).count { it.side == 1 && it.y > 60 }; assertTrue("на другой арене $c", c >= 2) }
    @Test fun `значок без войска и значок отброшенной отметки остаются без хозяина`() { val v = xmas.view(frame("rec5_115")); val a = Proof(); a.check(v, emptyList(), 99f, 1f, BooleanArray(6) { true }); val n = a.lone.count { it[3] == 1f }; assertTrue("без хозяина $n", n >= 4)
        val z = a.lone.first { it[3] == 1f && it[1] in 7f..23f }; val b = Proof(); val out = b.check(v, listOf(spot(1, z[0], z[1], "knight", .9f)), 99f, 1f, BooleanArray(6) { true }); assertEquals(1, out.size); assertTrue(b.lone.count { it[3] == 1f } < n) }
    // Бой 30.12 19:00: значок эволюции — ромб, а не квадрат. Чужого Мушкетёра-эволюцию бот считал своим и не защищался.
    @Test fun `красный ромб эволюции — чужое войско`() { val text = asset("live/badge.txt").readText()
        for ((n, x, y) in listOf(Triple("b17_222", 4, 10), Triple("b17_147", 14, 9), Triple("b14_88", 11, 5))) { val v = Geo.guess(540, 1200).view(frame(n)); val old = Proof().find(v); val now = Proof().apply { teach(text) }.find(v); val add = now.filter { a -> old.none { it === a || it.x == a.x && it.y == a.y } }
            println("$n: было ${old.size}, стало ${now.size}: ${add.map { "${it.side} ${it.x},${it.y} ${it.q}" }}"); assertTrue(n, add.any { it.side == 1 && it.q >= 70 }) } }
    @Test fun `своих варваров, которых сеть приняла за чужих, бот узнаёт`() {
        val t = Tracker { false }; t.allowed[0] = BooleanArray(Names.N) { Names.UNITS[it] == "elite_barbarian" }; t.allowed[1] = BooleanArray(Names.N) { true }
        for (i in 0..6) t.update(listOf(spot(1, 13.6f, 20f - i * .3f, "elite_barbarian", .72f, 0)), i * .3f); assertEquals(1, t.list.size); assertEquals(0, t.list[0].side); assertTrue(t.turned > 0)
        // Такое же войско с красным значком — чужое.
        t.reset(); for (i in 0..6) t.update(listOf(spot(1, 13.6f, 12f + i * .3f, "elite_barbarian", .72f, 1)), i * .3f); assertEquals(1, t.list[0].side); assertTrue(t.list[0].firm)
        // И остаётся чужим, если значок на миг закрыла надпись.
        t.update(listOf(spot(1, 13.6f, 14.1f, "elite_barbarian", .72f, 0)), 2.1f); assertEquals(1, t.list.size); assertEquals(1, t.list[0].side) }
    @Test fun `незнакомое войско без значка врагом сразу не считается`() { val t = Tracker { false }; for (i in 0..2) t.update(listOf(spot(1, 5f, 9f, "knight", .8f, 0)), i * .3f); assertFalse(t.list[0].firm); for (i in 3..4) t.update(listOf(spot(1, 5f, 9f, "knight", .8f, 0)), i * .3f); assertTrue(t.list[0].firm) }

    @Test fun `дополнительное время видно по красной панели`() { for ((n, x) in listOf("rec5_7" to false, "rec5_115" to false, "rec5_172" to true, "rec5_231" to true)) assertEquals(n, x, hud.extra(frame(n), xmas)); assertFalse(hud.extra(frame("rec4_85"), blue)); assertFalse(hud.extra(frame("b2_61"), cake)) }
    @Test fun `капля под часами читается`() { for ((n, x) in listOf("rec5_7" to 1, "rec5_115" to 2, "rec5_172" to 2, "rec5_231" to 3)) assertEquals(n, x, hud.boost(frame(n), xmas)); assertEquals(1, hud.boost(frame("rec4_85"), blue)); assertEquals(1, hud.boost(frame("b2_61"), cake)) }
    @Test fun `время не идёт назад`() {
        val b = brain(); for (i in 0..20) b.see(read(clock = 160f + i), i.toFloat()); assertEquals(180f, b.time, 1.2f)
        // «1:58» дополнительного времени без знака «+» раньше читалось как 62-я секунда.
        for (i in 21..60) { b.see(read(clock = 41f + i), i.toFloat()); assertEquals("секунда $i", 160f + i, b.time, 1.5f) }
        // Одно неверное чтение ничего не меняет, а три одинаковых — меняют.
        b.see(read(clock = 100f), 61f); assertEquals(221f, b.time, 1.5f) }
    @Test fun `ошибка в первом чтении часов исправляется`() { val b = brain(); b.see(read(clock = 150f), 0f); for (i in 1..4) b.see(read(clock = 20f + i), i.toFloat()); assertEquals(24f, b.time, 1.5f) }
    @Test fun `при тройном эликсире соперник копит втрое быстрее`() { fun got(boost: Int): Float { val b = brain(); for (i in 0..10) b.see(read(clock = 30f + i * .2f, boost = boost), i * .2f); return b.foeMade }; val a = got(1); val c = got(3); assertEquals(2f / 2.8f, a - c / 1f + (c - a) + 2f / 2.8f, .01f); assertEquals(3f, (c - a) / (2f / 2.8f) + 1f, .35f) }

    @Test fun `красная дорога на месте упавшей башни — не полоса здоровья`() {
        val (a, up) = hud.bars(frame("rec4_85"), blue); assertFalse(up[3]); assertTrue(up[4]); assertFalse(up[0]); assertTrue(up[1]); assertEquals(1036 / 3052f, a[1], .05f); assertEquals(2884 / 3052f, a[4], .05f)
        // И при неточной разметке тоже.
        val (_, un) = hud.bars(frame("rec4_85"), Geo.guess(540, 1200)); assertFalse(un[3]); assertTrue(un[4])
        val (c, all) = hud.bars(frame("rec5_231"), xmas); for (i in intArrayOf(0, 1, 3, 4)) assertTrue("башня $i", all[i]); assertEquals(1542 / 3052f, c[4], .07f) }
    private val full = intArrayOf(3052, 3052, -1, 3052, 3052, -1)
    @Test fun `последняя башня засчитывается, даже если бой на ней кончился`() {
        val b = brain(); for (i in 0..5) b.see(read(clock = 200f + i, hp = full), i.toFloat()); assertArrayEquals(intArrayOf(0, 0), brain().also { q -> for (i in 0..5) q.see(read(clock = 200f + i, hp = full), i.toFloat()) }.crowns())
        val end = BooleanArray(6) { it != 0 && it % 3 != 2 }; for (i in 0..3) b.ending(IntArray(6) { if (end[it]) 500 else -1 }, end); assertArrayEquals(intArrayOf(0, 1), b.crowns()) }
    @Test fun `бой кончился раньше времени — упал король`() { val b = brain(); for (i in 0..9) b.see(read(clock = 80f + i, hp = intArrayOf(900, 700, 1500, 3052, 3052, 4824)), i.toFloat()); val on = BooleanArray(6) { it > 2 }; b.ending(IntArray(6) { if (on[it]) 3000 else -1 }, on); assertArrayEquals(intArrayOf(0, 3), b.crowns()) }
    @Test fun `башня, которую закрыло войско, возвращается`() { val b = brain(); for (i in 0..5) b.see(read(clock = 60f + i, hp = full), i.toFloat()); for (i in 6..14) b.see(read(clock = 60f + i, bars = BooleanArray(6) { it != 1 }), i.toFloat()); assertEquals(0f, b.hp[1], 0f)
        for (i in 15..19) b.see(Reading(emptyList(), 60f + i, 5, full, all, golem.copyOf(4), golem[4], fill = floatArrayOf(1f, .8f, -1f, 1f, 1f, -1f)), i.toFloat()); assertTrue("башня ${b.hp[1]}", b.hp[1] > .7f) }

    /** Войско, которое бот видит с [from] до [to] секунды. */
    private class Seen1(val unit: String, val x: Float, val y: Float, val from: Float, val to: Float)
    private fun play(vararg s: Seen1, till: Float): Brain { val b = brain(); var t = 0f; while (t < till) { b.see(read(s.filter { t >= it.from && t < it.to }.map { spot(1, it.x, it.y + (t - it.from) * .4f, it.unit, .8f) }, 30f + t.toInt()), t); t += .3f }; return b }
    private fun names(b: Brain) = b.memory.order.map { book.cards[it].key }
    @Test fun `потерянный и найденный след — не новая карта`() { assertEquals(listOf("knight"), names(play(Seen1("knight", 5f, 8f, 2f, 8f), Seen1("knight", 6.5f, 21f, 15f, 20f), till = 22f))); assertEquals(listOf("knight"), names(play(Seen1("knight", 5f, 8f, 2f, 5f), Seen1("knight", 12f, 9f, 6.5f, 11f), till = 12f))) }
    @Test fun `ту же карту соперник сыграет снова, когда успеет накопить`() { assertEquals(listOf("knight", "knight"), names(play(Seen1("knight", 5f, 8f, 2f, 8f), Seen1("knight", 12f, 9f, 32f, 38f), till = 40f))) }
    @Test fun `соперник не тратит больше, чем накопил`() { val b = play(Seen1("golem", 9f, 3f, 1f, 9f), Seen1("pekka", 4f, 6f, 3f, 9f), Seen1("mega_knight", 14f, 9f, 5f, 12f), Seen1("giant", 12f, 5f, 6f, 12f), till = 13f); assertTrue("потрачено ${b.foeSpent}, накоплено ${b.foeMade}", b.foeSpent <= b.foeMade + 1.5f) }
    @Test fun `шесть рекрутов — одна карта`() { val b = play(*Array(6) { Seen1(if (it == 2) "mega_knight" else "royal_recruit", 2f + it * 2.6f, 6f, 20f, 27f) }, till = 27f); assertEquals(listOf("royal_recruits"), names(b)); assertEquals(6, b.tracks.list.count { Names.UNITS[it.unit] == "royal_recruit" }) }
}
