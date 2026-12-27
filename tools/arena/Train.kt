import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
/** Тренировочные режимы. [a]: каток, зерно, режим, варианты tipK:levelK (первый — база). */
object Train { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val q = a[1].toLong(); val w = load("tools/arena/brain_g.txt"); RMIN = 1f; RMAX = 2.2f; HALL += w.toArray(); PF = .4f; RG = 6; COPIES = 10; RICH = 2; val rv = HUM(w); MODX = Mod.valueOf(a[2])
 fun me(tk: Float, lk: Float): Pl { val p = real(pl9(w, 1, 5, .85f, "", 18f, 3f, Brain.PRO_MASK, 2.3f, 1.5f, false, 3f, 10f, 5f)); val s0 = p.set!!; val f = { b: Brain -> s0(b); b.firstFav = .6f; b.firstPair = if (MODX == Mod.FIRST_FREE) 2.5f else 0f; b.tipK = tk; b.levelK = lk }; val x = Pl(p.p, p.speed, p.form, p.name, { val b = Brain(w); f(b); b::decide }, cash = p.cash, ahead = p.ahead, buyT = p.buyT); x.set = f; x.tax = p.tax; x.miss = p.miss; return x }
 var b: IntArray? = null
 for (v in a.drop(3)) { val c = v.split(":").map { it.toFloat() }; val t = System.currentTimeMillis(); val r = plc(me(c[0], c[1]), q, n, rv); if (b == null) { b = r; println("${a[2]} база $v место %.3f, первых %.1f%%".format(r.average(), 100.0 * r.count { it == 1 } / n)) } else { cmp(v, b!!, r, t); println("    первых %.1f%%".format(100.0 * r.count { it == 1 } / n)) }; System.out.flush() } } }
