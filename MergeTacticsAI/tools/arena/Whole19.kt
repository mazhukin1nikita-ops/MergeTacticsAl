import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
/** 0.18.0 против 0.19.0: войска 3★ состава не продаются никогда, 2★ — с пятого раунда. [a]: каток, зерно, лишний эликсир, параметры 0.18.0 и 0.19.0. */
object Whole19 { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val q = a[1].toLong(); val o = load(a[3]); val w = load(a[4]); RMIN = 1f; RMAX = 2.2f; HALL += o.toArray(); PF = .4f; RG = 6; COPIES = 10
 val rv = { r: Rng, k: Int -> when (r.int(3)) { 0 -> Pl(o, r.range(1f, 1.3f), 0, cash = 3f); 1 -> oldPl(r.range(.95f, 1.4f), r.int(4)); else -> builder(r, k) } }
 for (rich in a[2].split(",").map { it.toInt() }) { RICH = rich; val me = pl9(o, 99, 99, .92f); println("лишнего $rich, 0.18.0: " + eval(me, q, n, rv)); val x = plc(me, q, n, rv)
  fun t(s: String, y: Pl) { val t = System.currentTimeMillis(); cmp(s, x, plc(y, q, n, rv), t); println("   " + eval(y, q, n, rv)); System.out.flush() }
  t("0.18.0 с запретом продажи", pl9(o, 1, 5, .92f)); t("0.19.0, та же скорость", pl9(w, 1, 5, .92f, "", 18f)); t("0.19.0, покупка 0,75", pl9(w, 1, 5, .75f, "", 18f)) } } }
