import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
/** Как запас магазина меняет катку и сколько дают копии на вырост. */
object Pool { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val q = a[1].toLong(); RICH = a[2].toInt(); RMIN = 1f; RMAX = 2.2f; HALL += BrainParams().toArray(); PF = .4f; RG = 6
 val b0 = BrainParams().toArray()
 val rv = { r: Rng, k: Int -> when (r.int(3)) { 0 -> Pl(BrainParams(), r.range(1f, 1.3f), 0, cash = 3f); 1 -> oldPl(r.range(.95f, 1.4f), r.int(4)); else -> builder(r, k) } }
 fun pl(z: FloatArray) = Pl(BrainParams.of(z), 1.1f, 0, "", { val b = Brain(BrainParams.of(z)); b.fav = Brain.PRO_MASK; b.favK = Brain.PRO_K; b::decide }, cash = 3f, ahead = true, buyT = .9f)
 for (c in listOf(0, 8, 10, 13)) { COPIES = c; println("запас $c: " + eval(pl(b0), q, n, rv)) }
 COPIES = 10; val x = plc(pl(b0), q, n, rv)
 for ((g, w) in listOf(.5f to 0f, 1f to 0f, 0f to 1f, 0f to 3f, .7f to 2f, 1.4f to 4f, 1.4f to 8f)) { val z = b0.clone(); z[19] = g; z[20] = w; val t = System.currentTimeMillis(); cmp("беречь $g, искать $w", x, plc(pl(z), q, n, rv), t) } } }
