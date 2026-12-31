import com.mergetacticsai.live.*
import java.io.File
import java.util.Locale
/** Отдельные кадры через глаза бота: где войска, как их зовёт сеть имён, часики. Вырезки 72 на 72 пишет рядом. args: папка выход */
object One { @JvmStatic fun main(a: Array<String>) { val n = PyNets(); val o = File(a[1] + ".txt").printWriter(); val bin = File(a[1] + ".bin").outputStream().buffered(1 shl 20); var k = 0; val pf = Proof()
  for (p in File(a[0]).listFiles()!!.filter { it.name.startsWith("f_") }.sortedBy { it.name }) { val i = p.name.substring(2, 6); val m = javax.imageio.ImageIO.read(p); val f = Frame(m.width, m.height, m.getRGB(0, 0, m.width, m.height, null, 0, m.width)); val g = Geo.guess(m.width, m.height)
   val v = g.view(f); val h = n.find(v)!!; val s = Seen(h, FloatArray(0), FloatArray(0)); val l = Look.spots(s, .3f, BooleanArray(6) { true })
   if (l.isNotEmpty()) { val c = Zoom.cut(f, g, l); val q = n.names(l.size, c)!!; for ((j, z) in l.withIndex()) { val r = q[j]; val t = r.indices.sortedByDescending { r[it] }.take(4); bin.write(c, j * 15552, 15552)
     o.println("U ${k++} $i ${z.side} %.2f %.2f %.2f ".format(Locale.US, z.x, z.y, z.p) + t.joinToString(" ") { (if (it == Zoom.NONE) "none" else Zoom.NAMES.getOrElse(it) { "x$it" }) + ":%.2f".format(Locale.US, Math.exp(r[it].toDouble())) }) } }
   for (d in Dials.look(f, g)) o.println("D $i ${d.side} %.2f %.2f %.2f".format(Locale.US, d.x, d.y, d.done)) }
  o.close(); bin.close(); System.exit(0) } }
