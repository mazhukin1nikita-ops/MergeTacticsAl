import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
/** Настоящая 0.24.0 (Brain24) против новой версии с её числами по умолчанию. [a]: каток, зерно, лишний эликсир через запятую. */
object Final25 { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val q = a[1].toLong(); val w = load("tools/arena/brain_g.txt"); RMIN = 1f; RMAX = 2.2f; HALL += w.toArray(); PF = .4f; RG = 6; COPIES = 4; val rv = HUM(w)
 // Продажу вдогонку за покупкой обе версии решают одним и тем же кодом, поэтому у 0.24.0 она идёт с прежними числами.
 val old = phone(w).let { z -> Pl(w, z.speed, z.form, "", { val b = Brain24(w); b.fav = Brain.PRO_MASK; b.favK = 2.3f; b.keepBest = true; b.iron3 = 1; b.iron2 = 5; b.ease = 18f; b.endK = 1.5f; b.bossK = 3f; b.bossBuy = 10f; b.tankBuy = 5f; b.ironTank = 5; b.firstFav = .6f; b::decide }, cash = z.cash, ahead = z.ahead, buyT = z.buyT).also { it.set = z.set; it.tax = z.tax; it.miss = z.miss; it.rw = 1; it.mk2 = 1; it.echo = 1 } }
 val new = phone(BrainParams(), two = BrainParams.RICH) { b -> b.favK = 2.2f; b.endK = 1.5f; b.bossBuy = 10f; b.tankBuy = 5f; b.bossFrom = 5; b.ironTank = 5 }
 for (rc in a[2].split(",").map { it.toInt() }) { RICH = rc; val A = ArrayList<Int>(); val B = ArrayList<Int>(); for (m in MODS) { MODX = m; val t = System.currentTimeMillis(); val (x, s) = line(old, q, n, rv); val (y, z) = line(new, q, n, rv); A += x.toList(); B += y.toList(); cmp("лишний $rc ${m.name} было %.3f".format(x.average()), x, y, t); if (m == Mod.NONE) println("    было  $s\n    стало $z") }
  cmp("ИТОГО лишний $rc было %.3f, 1-х %.1f → %.1f%%".format(A.average(), 100.0 * A.count { it == 1 } / A.size, 100.0 * B.count { it == 1 } / B.size), A.toIntArray(), B.toIntArray(), System.currentTimeMillis()) } } }
