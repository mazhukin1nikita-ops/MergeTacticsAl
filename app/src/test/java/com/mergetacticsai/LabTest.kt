package com.mergetacticsai

import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.Duel
import com.mergetacticsai.duel.Host
import com.mergetacticsai.duel.Net
import com.mergetacticsai.duel.Weights
import com.mergetacticsai.lab.Bank
import com.mergetacticsai.lab.Bout
import com.mergetacticsai.lab.Box
import com.mergetacticsai.lab.Evolution
import com.mergetacticsai.lab.Fighter
import com.mergetacticsai.lab.LabHost
import com.mergetacticsai.lab.Plan
import com.mergetacticsai.lab.RandomPlayer
import com.mergetacticsai.lab.RulePlayer
import com.mergetacticsai.lab.Series
import com.mergetacticsai.lab.Trainer
import com.mergetacticsai.lab.Version
import com.mergetacticsai.lab.Versions
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Collections
import java.util.Random

class LabTest {
    private fun asset(n: String) = listOf("src/main/assets/$n", "app/src/main/assets/$n").map { File(it) }.first { it.exists() }.readText()
    private val cards = asset("duel/cards.txt"); private val net = asset("duel/net.txt"); private val book = CardBook(cards)
    private class Mem : Box { val m = HashMap<String, String>(); override fun load(name: String) = m[name]; override fun save(name: String, text: String) { m[name] = text }; override fun drop(name: String) { m.remove(name) } }
    private val rules = Fighter("rules", "Правила") { RulePlayer(book, it) }; private val random = Fighter("random", "Случайный") { RandomPlayer(book, it) }
    private fun deck(n: String) = Host.DECKS.getValue(n).split(' ').map { book.cardIx.getValue(it) }.toIntArray()
    private fun version(id: Int, w: FloatArray = Weights.DEFAULT.clone(), n: String? = net, h: Float = 2f) = Version(id, "Версия $id", 0, 5, w, n, h, 0, 1.2f, "проверка")
    /** Урон по левой башне: время и сколько снято. */
    private fun hits(card: String): List<Pair<Float, Int>> { val c = book.cardIx.getValue(card); val d = Duel(book); d.start(intArrayOf(c) + (0 until 8).filter { it != c }.take(7), deck("Хог 2.6"), 1); d.elixir[0] = 10f; assertTrue(d.play(0, 0, 3.5f, 18.5f))
        val o = ArrayList<Pair<Float, Int>>(); var h = d.hp[3]; while (d.time < 14f) { d.step(); if (d.hp[3] < h - .5f) o += d.time to (h - d.hp[3]).toInt(); h = d.hp[3] }; return o }

    // ── Точность симулятора: числа из RoyaleSim (tools/lab/line.rs) ──
    @Test fun megaKnightLeapsOnceThenPunches() { val h = hits("mega_knight"); assertEquals(537, h[0].second); assertEquals(7.75f, h[0].first, .6f); for (i in 1..3) { assertEquals(268, h[i].second); assertEquals(1.7f, h[i].first - h[i - 1].first, .15f) } }
    @Test fun banditDashesOnce() { val h = hits("bandit"); assertEquals(389, h[0].second); assertEquals(5.1f, h[0].first, .4f); assertTrue(h.drop(1).all { it.second == 194 }) }
    @Test fun executionerWaitsForHisAxe() { val h = hits("executioner"); assertEquals(6.85f, h[0].first, .4f); assertEquals(2.45f, h[2].first - h[0].first, .15f) }
    @Test fun knightWalksAtGameSpeed() { val d = Duel(book); val c = book.cardIx.getValue("knight"); d.start(intArrayOf(c) + (0 until 8).filter { it != c }.take(7), deck("Хог 2.6"), 1); d.elixir[0] = 10f; d.play(0, 0, 3.5f, 30.5f); repeat(15) { d.step() }; val y = d.y[6]; repeat(20) { d.step() }; assertEquals(1.2f, (y - d.y[6]) / 2f, .03f) }

