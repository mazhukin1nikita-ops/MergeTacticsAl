// Собирается вместе с tools/lab/Judge.kt и просчётом приложения; таблицы карт для судьи в архив не входят.
import com.mergetacticsai.duel.*
import com.mergetacticsai.lab.*
import java.io.File
import java.util.Locale
/** Где просчёт приложения врёт про защиту: угроза у моста, наш ответ через секунду, потеря башни за 14 с у судьи и у нас. */
object Gap { @JvmStatic fun main(z: Array<String>) { val out = File(z[0]).printWriter(); val names = File(J3.A + "live/smash_names.txt").readText(); val onnx = File(J3.A + "live/smash.onnx").readBytes(); val book = J3.load(); val j = Judge(J3.EXE, J3.TAB); val w = Words(book, names, onnx, j); val e = Duel(book); val d = Duel(book)
 fun id(k: String) = book.cardIx.getValue(k)
 val hog = "hog musketeer ice_golem ice_spirit skeletons knight fireball log".split(' ').map { id(it) }; val fill = "knight archers giant musketeer mini_pekka valkyrie minions bomber".split(' ').map { id(it) }
 val foes = book.cards.filter { !it.spell && it.squads.any { q -> !book.units[q.unit].building } && w.card[it.id] != null }.map { it.key }
 val ans = listOf("" to 0f, "knight" to 21.5f, "skeletons" to 21.5f, "ice_spirit" to 22.5f, "ice_golem" to 21.5f, "musketeer" to 24.5f, "log" to 22.5f, "fireball" to 21.5f)
 for (f in foes) { val fd = book.cards[id(f)]; val row = StringBuilder("%-18s".format(f)); for ((c, y) in ans) { val my = (if (c == "") hog else listOf(id(c)) + hog.filter { it != id(c) }).toIntArray(); val fo = (listOf(id(f)) + fill.filter { it != id(f) }.take(7)).toIntArray(); var ok = false
  for (seed in 1..80) { if (!j.start(seed, my.map { w.card[it]!! }, fo.map { w.card[it]!! })) break; if ((7..10).any { j.obs[1][it] >= 0 && w.cards[j.obs[1][it]] == id(f) } && (c == "" || (7..10).any { j.obs[0][it] >= 0 && w.cards[j.obs[0][it]] == id(c) })) { ok = true; break } }
  if (!ok) { row.append(" %-12s".format("—")); continue }; while (!j.done && (j.obs[0][55] < 5000 || j.obs[1][2] < fd.cost * 10000 + 500)) { j.step(0, 0) }
  fun hand(s: Int, k: String) = (7..10).indexOfFirst { j.obs[s][it] >= 0 && w.cards[j.obs[s][it]] == id(k) }
  val fy = if (fd.anywhere) 9.5f else 17.5f
  val b: Int = action(j.open[1], hand(1, f), 14.5f, fy); if (b == 0) { row.append(" %-12s".format("клетка")); continue }
  d.start(my, fo, 5L); d.cast(1, fd, 3.5f, 32f - fy); val h = d.hp[0]; var t = 0f; var sent = c == ""; var first = true; w.fill(e, j.obs[0], emptyList(), emptyList(), 1L, j.obs[1]); val h1 = e.hp[0]; val at = if (c == "log" || c == "fireball") 2f else 1f; var bad = false
  while (t < 14f && !j.done) { var a = 0; if (!sent && t >= at - .01f) { a = action(j.open[0], hand(0, c), 3.5f, y); d.cast(0, book.cards[id(c)], 3.5f, y); sent = true }; if (!j.step(a, if (first) b else 0)) { bad = true; break }; first = false; for (k in 0 until (if ((t / .25f).toInt() % 2 == 0) 3 else 2)) { d.elixir[0] = 0f; d.elixir[1] = 0f; d.step() }; t += .25f }
  if (bad) { row.append(" %-12s".format("отказ")); continue }; w.fill(e, j.obs[0], emptyList(), emptyList(), 1L, j.obs[1]); val x = h1 - maxOf(0f, e.hp[0]); val v = h - maxOf(0f, d.hp[0]); row.append(" %-12s".format("%.0f/%.0f%s".format(Locale.US, x, v, if (Math.abs(x - v) > 450) "!" else ""))) }
  out.println(row); out.flush() }
 out.close(); j.close(); System.exit(0) } }
