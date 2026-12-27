import com.mergetacticsai.duel.*
/** Все карты вразнобой: нет ли бесконечностей, вылетов за поле, застрявших войск. */
object Fuzz { @JvmStatic fun main(a: Array<String>) { val r = java.util.Random(3); var bad = 0; var mx = 0; val stuck = HashMap<String, Int>(); val dealt = HashMap<String, Float>()
 for (g in 0 until a[0].toInt()) { val d = Duel(BOOK); val dk = IntArray(8) { (g * 8 + it) % 100 }; d.start(dk, dk, g.toLong()); val pos = HashMap<Int, FloatArray>()
  while (!d.over) { d.step(); if (r.nextInt(12) == 0) { val s = r.nextInt(2); d.elixir[s] = 10f; val y = if (s == 0) 17f + 14f * r.nextFloat() else 15f * r.nextFloat(); d.play(s, r.nextInt(4), 18f * r.nextFloat(), y) }; mx = maxOf(mx, d.n)
   for (i in 0 until d.n) { if (!d.x[i].isFinite() || !d.y[i].isFinite() || !d.hp[i].isFinite() || d.x[i] < 0 || d.x[i] > 18 || d.y[i] < 0 || d.y[i] > 32) { bad++; if (bad < 5) println("ПЛОХО ${d.u(i).name} ${d.x[i]} ${d.y[i]} ${d.hp[i]}") }
    if (i >= 6 && d.u(i).speed > 0 && !d.busy[i] && d.stun[i] <= 0 && d.deploy[i] <= 0) { val p = pos.getOrPut(d.uid[i]) { floatArrayOf(d.x[i], d.y[i], d.time) }; if (Math.abs(p[0] - d.x[i]) + Math.abs(p[1] - d.y[i]) > .5f) { p[0] = d.x[i]; p[1] = d.y[i]; p[2] = d.time } else if (d.time - p[2] > 5f) { stuck.merge(d.u(i).name, 1, Int::plus); p[2] = d.time } } else pos.remove(d.uid[i]) } } }
 println("плохих $bad, больше всего на поле $mx, стояли без дела 5 с: ${stuck.entries.sortedByDescending { it.value }.take(20)}")
 // Каждая карта одна против пустой стороны: сколько снимет башне.
 println(BOOK.cards.joinToString { c -> val d = Duel(BOOK); d.start(IntArray(8), IntArray(8), 1); d.cast(0, c, 3.5f, if (c.anywhere) (if (c.type == "barrel" || c.spell) 6.5f else 9f) else 18f); val h = d.hp.copyOf(6).sum(); repeat(400) { d.step() }; "${c.name} ${(h - d.hp.copyOf(6).sum()).toInt()}" }) } }
