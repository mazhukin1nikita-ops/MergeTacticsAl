package com.mergetacticsai.lab

import com.mergetacticsai.duel.Ai
import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.CardDef
import com.mergetacticsai.duel.Duel
import com.mergetacticsai.duel.Memory
import com.mergetacticsai.duel.Net
import com.mergetacticsai.duel.Play
import com.mergetacticsai.duel.Weights
import java.util.Random
import kotlin.math.abs

/** Один ход боя: шаг симулятора, сторона, карта, точка. По таким записям бой повторяется целиком. */
class Act(@JvmField val tick: Int, @JvmField val side: Int, @JvmField val card: Int, @JvmField val x: Float, @JvmField val y: Float)

/** Кто играет. [act] видит поле таким, каким оно станет, когда карта ляжет. */
interface Player { val every: Float; fun act(d: Duel, s: Int, known: IntArray?): Play? }

/** Версия ИИ: веса, сеть и глубина просчёта. */
class VersionPlayer(book: CardBook, v: Version, net: Net?, seed: Long, private val lv: Ai.Level = v.level()) : Player {
    private val ai = Ai(book, Weights(v.weights.clone()), seed, net).also { it.pro = 3 }
    override val every = lv.every
    override fun act(d: Duel, s: Int, known: IntArray?) = ai.decide(d, s, lv, known)
}

/** Ставит что попало куда попало: ниже этого уровня опускаться нельзя. */
class RandomPlayer(private val book: CardBook, seed: Long) : Player {
    private val r = Random(seed); override val every = 1.2f
    override fun act(d: Duel, s: Int, known: IntArray?): Play? { if (r.nextInt(3) == 0) return null; val i = r.nextInt(4); if (!d.affordable(s, i)) return null
        repeat(12) { val x = r.nextInt(18) + .5f; val y = r.nextInt(32) + .5f; if (d.canPlace(s, book.cards[d.deck[s][i]], x, y)) return Play(i, x, y) }; return null }
}

/** Соперник по простым правилам, без просчёта: отвечает на угрозу, копит на атаку, бьёт заклинанием по толпе. */
class RulePlayer(private val book: CardBook, seed: Long) : Player {
    private val r = Random(seed); override val every = .8f
    override fun act(d: Duel, s: Int, known: IntArray?): Play? {
        fun my(i: Int) = if (s == 0) d.y[i] else Duel.H - d.y[i]
        fun put(i: Int, x: Float, y: Float): Play? { val yy = if (s == 0) y else Duel.H - y; return if (d.canPlace(s, book.cards[d.deck[s][i]], x, yy)) Play(i, x, yy) else null }
        val hand = (0..3).filter { d.affordable(s, it) }; if (hand.isEmpty()) return null
        fun card(i: Int) = book.cards[d.deck[s][i]]
        val foes = (6 until d.n).filter { d.side[it] != s && d.hp[it] > 0f }
        // Толпа из трёх и больше — заклинание.
        for (i in hand) { val c = card(i); if (!c.spell || c.type == "barrel" || c.type == "grave" || c.type == "log" || c.rage || c.r <= 0f) continue
            val t = foes.maxByOrNull { a -> foes.sumOf { b -> if (abs(d.x[a] - d.x[b]) + abs(d.y[a] - d.y[b]) < c.r) d.u(b).worth.toDouble() else 0.0 } } ?: continue
            if (foes.sumOf { b -> if (abs(d.x[t] - d.x[b]) + abs(d.y[t] - d.y[b]) < c.r) d.u(b).worth.toDouble() else 0.0 } >= c.cost) return Play(i, d.x[t], d.y[t]) }
        val troops = hand.filter { !card(it).spell && !card(it).anywhere }
        val near = foes.filter { my(it) > 14f }.maxByOrNull { my(it) }
        if (near != null) { val fly = d.u(near).fly
            val i = troops.filter { !fly || card(it).squads.any { q -> book.units[q.unit].air } }.minByOrNull { abs(card(it).cost - 4) } ?: return null
            val x = d.x[near]; val side = if (x < 9f) 1f else -1f; return put(i, (x + side * 2f).coerceIn(1.5f, 16.5f).toInt() + .5f, (my(near) + 4f).coerceIn(18.5f, 27.5f).toInt() + .5f) }
        if (d.elixir[s] < 8.5f) return null
        val i = hand.filter { !card(it).spell || card(it).type == "barrel" || card(it).type == "grave" }.maxByOrNull { card(it).cost + r.nextInt(3) } ?: return null
        val left = r.nextBoolean(); return if (card(i).anywhere) put(i, if (left) 3.5f else 14.5f, 6.5f) else put(i, if (left) 3.5f else 14.5f, if (card(i).kind == CardDef.Kind.BUILDING) 21.5f else 17.5f)
    }
}

/** Чем кончился бой; индекс 0 — нижняя сторона. [hash] — отпечаток: у точного повтора он тот же. */
class Result(@JvmField val winner: Int, @JvmField val time: Float, @JvmField val hash: Long) {
    val crowns = IntArray(2); /** Урон по башням соперника. */ val damage = FloatArray(2); /** Доля оставшегося здоровья своих башен. */ val left = FloatArray(2)
    val spent = FloatArray(2); val leaked = FloatArray(2); /** Сколько эликсира стоили погибшие войска соперника. */ val killed = FloatArray(2)
    val acts = ArrayList<Act>()
}

/** Где проводится бой: в нашем симуляторе или у судьи. [mix] — разные начальные условия, [see] получает поле раз в секунду. */
interface Ring : java.io.Closeable { fun run(seed: Long, a: IntArray, b: IntArray, pa: Player, pb: Player, mix: Boolean = false, see: ((Duel) -> Unit)? = null): Result; override fun close() {} }

