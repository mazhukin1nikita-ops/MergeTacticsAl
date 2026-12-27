import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
/** Проверка идей парными катками. [a]: каток, зерно, числа бедной, числа богатой, список режимов, идеи через ; вида hold=0.5,edge=3,deny=0.3,aim=0.5@5 */
object IdeaS { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val q = a[1].toLong(); val w = load("tools/arena/brain_g.txt"); RMIN = 1f; RMAX = 2.2f; HALL += w.toArray(); PF = .4f; RG = 6; COPIES = 4; KINGS = true; RICH = -9; val rv = { r: Rng, k: Int -> idea(a[6], nums(a[2]), nums(a[3])) }; val x0 = nums(a[2]); val y0 = nums(a[3])
 fun mk(s: String) = idea(s, x0, y0)
 for (md in a[4].split(",")) { MODX = if (md == "all") null else Mod.valueOf(md); val t = System.currentTimeMillis(); val b = line(mk(a[6]), q, n, rv); println("$md как есть %.3f %s".format(b.first.average(), b.second)); for (s in a[5].split(";")) { KNOW = "know" in s; val c = line(mk(s), q, n, rv); KNOW = false; cmp("  ${s.substringAfter("axe=2@1@1,", s)}", b.first, c.first, t); println("     " + c.second) } } } }
