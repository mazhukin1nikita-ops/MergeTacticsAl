package com.mergetacticsai.duel

import kotlin.math.max

/** Положение перед ходом игрока или в паузе, когда он ничего не ставил. [slot] = −1 — игрок ждал. */
class Moment(val state: Duel, val slot: Int, val x: Float, val y: Float, val foe: IntArray)

enum class Fault(val title: String) {
    DEFENSE("Защита"), PLACE("Место"), CARD("Выбор карты"), SPELL("Заклинания"), RUSH("Лишний ход"), LATE("Опоздал с ответом"), ELIXIR("Полная шкала")
}

/** Ошибка: сколько капель потеряно, что было лучше и чем это кончилось бы. */
class Mistake(val at: Float, val fault: Fault, val loss: Float, val yours: String, val better: String, val why: String, val moment: Moment, val best: Play?, /** Карта соперника, от которой пришлось отбиваться, или −1. */ val foe: Int = -1)

/** Разбор боя: точность 0–100, ошибки по убыванию цены, перевес по секундам. */
class Review(val accuracy: Int, val plays: Int, val good: Int, val mistakes: List<Mistake>, val graph: FloatArray)

/**
 * Тренер. Каждый ход игрока и несколько других разумных ходов доигрывает по многу раз за обоих ([Playout]) и сравнивает средний итог. Ошибкой называет
 * только то, что подтвердилось: разница больше [SLIP] капли и заметно больше погрешности. На 133 таких «ошибках» ход тренера дал на 9,1 ± 3,6 % больше побед.
 */
class Coach(private val book: CardBook, private val ai: Ai, private val po: Playout) {
    companion object {
        const val SLIP = 1f
        /** Больше стольких положений не разбираем: на телефоне это около минуты. */
        const val LIMIT = 48
        /** Шанс победы, при котором бой ещё живой. */
        val LIVE = .06f.. .94f
        /** Что сравнивать доигрыванием: ход игрока первым, потом ожидание и лучшие разные ходы с быстрого взгляда. */
        fun pick(ai: Ai, d: Duel, mine: Play?, n: Int = 4): List<Play?> {
            val out = ArrayList<Play?>(); out += mine; if (mine != null) out += null
            val l = ai.plays(d, 0, Ai.Level(5.5f, 0, 1, 0f, .5f), null); val per = HashMap<Int, Int>()
            for (p in l) { if (out.size >= n + 2) break; if (mine != null && p.slot == mine.slot && p.x == mine.x && p.y == mine.y) continue; val k = per[p.slot] ?: 0; if (k >= 2) continue; per[p.slot] = k + 1; out += Play(p.slot, p.x, p.y, p.v) }
            return out
        }
    }
    /** Итог сравнения: сколько капель потеряно, чем стоило сходить и что стало бы с башнями в обоих случаях. */
    class Verdict(val best: Play?, /** Разница со знаком: ход игрока мог оказаться и лучше найденного. */ val gap: Float, val sure: Boolean, val yours: Playout.Line, val top: Playout.Line) { val loss get() = max(0f, gap) }

    fun judge(m: Moment, first: Int = 5, second: Int = 12): Verdict {
        val mine = if (m.slot >= 0) Play(m.slot, m.x, m.y) else null
        val (a, b) = po.compare(m.state, pick(ai, m.state, mine), first, second, (m.state.time * 10).toLong() * 7919)
        if (a.play === b.play) return Verdict(b.play, 0f, false, a, b)
        val (g, se) = po.gap(a, b); return Verdict(b.play, g, g > SLIP && g > 1.6f * se, a, b)
    }
    /** Стоит ли вообще разбирать паузу: был ли на первый взгляд нужный ответ. */
    private fun worthLook(m: Moment): Boolean { val t = ai.plays(m.state, 0, Ai.Level(5.5f, 0, 1, 0f, .5f), null).firstOrNull() ?: return false; return t.v > ai.bar(m.state, 0) + 1.5f }

    fun place(x: Float, y: Float): String {
        val lane = if (x < 6.5f) "слева" else if (x > 11.5f) "справа" else "в центре"
        return when { y < 9.5f -> (if (x < 9f) "у левой башни соперника" else "у правой башни соперника"); y < 15f -> "на чужой половине $lane"; y < 19.5f -> if (lane == "в центре") "у реки в центре" else "у моста $lane"; y < 24f -> "перед башнями $lane"; y < 28f -> "у своей башни $lane"; else -> "в глубине $lane" }
    }

