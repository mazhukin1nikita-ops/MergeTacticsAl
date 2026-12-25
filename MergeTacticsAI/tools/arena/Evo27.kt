import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
import java.util.Random
import java.util.stream.IntStream
/** Переобучение в мире с настоящим запасом 8/6/4. Цель — место, с небольшой прибавкой за слияния к 5-му раунду. [a]: поколений, каток, зерно, куда, откуда. */
object Evo27 { @JvmStatic fun main(a: Array<String>) { RMIN = 1f; RMAX = 2.2f; val gens = a[0].toInt(); val per = a[1].toInt(); val R = Random(a[2].toLong()); val lam = 20; val mu = 6; val D = 31; val MW = a.getOrElse(5) { "0.008" }.toDouble(); COPIES = 4; RICH = -4; PF = .4f; RG = 6
 val w0 = load("tools/arena/brain_g.txt"); var mean = java.io.File(a[4]).readText().split(",").map { it.trim().toFloat() }.toFloatArray(); if (mean.size < 31) mean = mean + floatArrayOf(2.3f, 1.5f, 10f, 5f)
 val lo = LO.copyOf(31).also { it[27] = 1.3f; it[28] = 1f; it[29] = 0f; it[30] = 0f; it[22] = 0f; it[23] = .8f; it[24] = .8f; it[25] = 0f; it[26] = .2f }; val hi = HI.copyOf(31).also { it[27] = 3.2f; it[28] = 2.5f; it[29] = 18f; it[30] = 12f; it[22] = 4f; it[23] = 3f; it[24] = 3.5f; it[25] = 6f; it[26] = 5f }
 val sg = FloatArray(D) { (if (it >= 22) .22f else .14f) * (mean[it] + .15f) }; HALL += w0.toArray(); val w = FloatArray(mu) { (Math.log(mu + .5) - Math.log(it + 1.0)).toFloat() }.let { x -> val s = x.sum(); FloatArray(mu) { x[it] / s } }
 var champ = mean.clone(); val base = HUM(w0)
 for (g in 1..gens) { val c = BrainParams.of(champ); val rv = { r: Rng, k: Int -> if (r.int(4) == 0) phone(c, r.range(1f, 1.4f)) else base(r, k) }
  val pop = List(lam) { i -> if (i == 0) mean.clone() else FloatArray(D) { d -> (mean[d] + sg[d] * R.nextGaussian().toFloat()).coerceIn(lo[d], hi[d]) } }
  val sc = pop.map { x -> val p = phone(BrainParams.of(x), f = { b -> b.favK = x[27]; b.endK = x[28]; b.bossBuy = x[29]; b.tankBuy = x[30]; b.bossFrom = 3 }); val from = 9000L + 1000 * a[2].toLong() + g; IntStream.range(0, per).parallel().mapToDouble { i -> val r = Rng(from * 1000003 + i); val s = play(from * 7919 + i, listOf(p) + (1..3).map { rv(r, it) })[0]; s.place - MW * (if (s.mr[5] > 0) s.mr[5] else 20) }.average().getAsDouble() }
  val ord = pop.indices.sortedBy { sc[it] }
  val nm = FloatArray(D) { d -> (0 until mu).sumOf { (w[it] * pop[ord[it]][d]).toDouble() }.toFloat() }
  for (d in 0 until D) { val v = Math.sqrt((0 until mu).sumOf { val q = pop[ord[it]][d] - mean[d]; (w[it] * q * q).toDouble() }).toFloat(); sg[d] = (.75f * sg[d] + .25f * v * 1.25f).coerceAtLeast(.02f) }
  mean = nm; if (g % 5 == 0) champ = mean.clone(); println("пок. $g лучший %.3f средний %.3f центр %.3f | ".format(sc[ord[0]], sc.average(), sc[0]) + mean.joinToString(",") { "%.2f".format(java.util.Locale.US, it) }); System.out.flush(); java.io.File(a[3]).writeText(mean.joinToString(",")) }
 println("каток ${GAMES.get()}, боёв ${FIGHTS.get()}") } }