/** Виртуальный бой: целиком определяется зерном, колодами и игроками. */
class Bout(private val book: CardBook) : Ring {
    companion object { /** От решения до карты на поле, как в настоящей игре. */ const val LAG = 1f; const val NEVER = Int.MAX_VALUE }
    private val d = Duel(book); private val v = Duel(book)

    private class Wait(val tick: Int, val card: Int, val x: Float, val y: Float)

    /** Начало боя. [mix] — разные условия: половина боёв начинается не с нуля, а с двойного или добавочного времени и с побитыми башнями. */
    private fun open(seed: Long, a: IntArray, b: IntArray, mix: Boolean) {
        d.start(a, b, seed); d.shuffle(0); d.shuffle(1); if (!mix) return
        val r = Random(seed * 6364136223846793005L + 7); when (r.nextInt(6)) { 0 -> d.time = 60f; 1 -> d.time = 120f; 2 -> d.time = 181f; else -> return }
        for (s in 0..1) { d.elixir[s] = 4f + r.nextInt(6); for (i in 0..1) d.hp[s * 3 + i] *= .35f + .65f * r.nextFloat() }
    }

    /** [see] получает поле раз в секунду: так собираются положения для обучения. */
    override fun run(seed: Long, a: IntArray, b: IntArray, pa: Player, pb: Player, mix: Boolean, see: ((Duel) -> Unit)?): Result {
        val r = Random(seed * 25214903917L + 11); open(seed, a, b, mix)
        val p = arrayOf(pa, pb); val next = FloatArray(2) { d.time + 1f + .5f * r.nextFloat() }; val wait = arrayOfNulls<Wait>(2); val mem = Array(2) { Memory(book) }; val acts = ArrayList<Act>()
        val kills = Kills(); var sec = d.time + 1f; var h = 17L; var tick = 0
        while (!d.over) {
            for (s in 0..1) { val w = wait[s]; if (w != null && tick >= w.tick) { wait[s] = null; val i = (0..3).firstOrNull { d.deck[s][it] == w.card }; if (i != null && d.play(s, i, w.x, w.y)) { acts += Act(tick, s, w.card, w.x, w.y); mem[1 - s].played(w.card); h = h * 31 + w.card + 131L * tick } } }
            d.step(); tick++; kills.look(d)
            if (d.over) break
            if (see != null && d.time >= sec) { sec += 1f; see(d) }
            for (s in 0..1) { if (wait[s] != null || d.time < next[s]) continue
                next[s] = d.time + p[s].every * (.7f + .6f * r.nextFloat())
                // Игрок решает для того мгновения, когда карта ляжет: сам досчитывает поле на секунду вперёд. О карте, которую соперник уже послал, он не знает.
                v.copyFrom(d); var k = (LAG / Duel.DT).toInt(); while (k-- > 0 && !v.over) v.step(); if (v.over) continue
                v.elixir[s] = d.elixir[s]; val q = p[s].act(v, s, mem[s].hand().takeIf { it.isNotEmpty() }) ?: continue
                if (q.slot >= 0) wait[s] = Wait(tick + (LAG / Duel.DT).toInt(), d.deck[s][q.slot], q.x, q.y) }
        }
        return done(h, acts, kills)
    }

    /** Повтор по записанным ходам, без игроков. [see] получает поле после каждого шага. */
    fun replay(seed: Long, a: IntArray, b: IntArray, acts: List<Act>, mix: Boolean = false, see: ((Duel) -> Unit)? = null): Result {
        open(seed, a, b, mix); var i = 0; var tick = 0; var h = 17L; val kills = Kills()
        while (!d.over) {
            while (i < acts.size && acts[i].tick <= tick) { val c = acts[i++]; val k = (0..3).firstOrNull { d.deck[c.side][it] == c.card }; if (k != null && d.play(c.side, k, c.x, c.y)) h = h * 31 + c.card + 131L * tick }
            d.step(); tick++; kills.look(d); see?.invoke(d)
        }
        return done(h, acts, kills)
    }

    private fun done(h0: Long, acts: List<Act>, kills: Kills): Result { var h = h0; for (i in 0 until 6) h = h * 31 + d.hp[i].toRawBits()
        val o = Result(d.winner, d.time, h); o.acts += acts
        for (s in 0..1) { o.crowns[s] = d.crowns[s]; o.spent[s] = d.spent[s]; o.leaked[s] = d.leaked[s]; o.killed[s] = kills.of[1 - s]; var x = 0f; var f = 0f; for (i in 0..2) { val u = d.u(s * 3 + i).hp; f += u; x += maxOf(0f, d.hp[s * 3 + i]) }; o.left[s] = x / f; o.damage[1 - s] = f - x }
        return o }

    /** Считает погибшие войска: номер войска был на поле и пропал. */
    private inner class Kills { val of = FloatArray(2); private var ids = IntArray(Duel.MAX); private var worth = FloatArray(Duel.MAX); private var side = IntArray(Duel.MAX); private var n = 0
        fun look(d: Duel) { // Номера только растут, а сжатие массива порядок не меняет: хватает одного прохода.
            var j = 6; for (i in 0 until n) { while (j < d.n && d.uid[j] < ids[i]) j++; if (j >= d.n || d.uid[j] != ids[i]) of[side[i]] += worth[i] }
            n = 0; for (i in 6 until d.n) { ids[n] = d.uid[i]; worth[n] = d.u(i).worth; side[n] = d.side[i]; n++ } } }
}
