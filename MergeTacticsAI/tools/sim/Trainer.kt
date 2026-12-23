import com.mergetacticsai.map.*
import java.util.Random

/** Эволюционный подбор состава и расстановки на симуляторе. Запуск: см. tools/sim/run.sh */
private const val SIZE = 6
private const val BUDGET = 19
private val ids = SimStats.table.keys.sorted()
private val cells = HexMap.ownCells
private val rnd = Random(1)
private var battles = 0

private typealias Team = Map<HexCell, PlacedUnit>

private fun cost(t: Team) = t.values.sumOf { SimStats.table.getValue(it.troopId).cost }

private fun randomTeam(): Team {
    while (true) {
        val t = cells.shuffled(rnd).take(SIZE).zip(ids.shuffled(rnd).take(SIZE).map { PlacedUnit(it) }).toMap()
        if (cost(t) <= BUDGET) return t
    }
}

private fun mutate(t: Team): Team {
    while (true) {
        val m = LinkedHashMap(t)
        val cell = m.keys.toList()[rnd.nextInt(m.size)]
        val unit = m.remove(cell)!!
        if (rnd.nextBoolean()) {
            m[cells.filter { it !in m }.shuffled(rnd).first()] = unit
        } else {
            val used = m.values.map { it.troopId }.toSet()
            m[cell] = PlacedUnit(ids.filter { it !in used }.shuffled(rnd).first())
        }
        if (cost(m) <= BUDGET) return m
    }
}

private fun score(t: Team, foes: List<Team>): Float {
    var s = 0f
    for (f in foes) {
        val r = Simulator.fight(t, f)
        battles++
        s += if (r.ownWon) 1f else if (r.enemyWon) 0f else 0.5f
    }
    return s / foes.size
}

fun main() {
    var population = List(80) { randomTeam() }
    val champions = ArrayList<Team>()
    repeat(60) { gen ->
        val foes = List(40) { randomTeam() } + champions.takeLast(20)
        val ranked = population.map { it to score(it, foes) }.sortedByDescending { it.second }
        champions.add(ranked.first().first)
        val best = ranked.take(20).map { it.first }
        population = best + List(50) { mutate(best[rnd.nextInt(best.size)]) } + List(10) { randomTeam() }
        if (gen % 10 == 9) println("поколение ${gen + 1}: лучший ${"%.0f".format(ranked.first().second * 100)}%, боёв $battles")
    }
    // Проверка на соперниках, которых при обучении не было.
    val exam = List(300) { randomTeam() } + champions
    val top = population.take(20).plus(champions.takeLast(20)).distinct()
        .map { it to score(it, exam) }.sortedByDescending { it.second }
        .distinctBy { p -> p.first.values.map { it.troopId }.sorted() }.take(5)
    println("Всего боёв: $battles")
    for ((team, s) in top) {
        println("${"%.0f".format(s * 100)}% (эликсир ${cost(team)}): " +
            team.entries.sortedBy { it.key.row * 10 + it.key.col }.joinToString { "${it.value.troopId}@${HexMap.label(it.key)}" })
    }
}
