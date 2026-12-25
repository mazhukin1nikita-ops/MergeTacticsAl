import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
import java.util.Random
/** Переобучение с выбором наград, метками и всеми режимами вперемешку. */
object Evo22 { @JvmStatic fun main(a: Array<String>) { RMIN = 1f; RMAX = 2.2f; val gens = a[0].toInt(); val per = a[1].toInt(); val R = Random(a[2].toLong()); val lam = 20; val mu = 6; val D = 22; COPIES = -1; RICH = -1; PF = .4f; RG = 6
 val w0 = load("tools/arena/brain_g.txt"); var mean = w0.toArray(); val sg = FloatArray(D) { .15f * (mean[it] + .15f) }; HALL += mean.clone(); val w = FloatArray(mu) { (Math.log(mu + .5) - Math.log(it + 1.0)).toFloat() }.let { x -> val s = x.sum(); FloatArray(mu) { x[it] / s } }
 fun me(p: BrainParams): Pl { val z = real(pl9(p, 1, 5, .85f, "", 18f, 3f, Brain.PRO_MASK, 2.3f, 1.5f, false, 3f, 10f, 5f)); val s0 = z.set!!; val x = Pl(p, z.speed, z.form, "", { val b = Brain(p); s0(b); b.firstFav = .6f; b::decide }, cash = z.cash, ahead = z.ahead, buyT = z.buyT); x.set = { b -> s0(b); b.firstFav = .6f }; x.tax = z.tax; x.miss = z.miss; x.rw = 1; x.mk2 = 1; x.echo = 1; return x }
 for (g in 1..gens) { val pop = List(lam) { i -> if (i == 0) mean.clone() else FloatArray(D) { d -> (mean[d] + sg[d] * R.nextGaussian().toFloat()).coerceIn(LO[d], HI[d]) } }
  val sc = pop.map { x -> eval(me(BrainParams.of(x)), 9000L + 1000 * a[2].toLong() + g, per, HUM(w0)) }; val ord = pop.indices.sortedBy { sc[it].avg }
  val nm = FloatArray(D) { d -> (0 until mu).sumOf { (w[it] * pop[ord[it]][d]).toDouble() }.toFloat() }
  for (d in 0 until D) { val v = Math.sqrt((0 until mu).sumOf { val q = pop[ord[it]][d] - mean[d]; (w[it] * q * q).toDouble() }).toFloat(); sg[d] = (.75f * sg[d] + .25f * v * 1.25f).coerceAtLeast(.02f) }
  mean = nm; println("пок. $g лучший %.3f средний %.3f прежний центр %.3f | ".format(sc[ord[0]].avg, sc.map { it.avg }.average(), sc[0].avg) + mean.joinToString(",") { "%.2f".format(java.util.Locale.US, it) }); System.out.flush(); java.io.File(a[3]).writeText(mean.joinToString(",")) }
 println("каток ${GAMES.get()}, боёв ${FIGHTS.get()}") } }
