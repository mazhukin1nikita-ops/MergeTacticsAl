import com.mergetacticsai.map.*
/** Мини-пекка: спереди или сзади; и кому стоять на клетке невидимости. Наши настоящие поля против чужих полей того же раунда. */
object Mini { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val B = bats(java.io.File(".").list()!!.filter { it.startsWith("p_") || it.startsWith("p3_") }.sorted()).filter { it.own.size >= 3 && it.foe.size >= 3 }
 val M = S12.index.getValue("mini_pekka"); val TK = setOf("knight", "giant", "mega_knight", "boss_bandit").map { S12.index.getValue(it) }
 fun win(x: Team, y: Team, s: Long): Double { val b = Battle(s); val r = Rng(s + 1); var q = 0.0; repeat(n) { q += b.fight(x, y, Rules().random(r)) }; return q / n }
 fun cell(t: Team, i: Int, rows: List<Int>): Int { val used = (0 until t.size).filter { it != i }.map { t.cell[it] }; for (r in rows) for (c in listOf(0, 4, 1, 3, 2)) if (r * 5 + c !in used) return r * 5 + c; return t.cell[i] }
 fun rep(name: String, d: List<Double>) { val m = d.average(); println("%-34s %+.1f ±%.1f %%  (%d)".format(name, m * 100, 196 * Math.sqrt(d.sumOf { (it - m) * (it - m) } / d.size / d.size), d.size)) }
 val R = B.flatMap { b -> B.filter { it.rd == b.rd && it !== b }.shuffled(java.util.Random(b.rd.toLong() + b.own.size)).take(6).map { b.own to it.foe } }
 for (z in 1..4) { val f = ArrayList<Double>(); val g = ArrayList<Double>(); for ((o, e) in R) { val i = (0 until o.size).filter { o.unit[it] !in TK }.minByOrNull { o.star[it] } ?: continue; val x = o.copy(); x.unit[i] = M; x.star[i] = z; val p = x.copy(); p.cell[i] = cell(x, i, listOf(0, 1)); val q = x.copy(); q.cell[i] = cell(x, i, listOf(3, 2)); val wp = win(p, e, 5); f += win(q, e, 5) - wp }; rep("мини-пекка $z★: сзади минус спереди", f) }
 for (dz in 0..1) for (late in listOf(false, true)) { val f = ArrayList<Double>(); val f0 = ArrayList<Double>(); val rr = java.util.Random(9); for ((o, e) in R) { if ((o.size >= 5) != late) continue; val i = (0 until o.size).filter { o.unit[it] !in TK && S12.troops[o.unit[it]].id != "firecracker" }.minByOrNull { com.mergetacticsai.strategy.Power.unit[o.unit[it] * 4 + o.star[it] - 1] } ?: continue; val x = o.copy(); x.unit[i] = M; x.star[i] = minOf(4, o.star[i] + dz)
   val free = (0..19).filter { it !in o.cell }; x.cell[i] = free[rr.nextInt(free.size)]; val w0 = win(o, e, 5); f0 += win(x, e, 5) - w0; x.tiled = i; x.tile = 2; f += win(x, e, 5) - w0 }; rep("мини на клетке вместо слабейшего, звёзд +$dz, поздно=$late", f); rep("   то же без клетки", f0) }
 if (a.size > 1) return
 val by = HashMap<String, ArrayList<Double>>(); val rr = java.util.Random(3)
 for ((o0, e) in R) for (mini in listOf(false, true)) { val o = o0.copy(); if (mini) { val i = (0 until o.size).filter { o.unit[it] !in TK }.minByOrNull { o.star[it] } ?: continue; o.unit[i] = M; o.star[i] = 2; o.cell[i] = cell(o, i, listOf(0, 1)) }
  val free = (0..19).filter { it !in o.cell }; val t = free[rr.nextInt(free.size)]; val base = win(o, e, 7)
  for (i in 0 until o.size) { val x = o.copy(); x.cell[i] = t; x.tiled = i; x.tile = 2; if (mini && o.unit[i] != M) continue; by.getOrPut(S12.troops[o.unit[i]].id + (if (mini) "*" else "") + (if (t / 5 <= 1) " клетка спереди" else " клетка сзади")) { ArrayList() } += win(x, e, 7) - base } }
 for ((k, v) in by.entries.sortedByDescending { it.value.average() }) if (v.size >= 12) rep(k, v) } }
