package com.mergetacticsai

import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.Duel
import com.mergetacticsai.duel.Shown
import com.mergetacticsai.duel.Smash
import com.mergetacticsai.duel.SmashNet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Поведение, выверенное по crsim — точному повтору игры: дороги, обход, отряды, заклинания и ввод модели GolemSmash. */
class JudgeTest {
    companion object {
        private fun asset(n: String) = listOf("src/main/assets/$n", "app/src/main/assets/$n").map { File(it) }.first { it.exists() }.readText()
        private val book = CardBook(asset("duel/cards.txt") + "\n" + asset("live/cards_extra.txt"))
    }
    private fun c(k: String) = book.cards[book.cardIx.getValue(k)]
    private val deck = "hog musketeer ice_golem ice_spirit skeletons cannon fireball log".split(' ').map { book.cardIx.getValue(it) }.toIntArray()
    private fun fresh() = Duel(book).also { it.start(deck, deck, 1) }
    private fun run(d: Duel, s: Float) { var k = (s * 10).toInt(); while (k-- > 0) d.step() }
    private fun of(d: Duel, s: Int, n: String) = (6 until d.n).filter { d.side[it] == s && d.u(it).name == n }

    @Test fun troopsWalkAroundOwnTowerThenStraight() {
        // Рыцарь из-за короля: у судьи через 8 секунд он у правой дороги, на (13,2; 24,3).
        val d = fresh(); d.cast(0, c("knight"), 9.5f, 31.5f); run(d, 8.5f); val i = of(d, 0, "Knight").single(); assertEquals(13.2f, d.x[i], .5f); assertEquals(24.3f, d.y[i], .6f)
    }

    @Test fun hogPassesKnightInsteadOfPushingHim() {
        val d = fresh(); d.cast(0, c("hog"), 3.5f, 22.5f); d.cast(1, c("knight"), 3.5f, 14.5f); run(d, 12f); assertTrue("башня ${d.hp[3]}", d.hp[3] < 2500f)
    }

    @Test fun squadComesOutOneByOne() {
        val d = fresh(); d.cast(0, c("goblins"), 9.5f, 22.5f); val t = of(d, 0, "Goblin_Stab").map { d.deploy[it] }.sorted(); assertEquals(4, t.size); for (k in 0..3) assertEquals(1f + .2f * k, t[k], .01f)
    }

    @Test fun hutReleasesTroopsInTurn() {
        val d = fresh(); d.cast(0, c("barbarian_hut"), 9.5f, 22.5f); run(d, 1.2f); assertEquals(1, of(d, 0, "Barbarian").size); run(d, 1.1f); assertEquals(3, of(d, 0, "Barbarian").size)
    }

    @Test fun logHitsEachTroopOnce() {
        val d = fresh(); d.cast(1, c("barbarians"), 3.5f, 13f); run(d, 2f); val h = of(d, 1, "Barbarian").sumOf { d.hp[it].toDouble() }; val n = of(d, 1, "Barbarian").size
        d.cast(0, c("log"), 3.5f, 19f); run(d, 3f); val lost = h - of(d, 1, "Barbarian").sumOf { d.hp[it].toDouble() }; assertEquals(5, n); assertTrue("$lost", lost <= 5 * 268 + 2 * 109 + 1 && lost >= 3 * 268)
    }

    @Test fun fallenTowerIsCountedOnce() {
        val d = fresh(); d.time = 200f; d.tower(0, 0f); d.tower(3, 0f); d.crowns[0] = 1; d.crowns[1] = 1; run(d, 2f); assertFalse(d.over); assertEquals(1, d.crowns[0]); assertEquals(1, d.crowns[1])
    }

    @Test fun minerTravelsUnderground() {
        val d = fresh(); d.cast(0, c("miner"), 3.5f, 8.5f); run(d, 3f); val h = d.hp[of(d, 0, "Miner").single()]; assertEquals("под землёй его не бьют", book.units[book.unitIx.getValue("Miner")].hp, h, 0f); assertEquals(3052f, d.hp[3], 0f)
        run(d, 4f); assertTrue(d.hp[3] < 3052f)
    }

    @Test fun cursedTroopTurnsIntoHog() {
        val d = fresh(); d.cast(0, c("mother_witch"), 9.5f, 22f); d.cast(1, c("skeletons"), 9.5f, 17.5f); var hogs = 0; repeat(80) { d.step(); hogs = maxOf(hogs, of(d, 0, "VoodooHog").size) }; assertTrue(hogs > 0)
    }

    @Test fun brokenCartBecomesCannon() {
        val d = fresh(); d.cast(0, c("cannon_cart"), 9.5f, 22f); run(d, 1.5f); d.hurt(of(d, 0, "MovingCannon").single(), 1000f); assertEquals(1, of(d, 0, "BrokenCannon").size); run(d, 20f); assertEquals(0, of(d, 0, "BrokenCannon").size)
    }

    private object Quiet : SmashNet { override fun run(obs: IntArray, open: ByteArray) = FloatArray(2311) }
    @Test fun modelInputMatchesTheEngineItLearnedIn() {
        val m = Smash(book, Quiet, asset("live/smash_names.txt")); val d = fresh(); d.time = 60f; val log = book.cardIx.getValue("log"); val hog = book.cardIx.getValue("hog")
        m.view(d, 0, 5f, 5f, listOf(Shown(hog, 50f, 3.5f, 14.5f), Shown(log, 55f, 3.5f, 14.5f))); val a = m.obs.clone()
        assertEquals(1201, a[0]); assertEquals(240, a[54]); assertEquals(60000, a[55]); assertEquals(0, a[103]); assertEquals(0, a[109]); for (i in 200..207) assertEquals(-1, a[i])
        assertEquals("бревно катится с места", 4, a[116 + 6]); assertEquals(100, a[116 + 3]); assertEquals(1, a[125 + 6])
        // Карты в руке меняются, а список колоды — нет.
        d.elixir[0] = 10f; assertTrue(d.play(0, 1, 9.5f, 22.5f)); run(d, 3f); m.view(d, 0, 5f, 5f, emptyList()); for (i in 20..27) assertEquals(a[i], m.obs[i]); assertFalse(a[8] == m.obs[8])
        // Таймер атаки растёт всю драку, а не сбрасывается с каждым ударом.
        val e = fresh(); e.cast(0, c("knight"), 3.5f, 18f); e.cast(1, c("giant"), 3.5f, 14f); run(e, 6f); m.reset(); m.view(e, 0, 5f, 5f, emptyList()); val k = (0 until m.obs[48]).map { Smash.HEAD + it * Smash.ROW }.first { m.obs[it + 1] == 1 && m.obs[it + 2] == 0 }; assertEquals(2, m.obs[k + 9]); assertTrue("${m.obs[k + 18]}", m.obs[k + 18] > 1300)
    }
}
