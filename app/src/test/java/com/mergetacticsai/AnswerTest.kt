package com.mergetacticsai

import com.mergetacticsai.duel.*
import com.mergetacticsai.live.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** 0.54.0: чем отвечать на Бочку с гоблинами. Числа для сравнения — у точного судьи (crsim), башня 3052: без ответа 875, дух 625, скелеты 375, Бревно вовремя 0. */
class AnswerTest {
    private fun asset(n: String) = listOf("src/main/assets/$n", "app/src/main/assets/$n").map { File(it) }.first { it.exists() }
    private val book = CardBook(asset("duel/cards.txt").readText() + "\n" + asset("live/cards_extra.txt").readText()); private fun id(k: String) = book.cardIx.getValue(k)
    private val foe = "goblin_barrel princess goblin_gang knight inferno_tower ice_spirit rocket log".split(' ').map { id(it) }.toIntArray()
    private fun deck(hand: String) = (hand.split(' ') + "hog musketeer ice_golem ice_spirit skeletons knight fireball log".split(' ').filter { it !in hand.split(' ') }).map { id(it) }.toIntArray()
    /** Бочка летит в левую башню, до падения [left] секунд. */
    private fun sky(hand: String, left: Float, el: Float = 6f): Duel { val d = Duel(book); d.start(deck(hand), foe, 5L); d.time = 60f; d.cast(1, book.cards[id("goblin_barrel")], 3.5f, 25.5f); var k = 0; val ai = Ai(book); while (ai.falling(d, 0).first().left > left && k++ < 60) d.step(); d.elixir[0] = el; d.elixir[1] = 4f; return d }
    /** Сколько башня теряет, если через [at] секунд после броска сыграть карту. */
    private fun loss(card: String?, y: Float, at: Float): Float { val d = Duel(book); d.start(deck("log"), foe, 5L); val h = d.hp[0]; d.cast(1, book.cards[id("goblin_barrel")], 3.5f, 25.5f); var t = 0f; var done = card == null
        while (t < 9f) { if (!done && t >= at - .01f) { d.cast(0, book.cards[id(card!!)], 3.5f, y); done = true }; d.elixir[0] = 0f; d.elixir[1] = 0f; d.step(); t += Duel.DT }; return h - d.hp[0] }

    @Test fun `дух Бочку не останавливает, а Бревно вовремя - останавливает`() { assertEquals(875f, loss(null, 0f, 0f), 1f); assertTrue("дух ${loss("ice_spirit", 27.5f, 1.5f)}", loss("ice_spirit", 27.5f, 1.5f) >= 500f); assertTrue("скелеты ${loss("skeletons", 27.5f, 1.5f)}", loss("skeletons", 27.5f, 1.5f) in 250f..625f)
        for (at in listOf(2.5f, 3f)) assertEquals("Бревно на $at", 0f, loss("log", 27.5f, at), 1f); assertTrue("слишком рано", loss("log", 27.5f, 1.2f) > 800f) }

