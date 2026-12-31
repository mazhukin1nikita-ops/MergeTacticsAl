package com.mergetacticsai.live

import kotlin.math.abs

/**
 * Какие карты вышли под часиками, если смотреть на весь бой сразу. По одному розыгрышу сеть иногда ошибается, но в колоде всего восемь карт, и сыгранная
 * возвращается не раньше чем через четыре другие. Поэтому ищем колоду, которая лучше всех объясняет все часики боя, и порядок карт, который не спорит с кругом.
 * Пересчитывается заново после каждого взгляда: новая карта может исправить имя старой.
 */
object Guess {
    /** Во сколько обходится каждая карта колоды: лишнюю без веской причины не заводим. */ @JvmField var CARD = 2f
    /** Штраф, если между двумя розыгрышами карты видно только 0, 1, 2 или 3 другие. Не видно бывает и заклинаний, поэтому запрета нет, кроме повтора подряд. */ private val SOON = floatArrayOf(7f, 4f, 2f, .8f)
    private const val BEAM = 12

    /**
     * [s] — насколько каждая карта подходит к каждым часикам, по времени; [at] — когда они были; [other] — когда сыграно остальное (заклинания);
     * [cost] — своя цена каждой карты сверх [CARD]; [room] — сколько мест в колоде; [no] — сколько стоит ответ «не узнал».
     * Возвращает карту на каждые часики или −1.
     */
    fun run(s: List<FloatArray>, at: FloatArray, other: FloatArray, cost: FloatArray, room: Int, no: Float): IntArray { val n = s.size; if (n == 0) return IntArray(0); val m = cost.size
        val deck = ArrayList<Int>(); val top = FloatArray(n) { no }
        fun gain(c: Int): Float { var g = -CARD - cost[c]; for (p in 0 until n) { val d = s[p][c] - top[p]; if (d > 0f) g += d }; return g }
        fun rest() { for (p in 0 until n) { top[p] = no; for (c in deck) if (s[p][c] > top[p]) top[p] = s[p][c] } }
        fun add(): Boolean { var b = -1; var v = 0f; for (c in 0 until m) if (c !in deck) { val g = gain(c); if (g > v) { v = g; b = c } }; if (b < 0) return false; deck += b; rest(); return true }
        while (deck.size < room && add()) { }
        // Жадный выбор мог взять карту, которую потом объяснили другие: каждую пробуем заменить.
        repeat(2) { for (i in deck.toList()) { deck.remove(i); rest(); if (!add()) { } }; while (deck.size < room && add()) { } }
        // Порядок: лучшие несколько вариантов ведём от первых часиков к последним.
        class Way(val pick: IntArray, val v: Float)
        fun between(w: IntArray, c: Int, p: Int): Int { var q = -1; for (i in w.indices.reversed()) if (w[i] == c) { q = i; break }; if (q < 0) return 9; return p - 1 - q + other.count { it > at[q] && it < at[p] } }
        // За пару секунд четыре карты не сыграть: та же карта так быстро не вернётся, что бы ни показала сеть (Ледяного духа среди гоблинов она звала второй Бандой).
        fun fee(w: IntArray, c: Int, p: Int): Float { val b = between(w, c, p); var f = if (b < SOON.size) SOON[b] else 0f; for (i in w.indices.reversed()) if (w[i] == c) { val g = at[p] - at[i]; if (g < 4f) f += 14f else if (g < 7f) f += 4f; break }; return f }
        fun order(): Way { var ways = listOf(Way(IntArray(0), 0f))
            for (p in 0 until n) { val next = ArrayList<Way>(ways.size * (deck.size + 1))
                for (w in ways) { next += Way(w.pick + -1, w.v + no); for (c in deck) { val v = s[p][c]; if (v < no - 4f) continue; next += Way(w.pick + c, w.v + v - fee(w.pick, c, p)) } }
                ways = next.sortedByDescending { it.v }.take(BEAM) }
            return ways[0] }
        var best = order()
        // Колоду выше собирали без круга. Если часики остались без имени только потому, что их карта ещё не могла вернуться, пробуем добавить вторую по сходству.
        var tries = 0; while (deck.size < room && tries++ < 2) { val c = (0 until n).filter { best.pick[it] < 0 || fee(best.pick.copyOf(it), best.pick[it], it) > 3f }.mapNotNull { p -> (0 until m).filter { it !in deck && s[p][it] > no + CARD }.maxByOrNull { s[p][it] - cost[it] } }.distinct(); var win: Way? = null; var card = -1
            for (x in c) { deck += x; val w = order(); deck.removeAt(deck.size - 1); if (w.v - CARD - cost[x] > (win?.let { it.v - CARD - cost[card] } ?: best.v)) { win = w; card = x } }
            if (win == null) break; deck += card; best = win }
        return best.pick }
}
