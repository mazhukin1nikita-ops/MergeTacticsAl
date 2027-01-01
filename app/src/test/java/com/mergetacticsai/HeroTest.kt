package com.mergetacticsai

import com.mergetacticsai.duel.*
import com.mergetacticsai.live.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.*

/** Способность героя, книга мест и имена войск в толпе: бои с тренером 1.01. */
class HeroTest {
    private fun asset(n: String) = listOf("src/main/assets/$n", "app/src/main/assets/$n").map { File(it) }.first { it.exists() }
    private val book = CardBook(asset("duel/cards.txt").readText() + "\n" + asset("live/cards_extra.txt").readText())
    private fun id(k: String) = book.cardIx.getValue(k); private fun unit(k: String) = book.unitIx.getValue(k)
    private val hog = "hog musketeer ice_golem ice_spirit skeletons knight fireball log".split(' ').map { id(it) }.toIntArray()
    private fun duel(vararg u: Triple<String, Int, Pair<Float, Float>>): Duel { val d = Duel(book); d.start(hog, hog, 1); for ((n, s, p) in u) d.seen(unit(n), s, p.first, p.second, 1f, 0f); return d }

    /** Рисует кнопку там, где она на экране 540 × 1200: кольцо радиусом 28 и капля слева вверху. */
    private fun button(ring: Int, drop: Int): Frame { val w = 540; val h = 1200; val px = IntArray(w * h) { 0xFF6FA83A.toInt() }; val f = Frame(w, h, px); val (cx, cy) = Skill.at(Geo.guess(w, h))
        for (y in -40..40) for (x in -40..40) { val r = hypot(x.toFloat(), y.toFloat()); val q = (cy + y).toInt() * w + (cx + x).toInt(); if (r in 22f..33f) px[q] = ring; if (hypot(x + 28f, y + 27f) < 11f) px[q] = drop }; return f }
    @Test fun `кнопка способности - горит, серая, нет её`() { val g = Geo.guess(540, 1200); assertEquals(Skill.READY, Skill.look(button(0xFF18A8F0.toInt(), 0xFFD020D8.toInt()), g)); assertEquals(Skill.GREY, Skill.look(button(0xFF707070.toInt(), 0xFF606060.toInt()), g)); assertEquals(Skill.NONE, Skill.look(button(0xFF6FA83A.toInt(), 0xFF6FA83A.toInt()), g))
        assertEquals("кнопка справа над рукой", 486f, Skill.at(g)[0], 3f); assertEquals(967f, Skill.at(g)[1], 3f) }

    private val heroes = Heroes(book)
    @Test fun `турель - у чужой башни и без врагов рядом`() { assertNotNull(heroes.want(duel(Triple("Musketeer", 0, 3.5f to 14f)), hog)); assertNull("далеко", heroes.want(duel(Triple("Musketeer", 0, 3.5f to 22f)), hog))
        assertNull("рядом враг", heroes.want(duel(Triple("Musketeer", 0, 3.5f to 14f), Triple("Knight", 1, 4f to 10f)), hog)); assertNull("нет Мушкетёра", heroes.want(duel(Triple("Knight", 0, 3.5f to 14f)), hog))
        assertNull("не та колода", heroes.want(duel(Triple("Musketeer", 0, 3.5f to 14f)), IntArray(8) { id("log") })) }
    @Test fun `у героя без правила способность не тратим`() { assertNull(heroes.want(duel(Triple("Knight", 0, 3.5f to 9f), Triple("IceGolemite", 0, 3.5f to 9f)), hog)); assertTrue(HeroSkill.ALL.count { it.solve != null } == 1) }

    private val places = Places(asset("live/places.bin").readBytes(), book)
    @Test fun `книга мест узнаёт атаку, сторону и не лезет в свалку`() { val a = places.find(duel(Triple("MiniPekka", 1, 3.5f to 17f)))!!; assertFalse(a.mirror); assertTrue(a.share > .9f); val b = places.find(duel(Triple("MiniPekka", 1, 14.5f to 17f)))!!; assertTrue(b.mirror)
        assertNull("никого", places.find(duel())); assertNull("далеко", places.find(duel(Triple("MiniPekka", 1, 3.5f to 5f)))); assertNull("главной угрозы нет", places.find(duel(Triple("MiniPekka", 1, 3.5f to 17f), Triple("Valkyrie", 1, 14.5f to 17f), Triple("Knight", 1, 9f to 14f)))) }
    @Test fun `левая и правая стороны - зеркало`() { val a = places.find(duel(Triple("RoyalGiant", 1, 3.5f to 17f)))!!; val b = places.find(duel(Triple("RoyalGiant", 1, 14.5f to 17f)))!!
        for (y in 18..30) for (x in 0..17) { val p = places.value(a, id("knight"), x + .5f, y + .5f); val q = places.value(b, id("knight"), 17.5f - x, y + .5f); if (!p.isNaN()) assertEquals(p, q, .01f) }
        val l = places.best(a, id("knight"), 3); assertEquals(3, l.size); assertTrue(l[0][2] >= l[1][2]); assertTrue("лучшая клетка полезна", l[0][2] > 2f); assertTrue(places.value(a, id("fireball"), 9f, 20f).isNaN()) }

