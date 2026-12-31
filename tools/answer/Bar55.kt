// Собирается вместе с tools/lab/Judge.kt и просчётом приложения; таблицы карт для судьи в архив не входят.
import com.mergetacticsai.duel.*
import java.util.Locale
/** То же в просчёте приложения: Бочка летит, ответ через [t] секунд. */
object Bar55 { @JvmStatic fun main(z: Array<String>) { val book = J3.load(); val d = Duel(book)
 fun id(k: String) = book.cardIx.getValue(k)
 val my = "log ice_spirit skeletons knight musketeer hog ice_golem fireball".split(' ').map { id(it) }.toIntArray(); val foe = "goblin_barrel princess goblin_gang knight inferno_tower ice_spirit rocket log".split(' ').map { id(it) }.toIntArray()
 fun run(c: String?, x: Float, y: Float, at: Float): String { d.start(my, foe, 5L); val h = d.hp[0]; d.cast(1, book.cards[id("goblin_barrel")], 3.5f, 25.5f); var t = 0f; var done = c == null; var land = -1f; while (t < 9f) { if (!done && t >= at - .01f) { d.cast(0, book.cards[id(c!!)], x, y); done = true }; d.elixir[0] = 0f; d.elixir[1] = 0f; d.step(); t += Duel.DT; if (land < 0f && (6 until d.n).any { d.side[it] == 1 }) land = t }; return "%.0f (%.1f%%) упала %.2f".format(Locale.US, h - d.hp[0], 100 * (h - d.hp[0]) / h, land) }
 println("ничего ${run(null, 0f, 0f, 0f)}"); for (y in listOf(24.5f, 26.5f, 27.5f, 28.5f)) println("log $y: " + listOf(1f, 1.5f, 2f, 2.5f, 3f, 3.5f, 4f).joinToString(" | ") { "$it ${run("log", 3.5f, y, it)}" }); for (c in listOf("ice_spirit", "skeletons", "knight", "musketeer", "ice_golem")) for (y in listOf(23.5f, 27.5f)) println("$c $y: " + listOf(.75f, 1.5f, 2.25f, 3f).joinToString(" | ") { "$it ${run(c, 3.5f, y, it)}" }); System.exit(0) } }
