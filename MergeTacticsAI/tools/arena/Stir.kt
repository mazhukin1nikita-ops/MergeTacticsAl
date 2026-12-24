import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
/** Простой без эликсира: насколько охотнее распродавать лишнее. */
object Stir { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val q = a[1].toLong(); val o = load("tools/arena/brain_f.txt"); val w = load("tools/arena/brain_g.txt"); RMIN = 1f; RMAX = 2.2f; HALL += o.toArray(); PF = .4f; RG = 6; COPIES = 10; val rv = HUM(o); RICH = 2
 fun p(ea: Float, sl: Float = 99f, sk: Float = 1f) = real(pl9(w, 1, 5, .85f, "", ea, 3f, Brain.PRO_MASK, 2.3f, 1.5f, false, 3f, 10f, 5f, 3, sl, sk))
 val me = p(18f); println("сейчас: " + eval(me, q, n, rv).toString().take(90)); val x = plc(me, q, n, rv); fun t(s: String, y: Pl) { cmp(s, x, plc(y, q, n, rv), 0L); System.out.flush() }
 for ((l, k) in listOf(14f to 2f, 14f to 4f, 11f to 3f, 9f to 4f)) t("простой >$l с, x$k", p(18f, l, k)) } }
