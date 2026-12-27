import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
object Peek { @JvmStatic fun main(a: Array<String>) { val p = load("tools/arena/brain_a.txt"); RMIN = 1f; RMAX = 2.2f; val n = a[0].toInt(); val q = a[1].toLong(); HALL += p.toArray(); val me = Pl(p, 1.1f, 0)
 val rv = { r: Rng, k: Int -> when (r.int(3)) { 0 -> Pl(BrainParams(), r.range(1f, 1.3f), 0); 1 -> oldPl(r.range(.95f, 1.4f), r.int(4)); else -> builder(r, k) } }
 for (w in listOf(a[2].toFloat())) { WIDE = w; println("мир ±$w"); val x = plc(me, q, n, rv); println("  без просмотра %.3f".format(x.average()))
 for ((pk, no, rb) in a.drop(3).map { it.split(":").let { z -> Triple(z[0].toFloat(), z[1].toFloat(), z.getOrElse(2) { "0" }.toFloat()) } }) { PEEK = pk; NOISE = no; RBST = rb; val t = System.currentTimeMillis(); for (sc in listOf(4, 5)) cmp("  режим $sc просмотр $pk с, неточность $no запас $rb", x, plc(Pl(p, 1.1f, 0, scout = sc), q, n, rv), t) } } } }
