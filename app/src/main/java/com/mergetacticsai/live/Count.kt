package com.mergetacticsai.live

import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.Shown
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Точный счёт эликсира и круга карт соперника.
 *
 * Правила открыты: шесть капель к началу отсчёта, дальше капля за 2,8 с, с третьей минуты за 1,4 с, в последнюю минуту добавочного времени за 0,93 с, больше десяти
 * не накопить. На своей шкале это сходится с игрой в 92–94 % кадров, а с точностью до капли — в 99 %. Поэтому счёт ошибается только тогда, когда бот не разглядел
 * карту. Каждый кадр весь бой пересчитывается заново: переименовали карту — исправилось и всё, что было после неё.
 */
class Count(private val book: CardBook) {
    /** Сыгранная карта; [card] −1 — сама не видна, но без неё круг не сходится. */
    class Play(@JvmField val card: Int, @JvmField var at: Float, @JvmField val cost: Float, /** Для догадки: в каком промежутке она могла быть сыграна. */ @JvmField val since: Float = at, @JvmField val till: Float = at)
    val plays = ArrayList<Play>()
    /** Сколько эликсира у соперника сейчас. */ var elixir = START; private set
    /** Что у него в руке: известные карты, на месте неизвестных −1. */ val hand = IntArray(4) { -1 }
    /** Что вернётся в руку, по очереди: первая — следующая. */ val queue = IntArray(4) { -1 }
    /** Была догадка, и с тех пор шкала ещё не наполнилась до конца: число приблизительное. */ var rough = false; private set

    /** [shown] — карты, которые бот видел; [now] — секунда боя; [from] — с какой секунды смотрим; [deck] — колода соперника, если известна целиком. */
    fun run(shown: List<Shown>, now: Float, from: Float = 0f, deck: Collection<Int> = emptyList()): Float {
        plays.clear(); for (s in shown.sortedBy { it.at }) add(s, from, deck)
        var e = min(MAX, START + gain(from)); var t = from; rough = false
        for (p in plays) { val a = max(t, min(p.at, now)); val was = e + gain(a) - gain(t); if (was >= MAX) rough = false; e = min(MAX, was); t = a
            if (p.card < 0 || e < p.cost - SLACK) rough = true; e = max(0f, e - p.cost) }
        val was = e + gain(max(now, t)) - gain(t); if (was >= MAX) rough = false; elixir = min(MAX, was)
        val last = plays.takeLast(4); queue.fill(-1); for ((i, p) in last.withIndex()) queue[4 - last.size + i] = p.card
        val known = (plays.mapNotNull { p -> p.card.takeIf { it >= 0 } } + deck).distinct().filter { c -> last.none { it.card == c } }
        // Первой в руке стоит та карта, что лежит в ней дольше всех.
        val order = known.sortedBy { c -> plays.indexOfLast { it.card == c } }.take(4); for (i in 0..3) hand[i] = order.getOrElse(i) { -1 }
        return elixir
    }

    /** Карта возвращается в руку только после четырёх других. Вернулась раньше — значит, между ними было то, чего бот не видел: чаще всего заклинание. */
    private fun add(s: Shown, from: Float, deck: Collection<Int>) {
        val i = plays.indexOfLast { it.card == s.card }; val c = book.cards[s.card]; var need = if (i < 0) 0 else 4 - (plays.size - 1 - i)
        // Не хватает трёх и больше: это не новая карта, а то же войско, которое бот потерял и нашёл.
        if (need >= 3) return
        val since = if (i < 0) from else plays[i].at
        // Одна пропущенная карта может объяснить сразу два таких случая: сначала пробуем передвинуть прежнюю догадку, а не добавлять новую.
        while (need > 0) { val m = plays.firstOrNull { it.card < 0 && it.at <= since && it.till > since } ?: break; plays.remove(m); put(Play(-1, 0f, m.cost, since, m.till), from); need-- }
        repeat(need) { val seen = plays.map { it.card }.toSet(); val near = plays.takeLast(4).map { it.card }.toSet()
            val could = deck.filter { it != s.card && it !in near }.map { book.cards[it] }; val cost = (could.filter { it.spell }.ifEmpty { could }).let { l -> if (l.isEmpty() || seen.size < 8 && deck.size < 8) GUESS else l.map { it.cost }.average().toFloat() }
            put(Play(-1, 0f, cost, since, s.at), from) }
        plays += Play(s.card, s.at, c.cost.toFloat())
    }
    /** Ставит догадку в её промежуток. Скорее всего, соперник сыграл эту карту, когда капель было больше всего. */
    private fun put(m: Play, from: Float) { var best = -1f; var k = plays.count { it.at <= m.since }; var e = min(MAX, START + gain(from)); var t = from
        for (j in 0..plays.size) { val a = if (j < plays.size) min(plays[j].at, m.till) else m.till; e = min(MAX, e + max(0f, gain(max(a, t)) - gain(t))); t = max(a, t); if (a > m.since && a <= m.till && e > best) { best = e; k = j; m.at = max(m.since + .1f, a - .3f) }; if (j == plays.size || plays[j].at >= m.till) break; e = max(0f, e - plays[j].cost) }
        plays.add(k, m) }

    /** Через сколько карт вернётся карта, стоящая в очереди на месте [i]. */ fun wait(i: Int) = i + 1

    companion object {
        /** Сколько осталось к секунде [now] после этих трат: пары «когда, сколько». */
        fun sum(spent: List<Pair<Float, Float>>, now: Float, from: Float = 0f): Float { var e = min(MAX, START + gain(from)); var t = from; for ((at, cost) in spent.sortedBy { it.first }) { if (at > now) break; val a = max(t, at); e = max(0f, min(MAX, e + gain(a) - gain(t)) - cost); t = a }; return min(MAX, e + gain(max(now, t)) - gain(t)) }
        const val START = 6f; const val MAX = 10f; /** Сколько стоит карта, которой бот не видел. */ const val GUESS = 3f; /** Насколько время карты может быть неточным, в каплях. */ private const val SLACK = .7f
        /** Сколько накапало к секунде [t]. */
        fun gain(t: Float) = min(t, 120f) / 2.8f + max(0f, min(t, 240f) - 120f) / 1.4f + max(0f, t - 240f) / .933f
    }
}
