package com.mergetacticsai

import com.mergetacticsai.duel.*
import com.mergetacticsai.live.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** Бои с тренером 1.01: погибший Всадник «возвращался» к своей башне, а у тренера всего несколько готовых колод. */
class SchoolTest {
    private fun asset(n: String) = listOf("src/main/assets/$n", "app/src/main/assets/$n").map { File(it) }.first { it.exists() }
    private val book = CardBook(asset("duel/cards.txt").readText() + "\n" + asset("live/cards_extra.txt").readText())
    private fun id(k: String) = book.cardIx.getValue(k)
    private val hog = "hog musketeer ice_golem ice_spirit skeletons cannon fireball log".split(' ').map { id(it) }.toIntArray()
    private fun brain() = Brain(book, asset("duel/net.txt").readText(), hog, null, Ai.Level(5.5f, 12, 4, 0f, .4f), 3, null)
    private fun spot(x: Float, y: Float, unit: String, side: Int) = Spot(side, x, y, .85f, FloatArray(Names.N) { -6f }.also { it[Names.UNITS.indexOf(unit)] = 3f }, side, false, -1f)
    private fun read(t: Float, l: List<Spot>) = Reading(l, 150f - t, 6, IntArray(6) { -1 }, BooleanArray(6) { true }, intArrayOf(id("log"), id("skeletons"), id("fireball"), id("ice_golem")), id("musketeer"))
    private fun mine(b: Brain, n: String) = b.world(hog.copyOf(4), hog[4]).let { d -> (6 until d.n).filter { d.side[it] == 0 && d.hp[it] > 0f && d.u(it).name == n && d.y[it] > 18f }.size }

    /** Карта [k] сыграна у моста, войско ушло вперёд до [end], пропало на четыре секунды и «появилось» у своей башни. */
    private fun back(k: String, unit: String, name: String, end: Float, again: Float, rule: Boolean = true): Int { val b = brain(); b.BACK = rule; var t = 0f; var last = 99f
        while (t < last + 6f && t < 30f) { if (abs(t - 5f) < .05f) b.played(Order(0, book.cards[id(k)], 14.5f, 17.5f, 0f), .6f)
            val y = 17.5f - (if (t > 6.6f) (t - 6.6f) * 2f else 0f); b.see(read(t, if (t > 5.6f && y > end) listOf(spot(14.5f, y, unit, 0)).also { last = t } else if (t > last + 4f) listOf(spot(14f, again, unit, 0)) else emptyList()), t); b.world(hog.copyOf(4), hog[4]); t += .2f }
        return mine(b, name) }
    @Test fun `погибший Всадник не возвращается к своей башне`() { assertEquals("раньше бот верил", 1, back("hog", "hog_rider", "HogRider", 9f, 21f, false))
        assertEquals(0, back("hog", "hog_rider", "HogRider", 9f, 21f)) }
    @Test fun `Мушкетёр, который отошёл на три клетки, на месте`() { assertEquals(1, back("musketeer", "musketeer", "Musketeer", 16f, 19.5f)) }

    private val lessons = Decks(asset("live/coach_decks.txt").readText(), book)
    @Test fun `колоды тренера прочитаны, лишних карт в них нет`() { assertEquals(5, lessons.size); assertEquals(0, lessons.odd(listOf("royal_giant", "mini_pekka", "mega_knight", "wizard").map { id(it) })); assertEquals(1, lessons.odd(listOf("royal_giant", "mini_pekka", "hog").map { id(it) })); assertEquals(0, lessons.odd(emptyList())) }
    @Test fun `по двум картам тренера бот знает остальные`() { val p = lessons.guess(listOf(id("royal_giant"), id("skeleton_army"))); for (k in listOf("wizard", "mega_knight", "mini_pekka", "valkyrie", "firecracker")) assertTrue(k, p[id(k)] > .9f); for (k in listOf("sparky", "xbow", "bats", "knight")) assertTrue(k, p[id(k)] < .1f) }
}
