import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
object Forms { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val p = BrainParams.of(java.io.File(a[1]).readText().split(",").map { it.toFloat() }.toFloatArray()); RMIN = 1f; RMAX = 2.2f; HALL += p.toArray(); val sd = 4242L
 for (i in FORMS.indices) println("%-12s %s".format(i.toString() + ":" + FORMS[i].joinToString("") + "/" + FORMR[i].joinToString(""), eval(Pl(p, 1.1f, i), sd, n, ::hard))) } }
fun hard(r: Rng, k: Int): Pl { val q = r.float(); return if (q < .45f) rival(r, k) else if (q < .8f) Pl(BrainParams.of(HALL[r.int(HALL.size)]), r.range(1f, 1.5f), r.int(FORMS.size), "чемпион") else oldPl(r.range(1f, 1.5f), r.int(4)) }
