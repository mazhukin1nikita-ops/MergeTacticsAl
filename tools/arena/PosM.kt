import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
import java.util.stream.IntStream
/** Как прикрыть Хлопушку от мушкетёра: наши поля с Хлопушкой и ещё двумя стрелками против чужих полей с мушкетёром. [a]: боёв на пару. */
object PosM { val FC = S12.index.getValue("firecracker"); val MU = S12.index.getValue("musketeer")
 val E = intArrayOf(0, 4, 1, 3, 2); val C = intArrayOf(2, 1, 3, 0, 4)
 fun lay(t: Team, how: String, rng: Rng): Team { val o = t.copy(); val used = HashSet<Int>(); fun put(i: Int, cells: List<Int>) { val c = cells.first { it !in used }; used += c; o.cell[i] = c }
  val ord = (0 until t.size).sortedByDescending { Power.unit[t.unit[it] * 4 + t.star[it] - 1] }; val rg = { i: Int -> S12.troops[t.unit[i]].range }
  fun row(vararg r: Int, cols: IntArray) = r.flatMap { x -> cols.map { x * 5 + it } }
  for (i in ord) if (rg(i) == 1) put(i, row(0, 1, 2, 3, cols = E))
  val back = row(3, 2, 1, 0, cols = E); val mid = row(3, 2, 1, 0, cols = C)
  val fc = if ("f" in how) ord.firstOrNull { t.unit[it] == FC } else null; if (fc != null) put(fc, listOf(17) + mid)
  for (i in ord) if (rg(i) > 1 && i != fc) put(i, if (t.unit[i] == MU && "m" in how) row(2, 3, 1, 0, cols = if ("c" in how) C else E) else if ("n" in how) row(3, 2, 1, 0, cols = intArrayOf(1, 3, 0, 4, 2)) else if ("c" in how) mid else back)
  if ("s" in how) { val b = ord.filter { o.cell[it] >= 15 }; if (b.size > 1) { val x = b[rng.int(b.size)]; val y = b.filter { it != x }.let { it[rng.int(it.size)] }; val q = o.cell[x]; o.cell[x] = o.cell[y]; o.cell[y] = q } }
  return o }
 @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val L = facts() .map { Triple(it.rd, it.own, it.foe) } + bats(java.io.File(".").list()!!.filter { it.startsWith("p_") }.sorted()).map { Triple(it.rd, it.own, it.foe) }; val G = L.filter { it.second.size > 1 && it.third.size > 1 }.groupBy { it.first }
  println("полей ${L.size}"); val H = a[1].split(","); val cs0 = G.filterKeys { it <= 7 }.values.flatMap { g -> g.map { x -> x.second to g.map { it.third }.filter { MU in it.unit } }.filter { it.second.isNotEmpty() } }
  val cs = cs0.filter { FC in it.first.unit && it.first.unit.count { u -> S12.troops[u].range > 1 } >= 3 }; println("полей с Хлопушкой и ещё двумя стрелками ${cs.size}")
  val res = H.map { h -> IntStream.range(0, cs.size).parallel().mapToDouble { k -> val (own, foes) = cs[k]; val b = Battle(k * 7L + 3); val r = Rng(k * 11L + 5); val rr = Rng(k * 13L + 1); var x = 0f; for (e in foes) repeat(n) { x += b.fight(if (h == "real") own else lay(own, h, rr), e, Rules().random(r)) }; (x / foes.size / n).toDouble() }.toArray() }
  for ((nm, f) in listOf<Pair<String, (Team) -> Boolean>>("все" to { true }, "с Хлопушкой" to { t -> FC in t.unit }, "с Мушкетёром" to { t -> MU in t.unit }, "с обоими" to { t -> MU in t.unit && FC in t.unit })) { val ix = cs.indices.filter { f(cs[it].first) }; println("$nm (${ix.size})"); for (j in H.indices) { val d = ix.map { res[j][it] - res[0][it] }; val m = d.average(); println("   %-6s %.2f%%  %+.2f ±%.2f".format(H[j], 100 * ix.map { res[j][it] }.average(), 100 * m, 196 * Math.sqrt(d.sumOf { (it - m) * (it - m) } / d.size / d.size))) } } } }
