import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
/** Сколько покупок по раундам и сколько секунд бот простоял, не дождавшись эликсира. */
object Buys { @JvmStatic fun main(a: Array<String>) { val q = 91L; RICH = 2; val o = load("tools/arena/brain_f.txt"); val w = load("tools/arena/brain_g.txt"); RMIN = 1f; RMAX = 2.2f; HALL += o.toArray(); PF = .4f; RG = 6; COPIES = 10; val rv = HUM(o)
 fun show(nm: String, p: Pl) { val b = DoubleArray(9); val c = IntArray(9); val id = DoubleArray(9); IDLE = id; for (i in 0 until 800) { val r = Rng(q * 1000003 + i); val s = play(q * 7919 + i, listOf(p) + (1..3).map { rv(r, it) })[0]; for (k in 1..7) if (s.by[k] > 0) { b[k] += (s.by[k] - s.by[k - 1]).toDouble(); id[k] += (if (s.idl[k] > 5f) 100.0 else 0.0); c[k]++ } }; println(nm + (1..7).joinToString("  ") { "р$it %.1f/%.0f%%".format(b[it] / c[it], id[it] / c[it]) }) }
 show("0.20.0 ", real(pl9(o, 1, 5, .85f, "", 18f, 3f, Brain.PRO_MASK, 1.25f))); show("0.21.0 ", real(pl9(w, 1, 5, .85f, "", 18f, 3f, Brain.PRO_MASK, 2.3f, 1.5f, false, 3f, 10f, 5f)))
 for ((l, k) in listOf(14f to 2f, 14f to 4f, 11f to 3f)) show("простой >$l x$k ", real(pl9(w, 1, 5, .85f, "", 18f, 3f, Brain.PRO_MASK, 2.3f, 1.5f, false, 3f, 10f, 5f, 3, l, k))) } }
