import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
/** Скорость рук и продажа, пока вылетают карточки. */
object New { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val q = a[1].toLong(); RICH = a[2].toInt(); val p = load(a[3]); RMIN = 1f; RMAX = 2.2f; HALL += p.toArray(); PF = .4f; if (a.size > 4) MODX = Mod.valueOf(a[4])
 val rv = { r: Rng, k: Int -> when (r.int(3)) { 0 -> Pl(p, r.range(1f, 1.3f), 0, cash = 3f); 1 -> oldPl(r.range(.95f, 1.4f), r.int(4)); else -> builder(r, k) } }
 val me = Pl(p, 1.1f, 0, cash = 3f); println("лишнего $RICH: " + eval(me, q, n, rv)); val x = plc(me, q, n, rv)
 fun t(s: String, pl: Pl) { val t = System.currentTimeMillis(); cmp(s, x, plc(pl, q, n, rv), t) }
 t("продажа заранее", Pl(p, 1.1f, 0, cash = 3f, ahead = true)); t("покупка 0,7", Pl(p, 1.1f, 0, cash = 3f, buyT = .7f)); t("оба", Pl(p, 1.1f, 0, cash = 3f, ahead = true, buyT = .7f)); for (g in listOf(6, 12)) { RG = g; t("заранее при эликсире от $g", Pl(p, 1.1f, 0, cash = 3f, ahead = true, buyT = .7f)) } } }
