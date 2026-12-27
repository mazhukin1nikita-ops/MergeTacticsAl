package com.mergetacticsai.strategy

import kotlin.math.abs

/** Клетка поля. x, y — центр в долях экрана (0..1). */
data class Cell(val row: Int, val col: Int, val x: Float, val y: Float)

/**
 * Сетка поля игрока: 4 ряда по 5 клеток, те же точки, что в [com.mergetacticsai.map.HexMap].
 * Ряды 0-3 принадлежат сопернику, 4-7 — игроку (проверено по положению юнитов на скриншотах).
 * Ряд 8 рядом со скамейкой не используется.
 */
object HexGrid {
    const val FIRST_ROW = 4
    const val LAST_ROW = 7
    const val COLS = com.mergetacticsai.map.HexMap.COLS

    val cells: List<Cell> = (FIRST_ROW..LAST_ROW).flatMap { r ->
        (0 until COLS).map { c -> com.mergetacticsai.map.HexMap.center(com.mergetacticsai.map.HexCell(r, c)).let { (x, y) -> Cell(r, c, x, y) } }
    }

    /** Порядок предпочтения: центр поля и средние ряды раньше краёв. */
    val preferred: List<Cell> = cells.sortedBy { abs(it.x - 0.5f) * 2f + abs(it.y - 0.66f) }

    fun indexOf(c: Cell) = cells.indexOf(c)
}
