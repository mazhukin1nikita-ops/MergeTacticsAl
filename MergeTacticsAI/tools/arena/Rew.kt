import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
import java.util.stream.IntStream
/** Сколько мест стоит каждая награда: берём её каждый раз, когда предложили, против второй награды в том же окне. */
object Rew { val NM = listOf("+3 эликсира", "капля за раунд x5", "войско 1*", "снаряжение", "новобранец 1*", "капля за 10 слияний", "метка", "войско 2*", "чучело", "новобранец 2*", "+1 место", "легенд. снаряжение", "войско 3*", "новобранец 3*")
 @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val q = a[1].toLong(); val w = load("tools/arena/brain_g.txt"); RMIN = 1f; RMAX = 2.2f; HALL += w.toArray(); PF = .4f; RG = 6; COPIES = 10; RICH = a[2].toInt(); val rv = HUM(w); MODX = Mod.NONE
  val ks = if (a.size > 3) a[3].split(",").map { it.toInt() } else (0..13).toList()
  fun me(k: Int) = real(pl9(w, 1, 5, .85f, "", 18f, 3f, Brain.PRO_MASK, 2.3f, 1.5f, false, 3f, 10f, 5f)).also { it.rw = 100 + k; it.mk2 = 1 }
  for (k in ks) { val f = Array(2) { v -> OTH = v == 1; IntStream.range(0, n).parallel().mapToObj { i -> val r = Rng(q * 1000003 + i); val s = play(q * 7919 + i, listOf(me(k)) + (1..3).map { rv(r, it) })[0]; s.offer to s.place }.toArray() }
   @Suppress("UNCHECKED_CAST") val x = f[0].map { it as Pair<Int, Int> }; @Suppress("UNCHECKED_CAST") val y = f[1].map { it as Pair<Int, Int> }
   fun rep(t: String, ok: (Int) -> Boolean) { val d = x.indices.filter { x[it].first > 0 && ok(x[it].first - 1) }.map { (y[it].second - x[it].second).toDouble() }; if (d.size < 30) return; val m = d.average(); println("%-22s %-14s польза %+.3f ±%.3f  (%d)".format(NM[k], t, m, 1.96 * Math.sqrt(d.map { (it - m) * (it - m) }.average() / d.size), d.size)) }
   rep("") { true }; if (k == 6) S12.T.values().forEach { t -> rep(t.name) { it == t.ordinal } }; if (k == 3 || k == 11) listOf("щит", "топор", "меч", "прочее").forEachIndexed { i, t -> rep(t) { it == i } }; if (k == 2 || k == 7 || k == 12) { rep("чужое") { it == 0 }; rep("сборка") { it == 1 }; rep("чужое, есть") { it == 2 }; rep("сборка, есть") { it == 3 } } } } }
