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
import kotlin.math.abs

/** 0.39.0: полосы здоровья над войсками, карты в пути, клетки и цели для GolemSmash, подстраховка от молчания. Кадры — из боя 28 декабря, верх и низ экрана закрашены. */
class FlightTest {
    private fun asset(n: String) = listOf("src/main/assets/$n", "app/src/main/assets/$n").map { File(it) }.first { it.exists() }
    private val book = CardBook(asset("duel/cards.txt").readText() + "\n" + asset("live/cards_extra.txt").readText()); private val names = asset("live/smash_names.txt").readText()
    private val hog = Host.DECKS.getValue("Хог 2.6").split(' ').map { book.cardIx.getValue(it) }.toIntArray()
    private fun frame(n: String): Frame { val i = Class.forName("javax.imageio.ImageIO").getMethod("read", java.io.InputStream::class.java).invoke(null, javaClass.getResourceAsStream("/frames/live_$n.jpg")); val c = i.javaClass
        val w = c.getMethod("getWidth").invoke(i) as Int; val h = c.getMethod("getHeight").invoke(i) as Int; val px = IntArray(w * h); val t = Int::class.javaPrimitiveType; c.getMethod("getRGB", t, t, t, t, IntArray::class.java, t, t).invoke(i, 0, 0, w, h, px, 0, w); return Frame(w, h, px) }
    private fun spot(side: Int, x: Float, y: Float, unit: String, hp: Float = -1f, mark: Int = 1, p: Float = .85f) = Spot(side, x, y, p, FloatArray(Names.N) { -6f }.also { it[Names.UNITS.indexOf(unit)] = 3f }, mark, false, hp)
    private fun read(spots: List<Spot>, el: Int = 6, clock: Float = -1f, hand: IntArray = hog.copyOf(4), hp: IntArray = IntArray(6) { -1 }) = Reading(spots, clock, el, hp, BooleanArray(6) { true }, hand, hog[4])
    /** Подставная модель: [wait] — вероятность ждать, иначе первая разрешённая карта. */
    private inner class Say(val wait: () -> Float) : SmashNet { var obs = IntArray(0); var open = ByteArray(0); var asked = 0
        override fun run(obs: IntArray, open: ByteArray): FloatArray { this.obs = obs.copyOf(); this.open = open.copyOf(); asked++; val w = wait(); return FloatArray(7 + 2304) { -8f }.also { z -> z[0] = Math.log(w.toDouble()).toFloat(); for (i in 1..4) z[i] = Math.log((1.0 - w) / 4).toFloat() } } }
    private fun brain(net: SmashNet) = Brain(book, asset("duel/net.txt").readText(), hog, null, Host.RIVALS[3].lv, 3, Smash(book, net, names, 5))
    private fun unit(d: Duel, n: String, side: Int) = (6 until d.n).filter { d.u(it).name == n && d.side[it] == side && d.hp[it] > 0f }
    private fun field() = Duel(book).also { it.start(hog, hog, 1); it.elixir[0] = 10f; it.elixir[1] = 10f; it.time = 30f }

    // ── Полосы здоровья ──
    @Test fun `полосы здоровья читаются с настоящих кадров`() {
        val p = Proof(); val v = Geo.guess(540, 1200).view(frame("rec6_30")); val l = p.find(v).map { it to p.bar(v, it) }.filter { it.second in 0f..0.999f }
        fun at(x: Int, y: Int) = l.first { abs(it.first.x - x) < 4 && abs(it.first.y - y) < 4 }.second
        assertEquals(.73f, at(243, 179), .06f); assertEquals(.28f, at(244, 270), .08f)
        val w = Geo.guess(540, 1200).view(frame("rec6_85")); val k = p.find(w).first { abs(it.x - 204) < 4 && abs(it.y - 359) < 4 }; assertEquals(.46f, p.bar(w, k), .06f) }
    @Test fun `без полосы здоровье неизвестно`() { val v = ByteArray(Geo.VW * Geo.VH * 3) { 90 }; assertEquals(-1f, Proof().bar(v, Badge(1, 100, 100, 9)), 0f)
        for (x in 110 until 135) for (y in 103..107) { val o = (y * Geo.VW + x) * 3; val lit = x < 120; v[o] = (if (lit) 225 else 96).toByte(); v[o + 1] = (if (lit) 38 else 44).toByte(); v[o + 2] = (if (lit) 98 else 72).toByte() }; assertEquals(.4f, Proof().bar(v, Badge(1, 100, 100, 9)), .05f) }
    @Test fun `здоровье по полосе падает сразу, а растёт только со второго раза`() { val t = Tracker { false }; var k = 0
        fun go(hp: Float): Float { t.update(listOf(spot(1, 5f, 9f, "knight", hp)), k++ * .3f); return t.list[0].hp }
        assertEquals(1f, go(1f), 0f); assertEquals(.6f, go(.6f), 0f); assertEquals(.6f, go(.95f), 0f); assertEquals(.5f, go(.5f), 0f); go(.9f); assertEquals(.9f, go(.9f), 0f) }
    @Test fun `здоровье из полосы попадает в просчёт`() { val b = brain(Say { .99f }); for (i in 0..9) b.see(read(listOf(spot(1, 5f, 9f + i * .3f, "knight", if (i < 5) 1f else .4f))), i * .3f)
        val d = b.world(hog.copyOf(4), hog[4]); val i = unit(d, "Knight", 1).single(); assertEquals(.4f, d.hp[i] / d.u(i).hp, .06f) }

