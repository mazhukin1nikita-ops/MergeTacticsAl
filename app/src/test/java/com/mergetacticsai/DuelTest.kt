package com.mergetacticsai

import com.mergetacticsai.duel.Ai
import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.Coach
import com.mergetacticsai.duel.Duel
import com.mergetacticsai.duel.Host
import com.mergetacticsai.duel.Memory
import com.mergetacticsai.duel.Moment
import com.mergetacticsai.duel.Net
import com.mergetacticsai.duel.Playout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Режим 1 на 1: карты, симулятор, соперник, тренер и связь с экраном. */
class DuelTest {
    companion object {
        private fun asset(n: String) = listOf("src/main/assets/duel/$n", "app/src/main/assets/duel/$n").map { File(it) }.first { it.exists() }.readText()
        private val text = asset("cards.txt"); private val netText = asset("net.txt"); private val book = CardBook(text)
    }
    private fun c(k: String) = book.cards[book.cardIx.getValue(k)]
    private fun deck(s: String) = s.split(" ").map { book.cardIx.getValue(it) }.toIntArray()
    private val hog = deck("hog musketeer ice_golem ice_spirit skeletons cannon fireball log")
    private fun fresh() = Duel(book).also { it.start(hog, hog, 1) }
    private fun run(d: Duel, s: Float) { var k = (s * 10).toInt(); while (k-- > 0) d.step() }

    @Test fun cardsAreRead() {
        assertEquals(100, book.cards.size); assertEquals(1766f, book.units[book.unitIx.getValue("Knight")].hp, 0f); assertEquals(1697f, book.units[book.unitIx.getValue("HogRider")].hp, 0f)
        assertEquals(100, book.cards.map { it.name }.toSet().size); assertTrue(book.cards.all { it.cost in 1..9 })
        for (l in Host.DECKS.values) assertEquals(l, 8, deck(l).toSet().size)
    }

    @Test fun hogHitsHardAloneAndCannonStopsIt() {
        val a = fresh(); a.cast(1, c("hog"), 3.5f, 14.5f); run(a, 16f); assertTrue("${a.hp[0]}", 3052f - a.hp[0] in 900f..2300f)
        val b = fresh(); b.cast(1, c("hog"), 3.5f, 14.5f); run(b, 1f); b.cast(0, c("cannon"), 8.5f, 20.5f); run(b, 15f); assertTrue(3052f - b.hp[0] < 330f)
    }

    @Test fun spellsHurtTowersLess() {
        val d = fresh(); d.cast(1, c("rocket"), 3.5f, 25.5f); run(d, 8f); assertEquals(341f, 3052f - d.hp[0], 3f)
        val e = fresh(); e.cast(1, c("minions"), 3.5f, 14.5f); run(e, 1.5f); e.cast(0, c("arrows"), 3.5f, 18f); run(e, 3f); assertEquals(6, e.n)
    }

    @Test fun groundTroopsCrossByBridge() {
        val d = fresh(); d.cast(0, c("knight"), 9f, 19f)
        repeat(150) { d.step(); for (i in 6 until d.n) if (d.y[i] > 15.1f && d.y[i] < 16.9f) assertTrue("x=${d.x[i]}", Math.abs(d.x[i] - 3.5f) < 1.6f || Math.abs(d.x[i] - 14.5f) < 1.6f) }
    }

    @Test fun copyPlaysTheSame() {
        val d = fresh(); d.cast(0, c("giant"), 3.5f, 18f); d.cast(1, c("skeleton_army"), 4f, 12f); d.cast(1, c("witch"), 4f, 8f); run(d, 4f)
        val e = Duel(book).copyFrom(d); run(d, 9f); run(e, 9f)
        assertEquals(d.n, e.n); for (i in 0 until d.n) { assertEquals(d.hp[i], e.hp[i], 0f); assertEquals(d.x[i], e.x[i], 0f) }
    }

    @Test fun placementRules() {
        val d = fresh()
        assertFalse(d.canPlace(0, c("knight"), 3.5f, 12.5f)); assertTrue(d.canPlace(0, c("knight"), 3.5f, 17.5f)); assertFalse(d.canPlace(0, c("cannon"), 3.5f, 25.5f))
        assertTrue(d.canPlace(0, c("fireball"), 3.5f, 6.5f)); assertFalse(d.canPlace(0, c("log"), 3.5f, 10f)); assertTrue(d.canPlace(0, c("miner"), 5.5f, 5.5f))
        d.hp[3] = 0f; assertTrue(d.canPlace(0, c("knight"), 3.5f, 12.5f)); assertFalse(d.canPlace(0, c("knight"), 14.5f, 12.5f))
    }

