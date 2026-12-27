import com.mergetacticsai.live.*
import com.mergetacticsai.duel.*
import java.io.File
/** Настоящий бой с телефона: гоняем кадры записи через весь код. args: сколько кадров */
object Real { @JvmStatic fun main(a: Array<String>) { val n = PyNets(); val (nm, v) = vecs("cards_vec.txt"); val A = "app/src/main/assets/"; val book = CardBook(File(A + "duel/cards.txt").readText() + "\n" + File(A + "live/cards_extra.txt").readText()); val R = "/home/claude/w/b1/raw/"
 val c = LiveCore(book, File(A + "duel/net.txt").readText(), n, nm, v, null, Host.RIVALS[3], null, { println("сохранил $it") }, { println("      ЖУРНАЛ $it") }); var ms = 0L; var k = 0
 for (i in 1..a[0].toInt()) { val f = raw(R + "%04d.raw".format(i)); val t = System.nanoTime(); val m = c.frame(f, i * 1.0f, .5f); if (i > 8) { ms += System.nanoTime() - t; k++ }; if (i % a[1].toInt() == 0) println("$i ${c.last?.json}") }
 println("кадр в среднем ${ms / 1000000 / k} мс (через мост)"); System.exit(0) } }
