package com.mergetacticsai.strategy

import com.mergetacticsai.map.HexCell
import com.mergetacticsai.map.PlacedUnit
import org.json.JSONObject

/** Готовый состав с расстановкой. strength — результат против других сильных составов на симуляторе (0..1). */
class MetaTeam(val strength: Double, val layout: Map<HexCell, PlacedUnit>) {
    val troops: Set<String> = layout.values.map { it.troopId }.toSet()
}

/**
 * Выбирает, какой из сильных составов собирать: учитывает и силу состава, и то, что уже куплено.
 * Составы лежат в assets/meta_s12.json (получены в tools/sim, с настоящей игрой не сверены).
 */
object MetaAdvisor {
    /** Насколько новый состав должен быть лучше, чтобы бросить текущий: без этого бот метался бы между сборками. */
    private const val SWITCH_MARGIN = 2.0
    private const val STRENGTH_WEIGHT = 6.0

    fun parse(text: String): List<MetaTeam> {
        val a = JSONObject(text).getJSONArray("teams")
        return (0 until a.length()).map { a.getJSONObject(it) }.filter { it.getString("stage").startsWith("late") }.map { o ->
            val u = o.getJSONArray("units")
            MetaTeam(o.getDouble("field"), (0 until u.length()).map { u.getJSONObject(it) }
                .associate { HexCell(it.getInt("row"), it.getInt("col")) to PlacedUnit(it.getString("id")) })
        }
    }

    /** [owned] — вес купленного: 1 за копию, 2 за 2★ (в копиях). */
    fun score(t: MetaTeam, owned: Map<String, Int>): Double =
        t.strength * STRENGTH_WEIGHT + t.troops.sumOf { id -> minOf(owned[id] ?: 0, 4).let { if (it == 0) 0.0 else 1.0 + 0.5 * (it - 1) } }

    /** [canSee] — войска, карточки которых бот умеет узнавать: состав с невидимой картой он никогда не соберёт. */
    fun pick(teams: List<MetaTeam>, owned: Map<String, Int>, current: MetaTeam?, canSee: (String) -> Boolean): MetaTeam? {
        val best = teams.filter { t -> t.troops.all(canSee) }.maxByOrNull { score(it, owned) } ?: return current
        if (current == null || current !in teams) return best
        return if (score(best, owned) > score(current, owned) + SWITCH_MARGIN) best else current
    }
}
