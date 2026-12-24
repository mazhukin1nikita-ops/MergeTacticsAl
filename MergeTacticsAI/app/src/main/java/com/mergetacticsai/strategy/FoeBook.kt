package com.mergetacticsai.strategy

import com.mergetacticsai.map.Battle
import com.mergetacticsai.map.Rng
import com.mergetacticsai.map.Rules
import com.mergetacticsai.map.S12
import com.mergetacticsai.map.Team

/** Войско в бою: [cell] 0..19 — своя половина глазами хозяина (ряд от середины поля × 5 + колонка). */
data class FightUnit(val id: String, val stars: Int, val cell: Int)

/**
 * Кого бот видел у соперников. Состав снимается, когда войска соперника выходят на поле («Готовься сражаться!»),
 * и пригодится при следующей встрече: соперников трое, и каждый попадается снова через раунд-другой.
 */
class FoeBook {
    class Seen(val round: Int, val units: List<FightUnit>)
    private val book = HashMap<Int, Seen>()

    fun clear() = book.clear()
    fun put(player: Int, round: Int, units: List<FightUnit>) { if (units.isNotEmpty()) book[player] = Seen(round, units) }
    fun get(player: Int?): Seen? = player?.let { book[it] }

    /** Каким состав станет к раунду [round]: за раунд соперник добавляет войско и поднимает звезду (среднее по записям каток). */
    fun expected(player: Int?, round: Int): List<FightUnit>? {
        val s = get(player) ?: return null
        val out = s.units.toMutableList()
        repeat((round - s.round).coerceIn(0, 4)) {
            if (out.size < cap(s.round + it + 1)) {
                val cell = (0..19).first { c -> out.none { u -> u.cell == c } }
                out += FightUnit("valkyrie", 1, cell)
            }
            val i = out.indices.filter { k -> out[k].stars < 3 }.minByOrNull { k -> out[k].stars } ?: return@repeat
            out[i] = out[i].copy(stars = out[i].stars + 1)
        }
        return out
    }

    companion object {
        /** Сколько войск выходит на поле в раунде. */
        fun cap(round: Int) = (round + 1).coerceIn(2, 6)

        fun team(units: List<FightUnit>): Team {
            val u = units.filter { it.id in S12.index }
            return Team(IntArray(u.size) { S12.index.getValue(u[it].id) }, IntArray(u.size) { u[it].stars.coerceIn(1, 4) }, IntArray(u.size) { u[it].cell })
        }
    }
}

/** Прогон боя «наши против соперника» в симуляторе. Это оценка: предметы и правители в ней не учтены. */
class FightCheck(seed: Long = 7L) {
    private val battle = Battle(seed)
    private val rng = Rng(seed + 1)
    private val rules = Rules()

    /** Доля побед 0..1. */
    fun chance(own: Team, foe: Team, fights: Int = 40): Float {
        if (own.size == 0) return 0f
        if (foe.size == 0) return 1f
        var x = 0f
        repeat(fights) { x += battle.fight(own, foe, rules.random(rng)) }
        return x / fights
    }

    /**
     * Лучшая перестановка: перебирает ходы «войско → свободная клетка», пока есть время [budgetMs].
     * Возвращает клетки в том же порядке, что [own], или null, если заметно лучше не стало.
     */
    fun arrange(own: Team, foe: Team, budgetMs: Long, movable: (Int) -> Boolean = { true }, moves: Int = 3): IntArray? {
        if (own.size == 0 || foe.size == 0) return null
        val idx = (0 until own.size).filter(movable); if (idx.isEmpty()) return null
        val end = System.currentTimeMillis() + budgetMs
        var best = own; var score = chance(own, foe, 40); val start = score
        while (System.currentTimeMillis() < end) {
            val t = best.copy(); val i = idx[rng.int(idx.size)]; val to = rng.int(20)
            if (to in t.cell) continue
            t.cell[i] = to
            if ((0 until t.size).count { t.cell[it] != own.cell[it] } > moves) continue
            val s = chance(t, foe, 24)
            // Удачный результат перепроверяем: короткий прогон шумит.
            if (s > score + 0.05f) { val again = chance(t, foe, 60); if (again > score + 0.03f) { best = t; score = again } }
        }
        return if (score > start + 0.06f) best.cell else null
    }
}