    /** Войска уязвимы, пока появляются: башня стреляет по гоблинам из бочки сразу. Урон — как в RoyaleSim. */
    @Test fun towerShootsAtTroopsWhileTheyDeploy() { val d = Duel(book); val c = book.cardIx.getValue("goblin_barrel"); d.start(intArrayOf(c) + (0 until 8).filter { it != c }.take(7), deck("Хог 2.6"), 1); d.elixir[0] = 10f; assertTrue(d.play(0, 0, 3.5f, 6.5f)); val h = d.hp[3]; while (d.time < 12f) d.step(); assertEquals(875f, h - d.hp[3], 1f) }

    // ── Бои ──
    @Test fun replayIsExact() { val b = Bout(book); for (s in 1L..12L) { val a = deck("Мегарыцарь"); val c = deck("Кладбище"); val mix = s % 2 == 0L; val r = b.run(s, a, c, RulePlayer(book, s), RandomPlayer(book, s + 9), mix); assertTrue(r.acts.size > 10); var n = 0; val q = b.replay(s, a, c, r.acts, mix) { n++ }
        assertEquals(r.hash, q.hash); assertEquals(r.winner, q.winner); assertEquals(r.damage[0], q.damage[0], 0f); assertEquals(r.killed[1], q.killed[1], 1e-3f); assertTrue(n > 300) } }
    @Test fun replayOfThinkingPlayersIsExact() { val e = Evolution(book, Versions(Mem(), net)); val f = e.fighter(version(1)); val r = Series(book, f, rules, 2, 40, keep = 4).run(); assertEquals(4, r.tapes.size); for (t in r.tapes) assertEquals(t.result.hash, Bout(book).replay(t.seed, t.decks[0], t.decks[1], t.result.acts, t.mix).hash) }
    @Test fun changedRecordIsNoticed() { val b = Bout(book); val a = deck("Голем"); val r = b.run(3, a, a, RulePlayer(book, 1), RulePlayer(book, 2)); assertTrue(b.replay(3, a, a, r.acts.dropLast(1)).hash != r.hash); assertTrue(b.replay(4, a, a, r.acts).hash != r.hash) }
    @Test fun resultDoesNotDependOnThreads() { val a = Series(book, rules, random, 15, 100, threads = 1).run(); val b = Series(book, rules, random, 15, 100, threads = 3).run(); assertEquals(a.score, b.score, 0f); assertEquals(a.damage[0], b.damage[0], 0f); assertEquals(a.tapes.map { it.result.hash }, b.tapes.map { it.result.hash }) }
    @Test fun equalPlayersGetExactlyHalf() { val r = Series(book, rules, rules, 15, 7).run(); assertEquals(50f, r.score, 0f); assertFalse(r.better); assertFalse(r.worse); assertEquals(r.crowns[0], r.crowns[1], 0f) }
    @Test fun rulesBeatRandom() { val r = Series(book, rules, random, 25, 9).run(); assertTrue("очки ${r.score} ±${r.error}", r.better); assertEquals(50, r.games); assertEquals(50, r.win + r.draw + r.loss); assertTrue(r.byDeck.values.sumOf { it[1].toInt() } == 50) }
    @Test fun decksAreSpreadEvenly() { val r = Series(book, random, random, 180, 1_000_000).run(); assertEquals(12, r.byDeck.size); assertTrue(r.byDeck.toString(), r.byDeck.values.all { it[1] in 10f..55f }) }
    @Test fun wildSeriesChangesCardsButReplaysExactly() { val r = Series(book, rules, random, 10, 60, wild = true, keep = 20).run(); assertTrue(r.tapes.any { t -> Host.DECKS.values.none { it.split(' ').toSet() == t.decks[0].map { c -> book.cards[c].key }.toSet() } }); assertTrue(r.tapes.all { t -> t.decks.all { it.toSet().size == 8 } }); for (t in r.tapes) assertEquals(t.result.hash, Bout(book).replay(t.seed, t.decks[0], t.decks[1], t.result.acts, t.mix).hash) }
    @Test fun stoppedSeriesCountsOnlyFullPairs() { val s = Series(book, rules, random, 5000, 1); Thread { Thread.sleep(300); s.cancel() }.start(); val r = s.run(); assertTrue(r.games in 2..9998); assertEquals(0, r.games % 2) }

