import com.mergetacticsai.duel.*
import java.io.File
object Line { @JvmStatic fun main(z: Array<String>) { val R = "/home/claude/w/MergeTacticsAI/app/src/main/assets/"; val book = CardBook(File(R + "duel/cards.txt").readText() + "\n" + File(R + "live/cards_extra.txt").readText())
  for (a in z) { val c = book.cardIx.getValue(a); val fill = (0 until 8).filter { it != c }.take(7).toIntArray(); val d = Duel(book); d.start(intArrayOf(c) + fill, intArrayOf(c) + fill, 1); d.elixir[0] = 10f; d.play(0, 0, 3.5f, 18.5f)
   var h = d.hp[3] + d.hp[4] + d.hp[5]; print("$a:"); while (d.time < 40f && !d.over) { d.step(); val q = d.hp[3] + d.hp[4] + d.hp[5]; if (q < h - .5f) print(" %.1f=%d".format(java.util.Locale.US, d.time, (h - q).toInt())); h = q }; println() } } }