    private val lv = Ai.Level(5.5f, 0, 4, 0f, .7f)
    // Бой 31.12 в 10:01, пятая секунда: в руке были дух, Мушкетёр, Бревно и Рыцарь, бот отдал духа.
    @Test fun `пока Бочка далеко, бот бережёт Бревно и ждёт`() { val d = sky("ice_spirit musketeer log knight", 1.9f); val p = Ai(book).plays(d, 0, lv, null).first(); assertEquals("log", book.cards[d.deck[0][p.slot]].key); assertTrue("через ${p.after}", p.after > .3f); assertEquals(3.5f, p.x, 1f); assertTrue("${p.y}", p.y in 26f..29f) }
    @Test fun `Бочка вот-вот упадёт - Бревно сейчас`() { val d = sky("ice_spirit musketeer log knight", .3f); val p = Ai(book).plays(d, 0, lv, null).filter { it.after == 0f }.first(); assertEquals("log", book.cards[d.deck[0][p.slot]].key); d.play(0, p.slot, p.x, p.y); val h = d.hp[0]; repeat(80) { d.elixir[1] = 0f; d.step() }; assertTrue("потеряли ${h - d.hp[0]}", h - d.hp[0] < 150f) }
    @Test fun `без Бревна отвечает войском, а не ждёт`() { val d = sky("ice_spirit musketeer hog skeletons", 1.2f); val p = Ai(book).plays(d, 0, lv, null).first(); assertEquals(0f, p.after, 0f); assertTrue(book.cards[d.deck[0][p.slot]].key, p.v > 0f) }
    @Test fun `на чистом небе ничего не меняется`() { val d = Duel(book); d.start(deck("log"), foe, 5L); assertTrue(Ai(book).falling(d, 0).isEmpty()); assertTrue(Ai(book).plays(d, 0, lv, null).none { it.after > 0f }) }

    // ── Время своей карты ──
    private fun brain() = Brain(book, null, deck("hog"), null, Ai.Level(5.5f, 2, 1, 0f, .3f), 3, null)
    private fun spot(x: Float, y: Float, unit: String) = Spot(0, x, y, .85f, FloatArray(Names.N) { -6f }.also { it[Names.UNITS.indexOf(unit)] = 3f }, 0, false, -1f)
    private fun see(b: Brain, t: Float, s: List<Spot>, d: List<Dial> = emptyList()) = b.see(Reading(s, 60f + t, 5, IntArray(6) { -1 }, BooleanArray(6) { true }, IntArray(4) { b.mine[it] }, b.mine[4], dials = d), t)
    /** Мушкетёр поставлен по кадру в 0 с, тень видна с 0,5 с, часики идут с 1,5 до 2,5 с. */
    private fun shadow(till: Float, step: Float = .25f): Brain { val b = brain(); see(b, 0f, emptyList()); b.played(Order(0, book.cards[id("musketeer")], 9.5f, 22.5f, 0f), 1.55f); var t = step
        while (t <= till + .01f) { see(b, t, if (t >= .5f) listOf(spot(9.5f, 22.5f, "musketeer")) else emptyList(), if (t in 1.5f..2.45f) listOf(Dial(0, 9.5f, 22.5f + Brain.PUT_Y, t - 1.5f)) else emptyList()); b.world(b.mine.copyOf(4), b.mine[4]); t += step }; return b }
    private fun mine(b: Brain) = b.world(b.mine.copyOf(4), b.mine[4]).let { d -> (6 until d.n).filter { d.side[it] == 0 && d.hp[it] > 0f }.map { d.u(it).name to d.deploy[it] } }
    @Test fun `тень карты - ещё не войско`() { assertEquals(emptyList<Any>(), mine(shadow(1.25f))) }
    @Test fun `карта на поле одна, и высаживается она по часикам`() { val l = mine(shadow(2f)); assertEquals(l.toString(), 1, l.size); assertEquals(l.toString(), .5f, l[0].second, .16f); val z = mine(shadow(3f)); assertEquals(z.toString(), 1, z.size); assertEquals(0f, z[0].second, .01f) }
    @Test fun `задержка считается от кадра до часиков`() { val b = shadow(1.25f); assertEquals(-1f, b.landed, 0f); assertEquals(1.5f, shadow(1.75f).landed, .05f) }

