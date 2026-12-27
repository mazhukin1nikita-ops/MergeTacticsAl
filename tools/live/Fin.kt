import com.mergetacticsai.duel.*
import java.io.File
import java.util.stream.IntStream
/** Итог: бот с глазами против уровней тренировки. args: боёв, колода бота (-1 — все), знает ли колоду соперника */
object Fin { @JvmStatic fun main(z: Array<String>) { val book = CardBook(File("app/src/main/assets/duel/cards.txt").readText()); val net = File("app/src/main/assets/duel/net.txt").readText(); val n = z[0].toInt(); val decks = Host.DECKS.values.map { x -> x.split(' ').map { book.cardIx.getValue(it) }.toIntArray() }
 for (q in z[1].split(',')) for (know in listOf(true, false)) for (r in 0..4) { if (!know && r !in 1..2) continue; val w = IntStream.range(0, n).parallel().mapToDouble { g -> val x = Blind.game(book, net, 500000L + g * 7 + r, Host.RIVALS[3].lv, Host.RIVALS[r], decks[if (q == "a") g / 12 % 12 else q.toInt()], decks[g % 12], know, { m -> Cam(book, m, .75f, .3f, if (know) .85f else .65f, .35f) }, 3.5f, .5f, false, null); if (x == 0) 1.0 else if (x < 0) .5 else .0 }.sum() / n
  println("колода %s, колода соперника %s, против %-9s %.0f%% ±%.0f".format(if (q == "a") "любая" else Host.DECKS.keys.toList()[q.toInt()], if (know) "известна" else "неизвестна", Host.RIVALS[r].title, w * 100, 196 * Math.sqrt(w * (1 - w) / n))); System.out.flush() } } }
