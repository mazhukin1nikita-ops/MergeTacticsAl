import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
/** Настоящие раунды против симулятора: та же начальная позиция, та же скорость. Насколько настоящий итог хуже предсказанного. */
fun hnd(u: String): Hand { val h = Hand(); if (u.isNotEmpty()) for (x in u.split(",")) { val (w, y) = x.split(" "); h.add(S12.index.getValue(y.dropLast(1)), y.last() - '0', w == "f") }; return h }
object Calib { @JvmStatic fun main(a: Array<String>) { PF = .4f; RG = 6; DBL = (System.getenv("DBL") ?: "0").toFloat(); val pw = Brain(); val str = { h: Hand -> pw.power(h, pw.best(h)) }; val z = ArrayList<Double>(); val only = a.getOrNull(0)
 for (l in java.io.File("rounds.txt").readLines()) { val f = l.split("|"); val rd = f[1].toInt(); if (rd < 2 || only != null && f[0] != only) continue; val md = when {
   f[8].startsWith("Подар") -> Mod.TRAIT_GIFT
   f[8].startsWith("Перв") -> Mod.FIRST_FREE
   else -> Mod.NONE }
  val prm = load(when (f[0]) { "m13" -> "tools/arena/brain_e.txt"
   "m14" -> "tools/arena/brain_f.txt"
   else -> "tools/arena/brain_d.txt" }); val ir = f[0] == "m14"; val bt = f[12].toFloat().coerceIn(.6f, 1.6f)
  val real = hnd(f[9]).also { it.cap = 6; it.cap = intArrayOf(2, 3, 4, 5, 6, 6, 6)[rd - 1] }; val rs = str(real); val n = 600; val s = FloatArray(n); var bu = 0; var mg = 0; var sl = 0
  for (k in 0 until n) { val h0 = hnd(f[5]).also { it.round = rd; it.elixir = f[2].toInt(); it.left = f[3].toFloat() - (System.getenv("TAX") ?: "0").toFloat(); it.merges = f[4].toInt(); it.hp = f[7].toIntOrNull() ?: 5; it.mod = md; it.first = md == Mod.FIRST_FREE; it.cap = real.cap; f[6].split(",").forEachIndexed { i, c -> it.shop[i] = S12.index[c] ?: 0 } }
   val pl = if (ir) pl9(prm, 1, 5, bt, "", 18f) else Pl(prm, 1f, 0, "", { val b = Brain(prm); b.fav = Brain.PRO_MASK; b.favK = Brain.PRO_K; b::decide }, cash = 3f, ahead = true, buyT = bt)
   val seat = Seat(pl, 77L + k); seat.h.set(h0); seat.h.mod = md; seat.h.first = h0.first; seat.h.pool = IntArray(S12.troops.size) { u -> maxOf(0, 10 - (0 until h0.n).sumOf { if (h0.id[it] == u) 1 shl (h0.star[it] - 1) else 0 } - seat.r.int(4)) }; val b0 = seat.h.buys; seat.turn(); s[k] = str(seat.h); bu += seat.h.buys - b0; mg += seat.h.merges - h0.merges }
  s.sort(); val pc = s.count { it < rs } * 100.0 / n; z += pc
  println("%s р%d эл.%s %.1f с, покупка %.2f | начало %.1f | на деле: %.1f, покупок %s, слияний %s, эл. %s | в симуляторе: %.1f, покупок %.1f, слияний %.1f | место среди симуляций %.0f%%".format(f[0], rd, f[2], f[3].toFloat(), bt, str(hnd(f[5]).also { it.cap = real.cap }), rs, f[10], f[13], f[14], s.average(), bu.toFloat() / n, mg.toFloat() / n, pc)) }
 println("среднее %.0f%% (должно быть 50)".format(z.average())) } }