    // ── Бочка и карта в пути ──
    private fun rush(barrel: Boolean): String { val b = brain(); b.calm = true; see(b, 0f, emptyList()); b.played(Order(0, book.cards[id("ice_golem")], 9.5f, 31.5f, 0f), 1.55f); var t = .2f; while (t < 1.1f) { val k = (t + .3f) * .37f; val air = if (barrel) listOf(Bolt(id("goblin_barrel"), 9f - 5.5f * k, 3f + 22.5f * k)) else emptyList()
        b.see(Reading(emptyList(), 60f + t, 6, IntArray(6) { -1 }, BooleanArray(6) { true }, IntArray(4) { b.mine[it] }, b.mine[4], air = air), t); t += .2f }; b.decide(Reading(emptyList(), 61f, 6, IntArray(6) { -1 }, BooleanArray(6) { true }, IntArray(4) { b.mine[it] }, b.mine[4]), 1.55f); return b.why }
    @Test fun `летящая Бочка не ждёт, пока ляжет прошлая карта`() { assertEquals("карта в пути", rush(false)); assertNotEquals("карта в пути", rush(true)) }

    // ── Долгий взгляд исправляет первое имя ──
    private val kinds = IntArray(book.cards.size + 1) { if (it < book.cards.size) it else Brain.BOMB }
    /** Под часиками сеть не уверена: Тёмный принц чуть вероятнее Мини П.Е.К.К.А. Потом глаза [n] раз видят [unit]. */
    private fun doubt(unit: String, n: Int, first: Float = -2.1f): Brain { val b = brain(); var t = 0f; val at = 3f; while (t < at + 2f + n * .25f) { val on = t >= at + .1f; val s = if (on) listOf(Spot(1, 14.5f, 9f + max0(t - at - 1f) * 1.2f, .85f, FloatArray(Names.N) { -6f }.also { it[Names.UNITS.indexOf(if (t < at + 2f) "dark_prince" else unit)] = 1.5f }, 1, false, 1f)) else emptyList()
        val d = if (t in at..(at + 1.2f)) listOf(Dial(1, 14.5f, 9f + Brain.PUT_Y, minOf(1f, t - at))) else emptyList(); b.see(Reading(s, 60f + t, 5, IntArray(6) { -1 }, BooleanArray(6) { true }, IntArray(4) { b.mine[it] }, b.mine[4], dials = d), t)
        for (p in b.asks()) b.vote(p, FloatArray(book.cards.size + 1) { -8f }.also { it[id("dark_prince")] = first; it[id("mini_pekka")] = -4f + 2f * (-2.1f - first) }, kinds); t += .25f }; return b }
    private fun max0(v: Float) = if (v > 0f) v else 0f
    private fun cards(b: Brain) = b.puts.filter { it.real }.map { if (it.card < 0) "?" else book.cards[it.card].key }
    // Бой 31.12 в 12:18: Мини П.Е.К.К.А. весь бой числилась Тёмным принцем, хотя глаза десятки кадров подряд звали её верно.
    @Test fun `долгий уверенный взгляд сильнее первого неуверенного`() { assertEquals(listOf("dark_prince"), cards(doubt("dark_prince", 2))); val b = doubt("minipekka", 30); assertEquals(b.log.toString(), listOf("mini_pekka"), cards(b)); assertFalse(b.memory.seen.contains(id("dark_prince"))) }
    @Test fun `если сеть под часиками уверена, взгляд её не сбивает`() = assertEquals(listOf("dark_prince"), cards(doubt("minipekka", 30, -.2f)))

    // ── Имена ──
    @Test fun `одну карту дважды за секунду не сыграть`() { val n = book.cards.size; fun say(vararg q: Pair<String, Float>) = FloatArray(n + 1) { -13f }.also { for ((k, v) in q) it[id(k)] = v }
        val l = listOf(say("goblin_gang" to -.2f), say("goblin_gang" to -1.6f, "spear_goblins" to -4.6f, "ice_spirit" to -3.7f), say("knight" to -1f)); val r = Guess.run(l, floatArrayOf(10.9f, 11.4f, 30f), FloatArray(0), FloatArray(n), 8, -9f).map { if (it < 0) "?" else book.cards[it].key }; assertEquals("goblin_gang", r[0]); assertNotEquals("goblin_gang", r[1]); assertEquals("ice_spirit", r[1]) }
}
