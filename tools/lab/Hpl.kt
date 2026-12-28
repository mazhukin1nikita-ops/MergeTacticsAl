import com.mergetacticsai.duel.*
import java.io.File
object Hpl { @JvmStatic fun main(z: Array<String>) { val R = "/home/claude/w/MergeTacticsAI/app/src/main/assets/"; val book = CardBook(File(R + "duel/cards.txt").readText() + "\n" + File(R + "live/cards_extra.txt").readText())
  for (a in z) { val c = book.cardIx.getValue(a); val fill = (0 until 8).filter { it != c }.take(7).toIntArray(); val d = Duel(book); d.start(intArrayOf(c) + fill, intArrayOf(c) + fill, 1); d.elixir[0] = 10f; d.play(0, 0, 3.5f, 18.5f)
   var l = -1; print("$a:"); while (d.time < 20f && !d.over) { d.step(); if (d.n > 6 && d.side[6] == 0) { val h = d.hp[6].toInt(); if (h != l) { print(" %.1f/%.1f:%d".format(java.util.Locale.US, d.time, 32 - d.y[6], h)); l = h } } }; println() } } }
