import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
object Tank { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val q = a[1].toLong(); RICH = a[2].toInt(); val w = load("tools/arena/brain_f.txt"); RMIN = 1f; RMAX = 2.2f; HALL += w.toArray(); PF = .4f; RG = 6; COPIES = 10; val rv = HUM(w)
 fun p(x: BrainParams = w, fm: Long = Brain.PRO_MASK, fk: Float = 1.25f, ek: Float = 0f, h3: Boolean = false, i2: Int = 5) = real(pl9(x, 1, i2, .85f, "", 18f, 3f, fm, fk, ek, h3))
 val me = p(); println("0.20.0: " + eval(me, q, n, rv)); val x = plc(me, q, n, rv); fun t(s: String, y: Pl) { val t = System.currentTimeMillis(); cmp(s, x, plc(y, q, n, rv), t); System.out.flush() }
 val v = ed(w, 21 to 14f); t("x2.3", p(x = v, fk = 2.3f)); for (ek in listOf(1f, 1.25f, 1.5f)) t("x2.3, в конце x$ek", p(x = v, fk = 2.3f, ek = ek)); for (ek in listOf(1f, 1.25f)) t("x3, в конце x$ek", p(x = v, fk = 3f, ek = ek))
 t("x2.3/1.25, 3★ на поле держать", p(x = v, fk = 2.3f, ek = 1.25f, h3 = true)); t("x3/1.25, 3★ держать", p(x = v, fk = 3f, ek = 1.25f, h3 = true)); t("x2.3/1.25, 2★ с р4", p(x = v, fk = 2.3f, ek = 1.25f, i2 = 4)); t("x2.3/1.25, 2★ не беречь", p(x = v, fk = 2.3f, ek = 1.25f, i2 = 99)) } }
