import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
import com.mergetacticsai.strategy.Build
import java.io.File

/**
 * Проверка прокрутки: целый матч по раундам — магазин, скамейка, слияния, продажа. Правила сняты с записи матчей 12-го сезона:
 * покупка меняет весь магазин, +5 эликсира за раунд, размер команды 2,3,4,5,6,6,6, слияние +1 (Императрица ещё +1, до 5 за раунд).
 * Время действий и длина фаз — тоже по записи. Пул карт считаем бесконечным.
 */
class Match(seed: Long, val teams: List<MetaTeam>) {
    val r = Rng(seed)
    class Un(val id: Int, var star: Int)
    val bench = arrayOfNulls<Un>(5); val board = ArrayList<Un>(); var elixir = 0; var shop = IntArray(3); var bonus = 0; var cap = 2
    var team: MetaTeam? = null; var spins = 0; var merges = 0
    fun id(u: Int) = S12.troops[u].id
    fun roll() { do { shop = IntArray(3) { shopPool[r.int(shopPool.size)] } } while (shop.toSet().size < 3) }
    fun has(u: Int) = board.any { it.id == u && it.star == 1 } || bench.any { it?.id == u && it.star == 1 }
    fun owned() = HashMap<String, Int>().also { m -> (bench.filterNotNull() + board).forEach { m.merge(id(it.id), 1 shl (it.star - 1), Int::plus) } }
    fun build(): Build { team = MetaAdvisor.pick(teams, owned(), team) { true }; return Build(emptySet(), team!!.troops) }
    fun buy(i: Int): Boolean {
        val u = shop[i]; val c = S12.troops[u].cost; if (c > elixir) return false
        var n = Un(u, 1); val slot = bench.indexOfFirst { it == null }
        if (slot < 0 && !has(u)) return false
        elixir -= c; spins++
        while (true) {
            val b = board.firstOrNull { it.id == n.id && it.star == n.star && it !== n && it.star < 4 }
            val k = bench.indexOfFirst { it != null && it !== n && it.id == n.id && it.star == n.star && it.star < 4 }
            if (b != null) { b.star++; bench.indexOfFirst { it === n }.let { if (it >= 0) bench[it] = null }; merged(); n = b }
            else if (k >= 0) { bench[k]!!.star++; bench.indexOfFirst { it === n }.let { if (it >= 0) bench[it] = null }; merged(); n = bench[k]!! }
            else break
        }
        if (board.none { it === n } && bench.none { it === n }) bench[slot] = n
        roll(); return true
    }
    private fun merged() { merges++; elixir += 1; if (bonus < 5) { bonus++; elixir++ } }
    fun sell(s: Int) { val u = bench[s]!!; elixir += SpinPlanner.refund(S12.troops[u.id].cost, u.star); bench[s] = null }
    /** Расстановка общая для обеих логик: свободные места, затем замена лишних на войска сборки и слабых на сильных. */
    fun place(b: Build) {
        fun w(u: Un) = (if (id(u.id) in b.troops) 1000 else 0) + S12.troops[u.id].cost * (1 shl (u.star - 1))
        while (true) {
            val k = (0..4).filter { bench[it] != null && board.none { x -> x.id == bench[it]!!.id } }.maxByOrNull { w(bench[it]!!) } ?: return
            if (board.size < cap) { board += bench[k]!!; bench[k] = null; continue }
            val v = board.minByOrNull { w(it) }!!
            if (w(v) >= w(bench[k]!!)) return
            board.remove(v); board += bench[k]!!; bench[k] = v
        }
    }
    fun toTeam(): Team {
        val free = (0..23).toMutableList(); val cells = IntArray(board.size); val t = team!!
        val spot = t.layout.entries.associate { it.value.troopId to (it.key.row - 4) * 6 + it.key.col }
        board.forEachIndexed { i, u -> val c = spot[id(u.id)]; if (c != null && c in free) { cells[i] = c; free.remove(c) } else cells[i] = -1 }
        board.forEachIndexed { i, u -> if (cells[i] < 0) { val rows = if (S12.troops[u.id].range > 1) free.filter { it >= 12 } else free.filter { it < 12 }; cells[i] = rows[r.int(rows.size)]; free.remove(cells[i]) } }
        return Team(board.map { it.id }.toIntArray(), board.map { it.star }.toIntArray(), cells)
    }
}
val shopPool = S12.troops.indices.filter { !S12.troops[it].quest }
/** Доход за раунд; второй аргумент запуска после числа матчей. */
var INCOME = 5
val SECS = floatArrayOf(12f, 18f, 24f, 30f, 35f, 40f, 40f); val CAP = intArrayOf(2, 3, 4, 5, 6, 6, 6)

typealias Policy = (Match, Build, Int) -> Float

