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
    /** Сколько копий каждого войска держат соперники, которых мы видели не раньше четырёх раундов назад: магазин общий, и этих копий в нём уже нет. */
    fun copies(round: Int): IntArray = IntArray(S12.troops.size).also { c -> for (s in book.values) if (round - s.round <= 4) for (u in s.units) S12.index[u.id]?.let { c[it] += 1 shl (u.stars.coerceIn(1, 4) - 1) } }

    fun get(player: Int?): Seen? = player?.let { book[it] }

    /** Каким состав станет к раунду [round]: за раунд соперник добавляет войско и поднимает звезду (среднее по записям каток). */
    fun expected(player: Int?, round: Int): List<FightUnit>? {
        val s = get(player) ?: return null
        val out = known(s.units).toMutableList()
        // Эликсирный дракон даёт на одно войско больше обычного: лишнее место останется у соперника до конца катки.
        val more = (out.size - cap(s.round)).coerceIn(0, 1)
        repeat((round - s.round).coerceIn(0, 4)) {
            if (out.size < cap(s.round + it + 1) + more) {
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

        /** Кто есть кто: [now] — войска соперника без имён (клетка и звёзды), [old] — его состав с прошлой встречи. Сначала по клетке, потом по звёздам. */
        fun match(old: List<FightUnit>, now: List<FightUnit>): List<FightUnit> {
            val rest = old.filter { it.id != "?" }.toMutableList(); val out = now.toMutableList()
            for (u in now) if (u.id != "?") rest.firstOrNull { it.id == u.id }?.let { rest -= it }
            for (i in out.indices) if (out[i].id == "?") rest.firstOrNull { it.cell == out[i].cell && it.stars <= out[i].stars }?.let { out[i] = out[i].copy(id = it.id); rest -= it }
            for (i in out.indices.sortedByDescending { out[it].stars }) if (out[i].id == "?") rest.filter { it.stars <= out[i].stars }.maxByOrNull { it.stars }?.let { out[i] = out[i].copy(id = it.id); rest -= it }
            return out
        }

        /** Неузнанное войско считаем середняком: пропустить его — значит переоценить себя. Чучело — не боец. */
        fun known(units: List<FightUnit>) = units.filter { it.id != com.mergetacticsai.vision.UnitEyes.DUMMY }.map { if (it.id in S12.index) it else it.copy(id = "valkyrie") }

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
    /** Модификатор катки: «Зелье роста» и «Последний герой» меняют сам бой. */
    var mod: Mod = Mod.NONE; set(v) { field = v; rules.potion = v == Mod.MONSTER_DRINK; rules.lastHero = v == Mod.LAST_STAND }

    /** Доля побед 0..1. */
    fun chance(own: Team, foe: Team, fights: Int = 40): Float {
        if (own.size == 0) return 0f
        if (foe.size == 0) return 1f
        var x = 0f
        repeat(fights) { x += battle.fight(own, foe, rules.random(rng)) }
        return x / fights
    }

    /** Доля побед против нескольких вариантов состава соперника. */
    private fun chance(own: Team, foes: List<Team>, fights: Int): Float { var x = 0f; for (i in 0 until fights) x += battle.fight(own, foes[i % foes.size], rules.random(rng)); return x / fights }

    /** Как соперник может измениться за последние секунды: часть войск другая, часть переставлена. */
    private fun variant(t: Team): Team {
        val o = t.copy()
        for (i in 0 until o.size) {
            if (rng.range(0f, 1f) < DOUBT) { if (rng.int(2) == 0) o.star[i] = maxOf(1, o.star[i] - 1) else o.unit[i] = Hand.POOL[rng.int(Hand.POOL.size)] }
            if (rng.range(0f, 1f) < DOUBT) { val to = rng.int(20); if (to !in o.cell) o.cell[i] = to }
        }
        return o
    }
    companion object { private const val DOUBT = 0.2f }

    /**
     * Кого поставить на особую клетку [cell]: [kind] 1 — пружина (прыжок в тыл), 2 — невидимость. Кто стоял на ней, меняется с ним местами.
     * Возвращает номер войска или null, если пустая клетка не хуже. Правила вроде «лучшего стрелка» проигрывают: в самоигре невидимость для него
     * отнимала 1,8 % побед, а выбор симулятором против увиденного соперника прибавлял.
     */
    fun stand(own: Team, foe: Team, cell: Int, kind: Int, fights: Int = 90, movable: (Int) -> Boolean = { true }): Int? {
        if (own.size == 0 || foe.size == 0) return null
        val foes = listOf(foe) + List(5) { variant(foe) }
        val was = (0 until own.size).firstOrNull { own.cell[it] == cell }
        fun put(i: Int) = own.copy().also { t -> if (was != null && was != i) t.cell[was] = own.cell[i]; t.cell[i] = cell; t.tiled = i; t.tile = kind }
        val base = chance(if (was != null) put(was) else own, foes, fights)
        val c = (0 until own.size).filter { movable(it) || it == was }.map { it to chance(put(it), foes, fights / 2) }.sortedByDescending { it.second }.take(2).map { (i, _) -> i to chance(put(i), foes, fights) }.maxByOrNull { it.second } ?: return null
        return if (c.second > base + .04f) c.first else was
    }

    /**
     * Лучшая перестановка: перебирает ходы «войско → свободная клетка», пока есть время [budgetMs].
     * Проверяем не только на увиденном составе, но и на пяти похожих: соперник ещё успеет что-то поменять. Когда меняется треть войск,
     * без этого запаса место ухудшалось (+0,022), с ним — улучшилось (−0,034).
     * Возвращает клетки в том же порядке, что [own], или null, если заметно лучше не стало.
     */
    fun arrange(own: Team, foe: Team, budgetMs: Long, movable: (Int) -> Boolean = { true }, moves: Int = 3, free: (Int) -> Boolean = { true }): IntArray? {
        if (own.size == 0 || foe.size == 0) return null
        val idx = (0 until own.size).filter(movable); if (idx.isEmpty()) return null
        val end = System.currentTimeMillis() + budgetMs
        val foes = listOf(foe) + List(5) { variant(foe) }
        var best = own; var score = chance(own, foes, 40); val start = score
        while (System.currentTimeMillis() < end) {
            val t = best.copy(); val i = idx[rng.int(idx.size)]; val to = rng.int(20)
            if (to in t.cell || !free(to)) continue
            t.cell[i] = to
            if ((0 until t.size).count { t.cell[it] != own.cell[it] } > moves) continue
            val s = chance(t, foes, 24)
            // Удачный результат перепроверяем: короткий прогон шумит.
            if (s > score + 0.05f) { val again = chance(t, foes, 60); if (again > score + 0.03f) { best = t; score = again } }
        }
        return if (score > start + 0.06f) best.cell else null
    }
}