    // ── Память о войсках ──
    @Test fun `рыцарь, которого закрыли скелеты, не исчезает`() { val b = brain(Say { .99f }); var t = 0f; repeat(8) { b.see(read(listOf(spot(1, 5f, 9f, "knight", 1f))), t); b.world(hog.copyOf(4), hog[4]); t += .3f }
        repeat(6) { b.see(read(listOf(spot(1, 5.2f, 9.8f + it * .2f, "skeleton", 1f))), t); b.world(hog.copyOf(4), hog[4]); t += .3f }; val d = b.world(hog.copyOf(4), hog[4]); assertEquals(1, unit(d, "Knight", 1).size); assertTrue(unit(d, "Skeleton", 1).isNotEmpty())
        repeat(20) { b.see(read(emptyList()), t); b.world(hog.copyOf(4), hog[4]); t += .3f }; assertEquals(0, unit(b.world(hog.copyOf(4), hog[4]), "Knight", 1).size) }
    @Test fun `скелеты по одному у башни — это Кладбище`() { val b = brain(Say { .99f }); var t = 0f
        fun at(k: Float) = listOf(Triple(2f, 26f, 6f), Triple(3f, 23.5f, 6.6f), Triple(5.5f, 29.5f, 7.2f), Triple(7.5f, 26f, 7.8f)).filter { k >= it.third }.map { spot(1, it.first, it.second, "skeleton", 1f) }
        while (t < 9f) { b.see(read(at(t), clock = 40f + t.toInt()), t); b.world(hog.copyOf(4), hog[4]); t += .3f }; assertEquals(b.log.toString(), listOf("graveyard"), b.memory.order.map { book.cards[it].key }) }

    // ── Карта в пути ──
    @Test fun `пока карта летит, модель видит её в руке и не играет второй раз`() { val net = Say { .0001f }; val b = brain(net); b.see(read(emptyList(), 6, 40f), 0f); val r0 = read(emptyList(), 6); val o = b.decide(r0, 1.35f)!!; b.played(o, 1.35f)
        // Место пустое, эликсир ещё старый: карта в пути.
        val empty = hog.copyOf(4).also { it[o.slot] = Reading.NONE }; val r1 = read(emptyList(), 6, hand = empty); b.see(r1, .4f); val q = b.decide(r1, 1.35f); assertEquals(1, net.obs[53]); assertTrue(net.obs[7 + o.slot] >= 0); assertEquals(1, net.obs[15 + o.slot]); assertEquals(o.card.cost * 10000, net.obs[3]); assertTrue(q == null || q.slot != o.slot)
        // Эликсир на экране пропал сразу, а карта ещё летит: модель вычтет её цену сама, второй раз вычитать нельзя.
        val r3 = read(emptyList(), 6 - o.card.cost, hand = empty); b.see(r3, .7f); b.decide(r3, 1.35f); assertEquals(1, net.obs[53]); assertTrue("${net.obs[2]}", net.obs[2] >= 60000)
        // Пришло время: карта на поле.
        val r2 = read(emptyList(), 6 - o.card.cost, hand = empty); b.see(r2, 1.36f); b.decide(r2, 1.35f); assertEquals(0, net.obs[53]); assertEquals(-1, net.obs[7 + o.slot]) }
    @Test fun `карта, которая не легла, забывается`() { val net = Say { .0001f }; val b = brain(net); b.see(read(emptyList(), 6, 40f), 0f); val o = b.decide(read(emptyList(), 6), 1.35f)!!; b.played(o, 1.35f); b.failed(o); b.see(read(emptyList(), 6), .4f); b.decide(read(emptyList(), 6), 1.35f); assertEquals(0, net.obs[53]) }

