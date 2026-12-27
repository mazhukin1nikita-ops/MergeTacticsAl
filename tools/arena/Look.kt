import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
/** Проверка взгляда вперёд: та же стратегия с доигрыванием и без него, на одних и тех же катках. */
fun lookPl(p: BrainParams, sp: Float, every: Int, mk: (BrainParams) -> Lookahead) = Pl(p, sp, 0, "look", { val b = Brain(p); val l = mk(p); var c = 0; { h: Hand -> if (!h.battle && h.left > p.tail + 1f) { if (c++ % every == 0) b.bold = l.choose(h, 0L, h.merges * 131L + h.left.toLong(), sp) } else { b.bold = 1f; c = 0 }; b.decide(h) } })
object LookOld { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val p = BrainParams.of(java.io.File(a[1]).readText().split(",").map { it.toFloat() }.toFloatArray()); RMIN = 1.2f; RMAX = 3.5f; val sd = 777L
 fun t(nm: String, pl: Pl) { val t0 = System.currentTimeMillis(); println("%-26s %s  %d с".format(nm, eval(pl, sd, n, ::mixed), (System.currentTimeMillis() - t0) / 1000)); System.out.flush() }
 t("0.12.0", oldPl(1.1f)); t("без настройки", Pl(BrainParams(), 1.1f, 0)); t("после самоигры", Pl(p, 1.1f, 0))
 for ((d, m) in listOf(.35f to .05f, .7f to .05f, .7f to .3f, 1.1f to .1f)) t("взгляд d$d m$m", lookPl(p, 1.1f, 4) { Lookahead(it, 10, drop = d, merge = m) }) } }
