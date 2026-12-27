import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
object Iron { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val q = a[1].toLong(); RICH = a[2].toInt(); val w = load("tools/arena/brain_f.txt"); RMIN = 1f; RMAX = 2.2f; HALL += w.toArray(); PF = .4f; RG = 6; COPIES = 10; val bt = .9f
 val rv = { r: Rng, k: Int -> when (r.int(3)) { 0 -> Pl(w, r.range(1f, 1.3f), 0, cash = 3f); 1 -> oldPl(r.range(.95f, 1.4f), r.int(4)); else -> builder(r, k) } }
 val me = pl9(w, 1, 5, bt); println("0.18.0: " + eval(me, q, n, rv)); val x = plc(me, q, n, rv); fun t(s: String, y: Pl) { val t = System.currentTimeMillis(); cmp(s, x, plc(y, q, n, rv), t); System.out.flush() }
 for ((q3, q2, es) in listOf(Triple(1, 99, 99f), Triple(1, 5, 25f), Triple(1, 5, 18f), Triple(1, 5, 12f), Triple(1, 4, 12f), Triple(1, 6, 99f))) t("3★ с р$q3, 2★ с р$q2, кроме >$es с", pl9(w, q3, q2, bt, "", es)) } }
