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
    /** Вторую Хлопушку — к краю, а не вплотную к первой. */
    private val MIDDLE = intArrayOf(2, 0, 4, 1, 3)

    /**
     * Роли вместо дальности. Мушкетёр ([SNIPER]) первые три выстрела делает по самому дальнему врагу в радиусе 6: с последнего ряда чужой задний ряд
     * дальше этих шести клеток, с третьего — достаёт. На 122 настоящих полях это +1,7 ±1,2 % побед для полей с мушкетёром.
     * Хлопушка ([STAR]) — в середине последнего ряда, до неё дальше всего бежать с обоих краёв (так просил игрок; в симуляторе разницы нет: −0,2 ±0,4 %).
     */
    const val SNIPER = 103
    const val STAR = 104
    /** Прикрытие Хлопушки: у соперника мушкетёр, и задние встают вплотную к ней с двух сторон — кто-то из них всегда дальше от него, чем она. */
    const val GUARD = 105
    private val SIDES = intArrayOf(1, 3, 0, 4, 2)
    /** Клетка Хлопушки: последний ряд, середина. */
    const val STAR_CELL = 17
    /** С какой вероятностью в последнюю секунду меняем задних местами, чтобы соперник расставлялся против старого поля. */
    const val TRICK = 0.7f

    private fun rows(range: Int) = when { range == SNIPER -> intArrayOf(2, 3, 1, 0); range > 1 -> intArrayOf(3, 2, 1, 0); else -> intArrayOf(0, 1, 2, 3) }

    /** Порядок клеток для войска: сначала нужный ряд, в нём — от краёв. */
    fun order(range: Int): List<Int> = rows(range).flatMap { r -> (if (range == STAR) MIDDLE else if (range == GUARD) SIDES else COLS).map { r * HexGrid.COLS + it } }

    /** Свободная клетка для нового войска. */
    fun cell(range: Int, taken: (Int) -> Boolean): Int? = order(range).firstOrNull { !taken(it) }

    private fun miss(range: Int, cell: Int): Int {
        val col = cell % HexGrid.COLS
        return rows(range).indexOf(cell / HexGrid.COLS).let { if (it < 0) 4 else it } * 10 + (if (range == STAR) (if (col == 2) 0 else 1) else if (range == GUARD) SIDES.indexOf(col) / 2 else COLS.indexOf(col) / 2)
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
        for ((from, u) in units.entries.filter { it.key !in done }.sortedWith(compareBy({ if (miss(it.value.first, it.key) >= 10) 0 else 1 }, { if (it.value.first == STAR) -4 else if (it.value.first == GUARD) -3 else -it.value.first.coerceAtMost(2) }, { -it.value.second }))) {
            val to = cell(u.first) { it in units || it in blocked } ?: continue
            if (miss(u.first, from) - miss(u.first, to) >= 1) return FormationMove(from, to)
        }
        return null
    }
}
