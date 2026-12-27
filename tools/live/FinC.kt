import com.mergetacticsai.duel.*
import com.mergetacticsai.live.*
import java.io.File
import java.util.stream.IntStream
/** Что мешает сильнее. args: боёв, колоды, порт, номер, условия «видит/лишние/имя/разброс/кадров/задержка/знает» через ; */
object FinC { @JvmStatic fun main(z: Array<String>) { val book = SmashT.load(); val net = File(SmashT.R + "duel/net.txt").readText(); val n = z[0].toInt(); val foe = Host.DECKS.values.map { x -> x.split(' ').map { book.cardIx.getValue(it) }.toIntArray() }; val keys = SmashT.DECKS.keys.toList(); SMASHP = z[2].toInt(); val sum = LinkedHashMap<String, ArrayList<Double>>()
 for (k in z[1].split(',').map { it.toInt() }) { val a = SmashT.DECKS[keys[k]]!!.split(' ').map { book.cardIx.getValue(it) }.toIntArray()
  for (c in z[4].split(';')) { val v = c.split(47.toChar()).map { it.toFloat() };
   val r = DoubleArray(n); IntStream.range(0, n).parallel().forEach { g -> val x = Blind.game(book, net, z[3].toLong() + g * 7, Host.RIVALS[3].lv, Host.RIVALS[3], a, foe[g % 12], v[6] > 0f, { q -> Cam(book, q, v[0], v[1], v[2], v[3]) }, v[4], v[5], false, null); r[g] = if (x == 0) 1.0 else if (x < 0) .5 else .0 }
   sum.getOrPut(c) { ArrayList() }.addAll(r.toList()); println("%-20s %-30s %3.0f%%".format(keys[k], c, r.average() * 100)); System.out.flush() } }
 val b = sum.values.first(); for ((c, x) in sum) { val d = DoubleArray(x.size) { x[it] - b[it] }; val m = d.average(); println("ИТОГО %-30s %3.0f%%  разница %+.0f ±%.0f".format(c, x.average() * 100, m * 100, 196 * Math.sqrt(d.sumOf { (it - m) * (it - m) } / d.size / d.size))) }; System.exit(0) } }
