import com.mergetacticsai.live.*
import com.mergetacticsai.duel.*
import java.io.File
/** Запись боя, где бот делает те же ходы, что сделал тогда, и на каждом кадре спрашиваем модель, что бы она сыграла. args: запись выход [модель имена] */
object Rep7 { @JvmStatic fun main(a: Array<String>) { val n = PyNets(); val E = "/home/claude/w/eye/"; val l0 = File(E + "cards_vec.txt").readLines().filter { it.isNotBlank() }; val A = "/home/claude/w/MergeTacticsAI/app/src/main/assets/"
  val book = CardBook(File(A + "duel/cards.txt").readText() + "\n" + File(A + "live/cards_extra.txt").readText()); Brain.HINT = .6f; Brain.HOLD = 1.5f
  val R = "/home/claude/w/${a[0]}/"; val at = java.util.TreeMap<Int, Float>(); fun tm(g: List<String>) = (g[1].toInt() + (if (g[1].toInt() < 12) 24 else 0)) * 3600f - 43200f + g[2].toInt() * 60 + g[3].toFloat()
  val put = ArrayList<Triple<Float, String, IntArray>>()
  for (l in File(R + "battle.txt").readLines()) { Regex("\\[(\\d+):(\\d+):([\\d.]+)] f(\\d+) \\| ВИЖУ").find(l)?.let { at[it.groupValues[4].toInt()] = tm(it.groupValues) }; Regex("\\[(\\d+):(\\d+):([\\d.]+)] f(\\d+) \\| Ставлю «(.+?)» в клетку (\\d+), (\\d+)").find(l)?.let { put += Triple(tm(it.groupValues), it.groupValues[5], intArrayOf(it.groupValues[6].toInt(), it.groupValues[7].toInt())) } }
  val net = OrtSmash(File(a.getOrElse(2) { A + "live/top.onnx" }).readBytes(), 1); val m = Smash(book, net, File(a.getOrElse(3) { A + "live/top_names.txt" }).readText(), 1); m.heat = .05f
  val c = LiveCore(book, null, n, l0.map { it.substringBefore(' ') }, l0.map { x -> x.split(' ').drop(1).map { it.toFloat() }.toFloatArray() }.toTypedArray(), null, Host.RIVALS.last(), null, {}, {}, null, null, Decks(File(A + "live/decks.txt").readText(), book))
  val out = File(a[1]).printWriter(); val sh = Brain::class.java.getDeclaredField("shown").also { it.isAccessible = true }; val rv = Brain::class.java.getDeclaredMethod("getRival")
  for ((i, t) in at) { val p = File(R + "raw/%04d.raw".format(i)); if (!p.exists()) continue; val mv = c.frame(raw(p.path), t, 1.35f); val b = c.brain ?: continue; if (mv != null) b.failed(mv.order); for (n0 in listOf("wait", "retry")) LiveCore::class.java.getDeclaredField(n0).also { it.isAccessible = true }.set(c, null); val j = c.last?.json ?: ""; if ("\"hand\":" !in j) continue
   val hand = Regex("\"hand\":\\[(.*?)]").find(j)!!.groupValues[1].split(',').map { book.cardIx[it.trim('"')] ?: -1 }.toIntArray(); val next = book.cardIx[Regex("\"next\":\"(.*?)\"").find(j)!!.groupValues[1]] ?: -1; val el = Regex("\"el\":(-?\\d+)").find(j)!!.groupValues[1].toFloat()
   val my = Brain::class.java.getDeclaredField("tick").also { it.isAccessible = true }
   val mst = Master(File(A + "live/master_hog.txt").readText()); if (b.trust == 0f) { mst.tune(b); Brain::class.java.getDeclaredField("smash").also { it.isAccessible = true }.set(b, m) }
   val rd = Reading(emptyList(), -1f, el.toInt(), IntArray(6) { -1 }, BooleanArray(6) { true }, hand, next); val q = b.decide(rd, .6f); val d = b.view
   val f = (6 until d.n).filter { d.hp[it] > 0f }.joinToString(" ") { "${if (d.side[it] == 0) "+" else "-"}${d.u(it).name}(%.0f,%.0f,%.0f)".format(java.util.Locale.US, d.x[it], d.y[it], d.hp[it]) }
   out.println("f$i t${b.time.toInt()} эл${el.toInt()} ${q?.let { "СТАВИТ ${it.card.key} ${it.x.toInt()},${it.y.toInt()} (%.1f)".format(java.util.Locale.US, it.gain) } ?: b.why} | $f")
   val nx = at.higherEntry(i)?.value ?: 1e9f; for (z in put) if (z.first >= t && z.first < nx) { val cd = book.cards.first { it.name == z.second }; val sl = hand.indexOf(cd.id).let { if (it < 0) 0 else it }; b.played(Order(sl, cd, z.third[0] + .5f, z.third[1] + .5f, 0f), z.first - t + .6f) } }
  out.close(); System.exit(0) } }
