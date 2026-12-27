import com.mergetacticsai.live.*
import com.mergetacticsai.duel.*
import java.io.File
/** Запись b2: время кадров берём из журнала. args: колода соперника через запятую или «-», порог */
object Real2 { @JvmStatic fun main(a: Array<String>) { val n = PyNets(); val (nm, v) = vecs("cards_vec.txt"); val A = "../MergeTacticsAI/app/src/main/assets/"; val book = CardBook(File(A + "duel/cards.txt").readText() + "\n" + File(A + "live/cards_extra.txt").readText()); val R = "/home/claude/w/b2/"
 val at = HashMap<Int, Float>(); for (l in File(R + "battle.txt").readLines()) { val m = Regex("\\[(\\d+):(\\d+):([\\d.]+)] f(\\d+) \\| ВИЖУ").find(l) ?: continue; val g = m.groupValues; at[g[4].toInt()] = g[1].toInt() * 3600f - 71000f + g[2].toInt() * 60 + g[3].toFloat() }
 val foe = if (a[0] == "-") null else a[0].split(','); Brain.ALIEN = a[1].toFloat()
 val c = LiveCore(book, File(A + "duel/net.txt").readText(), n, nm, v, foe, Host.RIVALS.last(), null, { }, { println("      ЖУРНАЛ $it") })
 for (i in 1..83) { val f = raw(R + "raw/%04d.raw".format(i)); c.frame(f, at[i] ?: continue, .5f); val j = c.last?.json ?: continue; if (i % 2 == 0) println("$i hp" + j.substringAfter("\"hp\":").substringBefore(",\"seen") + " " + j.substringAfter("units\":").substringBefore(",\"eyes") + "  " + (c.brain?.tracks?.list?.filter { it.side == 1 && it.weight > 0 }?.joinToString(" ") { "%d:%.1f/%d".format(it.id, it.odd / it.weight, it.hits) } ?: "")) }
 System.exit(0) } }
