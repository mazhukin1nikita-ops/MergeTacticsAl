package com.mergetacticsai.strategy

import com.mergetacticsai.map.HexCell
import kotlin.math.abs

/** Перестановка: с клетки на свободную клетку (номера в [HexGrid.cells]). */
data class FormationMove(val from: Int, val to: Int)

/**
 * Расстановка «углами»: стрелки в нижнем ряду, бойцы ближнего боя впереди, и те и другие — от краёв к центру, сильнейшие первыми.
 * В симуляторе каток она дала лучшее место, чем толпа по центру (в среднем 2,3 против 2,5 из четырёх): урон по площади задевает меньше войск.
 */
object Formation {
    private val COLS = intArrayOf(0, 4, 1, 3, 2)

    /** Порядок клеток для войска: сначала нужный ряд, в нём — от краёв. */
    fun order(range: Int): List<Int> {
        val rows = if (range > 1) intArrayOf(3, 2, 1, 0) else intArrayOf(0, 1, 2, 3)
        return rows.flatMap { r -> COLS.map { r * HexGrid.COLS + it } }
    }

    /** Свободная клетка для нового войска. */
    fun cell(range: Int, taken: (Int) -> Boolean): Int? = order(range).firstOrNull { !taken(it) }

    private fun miss(range: Int, cell: Int): Int {
        val row = cell / HexGrid.COLS
        return (if (range > 1) 3 - row else row) * 10 + COLS.indexOf(cell % HexGrid.COLS) / 2
    }

    /** Где всё встанет, если довести расстановку до конца: нынешняя клетка → будущая. */
    fun settled(units: Map<Int, Pair<Int, Int>>, blocked: Set<Int>): Map<Int, Int> {
        val now = units.toMutableMap(); val home = units.keys.associateWith { it }.toMutableMap(); val done = HashSet<Int>()
        repeat(12) {
            val m = next(now, blocked, done) ?: return home
            now[m.to] = now.remove(m.from)!!; done += m.to
            home[home.entries.first { it.value == m.from }.key] = m.to
        }
        return home
    }

    /**
     * Следующая перестановка или null, если всё стоит как надо. [units]: клетка → (дальность, сила), [blocked] — занято чужими или недоступно,
     * [done] — кого в этом раунде уже двигали. Сначала войска не в своём ряду, затем сильнейшие — к краям.
     */
    fun next(units: Map<Int, Pair<Int, Int>>, blocked: Set<Int>, done: Set<Int>): FormationMove? {
        for ((from, u) in units.entries.filter { it.key !in done }.sortedWith(compareBy({ if (miss(it.value.first, it.key) >= 10) 0 else 1 }, { -it.value.first.coerceAtMost(2) }, { -it.value.second }))) {
            val to = cell(u.first) { it in units || it in blocked } ?: continue
            if (miss(u.first, from) - miss(u.first, to) >= 1) return FormationMove(from, to)
        }
        return null
    }
}
