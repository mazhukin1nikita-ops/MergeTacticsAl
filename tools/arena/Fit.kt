import com.mergetacticsai.map.*
import java.util.stream.IntStream
/** Подгонка правил боя по настоящим боям. */
val NM = listOf("move","ability","tank","captain","ace","noble","clan","warrior","ranger","assassin","blaster","melee","frenzy","forest","pekka","ranged","mega","period")
val BASE = floatArrayOf(1.05f,1f,.75f,1.7f,1f,1f,1f,.75f,.75f,.75f,.75f,1f,1f,1f,.78f,1f,1f,1.05f)
val SD = floatArrayOf(.25f,.3f,.6f,.5f,.5f,.35f,.4f,.4f,.4f,.4f,.4f,.2f,.5f,.4f,.2f,.15f,.2f,.2f)
fun rules(x: FloatArray, r: Rng): Rules { val q = Rules(); fun j(v: Float, w: Float) = v * r.range(1 - w, 1 + w)
 q.move = j(x[0], .25f); q.ability = j(x[1], .3f); q.tankShield = j(x[2], .2f); q.captain = j(x[3], .25f); q.ace = j(x[4], .2f); q.noble = x[5]; q.clan = x[6]; q.cls = 1f; q.warrior = x[7]; q.ranger = x[8]; q.assassin = x[9]; q.blaster = x[10]; q.melee = x[11]; q.frenzy = x[12]; q.forest = x[13]; q.period = j(x[17], .2f); q.bomberRadius = 1 + r.int(2)
 for (i in q.hp.indices) { val w = if (S12.troops[i].est) .25f else .08f; q.hp[i] = r.range(1 - w, 1 + w); q.dmg[i] = r.range(1 - w, 1 + w) * (if (S12.troops[i].range > 1) x[15] else 1f) }
 q.dmg[S12.index.getValue("pekka")] *= x[14]; val m = S12.index.getValue("mega_knight"); q.dmg[m] *= x[16]; return q }
val DATA: List<Triple<Team, Team, Int>> = RealFights.T1.map { Triple(it.first, it.second, if (it.third) 0 else -1) } + ALL2
/** log-потеря и ошибка по снятому здоровью */
fun loss(x: FloatArray, n: Int, sd: Long, ix: IntArray = DATA.indices.toList().toIntArray(), out: FloatArray? = null): Double { val a = IntStream.range(0, ix.size).parallel().mapToDouble { q -> val (o, e, hpl) = DATA[ix[q]]; val r = Rng(sd * 1009 + ix[q]); val b = Battle(sd + ix[q]); var w = 0f; var lost = 0f; repeat(n) { val v = b.fight(o, e, rules(x, r)); w += v; lost += if (v < .5f) 1f + b.survivors(1) else 0f }; w /= n; lost /= n; out?.set(ix[q], w)
  val c = (.03f + .94f * w); var l = -Math.log((if (hpl == 0) c else 1 - c).toDouble()); if (hpl > 0) l += .06 * (lost - hpl) * (lost - hpl) / 2; l }.sum(); return a / ix.size }
fun prior(x: FloatArray): Double = x.indices.sumOf { val z = (x[it] - BASE[it]) / SD[it]; .5 * (z * z).toDouble() } / DATA.size
val FREE = (System.getenv("FREE") ?: "0,1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17").split(",").map { it.toInt() }.toSet()
object Fit { @JvmStatic fun main(a: Array<String>) { val out = FloatArray(DATA.size); println("боёв ${DATA.size}")
 val old = (System.getenv("X") ?: "1.05,1,1.7,1.7,1,1,1,.75,.75,.75,.75,1,1,1,.54,1,1,1.05").split(",").map { it.toFloat() }.toFloatArray()
 fun show(x: FloatArray, t: String) { val l = loss(x, 200, 77, out = out); val ok = DATA.indices.count { (out[it] > .5f) == (DATA[it].third == 0) }; val o1 = (0 until 31).count { (out[it] > .5f) == (DATA[it].third == 0) }; println("$t: потеря %.3f, угадано $ok из ${DATA.size} (старые $o1/31, новые ${ok - o1}/${DATA.size - 31})".format(l)); println(DATA.indices.filter { (out[it] > .5f) != (DATA[it].third == 0) }.joinToString(" ") { "#$it:%.2f/%s".format(out[it], if (DATA[it].third == 0) "W" else "L") }) }
 show(old, "сейчас"); if (a[0] == "0") return
 val R = java.util.Random(a[1].toLong()); fun cma(ix: IntArray, gens: Int): FloatArray { var m = BASE.clone(); val s = FloatArray(m.size) { SD[it] * .6f }; for (g in 1..gens) { val pop = List(24) { i -> if (i == 0) m.clone() else FloatArray(m.size) { (if (it in FREE) m[it] + s[it] * R.nextGaussian().toFloat() else m[it]).coerceIn(.15f, 4f) } }; val sc = pop.map { loss(it, 40, g.toLong(), ix) + prior(it) }; val o = pop.indices.sortedBy { sc[it] }.take(7); for (d in m.indices) { val nm = o.map { pop[it][d] }.average().toFloat(); val v = Math.sqrt(o.map { (pop[it][d] - m[d]).toDouble().let { it * it } }.average()).toFloat(); s[d] = (.7f * s[d] + .3f * v * 1.2f).coerceAtLeast(.01f); m[d] = nm } }; return m }
 val gens = a[0].toInt(); val all = DATA.indices.toList().toIntArray()
 // перекрёстная проверка по пятёркам
 if (a.size > 2) { var lo = 0.0; var ln = 0.0; val K = 5; var hit = 0; var hitO = 0; for (k in 0 until K) { val te = all.filter { it % K == k }.toIntArray(); val tr = all.filter { it % K != k }.toIntArray(); val m = cma(tr, gens); lo += loss(old, 200, 5, te, out) * te.size; hitO += te.count { (out[it] > .5f) == (DATA[it].third == 0) }; ln += loss(m, 200, 5, te, out) * te.size; hit += te.count { (out[it] > .5f) == (DATA[it].third == 0) } }; println("проверка на отложенных: было %.3f ($hitO), стало %.3f ($hit)".format(lo / all.size, ln / all.size)) }
 val m = cma(all, gens); show(m, "подогнано"); println(m.indices.joinToString(", ") { NM[it] + "=%.2f".format(m[it]) }); println(m.joinToString(",")) } }
