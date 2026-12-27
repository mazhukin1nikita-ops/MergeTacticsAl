import com.mergetacticsai.live.*
import com.mergetacticsai.duel.*
import java.io.File
/** Запись b2: время кадров берём из журнала. args: колода соперника через запятую или «-», порог */
object Real6 { @JvmStatic fun main(a: Array<String>) { val n = PyNets(); val (nm, v) = vecs("cards_vec.txt"); val A = "../MergeTacticsAI/app/src/main/assets/"; val book = CardBook(File(A + "duel/cards.txt").readText() + "\n" + File(A + "live/cards_extra.txt").readText()); val R = "/home/claude/w/rec3/"
 val at = HashMap<Int, Float>(); for (l in File(R + "battle.txt").readLines()) { val m = Regex("\\[(\\d+):(\\d+):([\\d.]+)] f(\\d+) \\| ВИЖУ").find(l) ?: continue; val g = m.groupValues; at[g[4].toInt()] = g[1].toInt() * 3600f - 80000f + g[2].toInt() * 60 + g[3].toFloat() }
 val foe = if (a[0] == "-") null else a[0].split(','); Brain.ALIEN = a[1].toFloat()
 val c = LiveCore(book, File(A + "duel/net.txt").readText(), n, nm, v, foe, Host.RIVALS.last(), null, { }, { println("      ЖУРНАЛ $it") }, null, a.getOrNull(2)?.split(44.toChar()))
 for (i in 1..158) { val f = raw(R + "raw/%04d.raw".format(i)); c.frame(f, at[i] ?: continue, .5f); val j = c.last?.json ?: continue; if (i % 5 == 0) println("$i " + j.substringAfter("\"hand\":").substringBefore(",\"seen") + " " + j.substringAfter("\"hp\":").substringBefore(",\"seen") ) }
 System.exit(0) } }
