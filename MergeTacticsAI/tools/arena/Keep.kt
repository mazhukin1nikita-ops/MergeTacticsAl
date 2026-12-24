import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
object Keep { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val q = a[1].toLong(); RICH = a[2].toInt(); val o = load("tools/arena/brain_d.txt"); val w = load("tools/arena/brain_e.txt"); RMIN = 1f; RMAX = 2.2f; HALL += w.toArray(); PF = .4f; RG = 6; COPIES = 10
 val rv = { r: Rng, k: Int -> when (r.int(3)) { 0 -> Pl(w, r.range(1f, 1.3f), 0, cash = 3f); 1 -> oldPl(r.range(.95f, 1.4f), r.int(4)); else -> builder(r, k) } }
 fun pl(p: BrainParams, keep: Boolean, ah: Boolean, bt: Float, k: Float = Brain.PRO_K) = Pl(p, 1.1f, 0, "", { val b = Brain(p); b.fav = Brain.PRO_MASK; b.favK = k; b.keepBest = keep; b::decide }, cash = 3f, ahead = ah, buyT = bt).also { it.set = { b -> b.keepBest = keep } }
 for (bt in listOf(1f, .75f)) { val me = pl(o, false, true, bt); println("лишнего $RICH, покупка $bt, 0.17.0: " + eval(me, q, n, rv)); val x = plc(me, q, n, rv); fun t(s: String, y: Pl) { val t = System.currentTimeMillis(); cmp(s, x, plc(y, q, n, rv), t) }
  t("новые параметры", pl(w, false, true, bt)); t("  + основной состав не трогать", pl(w, true, true, bt)); t("  без продажи заранее", pl(w, false, false, bt)); t("  без сборки", pl(w, false, true, bt, 1f)); println("   " + eval(pl(w, false, true, bt), q, n, rv)) } } }