    // ── Клетки и цели ──
    @Test fun `модель выбирает только клетки, на которых училась`() { val m = Smash(book, Say { .5f }, names); val d = field(); m.view(d, 0, 10f, 5f, emptyList())
        val k = (0..3).first { book.cards[d.deck[0][it]].kind.name == "TROOP" }
        fun open(q: Int, r: Int, s: Int = k) = m.open[1 + s * 576 + r * 18 + q] != 0.toByte()
        // Снизу у края поля — только за королём; на реке — только мосты, и те до падения башни закрыты; на своей башне нельзя.
        assertTrue(open(6, 0) && open(11, 0) && !open(5, 0) && !open(12, 0)); assertTrue(open(9, 14) && !open(0, 14) && !open(3, 15) && !open(9, 16)); assertTrue(!open(3, 6) && !open(9, 2))
        d.tower(3, 0f); d.tower(4, 0f); m.view(d, 0, 10f, 5f, emptyList()); assertTrue(open(9, 18) && !open(9, 24)) }
    @Test fun `в первые секунды боя карты закрыты`() { val m = Smash(book, Say { .5f }, names); val d = field(); d.time = 2f; m.view(d, 0, 6f, 6f, emptyList()); assertFalse(m.any()); d.time = 4.2f; m.view(d, 0, 6f, 6f, emptyList()); assertTrue(m.any()) }
    @Test fun `войско без противника идёт к башне на своей стороне, а потом к королю`() { val m = Smash(book, Say { .5f }, names); val d = field(); d.seen(book.unitIx.getValue("Knight"), 0, 4f, 24f, 1f, 0f); val a = 224 + 6 * 34
        m.view(d, 0, 10f, 5f, emptyList()); assertEquals(listOf(3500, 25500), listOf(m.obs[a + 15], m.obs[a + 16])); d.tower(3, 0f); m.view(d, 0, 10f, 5f, emptyList()); assertEquals(9000, m.obs[(0 until m.obs[48]).map { 224 + it * 34 }.first { m.obs[it + 1] == 1 } + 15]) }

    // ── Молчание ──
    @Test fun `молчит под Гигантом — ходит подстраховка`() { fun play(care: Boolean): Order? { val b = brain(Say { .9999f }); b.care = care; b.rescue = care; var o: Order? = null; for (i in 0..14) { val r = read(listOf(spot(1, 3.5f, 20f + i * .2f, "giant", 1f)), 9, if (i == 0) 60f else -1f); b.see(r, i * .3f); o = b.decide(r, 1.35f); if (o != null) break }; return o }
        assertNull(play(false)); val o = play(true); assertNotNull(o); assertTrue("${o!!.y}", o.card.spell || o.y > 16f) }
    @Test fun `после падения башни бот не сдаётся`() { fun go(down: Boolean): Int { val b = brain(Say { .9999f }); val hp = IntArray(6) { if (it % 3 == 2) -1 else 3052 }; var n = 0; var t = 0f
            while (t < 14f) { val gone = down && t > 1.5f; val bars = BooleanArray(6) { !(gone && it == 1) }; val r = Reading(listOf(spot(1, 9f, 19f, "ice_spirit", 1f)), if (t == 0f) 60f else -1f, 7, hp.clone().also { if (gone) it[1] = -1 }, bars, hog.copyOf(4), hog[4]); b.see(r, t); val o = b.decide(r, 1.35f); if (o != null) n++; t += .3f }
            return n }
        assertEquals(0, go(false)); assertTrue(go(true) >= 3) }
    @Test fun `с полным эликсиром бот долго не стоит`() { val b = brain(Say { .9999f }); var o: Order? = null; var t = 0f; while (t < 6f && o == null) { val r = read(emptyList(), 10, if (t == 0f) 60f else -1f); b.see(r, t); o = b.decide(r, 1.35f); t += .3f }; assertNotNull(o); assertTrue("$t", t > 1.5f && t < 4f) }
    @Test fun `редкие кадры не делают бота медленнее`() { val m = Smash(book, Say { .8f }, names, 9); m.view(field(), 0, 10f, 5f, emptyList())
        fun rate(k: Float) = (1..4000).count { m.decide(0, k) != null } / 4000f
        assertEquals(.2f, rate(1f), .03f); assertEquals(.488f, rate(3f), .03f) }
}
