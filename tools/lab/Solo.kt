import com.mergetacticsai.duel.*
import java.io.File
/** Одна карта идёт к башне без защиты: когда первый удар и сколько снято за 40 секунд. */
object Solo { @JvmStatic fun main(z: Array<String>) { val R = "/home/claude/w/MergeTacticsAI/app/src/main/assets/"; val book = CardBook(File(R + "duel/cards.txt").readText() + "\n" + File(R + "live/cards_extra.txt").readText())
  for (l in File("/tmp/map.txt").readLines()) { val f = l.split(' '); if (f[3] != "troop") continue; val c = book.cardIx.getValue(f[0]); val fill = (0 until 8).filter { it != c }.take(7).toIntArray(); val d = Duel(book); d.start(intArrayOf(c) + fill, intArrayOf(c) + fill, 1); d.elixir[0] = 10f
   if (!d.play(0, 0, 3.5f, 32f - 13.5f)) { println("${f[0]} НЕТ"); continue }; val h = d.hp[3] + d.hp[4] + d.hp[5]; var first = 0f; while (d.time < 40f && !d.over) { d.step(); if (first == 0f && d.hp[3] + d.hp[4] + d.hp[5] < h - .5f) first = d.time }; println("${f[0]} %.1f %d".format(java.util.Locale.US, first, (h - d.hp[3] - d.hp[4] - d.hp[5]).toInt())) } } }