    @Test fun elixirRunsAndCardsRotate() {
        val d = fresh(); run(d, 2.8f); assertEquals(7f, d.elixir[0], .1f); val first = d.deck[0][0]; assertTrue(d.play(0, 0, 3.5f, 18.5f)); assertEquals(first, d.deck[0][7]); assertEquals(3f, d.elixir[0], .1f); d.elixir[0] = 2f; assertFalse(d.play(0, 1, 3.5f, 18.5f))
    }

    @Test fun netIsFairToBothSides() {
        val net = Net(netText); val d = fresh(); assertEquals(0f, net.logit(d, 0), .25f)
        d.hp[3] = 800f; assertTrue(net.logit(d, 0) > .3f); assertTrue(net.logit(d, 1) < -.3f)
    }

    @Test fun aiDefendsAgainstHog() {
        var saved = 0f
        for (q in 0 until 4) {
            val d = fresh(); d.elixir[0] = 7f; d.elixir[1] = 1f; d.cast(1, c("hog"), if (q % 2 == 0) 3.5f else 14.5f, 14.5f); run(d, .6f)
            val idle = Duel(book).copyFrom(d); run(idle, 15f); val ai = Ai(book, seed = q + 1L, net = Net(netText))
            repeat(150) { if (it % 4 == 0) ai.decide(d, 0, Ai.Level(5f, 0, 1, 0f, .4f), null)?.let { p -> d.play(0, p.slot, p.x, p.y) }; d.step() }
            saved += (d.hp[0] + d.hp[1]) - (idle.hp[0] + idle.hp[1])
        }
        assertTrue("спасено $saved", saved / 4 > 700f)
    }

    @Test fun coachNamesABetterMove() {
        val d = fresh(); d.elixir[0] = 7f; d.elixir[1] = 2f; d.cast(1, c("hog"), 3.5f, 14.5f); d.cast(1, c("musketeer"), 4.5f, 11.5f); run(d, .8f)
        val po = Playout(book, { Ai(book, seed = it, net = Net(netText)) }, 2); val coach = Coach(book, Ai(book, seed = 1, net = Net(netText)), po)
        // Огненный шар в пустой угол, пока Кабан бежит к башне.
        val slot = (0..3).firstOrNull { book.cards[d.deck[0][it]].key == "fireball" } ?: run { val t = d.deck[0][0]; val k = (0..7).first { q -> book.cards[d.deck[0][q]].key == "fireball" }; d.deck[0][0] = d.deck[0][k]; d.deck[0][k] = t; 0 }
        val m = Moment(d, slot, 16f, 30f, IntArray(0)); val v = coach.judge(m); assertTrue("потеря ${v.loss}", v.sure && v.loss > 1f)
        val e = coach.explain(m, v); assertTrue(e.why.isNotBlank() && e.better.isNotBlank()); po.close()
    }

    @Test fun playoutsRepeat() {
        val d = fresh(); val po = Playout(book, { Ai(book, seed = it, net = Net(netText)) }, 1); val h = po.run(d, null, 7).hp.copyOf(6); assertTrue(h.contentEquals(po.run(d, null, 7).hp.copyOf(6))); po.close()
    }

    @Test fun memoryKnowsWhatLeftTheHand() {
        val m = Memory(book); for (i in 0..5) m.played(i); assertEquals(listOf(0, 1), m.hand().toList())
    }

    @Test fun hostPlaysAGameAndReviewsIt() {
        val box = LinkedBlockingQueue<String>(); val mem = HashMap<String, String>()
        val h = Host(text, netText, { mem[it] ?: "" }, { k, v -> mem[k] = v }, { box.add(it) }, { 12345L })
        fun wait(k: String, s: Long): String { val end = System.currentTimeMillis() + s * 1000; while (System.currentTimeMillis() < end) { val l = box.poll(200, TimeUnit.MILLISECONDS) ?: continue; assertFalse(l, l.startsWith("{\"k\":\"error\"")); if (l.startsWith("{\"k\":\"$k\"")) return l }; throw AssertionError("нет ответа $k") }
        h.receive("init"); assertTrue(wait("init", 5).contains("Рыцарь"))
        h.receive("game|" + Host.DECKS.values.first() + "||easy"); wait("start", 5); h.receive("speed|4"); val f = wait("f", 5); assertFalse("эликсир соперника не показываем", f.contains("\"e\":[")); h.receive("play|0|3.5|19.5"); Thread.sleep(400)
        h.receive("surrender"); assertTrue(wait("end", 5).contains("\"win\":-1")); h.receive("review"); assertTrue(wait("review", 90).contains("\"acc\":")); assertTrue(mem.getValue("duel").contains("g_easy=1"))
        h.receive("drill|" + Host.DECKS.values.first()); wait("start", 60); h.receive("count|1"); assertTrue(wait("start", 5).contains("count")); h.close()
    }
}