    private fun spot(x: Float, y: Float, unit: String, side: Int, mark: Int = 1) = Spot(side, x, y, .85f, FloatArray(Names.N) { -6f }.also { it[Names.UNITS.indexOf(unit)] = 3f }, mark, false, 1f)
    private fun brain() = Brain(book, asset("duel/net.txt").readText(), hog, null, Ai.Level(5.5f, 12, 4, 0f, .4f), 3, null)
    private fun read(t: Float, l: List<Spot>) = Reading(l, 150f - t, 6, IntArray(6) { -1 }, BooleanArray(6) { true }, hog.copyOf(4), hog[4])
    @Test fun `Ведьма среди своих скелетов остаётся Ведьмой`() { fun run(on: Boolean): String { val b = brain(); b.APART = on; var t = 0f; while (t < 6.3f) { val y = 2f + max(0f, t - 5f); b.see(read(t, if (t > 5f) listOf(spot(8.5f, y, "witch", 1).also { it.name[Names.UNITS.indexOf("skeleton")] = -.5f }, spot(7f, y + 1.5f, "skeleton", 1), spot(10f, y + 1.5f, "skeleton", 1), spot(7.5f, y - 1f, "skeleton", 1), spot(9.5f, y - 1.2f, "skeleton", 1)) else emptyList()), t); t += .2f }
            return b.tracks.list.filter { it.side == 1 && it.unit >= 0 }.map { Names.UNITS[it.unit] }.sorted().joinToString(" ") }
        assertTrue(run(true), "witch" in run(true)); assertFalse("раньше её звали скелетом", "witch" in run(false)) }
    @Test fun `свой Всадник в толпе врагов не становится чужим`() { fun run(on: Boolean): Boolean { val b = brain(); b.tracks.HOME = on; b.school(Decks(asset("live/coach_decks.txt").readText(), book).also { it.pull = 1.2f; it.hold = 3.5f }); var t = 0f; while (t < 10f) { if (abs(t - 5f) < .05f) b.played(Order(0, book.cards[id("hog")], 14.5f, 17.5f, 0f), .6f); val y = 17.5f - max(0f, t - 6.6f) * 2f
                b.see(read(t, if (t <= 5.6f) emptyList() else if (t < 8f) listOf(spot(14.5f, y, "hog_rider", 0, 0)) else listOf(spot(14.5f, y, "hog_rider", 1), spot(13f, 11f, "skeleton", 1))), t); t += .2f }
            return b.tracks.list.any { it.side == 1 && it.unit >= 0 && Names.UNITS[it.unit] == "hog_rider" } }
        assertFalse(run(true)); assertTrue("раньше бот считал его чужим", run(false)) }
    @Test fun `Всадник проскочил вперёд между кадрами - карта переходит к новому следу`() { fun run(on: Boolean): Boolean { val b = brain(); b.HEIR = on; var t = 0f; while (t < 8.9f) { if (abs(t - 5f) < .05f) b.played(Order(0, book.cards[id("hog")], 14.5f, 17.5f, 0f), .6f); val y = 17.5f - max(0f, t - 6.6f) * 2f - (if (t > 8f) 2.4f else 0f)
                b.see(read(t, if (t <= 5.6f) emptyList() else listOf(spot(14.5f, y, "hog_rider", 0, 0))), t); t += .2f }
            val d = b.world(hog.copyOf(4), hog[4]); return (6 until d.n).any { d.side[it] == 0 && d.hp[it] > 0f && d.u(it).name == "HogRider" && abs(d.y[it] - (17.5f - 2.2f * 2f - 2.4f)) < 1.5f } }
        assertTrue(run(true)); assertFalse("раньше бот терял его", run(false)) }
}
