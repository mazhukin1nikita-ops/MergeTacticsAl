import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
import java.util.Random
import java.util.stream.IntStream
/** Переобучение на исправленном симуляторе, против соперников с разными правителями. [a]: поколений, каток, зерно, куда, откуда, лишний эликсир. */
object Evo28 { @JvmStatic fun main(a: Array<String>) { RMIN = 1f; RMAX = 2.2f; val gens = a[0].toInt(); val per = a[1].toInt(); val R = Random(a[2].toLong()); val lam = 20; val mu = 6; val D = 33; val MW = .004; COPIES = 4; RICH = a[5].toInt(); KINGS = true; PF = .4f; RG = 6
 val w0 = load("tools/arena/brain_g.txt"); var mean = nums(a[4])
 val lo = LO.copyOf(D).also { it[27] = 2f; it[28] = 3f; it[29] = 1f; it[30] = 1f; it[22] = 0f; it[23] = .8f; it[24] = .8f; it[25] = 0f; it[26] = .2f }; val hi = HI.copyOf(D).also { it[27] = 2f; it[28] = 3f; it[29] = 3.2f; it[30] = 2.5f; it[31] = 18f; it[32] = 12f; it[22] = 4f; it[23] = 3f; it[24] = 3.5f; it[25] = 6f; it[26] = 5f }
 val sg = FloatArray(D) { (if (it >= 22) .22f else .16f) * (mean[it] + .15f) }; HALL += w0.toArray(); val w = FloatArray(mu) { (Math.log(mu + .5) - Math.log(it + 1.0)).toFloat() }.let { x -> val s = x.sum(); FloatArray(mu) { x[it] / s } }
 var champ = mean.clone(); val base = HUM(w0)
 for (g in 1..gens) { val c = champ; val rv = { r: Rng, k: Int -> if (r.int(4) == 0) bot27(c, sp = r.range(1f, 1.4f)) else base(r, k) }
  val pop = List(lam) { i -> if (i == 0) mean.clone() else FloatArray(D) { d -> (mean[d] + sg[d] * R.nextGaussian().toFloat()).coerceIn(lo[d], hi[d]) } }
  val sc = pop.map { x -> val p = bot27(x); val from = 9000L + 1000 * a[2].toLong() + g; IntStream.range(0, per).parallel().mapToDouble { i -> val r = Rng(from * 1000003 + i); val s = play(from * 7919 + i, listOf(p) + (1..3).map { rv(r, it) })[0]; s.place - MW * (if (s.mr[5] > 0) s.mr[5] else 20) + .02 * (10 - s.h.hp.coerceAtLeast(0)) }.average().getAsDouble() }
  val ord = pop.indices.sortedBy { sc[it] }
  val nm = FloatArray(D) { d -> (0 until mu).sumOf { (w[it] * pop[ord[it]][d]).toDouble() }.toFloat() }
  for (d in 0 until D) { val v = Math.sqrt((0 until mu).sumOf { val q = pop[ord[it]][d] - mean[d]; (w[it] * q * q).toDouble() }).toFloat(); sg[d] = (.75f * sg[d] + .25f * v * 1.25f).coerceAtLeast(.02f) }
  mean = nm; if (g % 5 == 0) champ = mean.clone(); println("пок. $g лучший %.3f средний %.3f центр %.3f | ".format(sc[ord[0]], sc.average(), sc[0]) + mean.joinToString(",") { "%.2f".format(java.util.Locale.US, it) }); System.out.flush(); java.io.File(a[3]).writeText(mean.joinToString(",")) }
 println("каток ${GAMES.get()}, боёв ${FIGHTS.get()}") } }
