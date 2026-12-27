import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
/** Гоблины и обмен без продажи. [a]: каток, зерно, лишний эликсир, режим или all, варианты: gob:till:buy:keep. Первый — база. */
object Gob { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val q = a[1].toLong(); val w = load("tools/arena/brain_g.txt"); RMIN = 1f; RMAX = 2.2f; HALL += w.toArray(); PF = .4f; RG = 6; COPIES = 4; val rv = HUM(w); MODX = if (a[3] == "all") null else Mod.valueOf(a[3])
 for (rc in a[2].split(",").map { it.toInt() }) { RICH = rc; var b: IntArray? = null; println("лишний $rc, режим ${a[3]}")
  for (v in a.drop(4)) { val c = v.split(":").map { it.toFloat() }; val t = System.currentTimeMillis(); fun mk(p: BrainParams) = BrainParams.of(p.toArray().also { it[25] = c[0]; it[27] = c[1]; it[28] = c[2] })
   val pl = phone(mk(BrainParams()), two = mk(BrainParams.RICH)) { x -> x.favK = 2.2f; x.endK = 1.5f; x.bossBuy = 10f; x.tankBuy = 5f; x.bossFrom = 5; x.ironTank = 5 }; pl.keep = c[3] > 0f
   val (p, s) = line(pl, q, n, rv); if (b == null) { b = p; println("  база $v место %.3f".format(p.average())) } else cmp("  $v", b, p, t); println("      $s"); System.out.flush() } } } }
