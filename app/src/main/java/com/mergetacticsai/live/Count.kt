package com.mergetacticsai.live

import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.Shown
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
    class Play(@JvmField val card: Int, @JvmField var at: Float, @JvmField val cost: Float, /** Для догадки: в каком промежутке она могла быть сыграна. */ @JvmField val since: Float = at, @JvmField val till: Float = at,
        /** Чем она могла быть, если её не узнали: цена и насколько вероятна, по парам. */ @JvmField val could: FloatArray? = null)
    val plays = ArrayList<Play>(); private var blank = GUESS
    /** Сколько эликсира у соперника сейчас. */ var elixir = START; private set
    /**
     * Круг из восьми карт: первые четыре в руке, пятая — следующая. Сыгранная карта встаёт восьмой, остальные за ней сдвигаются на одну вперёд.
     * −1 — карту ещё не видели.
     */
    val line = IntArray(8) { -1 }
    /** Что у него в руке. */ val hand get() = line.copyOfRange(0, 4)
    /** Что вернётся в руку, по очереди: первая — следующая. */ val queue get() = line.copyOfRange(4, 8)
    /** Была догадка, и с тех пор шкала ещё не наполнилась до конца: число приблизительное. */ var rough = false; private set

    /** [shown] — карты, которые бот видел; [now] — секунда боя; [from] — с какой секунды смотрим; [deck] — колода соперника, если известна целиком;
     *  [fresh] — войска, которые уже на поле, но ещё не узнаны: эликсир за них потрачен. */
    fun run(shown: List<Shown>, now: Float, from: Float = 0f, deck: Collection<Int> = emptyList(), fresh: List<Play> = emptyList(), /** Сколько стоит карта, которой не видно. */ miss: Float = GUESS, /** Карты, которые бот уже видел: по ним и по кругу можно назвать невидимую. */ seen: Collection<Int> = emptyList()): Float {
        blank = miss; plays.clear(); val wait = fresh.sortedBy { it.at }.toMutableList()
        for (s in shown.sortedBy { it.at }) { while (wait.isNotEmpty() && wait[0].at <= s.at) plays += wait.removeAt(0); add(s, from, deck) }; plays += wait; if (seen.size >= 7) solve(seen)
        var e = min(MAX, START + gain(from)); var t = from; rough = false
        for (p in plays) { val a = max(t, min(p.at, now)); val was = e + gain(a) - gain(t); if (was >= MAX) rough = false; e = min(MAX, was); t = a; val cost = if (p.card == -1 && p.could != null) fit(p.could, e, p.cost) else p.cost
            if (p.card == -1 || e < cost - SLACK) rough = true; e = max(0f, e - cost) }
        val was = e + gain(max(now, t)) - gain(t); if (was >= MAX) rough = false; elixir = min(MAX, was)
        val l = ArrayList<Int>(); repeat(8) { l += -1 }
        for (p in plays) { var i = if (p.card != -1) l.indexOf(p.card) else -1; if (i < 0) i = (0..3).firstOrNull { l[it] < 0 } ?: -1
            // Рука вся известна, а сыграно что-то невидимое: вероятнее всего, заклинание.
            if (i < 0) i = if (p.card != -1) l.indexOf(-1).coerceAtLeast(0) else (0..3).firstOrNull { l[it] < 0 || book.cards[l[it]].spell } ?: 0
            l.removeAt(i); l += p.card }
        for (i in 0..7) line[i] = max(-1, l[i])
        return elixir
    }

    /**
     * Называет невидимые карты по кругу. Карта не вернётся в руку, пока не сыграны четыре другие, поэтому невидимая — это ни одна из четырёх соседних до неё
     * и после неё. Когда из колоды остаётся один вариант, это он и есть. Если видели только семь карт, восьмая — ещё один вариант, без имени.
     */
    private fun solve(seen: Collection<Int>) { val all = if (seen.size >= 8) seen.toList() else seen + NEW; if (all.size != 8) return
        repeat(3) { var any = false
            for (i in plays.indices) { val p = plays[i]; if (p.card != -1) continue; val near = HashSet<Int>(); for (j in max(0, i - 4)..min(plays.size - 1, i + 4)) if (j != i) near += plays[j].card
                val could = all.filter { it !in near }; if (could.size != 1) continue; val c = could[0]
                plays[i] = Play(c, p.at, if (c >= 0) book.cards[c].cost.toFloat() else blank, p.since, p.till); any = true }
            if (!any) return } }

    /** Карта возвращается в руку только после четырёх других. Вернулась раньше — значит, между ними было то, чего бот не видел: чаще всего заклинание. */
    private fun add(s: Shown, from: Float, deck: Collection<Int>) {
        val i = plays.indexOfLast { it.card == s.card }; val c = book.cards[s.card]; var need = if (i < 0) 0 else 4 - (plays.size - 1 - i)
        // Не хватает трёх и больше: это не новая карта, а то же войско, которое бот потерял и нашёл.
        if (need >= 3) return
        val since = if (i < 0) from else plays[i].at
        // Одна пропущенная карта может объяснить сразу два таких случая: сначала пробуем передвинуть прежнюю догадку, а не добавлять новую.
        while (need > 0) { val m = plays.firstOrNull { it.card < 0 && it.at <= since && it.till > since } ?: break; plays.remove(m); put(Play(-1, 0f, m.cost, since, m.till), from); need-- }
        repeat(need) { val seen = plays.map { it.card }.toSet(); val near = plays.takeLast(4).map { it.card }.toSet()
            val could = deck.filter { it != s.card && it !in near }.map { book.cards[it] }; val cost = (could.filter { it.spell }.ifEmpty { could }).let { l -> if (l.isEmpty() || seen.size < 8 && deck.size < 8) blank else l.map { it.cost }.average().toFloat() }
            put(Play(-1, 0f, cost, since, s.at), from) }
        plays += Play(s.card, s.at, c.cost.toFloat())
    }
    /** Цена неузнанной карты: дороже, чем было капель, она стоить не могла. */
    private fun fit(l: FloatArray, e: Float, else0: Float): Float { var a = 0f; var w = 0f; for (i in l.indices step 2) if (l[i] <= e + SLACK) { a += l[i] * l[i + 1]; w += l[i + 1] }; return if (w > 0f) a / w else min(else0, e) }
    /** Ставит догадку в её промежуток. Скорее всего, соперник сыграл эту карту, когда капель было больше всего. */
    private fun put(m: Play, from: Float) { var best = -1f; var k = plays.count { it.at <= m.since }; var e = min(MAX, START + gain(from)); var t = from
        for (j in 0..plays.size) { val a = if (j < plays.size) min(plays[j].at, m.till) else m.till; e = min(MAX, e + max(0f, gain(max(a, t)) - gain(t))); t = max(a, t); if (a > m.since && a <= m.till && e > best) { best = e; k = j; m.at = max(m.since + .1f, a - .3f) }; if (j == plays.size || plays[j].at >= m.till) break; e = max(0f, e - plays[j].cost) }
        plays.add(k, m) }

    companion object {
        /** Сколько осталось к секунде [now] после этих трат: пары «когда, сколько». */
        fun sum(spent: List<Pair<Float, Float>>, now: Float, from: Float = 0f): Float { var e = min(MAX, START + gain(from)); var t = from; for ((at, cost) in spent.sortedBy { it.first }) { if (at > now) break; val a = max(t, at); e = max(0f, min(MAX, e + gain(a) - gain(t)) - cost); t = a }; return min(MAX, e + gain(max(now, t)) - gain(t)) }
        /** Восьмая карта колоды, которую бот ещё ни разу не видел. */ private const val NEW = -2
        const val START = 6f; const val MAX = 10f; /** Сколько стоит карта, которой бот не видел. */ const val GUESS = 3f; /** Насколько время карты может быть неточным, в каплях. */ private const val SLACK = .7f
        /** Сколько накапало к секунде [t]. */
        fun gain(t: Float) = min(t, 120f) / 2.8f + max(0f, min(t, 240f) - 120f) / 1.4f + max(0f, t - 240f) / .933f
    }
}
