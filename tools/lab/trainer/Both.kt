import com.mergetacticsai.duel.*
import com.mergetacticsai.lab.*
import java.io.File
import java.util.*
/** Оба игрока повторяют настоящий бой по записи; смотрим, так же ли убывают башни. */
class Mv(val t: Float, val x: Float, val y: Float, val card: Int)
class Tape(val name: String, val my: IntArray, val foe: IntArray) { val m = ArrayList<Mv>(); val f = ArrayList<Mv>(); val h = ArrayList<Pair<Float, List<Int>>>() }
object J50 { /** От нажатия до появления карты у судьи проходит секунда, а в записи время — когда карта появилась. */ const val LEAD = 1f
 fun load(book: CardBook, file: String): List<Tape> { val out = ArrayList<Tape>(); fun ids(t: String) = t.trim().split(' ').map { book.cardIx.getValue(it) }.toIntArray()
  for (r in File(file).readLines()) { if (r.isEmpty()) continue; if (r[0] == '#') { val q = r.drop(1).split('|'); out += Tape(q[0], ids(q[1]), ids(q[2])); continue }; val q = r.split(' '); val z = out.last()
   when (q[0]) { "F" -> z.f += Mv(q[1].toFloat(), 18f - q[2].toFloat() - .5f, 32f - q[3].toFloat() - .5f, book.cardIx.getValue(q[4])); "M" -> z.m += Mv(q[1].toFloat(), q[2].toFloat() + .5f, q[3].toFloat() + .5f, book.cardIx.getValue(q[4])); "H" -> z.h += q[1].toFloat() to q.drop(2).map { it.toInt() } } }; return out }
 /** Как судья тасует колоду при этом зерне: место в раздаче по номеру карты в списке. */
 fun order(need: List<Mv>, deck: IntArray): List<Int> { val seen = ArrayList<Int>(); val late = ArrayList<Int>(); for (v in need) if (v.card !in seen && v.card in deck) seen += v.card; for (c in deck) if (c !in seen) late += c; return seen + late }
 fun fit(ord: List<Int>, need: List<Mv>): Int { val h = ord.take(4).toMutableList(); val q = ArrayDeque(ord.drop(4)); var n = 0; for (v in need) { if (!h.remove(v.card)) break; n++; h += q.removeFirst(); q.addLast(v.card) }; return n }
 fun best(need: List<Mv>, deck: IntArray): List<Int> { var b = emptyList<Int>(); var s = -1; fun go(p: List<Int>, r: List<Int>) { if (r.isEmpty()) { val k = fit(p, need); if (k > s) { s = k; b = p }; return }; for (c in r) go(p + c, r - c) }; go(emptyList(), deck.toList()); return b }
 class Side(val w: Words, val l: List<Mv>) { /** Ходы, нажатые позже этой секунды, уже не его. */ var stop = 1e9f; var k = 0; var miss = 0; val done = BooleanArray(l.size); val skipped = ArrayList<String>()
  fun act(j: Judge, s: Int): Int { val o = j.obs[s]; val t = o[55] / 1000f
   for (i in l.indices) { if (done[i]) continue; val m = l[i]; if (m.t - 1.4f >= stop) break; if (t < m.t - LEAD - .05f) break; if (t > m.t + 1.5f) { done[i] = true; miss++; skipped += "%.0f".format(m.t) + w.book.cards[m.card].key; continue }
    val c = (0..3).firstOrNull { o[7 + it] >= 0 && w.cards[o[7 + it]] == m.card } ?: continue; val a = action(j.open[s], c, m.x, m.y); if (a == 0) continue; done[i] = true; return a }; return 0 } }
 fun deal(j: Judge, w: Words, book: CardBook, r: Tape, seed: Int, lv: Int = 11, cl: Int = 9): Triple<List<IntArray>, Array<IntArray>, Array<IntArray>> { val probe = arrayOf(r.my, r.foe)
  j.forms(Array(2) { IntArray(8) }, Array(2) { IntArray(8) { lv } }, intArrayOf(lv, lv), intArrayOf(lv, lv)); check(j.start(seed, r.my.map { w.card[it]!! }, r.foe.map { w.card[it]!! })) { j.why }
  val cyc = Array(2) { s -> val o = j.obs[s]; (0..3).map { w.cards[o[7 + it]] }.toMutableList() }
  var t = 0; while (!j.done && t++ < 700 && cyc.any { it.size < 8 }) { val a = IntArray(2); for (s in 0..1) { val o = j.obs[s]; val nx = w.cards.getOrElse(o[19]) { -1 }; if (nx >= 0 && nx !in cyc[s]) cyc[s] += nx; if (cyc[s].size < 8) for (c in 0..3) { if (o[7 + c] < 0) continue; val q = action(j.open[s], c, 8.5f, 29.5f); if (q != 0) { a[s] = q; break } } }; if (!j.step(a[0], a[1])) break }
  check(cyc.all { it.size == 8 }); val decks = List(2) { s -> val want = best(if (s == 0) r.m else r.f, probe[s]); val d = IntArray(8); for (i in 0..7) d[probe[s].indexOf(cyc[s][i])] = want[i]; d }
  val evo = mapOf("skeletons" to 1, "cannon" to 1, "knight" to 1, "musketeer" to 2); return Triple(decks, arrayOf(IntArray(8) { evo[book.cards[decks[0][it]].key] ?: 0 }, IntArray(8) { if (book.cards[decks[1][it]].key == "royal_hogs") 1 else 0 }), arrayOf(IntArray(8) { if (book.cards[decks[0][it]].key == "cannon") cl else lv }, IntArray(8) { lv })) }
 @JvmStatic fun main(z: Array<String>) { val names = File(J3.A + "live/smash_names.txt").readText(); val onnx = File(J3.A + "live/smash.onnx").readBytes(); val book = H.book; val j = Judge(J3.EXE, J3.TAB); val w = Words(book, names, onnx, j); val lv = (System.getProperty("lv") ?: "16").toInt(); val cl = (System.getProperty("cannon") ?: "$lv").toInt(); val forms = System.getProperty("forms") != "0"
  for (r in load(book, "/home/claude/w/both.txt")) { if (z.isNotEmpty() && r.name !in z) continue
   // раздача: играем одним и тем же зерном, а список карт переставляем так, чтобы вышел нужный порядок
   val probe = arrayOf(r.my, r.foe); val seed = 5; val perm = Array(2) { IntArray(8) }
   j.forms(Array(2) { IntArray(8) }, Array(2) { IntArray(8) { lv } }, intArrayOf(lv, lv), intArrayOf(lv, lv)); if (!j.start(seed, r.my.map { w.card[it]!! }, r.foe.map { w.card[it]!! })) { println("${r.name}: ${j.why.take(200)}"); continue }
   val cyc = Array(2) { s -> val o = j.obs[s]; (0..3).map { w.cards[o[7 + it]] }.toMutableList() }; val last = Array(2) { s -> w.cards[j.obs[s][19]] }
   // доигрываем, чтобы узнать, что идёт следом: первый слот, как только хватает
   var t = 0; while (!j.done && t++ < 700 && cyc.any { it.size < 8 }) { val a = IntArray(2); for (s in 0..1) { val o = j.obs[s]; val nx = w.cards.getOrElse(o[19]) { -1 }; if (nx >= 0 && nx !in cyc[s]) cyc[s] += nx; if (cyc[s].size < 8) for (c in 0..3) { if (o[7 + c] < 0) continue; val q = action(j.open[s], c, 8.5f, 29.5f); if (q != 0) { a[s] = q; break } } }; if (!j.step(a[0], a[1])) break }
   if (cyc.any { it.size < 8 }) { println("${r.name}: не узнал раздачу ${cyc.map { c -> c.map { if (it < 0) "?" else book.cards[it].key } }} сейчас ${(0..1).map { s -> (7..10).map { j.names.getOrNull(j.obs[s][it]) } + j.names.getOrNull(j.obs[s][19]) }} тик ${j.tick} $t"); continue }
   val decks = Array(2) { s -> val want = best(if (s == 0) r.m else r.f, probe[s]); val d = IntArray(8); for (i in 0..7) { val k = probe[s].indexOf(cyc[s][i]); require(k >= 0) { "${r.name} $s ${cyc[s].map { if (it < 0) "?" else book.cards[it].key }}" }; d[k] = want[i] }; d }
   val evo = mapOf("skeletons" to 1, "cannon" to 1, "knight" to 1, "musketeer" to 2); val f0 = decks[0].map { if (forms) evo[book.cards[it].key] ?: 0 else 0 }.toIntArray(); val l0 = decks[0].map { if (book.cards[it].key == "cannon") cl else lv }.toIntArray()
   j.forms(arrayOf(f0, IntArray(8)), arrayOf(l0, IntArray(8) { lv }), intArrayOf(lv, lv), intArrayOf(lv, lv)); if (!j.start(seed, decks[0].map { w.card[it]!! }, decks[1].map { w.card[it]!! })) { println("${r.name}: ${j.why.take(200)}"); continue }
   val A = Side(w, r.m); val B = Side(w, r.f); var hi = 0; var prev = ""; println("== ${r.name}: моих ходов ${r.m.size}, тренера ${r.f.size}"); var lastH = emptyList<Int>(); val rows = ArrayList<String>()
   val d = Duel(book); val seenAt = HashMap<Int, Float>()
   val tr = System.getProperty("truth")?.let { File(it + "_" + r.name + ".txt").printWriter() }
   while (!j.done) { if (tr != null && j.tick % 5 == 0) { val o = j.obs[0]; w.fill(d, o, emptyList(), emptyList(), 5L); tr.println("%.2f %d ".format(java.util.Locale.US, o[55] / 1000f, o[2] / 10000) + (6 until d.n).filter { d.hp[it] > 0f }.joinToString(" ") { "%d:%s:%.1f:%.1f:%.2f".format(java.util.Locale.US, d.side[it], d.u(it).name, d.x[it], d.y[it], d.u(it).worth) }) }
    val x = A.act(j, 0); val y = B.act(j, 1); if (y != 0 && System.getProperty("ctx") == "1") { val o = j.obs[1]; w.fill(d, o, emptyList(), emptyList(), 5L); val c = w.cards[o[7 + (y - 1) / 576]]; val cc = (y - 1) % 576
     println("К %s %5.1f эл %4.1f %-15s (%4.1f,%4.1f) моё: %s | его: %s".format(r.name, o[55] / 1000f, o[2] / 10000f, book.cards[c].key, 17.5f - cc % 18, 31.5f - cc / 18, (6 until d.n).filter { d.side[it] == 1 && d.hp[it] > 0f }.joinToString(" ") { "%s(%.0f,%.0f)".format(d.u(it).name, 18 - d.x[it], 32 - d.y[it]) }, (6 until d.n).filter { d.side[it] == 0 && d.hp[it] > 0f }.joinToString(" ") { "%s(%.0f,%.0f)".format(d.u(it).name, 18 - d.x[it], 32 - d.y[it]) })) }; if (!j.step(x, y)) { println("сбой ${j.why.take(150)}"); break }; val o = j.obs[0]; val now = o[55] / 1000f; fun hp(a: Int) = (0..2).map { 100 * o[a + it * 2] / maxOf(1, o[a + it * 2 + 1]) }
    while (hi < r.h.size && r.h[hi].first < now) { lastH = r.h[hi].second; hi++ }; if ((now / 10).toInt() != ((now - .25f) / 10).toInt()) rows += "%4.0f с  судья %s %s   на деле %s".format(now, hp(36), hp(42), lastH) }
   tr?.close(); rows.forEach(::println); println("   не сыграно: я ${A.miss} ${A.skipped}, он ${B.miss} ${B.skipped}") }
  j.close(); System.exit(0) } }
