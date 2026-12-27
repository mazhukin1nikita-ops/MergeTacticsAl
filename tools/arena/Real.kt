import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
/** Оценка продажи с насыщением. RICH — лишний эликсир за раунд. */
object Real { @JvmStatic fun main(a: Array<String>) { val p = load("tools/arena/brain_a.txt"); RMIN = 1f; RMAX = 2.2f; val n = a[0].toInt(); val q = a[1].toLong(); RICH = a[2].toInt(); HALL += p.toArray(); PF = .4f
 val rv = { r: Rng, k: Int -> when (r.int(3)) { 0 -> Pl(BrainParams(), r.range(1f, 1.3f), 0); 1 -> oldPl(r.range(.95f, 1.4f), r.int(4)); else -> builder(r, k) } }
 val me = Pl(p, 1.1f, 0, cash = 3f); println("лишнего $RICH: " + eval(me, q, n, rv)); val x = plc(me, q, n, rv)
 for (v in a.drop(3)) { val t = System.currentTimeMillis(); val z = if (v.contains(",")) BrainParams.of(p.toArray().copyOf(16) + v.split(",").map { it.toFloat() }.toFloatArray()) else load(v); val pl = Pl(z, 1.1f, 0, cash = 3f); cmp(v, x, plc(pl, q, n, rv), t); if (a.size < 6) println("    " + eval(pl, q, n, rv)) } } }
