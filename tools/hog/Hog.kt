import com.mergetacticsai.duel.*
import com.mergetacticsai.lab.*
import java.io.File
import java.util.Random
import java.util.concurrent.atomic.AtomicInteger
/**
 * Стенд «Хог против Мастера»: «Хог 2.6» под управлением проверяемой настройки играет с «Мастером», у которого колода из боёв высших лиг (decks.txt).
 * Одинаковый расклад (колода, рука, сторона, зерно) достаётся всем настройкам, поэтому сравнение парное.
 * Аргументы: боёв потоков зерно соперник настройка… Настройка: ключи через «;»: net=файл w7=1.5 h=5.5 r=12 top=4 e=.4 pro=3 wide=64 book=файл
 */
object H { const val A = "/home/claude/w/MergeTacticsAI/app/src/main/assets/"
  val book = CardBook(File(A + "duel/cards.txt").readText() + "\n" + File(A + "live/cards_extra.txt").readText()); val factory = File(A + "duel/net.txt").readText()
  val hog = Host.DECKS.getValue("Хог 2.6").split(' ').map { book.cardIx.getValue(it) }.toIntArray()
  class D(val n: Float, val c: IntArray)
  val decks: List<D> by lazy { val l = File(A + "live/decks.txt").readLines(); val k = l[0].split(' ').map { book.cardIx[it] ?: -1 }; l.drop(1).filter { it.isNotBlank() }.map { x -> val z = x.split(' ').map { it.toInt() }; D(Math.pow(z[0].toDouble(), .75).toFloat(), z.drop(1).map { k[it] }.toIntArray()) }.filter { it.c.size == 8 && -1 !in it.c } }
  val sum by lazy { decks.sumOf { it.n.toDouble() } }
  fun deck(r: Random): IntArray { var q = r.nextDouble() * sum; for (d in decks) { q -= d.n; if (q <= 0) return d.c }; return decks[0].c }
  class Way(s: String) { fun k(n: String, d: Float) = m[n]?.toFloat() ?: d;  val m = s.split(';').filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }; val w = Weights.DEFAULT.clone().also { a -> for (i in a.indices) m["w$i"]?.let { a[i] = it.toFloat() } }
    val net = m["net"]?.let { if (it == "-") null else Net(File(it).readText()) } ?: if (m["net"] == "-") null else Net(factory)
    val lv = Ai.Level(m["h"]?.toFloat() ?: 5.5f, m["r"]?.toInt() ?: 12, m["top"]?.toInt() ?: 4, m["n"]?.toFloat() ?: 0f, m["e"]?.toFloat() ?: .4f, m["wide"]?.toInt() ?: 64); val pro = m["pro"]?.toInt() ?: 3; fun tune(b: com.mergetacticsai.live.Brain) { b.ai.weights.w.let { x -> w.copyInto(x) }; b.ai.pro = pro; b.ai.blend = k("m", 0f); b.calm = true; b.trust = k("tr", 0f); b.lean = k("ln", 0f); b.hints = k("hi", 4f).toInt(); b.brim = k("fu", 0f); b.press = k("pr", 0f); b.shy = k("lo", 3f) }; val text = m["net"]?.takeIf { it != "-" }?.let { File(it).readText() } ?: factory }
  class P(way: Way, seed: Long) : Player { private val ai = Ai(book, Weights(way.w), seed, if (way.net == null) null else Net(way.text)).also { it.pro = way.pro; it.blend = way.k("m", 0f) }; private val lv = way.lv; override val every = lv.every; override fun act(d: Duel, s: Int, known: IntArray?) = ai.decide(d, s, lv, known) }
  @JvmStatic fun main(z: Array<String>) { val n = z[0].toInt(); val base = z[2].toLong(); val foe = Way(z[3]); val ways = z.drop(4).map { Way(it) }; val at = AtomicInteger(); val out = Array(ways.size) { Array(n) { FloatArray(3) { Float.NaN } } }; val t0 = System.nanoTime()
    (0 until z[1].toInt()).map { kotlin.concurrent.thread { val b = Bout(book); while (true) { val q = at.getAndIncrement(); if (q >= n * ways.size) break; val k = q / ways.size; val v = q % ways.size; val r = Random(base * 7919 + k); r.nextInt(); val d = deck(r); val s = k % 2; val me = P(ways[v], base * 31 + k); val he = P(foe, base * 37 + k)
      val e = b.run(base + k, if (s == 0) hog else d, if (s == 0) d else hog, if (s == 0) me else he, if (s == 0) he else me); out[v][k][0] = if (e.winner == s) 1f else if (e.winner < 0) .5f else 0f; out[v][k][1] = (e.crowns[s] - e.crowns[1 - s]).toFloat() + (e.left[s] - e.left[1 - s]); out[v][k][2] = e.spent[s] } } }.forEach { it.join() }
    val sec = (System.nanoTime() - t0) / 1e9; for ((v, o) in out.withIndex()) { fun ci(l: List<Float>): String { val m = l.average(); return "%.3f ±%.3f".format(java.util.Locale.US, m, 1.96 * Math.sqrt(l.sumOf { (it - m) * (it - m) } / (l.size - 1) / l.size)) }
      println("${z[4 + v]}: побед ${ci(o.map { it[0] })} башни ${ci(o.map { it[1] })} эликсира %.0f".format(o.map { it[2] }.average()) + if (v > 0) " | к первой: победы ${ci(o.indices.map { o[it][0] - out[0][it][0] })} башни ${ci(o.indices.map { o[it][1] - out[0][it][1] })}" else "") }
    println("%.2f боя в секунду".format(java.util.Locale.US, n * ways.size / sec)) } }
