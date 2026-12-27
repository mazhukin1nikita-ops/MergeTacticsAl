import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
/** Что даёт каждая хитрость в своём режиме. [a]: каток, зерно, режим, варианты. */
object Mods { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val q = a[1].toLong(); val w = load("tools/arena/brain_g.txt"); RMIN = 1f; RMAX = 2.2f; HALL += w.toArray(); PF = .4f; RG = 6; COPIES = 10; RICH = 2; val rv = HUM(w); MODX = Mod.valueOf(a[2])
 fun me(ff: Float = 0f, sv: Float = .5f, sc: Float = 2.5f, ec: Int = 0, sl: Int = 0): Pl { val p = real(pl9(w, 1, 5, .85f, "", 18f, 3f, Brain.PRO_MASK, 2.3f, 1.5f, false, 3f, 10f, 5f)); val s0 = p.set!!; val x = Pl(p.p, p.speed, p.form, p.name, { val b = Brain(w); s0(b); b.firstFav = ff; b.firstPow = sv; b.firstPair = sc; b::decide }, cash = p.cash, ahead = p.ahead, buyT = p.buyT); x.set = { b -> s0(b); b.firstFav = ff; b.firstPow = sv; b.firstPair = sc }; x.tax = p.tax; x.miss = p.miss; x.echo = ec; x.slot = sl; return x }
 val b = plc(me(.6f), q, n, rv); println("${a[2]}: как в 0.21.0 место %.3f".format(b.average()))
 for (v in a.drop(3)) { val c = v.split(":").map { it.toFloat() }; val t = System.currentTimeMillis(); cmp(v, b, plc(me(c[0], c[1], c[2], c[3].toInt(), c[4].toInt()), q, n, rv), t); System.out.flush() } } }
