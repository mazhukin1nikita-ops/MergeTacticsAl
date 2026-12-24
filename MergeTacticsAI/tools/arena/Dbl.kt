import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
/** Цена второй продажи подряд (0.15–0.19) при настоящих помехах: 2,6 с раунда уходит на просмотр соперника и расстановку, 5 % нажатий не проходят. */
object Dbl { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val q = a[1].toLong(); val w = load("tools/arena/brain_f.txt"); RMIN = 1f; RMAX = 2.2f; HALL += w.toArray(); PF = .4f; RG = 6; COPIES = 10
 val rv = { r: Rng, k: Int -> when (r.int(3)) { 0 -> Pl(w, r.range(1f, 1.3f), 0, cash = 3f); 1 -> oldPl(r.range(.95f, 1.4f), r.int(4)); else -> builder(r, k) } }
 for (rich in listOf(2, 4)) { RICH = rich; val me = pl9(w, 1, 5, .85f, "", 18f).also { it.tax = 2.6f; it.miss = .05f }; val x = listOf(1f, .5f, 0f).map { d -> DBL = d; println("эл. +$rich, вторая продажа $d: " + eval(me, q, n, rv)); plc(me, q, n, rv) }
  cmp("без ошибки против ошибки всегда", x[0], x[2], 0L); cmp("против ошибки через раз", x[1], x[2], 0L) } } }
