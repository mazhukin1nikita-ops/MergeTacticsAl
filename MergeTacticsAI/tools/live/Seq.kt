import com.mergetacticsai.live.*
import com.mergetacticsai.duel.*
import java.io.File
object Seq { @JvmStatic fun main(a: Array<String>) { val n = PyNets(); val (nm, v) = vecs("cards_vec.txt"); val A = "app/src/main/assets/duel/"; val book = CardBook(File(A + "cards.txt").readText()); val info = File("seq/info.txt").readLines()
 var now = 0f; val c = LiveCore(book, File(A + "net.txt").readText(), n, nm, v, "archers cannon goblin_barrel knight mini_pekka musketeer witch ice_spirit".split(' '), null, Host.RIVALS[3], null, { println("сохранил: $it") }, { println("%.1f ЖУРНАЛ %s".format(now, it)) }); var hit = 0; var tot = 0; var ex = 0
 for (i in info.indices) { now += .5f; val f = raw("seq/%03d.raw".format(i)); val m = c.frame(f, now, .5f); if (m != null) println("%.1f НАЖАТЬ карта %.3f,%.3f поле %.3f,%.3f%s".format(now, m.cx, m.cy, m.x, m.y, if (m.drag) " перетащить" else ""))
  val b = c.brain ?: continue; val L = info[i].split(' ').filter { ':' in it }.map { it.split(':') }; val T = b.tracks.list.filter { it.firm }.toMutableList(); for (q in L) { tot++; val t = T.filter { it.side == q[1].toInt() }.minByOrNull { Math.hypot(it.x - q[2].toDouble(), it.y - q[3].toDouble()) }; if (t != null && Math.hypot(t.x - q[2].toDouble(), t.y - q[3].toDouble()) < 1.8) { hit++; T.remove(t) } }; ex += T.size
  if (i % 7 == 6) println("%.1f есть: %s\n     вижу: %s\n     %s".format(now, info[i], b.tracks.list.filter { it.firm }.joinToString(" ") { "${Names.UNITS[it.unit]}:${it.side}:%.1f:%.1f".format(it.x, it.y) }, c.last?.json?.take(160))) }
 println("после склейки кадров: найдено %.2f, верно %.2f; глаза ${c.eyesMs} мс, решение ${c.thinkMs} мс".format(hit.toFloat() / tot, hit.toFloat() / (hit + ex))) } }
