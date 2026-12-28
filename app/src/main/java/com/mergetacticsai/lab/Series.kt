package com.mergetacticsai.lab

import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.Duel
import com.mergetacticsai.duel.Host
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.math.sqrt

/** Участник серии. [make] заводит игрока на один бой: у каждого потока он свой. */
class Fighter(val key: String, val title: String, val make: (Long) -> Player)

/** Колода и её стиль. */
class LabDeck(val name: String, val style: String, val cards: IntArray)

/** Запись боя, по которой он повторяется целиком. [x] — на какой стороне был первый участник. */
class Tape(val seed: Long, val mix: Boolean, val x: Int, val names: Array<String>, val decks: Array<IntArray>, val deckNames: Array<String>, val result: Result)

/** Итог серии глазами первого участника. */
class Report(val games: Int) {
    var win = 0; var draw = 0; var loss = 0; /** Очки из 100: ничья — половина. */ var score = 50f; /** Погрешность очков, 95 %. */ var error = 100f
    val crowns = FloatArray(2); val damage = FloatArray(2); val left = FloatArray(2); val spent = FloatArray(2); val leaked = FloatArray(2); val killed = FloatArray(2); var time = 0f; var secs = 0f
    /** По каждой своей колоде и по каждому стилю соперника: очки и число боёв. */
    val byDeck = LinkedHashMap<String, FloatArray>(); val byStyle = LinkedHashMap<String, FloatArray>()
    /** Повторяющиеся ошибки в проигранных боях: что случилось и сколько раз. */
    val faults = LinkedHashMap<String, Int>()
    var tapes: List<Tape> = emptyList(); var base = 0L
    /** Разница с равной игрой больше погрешности. */
    val better get() = score - 50f > error; val worse get() = 50f - score > error
    /** Сколько эликсира соперника погибает за каплю своего. */
    fun trade(i: Int) = if (spent[i] > 0f) killed[i] / spent[i] else 0f
}

/**
 * Серия боёв парами: каждый расклад (зерно, колоды, руки) играется дважды, во второй раз участники меняются местами. Поэтому везение с колодой
 * и рукой достаётся обоим поровну, а погрешность считается по парам.
 */
