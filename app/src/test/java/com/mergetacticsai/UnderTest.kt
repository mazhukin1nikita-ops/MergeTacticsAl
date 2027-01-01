package com.mergetacticsai

import com.mergetacticsai.duel.*
import com.mergetacticsai.live.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Какая карта вышла под часиками: колода и круг карт исправляют ошибки сети. */
class UnderTest {
    private fun asset(n: String) = listOf("src/main/assets/$n", "app/src/main/assets/$n").map { File(it) }.first { it.exists() }
    private val book = CardBook(asset("duel/cards.txt").readText() + "\n" + asset("live/cards_extra.txt").readText())
    private fun id(k: String) = book.cardIx.getValue(k)
    private val n = book.cards.size
    /** Ответ сети: сколько весит каждая названная карта, остальные далеко позади. */
    private fun say(vararg q: Pair<String, Float>) = FloatArray(n + 1) { -13f }.also { for ((k, v) in q) it[id(k)] = v }
    private fun name(i: Int) = if (i < 0) "?" else book.cards[i].key
    private fun solve(l: List<FloatArray>, gap: Float = 6f) = Guess.run(l, FloatArray(l.size) { it * gap }, FloatArray(0), FloatArray(n), 8, -6f).map { name(it) }

    private val deck = "knight hog musketeer archers cannon skeletons ice_spirit bats".split(' ')
    @Test fun `ясные ответы остаются как есть`() { val l = (deck + deck).map { say(it to -1f) }; assertEquals(deck + deck, solve(l)) }
    // Огненную лучницу в бою 31.12 бот сначала назвал Лучницами: весь бой вместе показывает, что Лучниц в колоде нет.
    @Test fun `весь бой исправляет одну ошибку сети`() { val l = (deck + deck + deck).map { say(it to -1.5f) }.toMutableList(); l[9] = say("bandit" to -2f, "hog" to -3f); assertEquals("hog", solve(l)[9]) }
    @Test fun `девятой карты в колоде не бывает`() { val l = (deck + deck).map { say(it to -1f) } + say("golem" to -1.5f, "knight" to -4f); assertEquals("knight", solve(l).last()) }
    @Test fun `карта не возвращается сразу`() { val l = listOf("knight", "hog").map { say(it to -1f) } + say("hog" to -2f, "archers" to -3f) + deck.drop(4).map { say(it to -1f) }; assertEquals("archers", solve(l)[2]) }
    @Test fun `ничего похожего - не узнал`() { val l = deck.map { say(it to -1f) } + FloatArray(n + 1) { -12f }; assertEquals("?", solve(l).last()) }
    @Test fun `пустой бой`() = assertEquals(0, Guess.run(emptyList(), FloatArray(0), FloatArray(0), FloatArray(n), 8, -6f).size)
    @Test fun `считает быстро и к концу боя`() { val r = java.util.Random(3); val l = List(45) { FloatArray(n + 1) { -4f - 8f * r.nextFloat() } }; solve(l); val t = System.nanoTime(); repeat(5) { solve(l) }; assertTrue("${(System.nanoTime() - t) / 5e6} мс", System.nanoTime() - t < 5 * 60e6) }

