package com.mergetacticsai

import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.Host
import com.mergetacticsai.live.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Ошибки боя 29.12 21:26: Рыцарь вместо Мушкетёра, стрелок своей башни вместо войска; и новый уровень «Мастер · Хог». */
class HogTest {
    private fun asset(n: String) = listOf("src/main/assets/$n", "app/src/main/assets/$n").map { File(it) }.first { it.exists() }
    private val book = CardBook(asset("duel/cards.txt").readText() + "\n" + asset("live/cards_extra.txt").readText())
    private fun id(k: String) = book.cardIx.getValue(k)
    private val hog = "hog musketeer ice_golem ice_spirit skeletons cannon fireball log".split(' ')
    private val art = asset("live/cards_vec.txt").readLines().filter { it.isNotBlank() }.map { it.substringBefore(' ') }
    private object Still : Nets { override fun units(view: ByteArray) = throw IllegalStateException(); override fun cards(n: Int, img: ByteArray): Array<FloatArray> = throw IllegalStateException(); override fun digits(kind: Digits, n: Int, img: ByteArray): Array<FloatArray> = throw IllegalStateException() }
    private fun palm(own: List<String>?): Pair<Hand, Hud> { val hud = Hud(Still, art, Array(art.size) { FloatArray(art.size) }); return Hand(hud).also { it.reset(own) } to hud }
    /** Сходство: [a] похожа на [p], [b] — на [q], остальное далеко. */
    private fun sim(h: Hud, a: String, p: Float, b: String, q: Float) = FloatArray(h.cards.size) { when (h.cards[it]) { a -> p; b -> q; else -> .3f } }

    @Test fun `одна чужая карта в руке — бот читает колоду сам`() { val (h, hud) = palm(hog); repeat(3) { h.put(0, sim(hud, "hog", .93f, "log", .4f)) }; assertEquals("hog", h.name(0))
        repeat(3) { h.put(1, sim(hud, "knight", .77f, "musketeer", .6f)); assertNull("пока не ясно, места не занимаем", h.name(1)) }; repeat(4) { h.put(1, sim(hud, "knight", .77f, "musketeer", .6f)) }; assertTrue(h.wrong); assertEquals("knight", h.name(1)) }
    @Test fun `своя карта в другом оформлении колоду не сбивает`() { val (h, hud) = palm(hog); repeat(9) { h.put(1, sim(hud, "knight", .7f, "musketeer", .66f)) }; assertFalse(h.wrong) }

    private fun spot(side: Int, x: Float, y: Float, mark: Int) = Spot(side, x, y, .85f, FloatArray(Names.N) { -6f }.also { it[Names.UNITS.indexOf("musketeer")] = 3f }, mark, false, -1f)
    private fun view(x: Float = -9f, y: Float = 0f) = ByteArray(Geo.VW * Geo.VH * 3) { 110 }.also { v -> if (x >= 0f) for (b in (Proof.py(y) - 26).toInt()..(Proof.py(y) + 6).toInt()) for (a in (Proof.px(x) - 14).toInt()..(Proof.px(x) + 14).toInt()) if (b in 0 until Geo.VH && a in 0 until Geo.VW) for (c in 0..2) v[(b * Geo.VW + a) * 3 + c] = (if (c == 1) 40 else 200).toByte() }
    private fun left(x: Float, y: Float, up: BooleanArray = BooleanArray(6) { true }): Int { val p = Proof(); p.check(view(), emptyList(), 1f, 0f, up); return p.check(view(x, y), listOf(spot(0, x, y, 0)), 5f, 4f, up).size }
    @Test fun `стрелок на своей башне — не Мушкетёр`() { assertEquals(0, left(4.3f, 26.5f)); assertEquals(0, left(15.5f, 26.5f)); assertEquals("рядом с башней войско остаётся", 1, left(5.6f, 25f)); assertEquals("башня упала — место свободно", 1, left(4.3f, 26.5f, booleanArrayOf(false, true, true, true, true, true))) }

    @Test fun `Мастер на Хоге есть в списке и настраивает просчёт`() { assertTrue(LiveHost.LEVELS.any { it.first == LiveHost.HOG }); val m = Master(asset("live/master_hog.txt").readText()); val b = Brain(book, m.net ?: asset("duel/net.txt").readText(), hog.map { id(it) }.toIntArray(), null, m.lv, 3)
        m.tune(b); assertTrue(b.calm); assertTrue(b.trust > 0f); assertArrayEquals(m.weights, b.ai.weights.w, 0f); assertTrue(m.lv.every in .2f..1f) }
    @Test fun `пока карта в пути, Мастер не ходит`() { val b = Brain(book, asset("duel/net.txt").readText(), hog.map { id(it) }.toIntArray(), null, Host.RIVALS.last().lv, 3); b.calm = true; val hand = IntArray(4) { id(hog[it]) }
        fun read() = Reading(emptyList(), -1f, 9, IntArray(6) { -1 }, BooleanArray(6) { true }, hand, id(hog[4]))
        b.see(read(), 0f); b.see(read(), 20f); b.played(Order(0, book.cards[id("hog")], 3.5f, 17.5f, 0f), 1f); assertNull(b.decide(read(), 1f)); assertEquals("карта в пути", b.why) }
    @Test fun `совет топов решает спор близких ходов`() { val names = asset("live/top_names.txt").readText()
        /** Модель, которая хочет только [slot] в клетку [cell]. */ fun wish(slot: Int, cell: Int) = object : com.mergetacticsai.duel.SmashNet { override fun run(obs: IntArray, open: ByteArray) = FloatArray(7 + 2304) { -8f }.also { it[0] = -.7f; it[1 + slot] = -.7f; it[7 + slot * 576 + cell] = 0f } }
        fun move(slot: Int): Order? { val b = Brain(book, asset("duel/net.txt").readText(), hog.map { id(it) }.toIntArray(), null, Host.RIVALS.last().lv, 3, com.mergetacticsai.duel.Smash(book, wish(slot, 14 * 18 + (if (slot == 0) 1 else 3)), names, 5)); b.trust = 3f; b.lean = 1f; val hand = IntArray(4) { id(hog[it]) }
            val r = Reading(emptyList(), -1f, 10, IntArray(6) { -1 }, BooleanArray(6) { true }, hand, id(hog[4])); b.see(r, 0f); b.see(r, 20f); return b.decide(r, 1f) }
        assertEquals("hog", move(0)?.card?.key); assertEquals("ice_golem", move(2)?.card?.key) }
}
