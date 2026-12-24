import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
import java.util.stream.IntStream
/** Поиск расстановки: у каждой роли свой порядок клеток. Роли: 0 — крепкий ближний, 1 — слабый ближний, 2 — стрелок до 3 клеток, 3 — дальнобойный. */
fun role(u: Int): Int { val t = S12.troops[u]; return if (t.range > 1) (if (t.range >= 4) 3 else 2) else if (t.hp[0] >= 1300f) 0 else 1 }
fun put(t: Team, ord: Array<IntArray>): Team { val ix = t.unit.indices.sortedByDescending { Power.unit[t.unit[it] * 4 + t.star[it] - 1] }; val used = BooleanArray(20); val c = IntArray(t.size); for (i in ix) { val q = ord[role(t.unit[i])].first { !used[it] }; used[q] = true; c[i] = q }; return Team(t.unit, t.star, c) }
fun full(a: List<Int>) = (a + (0..19)).distinct().toIntArray()
fun rowsOf(vararg r: Int) = { c: IntArray -> full(r.flatMap { x -> c.map { x * 5 + it } }) }
object Place { @JvmStatic fun main(a: Array<String>) { val p = BrainParams.of(java.io.File(a[0]).readText().split(",").map { it.toFloat() }.toFloatArray()); RMIN = 1f; RMAX = 2.5f; HALL += p.toArray(); LOG = ArrayList(); eval(Pl(p, 1.1f, 0), 99, 700, ::hard); val T = LOG!!.toList(); LOG = null; println("составов ${T.size}")
 val g0 = Rng(5); val pairs = Array(40000) { val x = T[g0.int(T.size)]; var y: Team; do y = T[g0.int(T.size)] while (Math.abs(y.size - x.size) > 1 || Math.abs(y.star.sum() - x.star.sum()) > 3); x to y }
 val corner = arrayOf(rowsOf(0, 1, 2, 3)(CO), rowsOf(0, 1, 2, 3)(CO), rowsOf(3, 2, 1, 0)(CO), rowsOf(3, 2, 1, 0)(CO)); val center = arrayOf(rowsOf(0, 1, 2, 3)(CE), rowsOf(0, 1, 2, 3)(CE), rowsOf(3, 2, 1, 0)(CE), rowsOf(3, 2, 1, 0)(CE))
 val foes = ArrayList<Array<IntArray>>(); foes += center; foes += arrayOf(rowsOf(0, 1, 2, 3)(LE), rowsOf(0, 1, 2, 3)(LE), rowsOf(3, 2, 1, 0)(LE), rowsOf(3, 2, 1, 0)(LE)); foes += arrayOf(rowsOf(0, 1, 2, 3)(CE), rowsOf(1, 0, 2, 3)(CE), rowsOf(3, 2, 1, 0)(CO), rowsOf(3, 2, 1, 0)(CO)); foes += corner; foes += arrayOf(rowsOf(0, 1, 2, 3)(CE), rowsOf(1, 0, 2, 3)(CE), rowsOf(2, 3, 1, 0)(CE), rowsOf(3, 2, 1, 0)(CE))
 val tl = ThreadLocal.withInitial { Battle(77) }
 fun sc(o: Array<IntArray>, from: Int, n: Int): Double = IntStream.range(from, from + n).parallel().mapToDouble { i -> val (x, y) = pairs[i]; val b = tl.get(); val r = Rng(i * 31L + 7); tl.get().fight(put(x, o), put(y, foes[i % foes.size]), Rules().random(r)).toDouble() }.average().asDouble
 val N = a[1].toInt(); println("углы %.4f центр %.4f".format(sc(corner, 0, 20000), sc(center, 0, 20000)))
 val best = corner.map { it.clone() }.toTypedArray(); val r = Rng(a[2].toLong()); var s = sc(best, 0, N); val t0 = System.currentTimeMillis(); var it = 0
 while (System.currentTimeMillis() - t0 < a[3].toLong() * 1000) { it++; val c = best.map { it.clone() }.toTypedArray(); repeat(1 + r.int(2)) { val k = r.int(4); val i = r.int(5); val j = r.int(20); val x = c[k][i]; c[k][i] = c[k][j]; c[k][j] = x }; val q = sc(c, 0, N / 4); if (q < sc(best, 0, N / 4) - .002) continue; val f = sc(c, 0, N); if (f > s) { s = f; for (k in 0..3) best[k] = c[k] } }
 println("шагов $it, на обучении %.4f, на отложенных: углы %.4f центр %.4f найденная %.4f".format(s, sc(corner, 20000, 20000), sc(center, 20000, 20000), sc(best, 20000, 20000)))
 for (k in 0..3) println("роль $k: " + best[k].joinToString(",") + "   " + best[k].take(6).joinToString(" ") { "${"EFGH"[it / 5]}${it % 5 + 1}" })
} }
