import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
/** Экзамен. [a]: каток на режим, зерно, лишний эликсир через запятую, числа бедной, числа богатой, режимы (all — все), идеи новой версии и идеи прежней, как в Idea. */
object Final29 { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val q = a[1].toLong(); val w = load("tools/arena/brain_g.txt"); RMIN = 1f; RMAX = 2.2f; HALL += w.toArray(); PF = .4f; RG = 6; COPIES = 4; KINGS = true; val rv = HUM(w); val x0 = nums(a[3]); val y0 = nums(a[4]); val old = idea(a[7], x0, y0); val new = idea(a.getOrElse(6) { "" }, x0, y0)
 val ms = if (a[5] == "all") MODS.toList() else a[5].split(",").map { Mod.valueOf(it) }
 for (rc in a[2].split(",").map { it.toInt() }) { RICH = rc; val A = ArrayList<Int>(); val B = ArrayList<Int>(); for (m in ms) { MODX = m; val t = System.currentTimeMillis(); val (x, s) = line(old, q, n, rv); val (y, z) = line(new, q, n, rv); A += x.toList(); B += y.toList(); cmp("лишний $rc ${m.name} было %.3f".format(x.average()), x, y, t); if (m == Mod.NONE) println("    было  $s\n    стало $z") }
  cmp("ИТОГО лишний $rc было %.3f, 1-х %.1f → %.1f%%".format(A.average(), 100.0 * A.count { it == 1 } / A.size, 100.0 * B.count { it == 1 } / B.size), A.toIntArray(), B.toIntArray(), System.currentTimeMillis()) } } }