    /** Куда сдвинуть ту же карту. */
    private fun shift(a: Play, b: Play): String {
        fun k(v: Float): String { val n = Math.round(kotlin.math.abs(v)); val e = n % 10; return "$n " + (if (n in 11..14) "клеток" else if (e == 1) "клетку" else if (e in 2..4) "клетки" else "клеток") }
        val l = ArrayList<String>(); if (kotlin.math.abs(b.x - a.x) >= .5f) l += k(b.x - a.x) + (if (b.x < a.x) " левее" else " правее"); if (kotlin.math.abs(b.y - a.y) >= .5f) l += k(b.y - a.y) + (if (b.y > a.y) " ближе к себе" else " ближе к сопернику")
        return if (l.isEmpty()) "чуть в стороне" else "на " + l.joinToString(" и на ")
    }
    private fun name(m: Moment, slot: Int) = book.cards[m.state.deck[0][slot]].name

    fun explain(m: Moment, v: Verdict): Mistake {
        val d = m.state; val b = v.best; val mine = if (m.slot >= 0) Play(m.slot, m.x, m.y) else null
        var threat = 0f; var who = -1; var top = 0f
        for (i in 6 until d.n) if (d.side[i] == 1 && d.y[i] > 13f) { val w = d.u(i).worth; threat += w; if (w > top && d.card[i] >= 0) { top = w; who = d.card[i] } }
        val fault = when {
            m.slot < 0 -> if (d.elixir[0] >= 9.8f) Fault.ELIXIR else Fault.LATE
            b == null -> if (book.cards[d.deck[0][m.slot]].spell) Fault.SPELL else Fault.RUSH
            b.slot == m.slot -> if (book.cards[d.deck[0][m.slot]].spell) Fault.SPELL else Fault.PLACE
            threat >= 2f -> Fault.DEFENSE
            book.cards[d.deck[0][m.slot]].spell -> Fault.SPELL
            else -> Fault.CARD
        }
        val yours = if (mine == null) "Ничего не поставил" else "${name(m, m.slot)} ${place(m.x, m.y)}"
        val better = if (b == null) "Подождать" else if (mine != null && b.slot == m.slot) "${name(m, b.slot)} ${shift(mine, b)}" else "${name(m, b.slot)} ${place(b.x, b.y)}"
        fun hp(v: Float) = Math.round(v / 10) * 10
        val parts = ArrayList<String>()
        if (v.yours.mine - v.top.mine >= 120) parts += "твои башни в среднем теряют ${hp(v.yours.mine)} вместо ${hp(v.top.mine)}"
        if (v.top.foe - v.yours.foe >= 120) parts += "башни соперника — ${hp(v.yours.foe)} вместо ${hp(v.top.foe)}"
        if (parts.isEmpty()) parts += if (b == null) "карта не окупает эликсир" else if (fault == Fault.ELIXIR) "шкала полная, эликсир пропадает" else "после лучшего хода выгоднее размен войск и эликсира"
        return Mistake(d.time, fault, v.loss, yours, better, parts.joinToString(", ").replaceFirstChar { it.uppercase() }, m, b, if (threat >= 2f) who else -1)
    }

    /** Полный разбор. [step] — доля готового, 0–1. */
    fun review(ms: List<Moment>, graph: FloatArray, step: (Float) -> Unit = {}): Review {
        val out = ArrayList<Mistake>(); var good = 0; var plays = 0; var sum = 0f; var lastWait = -9f
        // Когда бой уже решён, все ходы равны: такие положения оценку только завышали бы.
        val live = ms.filter { ai.chance(it.state) in LIVE }
        val l = live.filter { it.slot >= 0 || worthLook(it) }.let { a -> if (a.size <= LIMIT) a else a.filter { it.slot >= 0 }.let { p -> if (p.size >= LIMIT) p.filterIndexed { i, _ -> i * LIMIT / p.size != (i - 1) * LIMIT / p.size || i == 0 } else (p + a.filter { it.slot < 0 }.take(LIMIT - p.size)).sortedBy { it.state.time } } }
        l.forEachIndexed { i, m ->
            if (m.slot >= 0) { val v = judge(m); plays++; sum += v.gap.coerceIn(-3f, 12f); if (v.sure) out += explain(m, v) else good++ }
            // Пауза — ошибка, только если ответ подтвердился и с прошлой такой прошло время.
            else if (m.state.time - lastWait > 5f) { val v = judge(m); if (v.sure && v.loss > 1.5f) { lastWait = m.state.time; plays++; sum += v.gap.coerceIn(-3f, 12f); out += explain(m, v) } }
            step((i + 1f) / l.size)
        }
        return Review(if (plays == 0) -1 else score(sum / plays), plays, good, out.sortedByDescending { it.loss }, graph)
    }
    /**
     * Точность по средней потере за ход. Шкала выставлена по ботам (tools/duel/Acc.kt): наугад теряют 3,5 капли за ход, Новичок — 2,5, Любитель — 1,4,
     * Опытный — 0,8, Сильный — 1,3, Мастер — 0,9. Выходит примерно 31, 44, 63, 77, 65 и 75: выше Любителя шкала уровни не различает.
     */
    fun score(loss: Float) = (100.0 * Math.exp(-max(0f, loss) / 3.0)).toInt()

}
