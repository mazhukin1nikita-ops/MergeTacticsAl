import com.mergetacticsai.map.*
/** Прогноз с поправкой на танков и без, с быстрой раскруткой Валькирии и без: на старых и на новых боях. */
object Cal12 { @JvmStatic fun main(a: Array<String>) { val L = Cal9.all(); val NEW = setOf(233802, 234637, 235225, 238, 1057, 1807, 2137, 2716, 3259, 3514)
 for ((nm, fix, spin) in listOf(Triple("0.29", false, 9f), Triple("0.30", true, 9f), Triple("0.30+раскрутка", true, .5f), Triple("0.29+раскрутка", false, .5f))) { Rules.SPIN = spin
  val P = L.map { (f, mod) -> f to run3(f, 600, if (mod == "") .025f else 0f, 5) { u, _ -> if (mod == "Зелье роста") u.potion = true; if (mod == "Последний герой") u.lastHero = true; if (!fix) for (i in Rules.FIX.indices) { u.hp[i] /= Rules.FIX[i]; u.dmg[i] /= Rules.FIX[i] } } }
  fun r(q: List<Pair<Fact, Float>>) = "%.3f (%d боёв, угадано %.0f%%)".format(q.map { (f, p0) -> val p = p0.coerceIn(.03f, .97f); -Math.log((if (f.win) p else 1 - p).toDouble()) }.average(), q.size, 100.0 * q.count { (it.second > .5f) == it.first.win } / q.size)
  val v = S12.index.getValue("valkyrie"); println("%-16s старые %s | новые %s | с Валькирией %s".format(nm, r(P.filter { it.first.m !in NEW }), r(P.filter { it.first.m in NEW }), r(P.filter { v in it.first.own.unit || v in it.first.foe.unit }))) } } }
