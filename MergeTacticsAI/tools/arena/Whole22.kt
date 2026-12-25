import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
/** 0.21.0 против 0.22.0: выбор наград, метка на войско без этого свойства, первая карточка раунда, крайний слот. [a]: каток, зерно, лишний эликсир, режимы. */
object Whole22 { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val q = a[1].toLong(); val w = load("tools/arena/brain_g.txt"); RMIN = 1f; RMAX = 2.2f; HALL += w.toArray(); PF = .4f; RG = 6; COPIES = 10; val rv = HUM(w)
 val nw = if (a.size > 4) load(a[4]) else w
 fun me(p: BrainParams, on: Int): Pl { val z = real(pl9(p, 1, 5, .85f, "", 18f, 3f, Brain.PRO_MASK, 2.3f, 1.5f, false, 3f, 10f, 5f)); val s0 = z.set!!; val f = if (on >= 1) .6f else 0f; val x = Pl(p, z.speed, z.form, "", { val b = Brain(p); s0(b); b.firstFav = f; if (on == 0) b.firstPair = 2.5f; b::decide }, cash = z.cash, ahead = z.ahead, buyT = z.buyT); x.set = { b -> s0(b); b.firstFav = f }; x.tax = z.tax; x.miss = z.miss; if (on >= 1) { x.rw = 1; x.mk2 = 1; x.echo = 1 }; return x }
 var sd = 0.0; var c = 0
 for (rich in a[2].split(",").map { it.toInt() }) for (m in (if (a[3] == "all") MODS.toList() else a[3].split(",").map { Mod.valueOf(it) })) { RICH = rich; MODX = m; val t = System.currentTimeMillis(); val x = plc(me(w, 0), q, n, rv); val y = plc(me(nw, 1), q, n, rv); sd += y.average() - x.average(); c++
  println("+%d %-14s 0.21.0 %.3f (1-е %.1f%%) → 0.22.0 %.3f (1-е %.1f%%)".format(rich, m, x.average(), x.count { it == 1 } * 100.0 / n, y.average(), y.count { it == 1 } * 100.0 / n)); cmp("", x, y, t); System.out.flush() }
 println("среднее по режимам %+.4f; каток %d, боёв %d".format(sd / c, GAMES.get(), FIGHTS.get())) } }
