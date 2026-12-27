import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
import java.util.stream.IntStream
/** Кому вешать метку: составы из самоигры, раунды 4–8, метка каждого свойства на войско без него. Прибавка к шансу на победу над тем же соперником. */
object Wear { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val w = load("tools/arena/brain_g.txt"); RMIN = 1f; RMAX = 2.2f; HALL += w.toArray(); PF = .4f; RG = 6; COPIES = 10; RICH = 2; val L = ArrayList<Team>(); LOG = L
  eval(real(pl9(w, 1, 5, .85f, "", 18f, 3f, Brain.PRO_MASK, 2.3f, 1.5f, false, 3f, 10f, 5f)), 77, 1500, HUM(w)); LOG = null; val T = L.filter { it.size >= 5 }; println("составов ${T.size}")
  fun hp(t: Team, i: Int) = S12.troops[t.unit[i]].hp[t.star[i] - 1]
  fun dps(t: Team, i: Int) = S12.troops[t.unit[i]].dmg[t.star[i] - 1] / S12.troops[t.unit[i]].hit
  fun rg(t: Team, i: Int) = S12.troops[t.unit[i]].range
  val R = listOf<Pair<String, (Team, Int) -> Float>>("здоровье" to { t, i -> hp(t, i) }, "здоровье, ближний" to { t, i -> hp(t, i) * (if (rg(t, i) <= 1) 1f else .3f) }, "урон" to { t, i -> dps(t, i) }, "урон, стрелок" to { t, i -> dps(t, i) * (if (rg(t, i) > 1) 1f else .3f) }, "сила" to { t, i -> Power.unit[t.unit[i] * 4 + t.star[i] - 1] }, "как в 0.21" to { t, i -> hp(t, i) * .5f + dps(t, i) * 6f }, "у кого уже есть" to { t, i -> 0f })
  for (tr in S12.T.values()) { val s = StringBuilder("%-10s".format(tr.name)); val res = IntStream.range(0, n).parallel().mapToObj { q -> val r = Rng(q * 7919L + tr.ordinal); var x = T[r.int(T.size)]; val y = T[r.int(T.size)]; val b = Battle(q.toLong()); val rules = List(6) { Rules().random(r) }; fun win(t: Team): Float { var z = 0f; for (u in rules) z += b.fight(t, y, u) + 1f - b.fight(y, t, u); return z / 12 }
    val base = win(x); FloatArray(R.size) { k -> fun own(i: Int) = S12.troops[x.unit[i]].a == tr || S12.troops[x.unit[i]].b == tr
     val c = (0 until x.size).filter { own(it) == (k == R.size - 1) }.maxByOrNull { R[k].second(x, it) }; if (c == null) 0f else { val t = x.copy(); t.emblem = IntArray(x.size) { if (it == c) tr.ordinal else -1 }; win(t) - base } } }.toArray().map { it as FloatArray }
   for (k in R.indices) { val m = res.map { it[k].toDouble() }.average(); val e = 1.96 * Math.sqrt(res.map { (it[k] - m) * (it[k] - m) }.average() / n); s.append(" | ${R[k].first} %+.1f±%.1f".format(m * 100, e * 100)) }; println(s) } } }