    // ── Версии ──
    @Test fun versionSurvivesExport() { val v = version(3).also { it.score = 61.5f; it.error = 2f; it.bouts = 300 }; val q = Version.parse(v.json().toString()); assertEquals("Версия 3", q.name); assertTrue(v.weights.contentEquals(q.weights)); assertEquals(net, q.net); assertEquals(61.5f, q.score, 0f); assertEquals(2f, q.horizon, 0f); assertEquals(1.2f, q.every, 1e-6f) }
    @Test fun brokenModelsAreRefused() { fun bad(t: String) = runCatching { Version.parse(t) }.exceptionOrNull().also { assertNotNull(it) }!!.message!!
        assertTrue("не файл" in bad("привет")); assertTrue("не файл" in bad("{}")); val o = JSONObject(version(3).json().toString()); assertTrue("Весов" in bad(JSONObject(o.toString()).put("weights", org.json.JSONArray(listOf(1, 2))).toString()))
        assertTrue("Сеть не подходит" in bad(JSONObject(o.toString()).put("net", "2 10 1 5").toString())); assertTrue("контрольная" in bad(JSONObject(o.toString()).put("weights", JSONObject(version(1, Weights.DEFAULT.clone().also { it[0] = 9f }).json().toString()).getJSONArray("weights")).toString())); assertTrue("новой" in bad(JSONObject(o.toString()).put("v", 2).toString())) }
    @Test fun rollbackReturnsPreviousVersions() { val m = Mem(); val s = Versions(m, net); assertFalse(s.rollback()); s.add(version(1)); s.add(version(2)); s.promote(1); s.promote(2); s.apply(2); val q = Versions(m, net); assertEquals(2, q.champion); assertEquals(2, q.applied); assertTrue(q.rollback()); assertEquals(1, q.champion); assertEquals(1, q.applied); assertTrue(q.rollback()); assertEquals(0, q.champion); assertFalse(q.rollback()); assertNotNull(q.get(2)) }
    @Test fun importNeverTouchesMain() { val s = Versions(Mem(), net); val v = s.import(version(9).json().toString()); assertEquals(0, s.champion); assertEquals(0, s.applied); assertEquals(1, v.id); assertEquals(-1f, v.score, 0f); assertTrue("загружена" in v.name) }
    @Test fun oldVersionsAreTrimmedButMainStays() { val m = Mem(); val s = Versions(m, net); s.add(version(1)); s.promote(1); for (i in 2..60) s.add(version(i)); assertTrue(s.list().size <= 40); assertNotNull(s.get(1)); assertNotNull(s.get(0)); assertNotNull(s.get(60)); assertNull(m.m["v5"]) }

    @Test fun modelIsReadFromCloudArchive() { val t = version(7).also { it.score = 55f; it.error = 2f; it.bouts = 1200 }.json().toString(); fun zip(vararg f: Pair<String, String>): ByteArray { val o = java.io.ByteArrayOutputStream(); java.util.zip.ZipOutputStream(o).use { z -> for ((n, x) in f) { z.putNextEntry(java.util.zip.ZipEntry(n)); z.write(x.toByteArray()); z.closeEntry() } }; return o.toByteArray() }
        assertEquals(t, LabHost.unpack(zip("report.md" to "отчёт", "lab-model-7.json" to t))); assertEquals(t, LabHost.unpack(t.toByteArray())); assertTrue("нет модели" in runCatching { LabHost.unpack(zip("report.md" to "отчёт")) }.exceptionOrNull()!!.message!!)
        val v = Versions(Mem(), net).import(t); assertEquals(55f, v.score, 0f); assertEquals(1200, v.bouts) }