    private fun brain() = Brain(book, null, "hog musketeer ice_golem ice_spirit skeletons knight fireball log".split(' ').map { id(it) }.toIntArray(), null, Ai.Level(5.5f, 2, 1, 0f, .3f), 3, null)
    private fun spot(x: Float, y: Float, unit: String) = Spot(1, x, y, .85f, FloatArray(Names.N) { -6f }.also { it[Names.UNITS.indexOf(unit)] = 3f }, 1, false, 1f)
    private class Out(val at: Float, val unit: String?, val x: Float, val y: Float, val card: String?, val sure: Float = -.3f, val clock: Boolean = true, val till: Float = 5f)
    private val kinds = IntArray(n + 1) { if (it < n) it else Brain.BOMB }
    /** Бой с частотой телефона: под каждыми часиками сеть отвечает картой [Out.card]. */
    private fun play(b: Brain, till: Float, l: List<Out>, field: Boolean = false) { var t = 0f; while (t < till) { val s = ArrayList<Spot>(); val d = ArrayList<Dial>()
        for (q in l) { if (q.unit != null && t in q.at..(q.at + q.till)) s += spot(q.x, q.y, q.unit); if (q.clock && t in q.at..(q.at + 1.4f)) d += Dial(1, q.x, q.y + Brain.PUT_Y, minOf(1f, t - q.at)) }
        b.see(Reading(s, 60f + t, 5, IntArray(6) { -1 }, BooleanArray(6) { true }, IntArray(4) { it }, 4, dials = d), t)
        for (p in b.asks()) { val q = l.filter { it.clock }.minByOrNull { kotlin.math.abs(it.at - p.at) + kotlin.math.abs(it.x - p.x) }!!; if (q.card != null) b.vote(p, FloatArray(n + 1) { -7f }.also { it[if (q.card == Under.NONE) n else id(q.card)] = q.sure }, kinds) }; if (field) b.world(IntArray(4) { it }, 4); t += .2f } }
    @Test fun `карта под часиками стоит в просчёте раньше, чем её увидят глаза`() { fun run(on: Boolean, till: Float, sure: Float = -.3f): Boolean { val b = brain(); b.EARLY = on; play(b, till, listOf(Out(4f, null, 9f, 2.5f, "royal_giant", sure))); val d = b.world(IntArray(4) { it }, 4); return (6 until d.n).any { d.side[it] == 1 && d.hp[it] > 0f && d.u(it).name == "RoyalGiant" } }
        assertTrue(run(true, 5.5f)); assertFalse("раньше просчёт ждал глаз", run(false, 5.5f)); assertFalse("неуверенной карте не верим", run(true, 5.5f, -6.5f)) }
    // Бой 01.01 18:21: Бревно закрыло карту, часики прочлись как Мегарыцарь, и бот девять секунд ждал танка, пока Колдун жёг башню.
    @Test fun `глаза долго видят Колдуна - Мегарыцаря с часиков на поле нет`() { fun run(on: Boolean): List<String> { val b = brain(); b.GLANCE = on; play(b, 8f, listOf(Out(4f, "wizard", 3.5f, 14.5f, "mega_knight", -1.6f))); val d = b.world(IntArray(4) { it }, 4); return (6 until d.n).filter { d.side[it] == 1 && d.hp[it] > 0f }.map { d.u(it).name } }
        assertEquals(listOf("Wizard"), run(true)); assertEquals("раньше имя с часиков было сильнее", listOf("MegaKnight"), run(false)) }
    @Test fun `войско вышло из-за башни короля - второй раз карту не списываем`() { fun run(on: Boolean): Int { val b = brain(); b.AGAIN = on; play(b, 9f, listOf(Out(4f, null, 8.5f, .6f, "wizard"), Out(6.8f, "valkyrie", 6.5f, 4f, null, clock = false))); return b.memory.order.size }
        assertEquals(1, run(true)); assertEquals("раньше списывали две", 2, run(false)) }
    @Test fun `надпись закрыла войско на секунду - бот его помнит`() { fun run(keep: Float): Boolean { val b = brain(); b.HIDDEN = keep; play(b, 7.4f, listOf(Out(4f, "wizard", 3.5f, 20f, "wizard", till = 2f)), true); val d = b.world(IntArray(4) { it }, 4); return (6 until d.n).any { d.side[it] == 1 && d.hp[it] > 0f && d.u(it).name == "Wizard" } }
        assertTrue(run(2f)); assertFalse(run(.8f)) }
    private fun paid(b: Brain) = b.puts.filter { it.real }.map { name(it.card) }

    // Берсерка за 2 капли бот три раза за бой принял за Электроколдуна за 4.
    @Test fun `имя войска спорит с сетью - верим сети`() { val b = brain(); play(b, 14f, listOf(Out(3f, "electro_wizard", 4f, 14f, "berserker"), Out(8f, "giant", 14f, 8f, "giant"))); assertEquals(b.log.toString(), listOf("berserker", "giant"), paid(b)); assertFalse(b.log.toString(), b.memory.seen.contains(id("electro_wizard"))) }
    @Test fun `карта посчитана один раз`() { val b = brain(); play(b, 14f, listOf(Out(3f, "skeleton", 4f, 14f, "skeletons"), Out(8f, "giant", 14f, 8f, "giant"))); assertEquals(b.log.toString(), 2, b.log.count { it.startsWith("соперник:") }) }
    @Test fun `войско зовётся именем своей карты`() { val b = brain(); play(b, 7f, listOf(Out(3f, "electro_wizard", 4f, 14f, "berserker"))); assertTrue(b.tracks.list.filter { it.side == 1 }.joinToString { Names.UNITS[it.unit] }, b.tracks.list.any { it.side == 1 && Names.UNITS[it.unit] == "berserker" }) }
    @Test fun `бомба от скелета - не карта`() { val b = brain(); play(b, 12f, listOf(Out(3f, "giant", 4f, 14f, "giant"), Out(7f, null, 14f, 12f, Under.NONE))); assertEquals(b.log.toString(), listOf("giant"), paid(b)) }
    @Test fun `без сети всё по-старому`() { val b = brain(); play(b, 14f, listOf(Out(3f, "giant", 4f, 14f, null), Out(8f, "prince", 14f, 8f, null))); assertEquals(b.log.toString(), listOf("giant", "prince"), paid(b)) }
    @Test fun `вырезка вокруг часиков`() { val f = Frame(540, 1200, IntArray(540 * 1200) { if (it % 540 in 268..272) -1 else 0 }); val g = Geo.guess(540, 1200); val p = Brain.Put((270f - g.ax) / g.tw, 16f, 0f, .5f); val b = Under.cut(f, g, listOf(p)); assertEquals(Under.S * Under.S * 3, b.size); fun lit(x: Int): Int { return b[(60 * Under.S + x) * 3].toInt() and 255 }
        assertTrue(lit(56) > 150); assertEquals(0, lit(30)) }
    @Test fun `все карты из ответа сети есть в приложении`() { val f = listOf("src/main/assets/live/drop.txt", "app/src/main/assets/live/drop.txt").map { File(it) }.firstOrNull { it.exists() } ?: return; val l = f.readText().trim().split(' '); assertTrue(l.size > 80); assertEquals(emptyList<String>(), l.filter { it != Under.NONE && it !in book.cardIx }) }
}
