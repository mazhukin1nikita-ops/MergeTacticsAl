import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
/** Сборка с видео как основная: во сколько раз ценить её войска. */
object Fav { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val q = a[1].toLong(); RICH = a[2].toInt(); val p = load(a[3]); RMIN = 1f; RMAX = 2.2f; HALL += p.toArray(); PF = .4f
 val rv = { r: Rng, k: Int -> when (r.int(3)) { 0 -> Pl(p, r.range(1f, 1.3f), 0, cash = 3f); 1 -> oldPl(r.range(.95f, 1.4f), r.int(4)); else -> builder(r, k) } }
 fun pl(k: Float, m: Long, f: Int = 0, pp: BrainParams = p) = Pl(pp, 1.1f, f, "", { val b = Brain(pp); b.fav = m; b.favK = k; b::decide }, cash = 3f, buyT = .8f)
 val me = pl(1f, 0L); println("лишнего $RICH: " + eval(me, q, n, rv)); val x = plc(me, q, n, rv)
 fun t(s: String, y: Pl) { val t = System.currentTimeMillis(); cmp(s, x, plc(y, q, n, rv), t) }
 val six = listOf("knight", "mega_knight", "giant", "boss_bandit", "firecracker", "princess").fold(0L) { m, id -> m or (1L shl S12.index.getValue(id)) }
 for (k in listOf(1.1f, 1.2f, 1.35f, 1.6f)) t("8 войск x$k", pl(k, Brain.PRO_MASK)); for (k in listOf(1.15f, 1.35f)) t("6 войск x$k", pl(k, six))
 for (f in listOf(1, 2, 3, 4)) t("расстановка $f", pl(1f, 0L, f)) } }
