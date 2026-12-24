import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
object Add { @JvmStatic fun main(a: Array<String>) { val p = load("tools/arena/brain_c.txt"); RMIN = 1f; RMAX = 2.2f; val n = a[0].toInt(); val q = a[1].toLong(); RICH = a[2].toInt(); HALL += p.toArray(); PF = .4f
 val rv = { r: Rng, k: Int -> when (r.int(3)) { 0 -> Pl(p, r.range(1f, 1.3f), 0); 1 -> oldPl(r.range(.95f, 1.4f), r.int(4)); else -> builder(r, k) } }
 val me = Pl(p, 1.1f, 0); println("лишнего $RICH: " + eval(me, q, n, rv)); val x = plc(me, q, n, rv)
 for (c in listOf(3f, 8f)) { val t = System.currentTimeMillis(); cmp("быстрая продажа, пока до конца круга > $c", x, plc(Pl(p, 1.1f, 0, cash = c), q, n, rv), t) }
 for (f in listOf(3f, 6f, 10f)) { val z = p.toArray(); z[9] = f; val t = System.currentTimeMillis(); cmp("плавный конец $f", x, plc(Pl(BrainParams.of(z), 1.1f, 0), q, n, rv), t) }
 val z = p.toArray(); z[8] += 1f; val t = System.currentTimeMillis(); cmp("конец круга на 1 с раньше", x, plc(Pl(BrainParams.of(z), 1.1f, 0), q, n, rv), t) } }