    // ── Обучение ──
    @Test fun trainerSpeaksTheSameLanguageAsNet() { val d = Duel(book); d.start(deck("Голем"), deck("Хог 2.6"), 1); repeat(300) { d.step() }; val f = FloatArray(Net.N); Net.features(d, 0, f); assertEquals(Net(net).logit(d, 0), Trainer(net).logit(f), 1e-3f); assertEquals(Net(net).logit(d, 0), Net(Trainer(net).text()).logit(d, 0), 5e-3f) }
    @Test fun trainerLearnsFromBattles() { val r = Random(1); val b = Bank(6000); for (g in 0 until 7000) { val f = FloatArray(Net.N) { if (r.nextInt(4) == 0) r.nextFloat() else 0f }; b.add(f, if (f[3] + f[20] > f[8] + f[44]) 1f else 0f, g) }; assertEquals(6000, b.n); val t = Trainer(net); val e = t.fit(b, 6, .002f, 5); assertTrue("${e[0]} → ${e[1]}", e[1] < e[0] * .8f) }

    // ── Эволюция ──
    private val tiny = Plan(4, 2, 12, 2); private val broken = floatArrayOf(-15f, 1f, -10f, -9f, -.6f, 1f, -.25f, -5f, .45f, 0f)
    @Test fun worseVersionDoesNotPass() { val s = Versions(Mem(), net); val r = Evolution(book, s, tiny).judge(1, version(1, broken, null), 1000); assertFalse(r.taken); assertEquals("Слабее главной версии", r.why); assertEquals(0, s.champion); assertNull(r.check); assertNull(s.get(1)) }
    @Test fun betterVersionPassesTwiceAndCanBeRolledBack() { val s = Versions(Mem(), net); s.add(version(1, broken, null)); s.promote(1); val r = Evolution(book, s, tiny).judge(1, version(2, h = 3f), 2000); assertTrue(r.why, r.taken || r.why == "Хуже заводской версии"); assertTrue(r.gate!!.better); assertTrue(r.check!!.better); assertTrue(r.gate!!.base != r.check!!.base); if (r.taken) { assertEquals(2, s.champion); assertTrue(s.rollback()); assertEquals(1, s.champion) } }

    // ── Экран ──
    private fun host(m: Mem, busy: () -> Boolean = { false }): Pair<LabHost, MutableList<JSONObject>> { val o = Collections.synchronizedList(ArrayList<JSONObject>()); val h = LabHost(cards, net, m, 2, busy, { 1000L }); h.send = { o += JSONObject(it) }; return h to o }
    private fun MutableList<JSONObject>.wait(f: (JSONObject) -> Boolean): JSONObject { for (i in 0 until 600) { synchronized(this) { firstOrNull(f) }?.let { return it }; Thread.sleep(50) }; throw AssertionError("не дождались: " + synchronized(this) { map { it.optString("k") } }) }
    @Test fun hostPlaysSeriesKeepsItAndShowsReplay() { val m = Mem(); val (h, o) = host(m); h.receive("series|rules|random|20|1|"); val e = o.wait { it.getString("k") == "init" }; assertFalse(e.getBoolean("run")); val r = e.getJSONObject("report"); assertEquals(20, r.getInt("games")); assertEquals(10, e.getJSONArray("tapes").length()); assertEquals(20, e.getInt("total")); h.close()
        val (q, p) = host(m); q.receive("init"); assertEquals(20, p.wait { it.getString("k") == "init" }.getInt("total")); q.receive("show|3"); val c = p.wait { it.getString("k") == "clip" }; assertTrue(c.getBoolean("same")); assertTrue(c.getJSONArray("f").length() > 100); assertTrue(c.getJSONArray("acts").length() > 5); q.close() }
    @Test fun hostStopsWhenBotGoesToRealBattle() { var real = false; val (h, o) = host(Mem()) { real }; h.receive("series|rules|random|20000|0|"); Thread.sleep(400); real = true; val e = o.wait { it.getString("k") == "init" }; assertTrue(e.getString("note"), "настоящий бой" in e.getString("note")); o.clear(); h.receive("series|rules|random|20|0|"); assertTrue("подождёт" in o.wait { it.getString("k") == "say" }.getString("text")); h.close() }
    @Test fun hostExplainsBadFile() { val (h, o) = host(Mem()); h.import("что-то не то"); assertTrue("Не загрузилась" in o.wait { it.getString("k") == "say" }.getString("text")); h.close() }
}
