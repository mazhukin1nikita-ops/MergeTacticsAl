import com.mergetacticsai.duel.*
import com.mergetacticsai.lab.*
import java.io.File
/** Отпечаток боёв: одинаковый до и после ускорения — значит, поведение не изменилось. */
object Hash { @JvmStatic fun main(z: Array<String>) { val R = "/home/claude/w/MergeTacticsAI/app/src/main/assets/"; val book = CardBook(File(R + "duel/cards.txt").readText() + "\n" + File(R + "live/cards_extra.txt").readText()); val net = File(R + "duel/net.txt").readText(); var h = 0L
  for (g in 0 until 400) { val r = java.util.Random(g * 7919L); fun dk(): IntArray { return (0 until book.cards.size).shuffled(r).take(8).toIntArray() }; val e = Bout(book).run(g.toLong(), dk(), dk(), RandomPlayer(book, g + 1L), RandomPlayer(book, g + 2L), g % 2 == 0); h = h * 1000003 + e.hash }
  println("случайные колоды: $h"); val ev = Evolution(book, Versions(FileBox(File("/tmp/none" + System.nanoTime())), net)); val f = ev.fighter(Version(1, "a", 0, 0, Weights.DEFAULT, net)); val t = System.nanoTime(); val r = Series(book, f, f, 12, 31, threads = 1, keep = 24).run(); h = 0; for (x in r.tapes) h = h * 1000003 + x.result.hash; println("ИИ: $h, ${r.games} боёв за ${(System.nanoTime() - t) / 1000000} мс") } }
