package com.mergetacticsai.strategy

import com.mergetacticsai.map.S12

/**
 * Разбор ошибок после катки: какие решения стоили дороже всего. Для каждого проигранного боя, где соперника удалось разглядеть, симулятор переигрывает бой
 * с другим решением — не продавать 2★ и выше, выставить другого со скамейки, занять пустое место, иначе расставить, иначе выбрать первую карточку, —
 * и сравнивает шансы. Цена — прибавка шанса, умноженная на здоровье, которое бот потерял в этом бою. Это оценка: капли от продажи тоже на что-то ушли,
 * поэтому «стоило» — верхняя граница. Чистая логика без Android.
 */
class Regrets(private val check: FightCheck = FightCheck(29L)) {
    class Sold(val id: String, val stars: Int, val at: String)
    class First(val options: List<String>, val taken: String, val stars: Int, val at: String)
    private class Fight(val round: Int, val own: List<FightUnit>, val bench: List<FightUnit>, val foe: List<FightUnit>, val cap: Int, val sold: List<Sold>, val first: First?, val at: String) { var lost = 0 }
    /** [cost] — здоровье, которого стоило решение. */
    class Case(val round: Int, val at: String, val did: String, val better: String, val was: Float, val could: Float, val cost: Float) {
        fun text(name: (String) -> String) = "р$round $at: ${fill(did, name)}. Для этого боя лучше: ${fill(better, name)}. Шанс ${(was * 100).toInt()} % → ${(could * 100).toInt()} %, цена ${"%.1f".format(java.util.Locale.US, cost)} здоровья"
        private fun fill(s: String, name: (String) -> String) = Regex("""\{([a-z_]+)\}""").replace(s) { "«${name(it.groupValues[1])}»" }
    }

    private val fights = ArrayList<Fight>()
    private val sold = ArrayList<Sold>()
    private var first: First? = null
    fun clear() { fights.clear(); sold.clear(); first = null }

    fun sold(id: String?, stars: Int, at: String) { if (id != null && stars >= 2 && id in S12.index) sold += Sold(id, stars, at) }
    fun first(options: List<String>, taken: String, stars: Int, at: String) { first = First(options, taken, stars, at) }

    /** Начало боя. Проданное с прошлого боя относится к этому. */
    fun fight(round: Int, own: List<FightUnit>, bench: List<FightUnit>, foe: List<FightUnit>, cap: Int, at: String) {
        fights += Fight(round, own.filter { it.id in S12.index }, bench.filter { it.id in S12.index }, foe, cap, sold.toList(), first, at); sold.clear(); first = null
    }

    /** Сколько здоровья отнял последний бой. */
    fun result(lost: Int) { fights.lastOrNull()?.lost = lost }

    private fun weight(u: FightUnit) = Power.unit[S12.index.getValue(u.id) * 4 + u.stars.coerceIn(1, 4) - 1]
    private fun team(l: List<FightUnit>) = FoeBook.team(l)

    /** Лучшее место для [u]: свободное или вместо одного из трёх слабейших. Возвращает шанс и кого заменили. */
    private fun with(own: List<FightUnit>, foe: List<FightUnit>, u: FightUnit, cap: Int, n: Int): Pair<Float, FightUnit?> {
        val e = team(foe)
        if (own.size < cap) { val far = S12.troops[S12.index.getValue(u.id)].range > 1; val c = (if (far) (15..19) + (10..14) else (0..4) + (5..9)).firstOrNull { x -> own.none { it.cell == x } } ?: 19; return check.chance(team(own + u.copy(cell = c)), e, n) to null }
        // Такое же войско на поле второй раз не поставить: оно бы слилось.
        return own.sortedBy { weight(it) }.take(3).map { v -> check.chance(team(own.map { if (it === v) u.copy(cell = v.cell) else it }), e, n) to v }.maxByOrNull { it.first } ?: (0f to null)
    }

    fun cases(n: Int = 120): List<Case> {
        val out = ArrayList<Case>()
        for (f in fights) {
            if (f.lost <= 0 || f.own.isEmpty() || f.foe.isEmpty() || f.foe.any { it.id !in S12.index }) continue
            val e = team(f.foe); val base = check.chance(team(f.own), e, n * 2)
            fun add(at: String, did: String, better: String, p: Float) { if (p - base >= MIN) out += Case(f.round, at, did, better, base, p, (p - base) * f.lost) }
            f.sold.filter { s -> (f.own + f.bench).none { it.id == s.id && it.stars >= s.stars } }.distinctBy { it.id to it.stars }.map { s -> s to with(f.own, f.foe, FightUnit(s.id, s.stars, 0), f.cap, n) }.maxByOrNull { it.second.first }?.let { (s, r) ->
                add(s.at, "продал {${s.id}} ${s.stars}★", "оставить" + (r.second?.let { " и выставить вместо {${it.id}} ${it.stars}★" } ?: " и поставить на пустое место"), r.first) }
            f.bench.map { b -> b to with(f.own, f.foe, b, f.cap, n) }.maxByOrNull { it.second.first }?.let { (b, r) ->
                add(f.at, "оставил на скамейке {${b.id}} ${b.stars}★", (r.second?.let { "выставить вместо {${it.id}} ${it.stars}★" } ?: "поставить на пустое место"), r.first) }
            if (f.own.size < f.cap && f.bench.isEmpty()) with(f.own, f.foe, FightUnit("knight", 1, 0), f.cap, n).let { r -> add(f.at, "вышел неполным составом: ${f.own.size} из ${f.cap}", "докупить хотя бы {knight} 1★ вместо прокрутки", r.first) }
            f.first?.let { q -> q.options.filter { it != q.taken && it in S12.index }.map { o -> o to with(f.own.filter { it.id != q.taken || it.stars != q.stars }, f.foe, FightUnit(o, q.stars, 0), f.cap, n) }.maxByOrNull { it.second.first }?.let { (o, r) -> add(q.at, "первой взял {${q.taken}} ${q.stars}★", "взять {$o}", r.first) } }
            check.arrange(team(f.own), e, 120L, moves = 3)?.let { c -> val t = team(f.own).copy(); for (i in c.indices) t.cell[i] = c[i]; add(f.at, "расставил {${f.own.first().id}} и остальных на прежние места", "переставить: " + f.own.indices.filter { c[it] != f.own[it].cell }.joinToString(", ") { "{${f.own[it].id}} в ряд ${c[it] / 5 + 1}, клетку ${c[it] % 5 + 1}" }, check.chance(t, e, n * 2)) }
        }
        return out.sortedByDescending { it.cost }
    }

    /** Три самых дорогих решения катки, не больше двух на один бой. */
    fun top(k: Int = 3): List<Case> { val r = HashMap<Int, Int>(); return cases().filter { c -> r.merge(c.round, 1, Int::plus)!! <= 2 }.take(k) }

    private companion object { const val MIN = 0.07f }
}