/** Новая прокрутка. Возвращает потраченные секунды, 0 — ждать нечего. */
val spin: Policy = { m, b, _ ->
    val cards = (0..2).map { i -> val t = S12.troops[m.shop[i]]; SpinCard(i, t.id, t.cost, t.cost <= m.elixir, m.has(m.shop[i]), t.id in b.troops) }
    val arrows = cards.filter { it.arrow }.map { it.id }
    val be = m.bench.mapIndexed { i, u -> u?.let { val t = S12.troops[it.id]; SpinUnit(i, t.id, t.cost, it.star, t.id in b.troops, it.star == 1 && t.id in arrows) } }
    when (val a = SpinPlanner.decide(cards, be, m.owned(), m.elixir)) {
        is SpinAction.Buy -> if (m.buy(a.index)) 1.3f else 0f
        is SpinAction.Sell -> { m.sell(a.slot); 0.8f }
        is SpinAction.Wait, is SpinAction.SellField -> 0f
    }
}

/** Прежняя логика LocalLoop. [blind] — как было на телефоне в 12-м сезоне: 2★ не видны, при полном поле бот останавливался. */
fun old(blind: Boolean): Policy = f@{ m, b, round ->
    if (blind && m.board.size >= m.cap) return@f 0f
    val cards = (0..2).map { i -> val t = S12.troops[m.shop[i]]; ShopCard(i, m.shop[i] * 0x1111111L * 7919, t.cost, "", t.id, t.cost <= m.elixir, m.has(m.shop[i]), true) }
    val be = m.bench.mapIndexed { i, u -> u?.let { val t = S12.troops[it.id]; BenchUnit(i, it.id * 0x1111111L * 7919, t.cost, "", t.id, it.star > 1 && !blind) } }
    val full = be.all { it != null }; val sig = cards.filter { it.arrow }.map { it.troopId }
    fun ok(u: BenchUnit) = u.troopId !in sig
    val broke = cards.none { it.affordable }
    val loose = be.filterNotNull().filter(::ok)
    val plan = if (round > 0 && cards.any { it.arrow && !it.affordable }) loose.sortedWith(compareByDescending<BenchUnit> { it.twoStar }.thenByDescending { it.cost }).firstOrNull()?.slot else null
    val cash = if (broke) loose.firstOrNull { it.twoStar }?.slot else null
    val stuck = if (full) loose.minWithOrNull(compareBy({ it.troopId in b.troops }, { !it.twoStar }, { it.cost }))?.slot else null
    val s = plan ?: CycleStrategy.pickSell(be, emptyList(), b) ?: cash ?: stuck
    if (s != null && (s == plan || be[s]!!.twoStar || full || cards.any { it.arrow && !it.affordable })) { m.sell(s); return@f 0.9f }
    val room = !full
    if (cards.none { it.affordable && (room || it.arrow) }) return@f 0f
    val lines = (m.bench.filterNotNull() + m.board).filter { it.star < 3 }.groupBy { it.id }.map { (u, l) -> Line(m.id(u), m.id(u), "", S12.troops[u].cost, l.count { it.star == 1 }, l.count { it.star == 2 }) }
    val env = Env(m.elixir, 5, 7 - round, 3)
    val d = AdaptivePlanner.decide(cards, cards.map { it.troopId!! }, lines, b, room, env, emptySet(), emptyMap())
    val pick = cards.indexOfFirst { it.arrow && it.affordable }.takeIf { it >= 0 } ?: d.index ?: (if (room) cards.filter { it.affordable }.minByOrNull { it.cost!! }?.index else null) ?: return@f 0f
    if (m.buy(pick)) 1.3f else 0f
}

fun play(seed: Long, teams: List<MetaTeam>, p: Policy): Pair<List<Team>, Match> {
    val m = Match(seed, teams); val out = ArrayList<Team>()
    for (round in 0..6) {
        m.elixir += INCOME; m.bonus = 0; m.cap = CAP[round]; if (round == 0) m.roll()
        var t = SECS[round]
        while (t > 0) { val b = m.build(); m.place(b); val dt = p(m, b, round); if (dt <= 0f) break; t -= dt }
        m.place(m.build()); out += m.toTeam()
    }
    return out to m
}

object Economy {
    @JvmStatic fun main(a: Array<String>) {
        val teams = MetaAdvisor.parse(File(a[0]).readText()); val n = a[1].toInt(); INCOME = a.getOrNull(2)?.toInt() ?: 5
        val ps = listOf("новая прокрутка" to spin, "старая логика, если бы видела всё" to old(false), "старая как на телефоне" to old(true))
        val res = ps.map { (nm, p) -> nm to (0 until n).map { play(1000L + it, teams, p) } }
        for ((nm, l) in res) {
            println("$nm: покупок за матч ${"%.0f".format(l.map { it.second.spins }.average())}, слияний ${"%.0f".format(l.map { it.second.merges }.average())}, " +
                "войск сборки в конце ${"%.1f".format(l.map { q -> q.second.board.count { q.second.id(it.id) in q.second.team!!.troops } }.average())}/6, сумма звёзд ${"%.1f".format(l.map { q -> q.second.board.sumOf { it.star } }.average())}")
        }
        val rules = Rules(); val rr = Rng(5); val bt = Battle(9)
        for (k in 1..2) println("новая против «${ps[k].first}», победы по раундам: " + (0..6).joinToString(" ") { rd ->
            var x = 0f; for (i in 0 until n) x += bt.fight(res[0].second[i].first[rd], res[k].second[(i * 7 + 3) % n].first[rd], rules.random(rr)); "${"%.0f".format(x / n * 100)}%" })
    }
}
