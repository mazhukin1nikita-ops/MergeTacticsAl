package com.mergetacticsai.map

/**
 * Симулятор боя на гексовой сетке: войска идут к ближайшему врагу и бьют со своей дальности.
 * ВАЖНО: с настоящей игрой не сверен. Способности войск, правители и модификаторы не моделируются.
 * Из свойств учтены благородные, лес, клан (только лечение) и боссы — см. [Effects].
 */
object SimStats {
    class S(val cost: Int, val trait: String, val hp: Float, val damage: Float, val hitSec: Float, val range: Int)

    /** HP, урон, секунды между ударами, дальность: crtactics.com/wiki (mini_pekka — seemeta.com). Сезон не подтверждён. */
    val table: Map<String, S> = mapOf(
        "archer" to S(2, "clan", 512f, 89f, 1.00f, 4),
        "barbarian" to S(2, "clan", 896f, 102f, 1.00f, 1),
        "knight" to S(2, "noble", 1280f, 64f, 1.66f, 1),
        "spear_goblin" to S(2, "goblin", 384f, 192f, 1.66f, 3),
        "dart_goblin" to S(2, "goblin", 677f, 85f, 0.83f, 5),
        "royal_ghost" to S(2, "undead", 883f, 121f, 0.90f, 1),
        "princess" to S(2, "noble", 661f, 176f, 2.50f, 6),
        "musketeer" to S(3, "noble", 984f, 98f, 1.66f, 3),
        "valkyrie" to S(3, "clan", 1354f, 135f, 1.66f, 1),
        "giant_skeleton" to S(3, "undead", 1047f, 57f, 1.66f, 1),
        "bandit" to S(3, "forest", 883f, 88f, 1.11f, 1),
        "baby_dragon" to S(3, "forest", 832f, 165f, 2.50f, 3),
        "witch" to S(3, "undead", 756f, 93f, 2.00f, 4),
        "golden_knight" to S(4, "noble", 1280f, 149f, 1.25f, 1),
        "archer_queen" to S(4, "clan", 906f, 96f, 1.25f, 4),
        "goblin_machine" to S(4, "goblin", 1213f, 88f, 1.00f, 1),
        "skeleton_king" to S(4, "undead", 1493f, 192f, 2.00f, 1),
        "mini_pekka" to S(5, "boss", 500f, 224f, 1.66f, 1),
        "pekka" to S(5, "boss", 1396f, 384f, 2.50f, 1),
        "mega_knight" to S(5, "boss", 1655f, 110f, 1.66f, 1),
    )
}

class SimResult(val ownWon: Boolean, val enemyWon: Boolean, val seconds: Float)

object Simulator {
    private const val DT = 0.1f
    private const val MAX_T = 45f
    /** Допущения: сколько секунд занимает шаг на клетку и во сколько раз растут HP и урон за звезду. */
    private const val STEP_SEC = 0.6f
    private const val STAR = 1.8f

    private class U(var cell: HexCell, val own: Boolean, val s: SimStats.S, var hp: Float, val maxHp: Float,
                    val dmg: Float, val hitSec: Float, val heal: Float) {
        var wait = 0f
        var healed = false
        val alive get() = hp > 0f
    }

    /** Переносит расстановку с вашей половины на половину противника (поворот на 180°). */
    fun mirror(c: HexCell) = HexCell(HexMap.ROWS - 1 - c.row, HexMap.COLS - 1 - c.col)

    /** [own] и [enemy] — расстановки в клетках своей (нижней) половины; противник разворачивается сам. */
    fun fight(own: Map<HexCell, PlacedUnit>, enemy: Map<HexCell, PlacedUnit>): SimResult {
        fun side(units: Map<HexCell, PlacedUnit>, isOwn: Boolean): List<U> {
            val known = units.values.filter { it.troopId in SimStats.table }
            val ctx = CombatContext(traitOf = known.associate { it.troopId to SimStats.table.getValue(it.troopId).trait })
            val b = Effects.sideBonus(known, ctx)
            return units.mapNotNull { (cell, p) ->
                val s = SimStats.table[p.troopId] ?: return@mapNotNull null
                var star = 1f
                repeat(p.stars - 1) { star *= STAR }
                val hp = s.hp * star * (1f + if (s.trait == "boss") b.bossHp else 0f)
                // Снижение получаемого урона («благородные») переводим в прибавку эффективного HP.
                val eff = hp / (1f - b.taken)
                U(if (isOwn) cell else mirror(cell), isOwn, s, eff, eff, s.damage * star * (1f + b.damage),
                    s.hitSec / (1f + b.attackSpeed), b.healShare)
            }
        }
        val a = side(own, true)
        val e = side(enemy, false)
        val all = ArrayList<U>(a.size + e.size)
        // Чередуем стороны, чтобы ни у кого не было постоянного преимущества хода.
        for (i in 0 until maxOf(a.size, e.size)) { a.getOrNull(i)?.let(all::add); e.getOrNull(i)?.let(all::add) }

        val damage = FloatArray(all.size)
        val taken = HashSet<HexCell>()
        all.forEach { taken.add(it.cell) }
        var t = 0f
        while (t < MAX_T && a.any { it.alive } && e.any { it.alive }) {
            damage.fill(0f)
            for (u in all) {
                if (!u.alive) continue
                if (u.wait > 0f) u.wait -= DT
                var target = -1
                var best = Int.MAX_VALUE
                for (i in all.indices) {
                    val v = all[i]
                    if (v.own == u.own || !v.alive) continue
                    val d = HexMap.distance(u.cell, v.cell)
                    if (d < best || (d == best && v.hp < all[target].hp)) { best = d; target = i }
                }
                if (target < 0 || u.wait > 0.0001f) continue
                if (best <= u.s.range) {
                    damage[target] += u.dmg
                    u.wait = u.hitSec
                } else {
                    val goal = all[target].cell
                    val next = HexMap.neighbors(u.cell).filter { it !in taken }.minByOrNull { HexMap.distance(it, goal) }
                    if (next != null && HexMap.distance(next, goal) <= best) {
                        taken.remove(u.cell); taken.add(next); u.cell = next
                        u.wait = STEP_SEC
                    }
                }
            }
            for (i in all.indices) {
                val u = all[i]
                if (damage[i] <= 0f) continue
                u.hp -= damage[i]
                if (!u.alive) taken.remove(u.cell)
                else if (u.s.trait == "clan" && !u.healed && u.heal > 0f && u.hp < u.maxHp / 2) {
                    u.healed = true
                    u.hp = minOf(u.maxHp, u.hp + u.maxHp * u.heal)
                }
            }
            t += DT
        }
        val ownAlive = a.any { it.alive }
        val enemyAlive = e.any { it.alive }
        return SimResult(ownAlive && !enemyAlive, enemyAlive && !ownAlive, t)
    }
}
