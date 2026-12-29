import com.mergetacticsai.duel.*
import com.mergetacticsai.lab.*
import com.mergetacticsai.live.*
import java.io.*
import java.net.Socket
import java.nio.*
import java.util.*
import java.util.concurrent.atomic.*
/** Связь с сервером: S — ученик, G — исходная модель за соперника, T — подсказка учителя к прежнему вопросу ученика (без ответа), R — итог боя. */
class Wire { private val s = Socket("127.0.0.1", 9931).also { it.tcpNoDelay = true }; private val o = BufferedOutputStream(s.getOutputStream(), 1 shl 16); private val i = DataInputStream(BufferedInputStream(s.getInputStream(), 1 shl 16)); private val back = ByteArray(2311 * 4)
 fun send(kind: Int, id: Int, obs: IntArray, open: ByteArray) { val n = obs[48].coerceIn(0, 200); val b = ByteBuffer.allocate(12 + (224 + n * 34) * 4 + 2307).order(ByteOrder.LITTLE_ENDIAN); b.putInt(kind).putInt(id).putInt(n); for (k in 0 until 224 + n * 34) b.putInt(obs[k]); b.put(open, 0, 2307); o.write(b.array()) }
 fun ask(): FloatArray { o.flush(); i.readFully(back); val f = FloatArray(2311); ByteBuffer.wrap(back).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(f); return f }
 fun tell(a: Int, b: Int, c: Int) { val q = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN); q.putInt(3).putInt(a).putInt(b * 100000 + c); o.write(q.array()); o.flush() } }
class Remote(private val w: Wire, private val kind: Int, private val ids: AtomicInteger) : SmashNet { var last = -1; override fun run(obs: IntArray, open: ByteArray): FloatArray { val id = if (kind == 0) ids.incrementAndGet() else 0; w.send(kind, id, obs, open); last = id; return w.ask() } }
/** Копия телефона, к каждому вопросу которой позже прикладывается ответ учителя, видящего настоящее поле в миг, когда карта ляжет. */
class Pupil(private val inner: LiveSeat, private val net: Remote, private val wire: Wire, private val w: Words, private val lag: Float) : Seat { private val due = ArrayDeque<Pair<Int, Float>>(); private val z = IntArray(7024)
 override fun reset() { inner.reset(); due.clear(); net.last = -1 }
 override fun act(j: Judge, s: Int): Int { val t = j.obs[s][55] / 1000f; while (due.isNotEmpty() && t >= due.peekFirst().second - .02f) { val q = due.pollFirst(); w.smash(j.obs[s], z); wire.send(2, q.first, z, j.open[s]) }
  net.last = -1; val a = inner.act(j, s); if (net.last >= 0) due.addLast(net.last to t + lag); return a } }
/** args: потоков зерно доляХога доляЧистогоСоперника [боёв] ; колоды из decks.txt */
object J43 { @JvmStatic fun main(z: Array<String>) { val th = z[0].toInt(); val base = z[1].toLong(); val hog = z[2].toFloat(); val pure = z[3].toFloat(); val max = z.getOrNull(4)?.toInt() ?: Int.MAX_VALUE; val names = File(J3.A + "live/smash_names.txt").readText(); val onnx = File(J3.A + "live/smash.onnx").readBytes(); val ids = AtomicInteger(); val games = AtomicInteger()
  val lines = File(J3.A + "live/decks.txt").readLines(); val keys = lines[0].split(' '); val know = names.lineSequence().filter { it.startsWith("C ") }.map { it.split(' ')[1] }.toSet()
  val meta = lines.drop(1).take(500).map { l -> val q = l.split(' '); q[0].toFloat() to q.drop(1).map { keys[it.toInt()] } }.filter { it.second.size == 8 && it.second.all { c -> c in know } }; val sum = meta.sumOf { Math.sqrt(it.first.toDouble()) }; val own = (Host.DECKS + J30.EXTRA).values.map { it.split(' ') }; val h26 = Host.DECKS.getValue("Хог 2.6").split(' ')
  (0 until th).map { n -> kotlin.concurrent.thread { val book = J3.load(); val j = Judge(J3.EXE, J3.TAB); val w = Words(book, names, onnx, j); val wire = Wire(); val r = Random(base * 7919 + n * 31L); r.nextInt()
   fun any(): List<String> { if (r.nextFloat() < .4f) return own[r.nextInt(own.size)]; var q = r.nextDouble() * sum; for (m in meta) { q -= Math.sqrt(m.first.toDouble()); if (q <= 0) return m.second }; return own[0] }
   while (true) { val g = games.incrementAndGet(); if (g > max) break; val mine = r.nextFloat() < hog; val a = (if (mine) h26 else any()).map { book.cardIx.getValue(it) }.toIntArray(); val b = any().map { book.cardIx.getValue(it) }.toIntArray(); val clean = r.nextFloat() < pure; val s = r.nextInt(2)
    fun pupil(d: IntArray): Pupil { val lag = if (r.nextFloat() < .6f) .27f else .5f; val eye = r.nextFloat(); val q = if (eye < .15f) 0f else .6f + r.nextFloat() * .8f; val net = Remote(wire, 0, ids); val sd = r.nextLong(); val told = Math.ceil(lag * 4.0 + .01).toFloat() / 4f + 1f
     return Pupil(LiveSeat(book, w, { Smash(book, net, names, sd or 1L) }, sd, d, J31.NET, J31.setup("off"), 1f - .13f * q, .03f * q, 1f - .08f * q, .3f * q, 5.5f, lag, told, 0f, 1f - .2f * q, 4f), net, wire, w, lag) }
    val me = pupil(a); val foe: Seat = if (clean) SmashSeat(book, w, Remote(wire, 1, ids), names, r.nextLong()) else pupil(b)
    val p0 = runCatching { bout(j, w, r.nextInt(1 shl 30), if (s == 0) a else b, if (s == 0) b else a, if (s == 0) me else foe, if (s == 0) foe else me) }.getOrElse { println("сбой: $it"); -1f }; if (p0 < 0f) continue
    val p = if (s == 0) p0 else 1f - p0; val o = j.obs[s]; fun hp(q: Int) = (0..2).sumOf { (o[q + it * 2].toDouble() / maxOf(1, o[q + it * 2 + 1])) }
    wire.tell((if (mine) 1 else 0) + (if (clean) 2 else 0), Math.round(p * 2), Math.round((o[4] - o[5] + (hp(36) - hp(42)) / 3) * 1000 + 10000).toInt()) }; j.close() } }.forEach { it.join() }; System.exit(0) } }
