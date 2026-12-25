import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
import java.util.stream.IntStream
/** Кого ставить на клетку-пружину и на клетку-невидимку: составы из самоигры, прибавка к шансу против того же соперника. */
val fc = List(64) { FightCheck(it.toLong()) }
/** За последние секунды соперник меняет треть войск. */
fun blurT(t: Team, r: Rng): Team { val o = t.copy(); for (i in 0 until o.size) { if (r.range(0f, 1f) < BL) { if (r.int(2) == 0) o.star[i] = maxOf(1, o.star[i] - 1) else o.unit[i] = Hand.POOL[r.int(Hand.POOL.size)] }; if (r.range(0f, 1f) < BL) { val to = r.int(20); if (to !in o.cell) o.cell[i] = to } }; return o }
var BL = 0f
object CELL { fun nextOf(q: Int) = Rng(q * 31L + 5).int(20) }
object Tiles { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); if (a.size > 1) BL = a[1].toFloat(); val w = load("tools/arena/brain_g.txt"); RMIN = 1f; RMAX = 2.2f; HALL += w.toArray(); PF = .4f; RG = 6; COPIES = 10; RICH = 2; val L = ArrayList<Team>(); LOG = L
  eval(real(pl9(w, 1, 5, .85f, "", 18f, 3f, Brain.PRO_MASK, 2.3f, 1.5f, false, 3f, 10f, 5f)), 78, 1200, HUM(w)); LOG = null; val T = L.filter { it.size >= 3 }
  fun hp(t: Team, i: Int) = S12.troops[t.unit[i]].hp[t.star[i] - 1]
  fun dps(t: Team, i: Int) = S12.troops[t.unit[i]].dmg[t.star[i] - 1] / S12.troops[t.unit[i]].hit
  fun rg(t: Team, i: Int) = S12.troops[t.unit[i]].range
  fun tk(t: Team, i: Int) = S12.troops[t.unit[i]].a == S12.T.TANK || S12.troops[t.unit[i]].b == S12.T.TANK
  val R = listOf<Pair<String, (Team, Int) -> Float>>("здоровье" to { t, i -> hp(t, i) }, "здоровье, стойкий ближний" to { t, i -> hp(t, i) * (if (rg(t, i) <= 1) 1f else .1f) }, "урон ближний" to { t, i -> dps(t, i) * (if (rg(t, i) <= 1) 1f else .1f) }, "урон стрелок" to { t, i -> dps(t, i) * (if (rg(t, i) > 1) 1f else .1f) }, "второй танк" to { t, i -> val s = (0 until t.size).filter { rg(t, it) <= 1 }.sortedByDescending { hp(t, it) }; if (s.size > 1 && s[1] == i) 1f else 0f }, "слабейший" to { t, i -> -Power.unit[t.unit[i] * 4 + t.star[i] - 1] }, "сильнейший" to { t, i -> Power.unit[t.unit[i] * 4 + t.star[i] - 1] }, "наименее ценный" to { t, i -> -hp(t, i) * dps(t, i) }, "здоровье x урон" to { t, i -> hp(t, i) * dps(t, i) })
  for (kind in 1..2) { val res = IntStream.range(0, n).parallel().mapToObj { q -> val r = Rng(q * 7919L + kind); val x = T[r.int(T.size)]; var y = T[r.int(T.size)]; var g = 0; while (y.size != x.size && g++ < 50) y = T[r.int(T.size)]; val b = Battle(q.toLong()); val rules = List(6) { Rules().random(r) }
    fun win(t: Team): Float { var z = 0f; for (u in rules) z += b.fight(t, y, u) + 1f - b.fight(y, t, u); return z / 12 }
    val base = win(x); val sim = Battle(q + 99L); val sr = Rng(q + 5L); FloatArray(R.size + 1) { k -> if (k == R.size) { val to = CELL.nextOf(q); val c = fc[(q % 64)].let { synchronized(it) { it.stand(x, blurT(y, Rng(q + 9L)), to, kind) } }; val bt = x.copy(); if (c != null) { val o = (0 until bt.size).firstOrNull { bt.cell[it] == to }; if (o != null && o != c) bt.cell[o] = bt.cell[c]; bt.cell[c] = to; bt.tiled = c; bt.tile = kind }; return@FloatArray win(bt) - base };  val c = (0 until x.size).maxByOrNull { R[k].second(x, it) }!!; val t = x.copy(); val to = CELL.nextOf(q); val o = (0 until t.size).firstOrNull { t.cell[it] == to }; if (o != null && o != c) t.cell[o] = t.cell[c]; t.cell[c] = to; t.tiled = c; t.tile = kind; win(t) - base } }.toArray().map { it as FloatArray }
   println(if (kind == 1) "ПРУЖИНА" else "НЕВИДИМКА"); for (k in 0..R.size) { val m = res.map { it[k].toDouble() }.average(); val e = 1.96 * Math.sqrt(res.map { (it[k] - m) * (it[k] - m) }.average() / n); println("  %-28s %+.1f%% ±%.1f".format(if (k == R.size) "выбор симулятором" else R[k].first, m * 100, e * 100)) } } } }