class Series(private val book: CardBook, private val x: Fighter, private val y: Fighter, private val pairs: Int, private val base: Long, private val decks: List<LabDeck> = decks(book), private val mix: Boolean = false, private val threads: Int = 1, private val keep: Int = 10,
    /** Для учёбы: в колодах случайно заменены до четырёх карт, чтобы сеть видела не одни и те же бои. */ private val wild: Boolean = false,
    /** Где идут бои: у каждого потока своё поле. */ private val ring: () -> Ring = { Bout(book) }) {
    companion object {
        private val STYLE = mapOf("Хог 2.6" to "Быстрый цикл", "Арбалет" to "Осада", "Гигант и Ночная ведьма" to "Танк", "П.Е.К.К.А. у моста" to "У моста", "Бочка гоблинов" to "Приманка", "Голем" to "Танк", "Гончая и Шар" to "Воздух", "Мегарыцарь" to "У моста", "Кладбище" to "Контроль", "Королевский гигант" to "Танк", "Королевские кабаны" to "Две линии", "Шахтёр и Яд" to "Контроль")
        fun decks(book: CardBook) = Host.DECKS.map { (n, c) -> LabDeck(n, STYLE[n] ?: "Другое", c.split(' ').map { book.cardIx.getValue(it) }.toIntArray()) }
    }
    val done = AtomicInteger(); private val stop = AtomicBoolean(); fun cancel() { stop.set(true) }
    private val out = arrayOfNulls<Tape>(pairs * 2)

    /** Колода по зерну: соседние зёрна дают несвязанные колоды. */
    private fun pick(seed: Long, k: Long): Int { var z = seed * 2 + k; z *= -7046029254386353131L; z = (z xor (z ushr 30)) * -4658895280553007687L; z = (z xor (z ushr 27)) * -7723592293110705685L; return ((z xor (z ushr 31)) ushr 33).toInt() % decks.size }

    private fun cards(i: Int, seed: Long, k: Int): IntArray { val d = decks[i].cards; if (!wild) return d; val r = java.util.Random(seed * 31 + k); r.nextInt(); val o = d.clone()
        repeat(r.nextInt(5)) { var c: Int; do { c = r.nextInt(book.cards.size) } while (c in o); o[r.nextInt(8)] = c }; return o }

    private fun game(b: Ring, k: Int, half: Int, see: ((Duel, Int) -> Unit)?): Tape {
        val seed = base + k; val p = pick(seed, 1); val q = pick(seed, 2); val f = if (half == 0) arrayOf(x, y) else arrayOf(y, x); val da = cards(p, seed, 1); val db = cards(q, seed, 2)
        val res = b.run(seed, da, db, f[0].make(seed * 2 + 1), f[1].make(seed * 2 + 2), mix, see?.let { g -> { d: Duel -> g(d, k * 2 + half) } })
        return Tape(seed, mix, half, arrayOf(f[0].title, f[1].title), arrayOf(da, db), arrayOf(decks[p].name, decks[q].name), res)
    }

    /** Играет всю серию. [see] получает поле раз в секунду и номер боя — из разных потоков. Прервали — считаем то, что сыграно. */
    fun run(see: ((Duel, Int) -> Unit)? = null): Report {
        val t0 = System.nanoTime(); val next = AtomicInteger(); var bad: Throwable? = null
        val l = (0 until threads.coerceAtLeast(1)).map { thread(name = "lab-$it", isDaemon = true, priority = Thread.NORM_PRIORITY) { try { ring().use { b -> while (!stop.get()) { val i = next.getAndIncrement(); if (i >= out.size) break; out[i] = game(b, i / 2, i % 2, see); done.incrementAndGet() } } } catch (e: Throwable) { bad = e; stop.set(true) } } }
        l.forEach { it.join() }; bad?.let { throw it }
        return sum((System.nanoTime() - t0) / 1e9f)
    }

    /** Все сыгранные бои по порядку. */
    fun each(f: (Int, Tape) -> Unit) { for (i in out.indices) out[i]?.let { f(i, it) } }

    /** Итог по уже сыгранным боям. */
    fun sum(secs: Float = 0f): Report {
        val full = (0 until pairs).filter { out[it * 2] != null && out[it * 2 + 1] != null }; val r = Report(full.size * 2); r.secs = secs; r.base = base; if (full.isEmpty()) return r
        val style = decks.associate { it.name to it.style }; var a = 0.0; var aa = 0.0
        for (k in full) { var pair = 0f
            for (h in 0..1) { val t = out[k * 2 + h]!!; val e = t.result; val me = t.x; val p = if (e.winner == me) 1f else if (e.winner < 0) .5f else 0f; pair += p / 2f
                if (p == 1f) r.win++ else if (p == 0f) r.loss++ else r.draw++; r.time += e.time
                for (i in 0..1) { val s = if (i == 0) me else 1 - me; r.crowns[i] += e.crowns[s].toFloat(); r.damage[i] += e.damage[s]; r.left[i] += e.left[s]; r.spent[i] += e.spent[s]; r.leaked[i] += e.leaked[s]; r.killed[i] += e.killed[s] }
                r.byDeck.getOrPut(t.deckNames[me]) { FloatArray(2) }.let { it[0] += p; it[1] += 1f }; r.byStyle.getOrPut(style.getValue(t.deckNames[1 - me])) { FloatArray(2) }.let { it[0] += p; it[1] += 1f }
                if (p == 0f) for (f in faults(e, me)) r.faults[f] = (r.faults[f] ?: 0) + 1 }
            a += pair; aa += pair * pair }
        val n = full.size; val m = a / n; r.score = (m * 100).toFloat(); r.error = if (n < 2) 100f else (196 * sqrt(maxOf(0.0, aa / n - m * m) / (n - 1))).toFloat().coerceAtLeast(100f / n)
        val g = r.games.toFloat(); for (v in listOf(r.crowns, r.damage, r.left, r.spent, r.leaked, r.killed)) for (i in 0..1) v[i] /= g; r.time /= g
        r.tapes = full.takeLast((keep + 1) / 2).flatMap { listOf(out[it * 2]!!, out[it * 2 + 1]!!) }.takeLast(keep)
        return r
    }

    private fun faults(e: Result, me: Int): List<String> { val o = ArrayList<String>(); val s = 1 - me
        if (e.leaked[me] > e.leaked[s] + 3f) o += "Проливал эликсир: ждал с полной шкалой"
        if (e.spent[me] > 0f && e.killed[me] / e.spent[me] < .85f * (e.killed[s] / maxOf(1f, e.spent[s]))) o += "Разменивал карты хуже соперника"
        if (e.crowns[s] == 3) o += "Отдал три короны: не удержал после первой башни"
        if (e.time < 120f) o += "Проиграл до двойного эликсира"
        if (e.time >= Duel.TOTAL - .5f) o += "Проиграл по здоровью башен в конце"
        if (e.damage[me] < 1000f) o += "Почти не бил по башням"
        return o }
}
