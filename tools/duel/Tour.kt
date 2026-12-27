import com.mergetacticsai.duel.*
import java.util.stream.IntStream
/** Игрок самоигры: числа и глубина. */
class Bot(val w: FloatArray, val lv: Ai.Level, val net: String? = null, val lag: Float = 0f)
val BOOK = CardBook(java.io.File("app/src/main/assets/duel/cards.txt").readText()); val DK = Decks.L.values.map { Decks.of(BOOK, it) }
/** Бой: 1 — победила сторона 0, 0,5 — ничья. */
fun match(p0: Bot, p1: Bot, d0: IntArray, d1: IntArray, seed: Long): Float { val d = Duel(BOOK); d.start(d0, d1, seed); d.shuffle(0); d.shuffle(1); val ai = arrayOf(Ai(BOOK, Weights(p0.w), seed * 2 + 1, p0.net?.let { Net(it) }), Ai(BOOK, Weights(p1.w), seed * 2 + 2, p1.net?.let { Net(it) })); val lv = arrayOf(p0.lv, p1.lv); val m = Array(2) { Memory(BOOK) }; val nx = floatArrayOf(1f, 1f)
 while (!d.over) { d.step(); for (s in 0..1) if (d.time >= nx[s]) { nx[s] = d.time + lv[s].every; val p = ai[s].decide(d, s, lv[s], m[1 - s].hand()); if (p != null) { val c = d.deck[s][p.slot]; if (d.play(s, p.slot, p.x, p.y)) m[s].played(c) } } }
 return if (d.winner == 0) 1f else if (d.winner == 1) 0f else .5f }
/** Доля очков [a] против [b]: каждая пара колод играется дважды, со сменой сторон и колод. */
fun score(a: Bot, b: Bot, n: Int, from: Long): FloatArray = IntStream.range(0, n / 2).parallel().mapToObj { i -> val r = java.util.Random(from * 7919 + i); val x = DK[r.nextInt(DK.size)]; val y = DK[r.nextInt(DK.size)]; val s = from * 100003 + i; (match(a, b, x, y, s) + 1f - match(b, a, x, y, s)) / 2f }.toList().toFloatArray()
fun say(t: String, x: FloatArray, t0: Long) { val m = x.average(); val sd = Math.sqrt(x.sumOf { (it - m) * (it - m) } / x.size / x.size); println("%-34s %.1f%% ±%.1f  %d с".format(t, 100 * m, 196 * sd, (System.currentTimeMillis() - t0) / 1000)); System.out.flush() }
object Tour { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val W0 = Weights.DEFAULT; val B = Bot(W0, Ai.Level(8f, 12, 4, 0f, .5f)); val t = System.currentTimeMillis()
 for (z in a.drop(1)) { val q = z.split(","); var h = 8f; var r = 12; var k = 4; var ev = .5f; val w = W0.clone(); for (e in q) { val (x, y) = e.split("="); when { x == "h" -> h = y.toFloat(); x == "r" -> r = y.toInt(); x == "k" -> k = y.toInt(); x == "ev" -> ev = y.toFloat(); else -> w[x.drop(1).toInt()] = y.toFloat() } }; say(z, score(Bot(w, Ai.Level(h, r, k, 0f, ev)), B, n, 1), t) } } }
