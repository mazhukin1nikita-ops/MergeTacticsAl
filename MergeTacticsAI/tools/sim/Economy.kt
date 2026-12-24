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
    var team: MetaTeam? = null; var spins = 0; var sellVictim=0; var left=0f; val mr=IntArray(7); var merges = 0
    fun id(u: Int) = S12.troops[u].id
    fun roll() { do { shop = IntArray(3) { shopPool[r.int(shopPool.size)] } } while (shop.toSet().size < 3) }
    fun has(u: Int) = board.any { it.id == u && it.star == 1 } || bench.any { it?.id == u && it.star == 1 }
    fun owned() = HashMap<String, Int>().also { m -> (bench.filterNotNull() + board).forEach { m.merge(id(it.id), 1 shl (it.star - 1), Int::plus) } }
    fun build(): Build { team = MetaAdvisor.pick(teams, owned(), team) { true }; return Build(emptySet(), team!!.troops) }
    fun buy(i: Int): Boolean {
        val u = shop[i]; val c = S12.troops[u].cost; if (c > elixir) return false
        var n = Un(u, 1); val slot = bench.indexOfFirst { it == null }
        if (slot < 0 && board.size >= cap && !has(u)) return false
        elixir -= c; spins++
        while (true) {
            val b = board.firstOrNull { it.id == n.id && it.star == n.star && it !== n && it.star < 4 }
            val k = bench.indexOfFirst { it != null && it !== n && it.id == n.id && it.star == n.star && it.star < 4 }
            if (b != null) { b.star++; bench.indexOfFirst { it === n }.let { if (it >= 0) bench[it] = null }; merged(); n = b }
            else if (k >= 0) { bench[k]!!.star++; bench.indexOfFirst { it === n }.let { if (it >= 0) bench[it] = null }; merged(); n = bench[k]!! }
            else break
        }
        if (board.none { it === n } && bench.none { it === n }) { if (board.size < cap) board += n else bench[slot] = n }
        roll(); return true
    }
    private fun merged() { merges++; elixir += 1; if (bonus < 5) { bonus++; elixir++ } }
    fun sell(s: Int) { val u = bench[s]!!; elixir += SpinPlanner.refund(S12.troops[u.id].cost, u.star); bench[s] = null }
    /** Одно действие расстановки со временем: 0 — нечего. [swap] — менять ли слабых на сильных. */
    fun w(u: Un, b: Build) = (if (id(u.id) in b.troops && !raw) 1000 else 0) + S12.troops[u.id].cost * (1 shl (2 * (u.star - 1)))
    var raw = false
    fun place(b: Build, swap: Boolean): Float {
        val k = (0..4).filter { bench[it] != null && (raw || board.none { x -> x.id == bench[it]!!.id }) }.maxByOrNull { w(bench[it]!!,b) } ?: return 0f
        if (board.size < cap) { board += bench[k]!!; bench[k] = null; return 0.8f }
        if (!swap) return 0f
        val v = board.minByOrNull { w(it,b) }!!
        if (w(v,b) >= w(bench[k]!!,b)) return 0f
        board.remove(v); board += bench[k]!!; bench[k] = null; elixir += SpinPlanner.refund(S12.troops[v.id].cost, v.star)
        return 1.9f
    }
    fun toTeam(): Team {
        val free = (0..19).toMutableList(); val cells = IntArray(board.size); val t = team!!
        val spot = t.layout.entries.associate { it.value.troopId to (it.key.row - 4) * 5 + it.key.col }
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




val GOB=setOf("goblins","spear_goblin","dart_goblin","goblin_machine","goblin_demolisher")
var ACT=1.3f; var SELL=1.1f
fun fieldSpin(circle:Int, tail0:Float, r6:Float=-1f, soft:Float=0f, prot:Int=99, gob:Boolean=false, pb:Int=99, goal:Int=999, rawTail:Boolean=true, tailBuy:Boolean=true): Policy = p@{ m, b, round ->
    val tail = if (round==5 && r6>=0f) r6 else tail0
    val on = round < circle && m.merges < goal && !(round==5 && r6>=0f && m.left<=r6)
    m.raw = on && rawTail
    if (!on || m.left <= tail || m.board.size<m.cap) { val d=m.place(b, !on || m.left<=tail); if (d>0f) return@p d }
    val cards = (0..2).map { i -> val t = S12.troops[m.shop[i]]; SpinCard(i, t.id, t.cost, t.cost <= m.elixir, m.has(m.shop[i]), t.id in b.troops, when { gob && t.id=="spear_goblin" -> 2; gob && round<3 && t.id in GOB && m.owned().keys.count{it in GOB}<2 -> 1; round>=pb && t.id in b.troops && m.elixir>=t.cost+2 -> 1; else -> 0 }) }
    val arrows = cards.filter { it.arrow }.map { it.id }
    fun un(i:Int,u:Match.Un):SpinUnit { val t = S12.troops[u.id]; return SpinUnit(i, t.id, t.cost, u.star, t.id in b.troops, u.star == 1 && t.id in arrows, (round>=prot && t.id in b.troops && u.star>=2) || (gob && round<3 && t.id in GOB && (u.star==1 || m.left<soft) && m.owned().keys.count{it in GOB}<=2)) }
    val be = m.bench.mapIndexed { i, u -> u?.let { un(i,it) } }
    val fl = m.board.mapIndexed { i,u -> un(i,u) }
    val room = m.board.size < m.cap
    val c = if (!on) null else if (m.left > tail) SpinPlanner.cycle(cards, be, fl, m.elixir, room, m.left<soft, DEEP && round>=3) else if (tailBuy) SpinPlanner.cycle(cards, be, emptyList(), m.elixir, room) else null
    when (val a = c ?: if (on) SpinAction.Wait("") else SpinPlanner.decide(cards, be, m.owned(), m.elixir, fl, m.left < 4f)) {
        is SpinAction.Buy -> if (m.buy(a.index)) ACT else 0f
        is SpinAction.Sell -> { m.sell(a.slot); SELL }
        is SpinAction.SellField -> { val u=m.board.removeAt(a.cell); m.elixir += SpinPlanner.refund(S12.troops[u.id].cost, u.star); SELL }
        is SpinAction.Wait -> 0f
    }
}

fun battle(m:Match, round:Int, goal:Int) { var t=18f
    while(t>0){ val b=m.build(); val cards = (0..2).map { i -> val t = S12.troops[m.shop[i]]; SpinCard(i, t.id, t.cost, t.cost <= m.elixir, m.has(m.shop[i]), t.id in b.troops, if(t.id=="spear_goblin") 2 else 0) }
      val arrows = cards.filter { it.arrow }.map { it.id }
      val be = m.bench.mapIndexed { i, u -> u?.let { val t = S12.troops[it.id]; SpinUnit(i, t.id, t.cost, it.star, t.id in b.troops, it.star == 1 && t.id in arrows) } }
      val a = if (round<5 && m.merges<goal) SpinPlanner.cycle(cards,be,emptyList(),m.elixir,false) else SpinPlanner.decide(cards, be, m.owned(), m.elixir, emptyList())
      val c0=m.cap; m.cap=m.board.size
      t -= when(a){ is SpinAction.Buy -> if(m.buy(a.index)) ACT else 99f; is SpinAction.Sell -> { m.sell(a.slot); SELL }; else -> 99f }; m.cap=c0 } }
var BATTLE=false; var DEEP=false; var GOAL=45
fun play(seed: Long, teams: List<MetaTeam>, p: Policy, sv:Int=0): Pair<List<Team>, Match> {
    val m = Match(seed, teams); val out = ArrayList<Team>()
    for (round in 0..6) {
        m.elixir += INCOME; m.bonus = 0; m.cap = CAP[round]; if (round == 0) m.roll()
        var t = SECS[round]; var idle=0
        while (t > 0) { m.left=t; val b = m.build(); val dt = p(m, b, round); t -= if (dt <= 0f) 1f else dt }
        m.mr[round]=m.merges; out += m.toTeam(); if (BATTLE) battle(m,round,GOAL)
    }
    return out to m
}

object Economy {
    @JvmStatic fun main(a: Array<String>) {
        val teams = MetaAdvisor.parse(File(a[0]).readText()); val n = a[1].toInt(); INCOME = a.getOrNull(2)?.toInt() ?: 5
        ACT=a.getOrNull(3)?.toFloat() ?: 1.3f; SELL=ACT*0.85f
        ACT=a.getOrNull(3)?.toFloat() ?: 1.3f; SELL=ACT*0.85f
        val ps = listOf(Triple("без",fieldSpin(6,4.5f,20f,goal=45,soft=8f,gob=true),1), Triple("deep р4+",fieldSpin(6,4.5f,20f,goal=45,soft=8f,gob=true),2))
        val res = ps.map { (nm, p, sv) -> BATTLE = true; DEEP = sv==2; nm to (0 until n).map { play(1000L + it, teams, p, sv) } }
        for ((nm, l) in res) println("$nm: покупок ${"%.1f".format(l.map { it.second.spins }.average())}, слияний ${"%.1f".format(l.map { it.second.merges }.average())}, сборки ${"%.1f".format(l.map { q -> q.second.board.count { q.second.id(it.id) in q.second.team!!.troops } }.average())}/6, слияний к р3/4/5/7 ${listOf(2,3,4,6).joinToString("/"){r->"%.0f".format(l.map{it.second.mr[r]}.average())}}, звёзд ${"%.1f".format(l.map { q -> q.second.board.sumOf { it.star } }.average())}")
        val rules = Rules(); val rr = Rng(5); val bt = Battle(9)
        for (k in 1 until ps.size) println("«${ps[k].first}» против первой (победы по раундам): " + (0..6).joinToString(" ") { rd ->
            var x = 0f; for (i in 0 until n) x += bt.fight(res[k].second[i].first[rd], res[0].second[(i * 7 + 3) % n].first[rd], rules.random(rr)); "${"%.0f".format(x / n * 100)}%" })
    }
}
