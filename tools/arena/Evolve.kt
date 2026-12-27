import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
import java.util.Random
/** Самоигра: поколения стратегий. Соперники — случайные стратегии, версия 0.12.0 и чемпионы прошлых поколений. Каждое поколение играет на новых катках. */
val HALL = ArrayList<FloatArray>()
fun mixed(r: Rng, k: Int): Pl { val q = r.float(); return if (q < .5f || (q < .75f && HALL.isEmpty())) rival(r, k) else if (q < .75f) Pl(BrainParams.of(HALL[r.int(HALL.size)]), r.range(1f, 1.6f), r.int(4), "чемпион") else oldPl(r.range(1f, 1.7f), r.int(4)) }
val LO = FloatArray(22) { 0f }.also { it[17] = .5f; it[8] = 3.5f; it[9] = .5f }; val HI = FloatArray(22) { 4f }.also { it[21] = 20f; it[20] = 12f; it[16] = 8f; it[17] = 8f; it[18] = 1f; it[8] = 9f; it[9] = 20f; it[10] = 2f; it[11] = 2f }
val REF = load("tools/arena/brain_f.txt")
object Evolve { @JvmStatic fun main(a: Array<String>) { RMIN = 1f; RMAX = 2.2f; val gens = a[0].toInt(); val per = a[1].toInt(); val R = Random(a[2].toLong()); val lam = 22; val mu = 6; val D = 22; COPIES = -1; RICH = -1; PF = .4f
 var mean = if (a.size > 4) java.io.File(a[4]).readText().split(",").map { it.toFloat() }.toFloatArray() else BrainParams().toArray(); if (mean.size < 19) mean = mean + floatArrayOf(3f, 3f, .1f); if (mean.size < 21) mean = mean + floatArrayOf(.7f, 3f); if (mean.size < 22) mean = mean + floatArrayOf(9f); val sg = FloatArray(D) { (if (a.size > 4) .2f else .35f) * (mean[it] + .15f) }; HALL += mean.clone(); val w = FloatArray(mu) { (Math.log(mu + .5) - Math.log(it + 1.0)).toFloat() }.let { x -> val s = x.sum(); FloatArray(mu) { x[it] / s } }
 for (g in 1..gens) { val pop = List(lam) { i -> if (i == 0) mean.clone() else FloatArray(D) { d -> (mean[d] + sg[d] * R.nextGaussian().toFloat()).coerceIn(LO[d], HI[d]) } }
  val sc = pop.map { x -> eval(real(pl9(BrainParams.of(x), 1, 5, .85f, "", 18f, 3f, Brain.PRO_MASK, 2.3f, 1.5f)), 5000L + 1000 * a[2].toLong() + g, per, HUM(REF)) }; val ord = pop.indices.sortedBy { sc[it].avg }
  val nm = FloatArray(D) { d -> (0 until mu).sumOf { (w[it] * pop[ord[it]][d]).toDouble() }.toFloat() }
  for (d in 0 until D) { val v = Math.sqrt((0 until mu).sumOf { val q = pop[ord[it]][d] - mean[d]; (w[it] * q * q).toDouble() }).toFloat(); sg[d] = (.75f * sg[d] + .25f * v * 1.25f).coerceAtLeast(.02f) }
  mean = nm; if (g % 5 == 0) HALL += mean.clone()
  println("пок. $g лучший %.3f средний %.3f прежний центр %.3f | ".format(sc[ord[0]].avg, sc.map { it.avg }.average(), sc[0].avg) + mean.joinToString(",") { "%.2f".format(java.util.Locale.US, it) }) ; System.out.flush() }
 java.io.File(a[3]).writeText(mean.joinToString(",")); println("каток ${GAMES.get()}, боёв ${FIGHTS.get()}") } }
