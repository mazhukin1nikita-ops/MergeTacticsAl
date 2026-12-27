import com.mergetacticsai.duel.*
import com.mergetacticsai.live.*
import java.io.File
import java.util.*
import kotlin.collections.ArrayDeque
import java.util.stream.IntStream
/** Настоящий бой изображает симулятор, а бот видит его «глазами» с ошибками. */
class Cam(val book: CardBook, val r: Random, val rec: Float, val falseP: Float, val nameOk: Float, val jit: Float) {
 val back = HashMap<String, Int>().also { m -> Names.UNITS.forEachIndexed { i, n -> if (Names.exact(n)) Names.sim(n)?.let { s -> m.putIfAbsent(s, i) } } }
 val q = HashMap<Int, Float>()
 fun spots(d: Duel): List<Spot> { val o = ArrayList<Spot>()
  for (i in 6 until d.n) { if (d.hp[i] <= 0f) continue; var n = d.u(i).name; n = when (n) { "Goblin", "BarrelGoblin" -> "Goblin_Stab"; "DeliveryRecruit" -> "Recruit"; "ThreeMusk" -> "Musketeer"; else -> n }; val u = back[n] ?: continue
   // У каждого войска своя заметность: одно видно почти всегда, другое — через раз.
   val z = q.getOrPut(d.uid[i]) { (rec + (r.nextFloat() - .5f) * .5f).coerceIn(.2f, .98f) }; if (r.nextFloat() > z) continue
   val nm = FloatArray(110) { -6f + r.nextGaussian().toFloat() * 1.2f }; nm[u] = 1.5f + r.nextGaussian().toFloat(); if (r.nextFloat() > nameOk) nm[r.nextInt(110)] = nm[u] + 1f + r.nextFloat()
   val p = (.3f + .65f * r.nextFloat() * z + .1f).coerceIn(.25f, .97f); if (o.any { it.side == d.side[i] && Math.abs(it.x - d.x[i]) < .8f && Math.abs(it.y - d.y[i]) < .8f }) continue
   o += Spot(d.side[i], (d.x[i] + r.nextGaussian().toFloat() * jit).coerceIn(.5f, 17.5f), (d.y[i] + r.nextGaussian().toFloat() * jit).coerceIn(.5f, 31.5f), p, nm) }
  var k = falseP; while (r.nextFloat() < k) { k -= 1f; o += Spot(r.nextInt(2), .5f + 17 * r.nextFloat(), .5f + 31 * r.nextFloat(), .25f + .4f * r.nextFloat() * r.nextFloat(), FloatArray(110) { -5f + r.nextGaussian().toFloat() * 1.5f }) }
  return o } }
object Blind {
 fun game(book: CardBook, net: String, seed: Long, lvA: Ai.Level, rv: Rival, a: IntArray, b: IntArray, know: Boolean, cam: (Random) -> Cam, fps: Float, lag: Float, perfect: Boolean, stat: LongArray?, care: Float = 0f): Int {
  val r = Random(seed); val d = Duel(book); d.start(a, b, r.nextLong()); d.shuffle(0); d.shuffle(1); val foe = Ai(book, seed = r.nextLong() or 1L, net = Net(net)); val me = Ai(book, seed = r.nextLong() or 1L, net = Net(net)); val brain = Brain(book, net, a, if (know) b else null, lvA, r.nextLong() or 1L); val c = cam(r)
  var nf = 1.5f; var nm = 1.5f; var nb = 1.3f; var todo: Order? = null; var at = 0f; var hold = 0f; val mine = Memory(book)
  val lvB = rv.lv; val old = ArrayDeque<Duel>()
  while (!d.over) { d.step(); old.addLast(Duel(book).copyFrom(d)); while (old.size > 20) old.removeFirst()
   if (d.time >= nb && !d.over) { nb = d.time + lvB.every * (.7f + .6f * r.nextFloat()); val vw = Duel(book).copyFrom(d); old.elementAtOrNull(old.size - 1 - (rv.lag * 10).toInt())?.let { q -> val ids = (0 until q.n).map { q.uid[it] }.toSet(); vw.hide(0) { it !in ids } }; val p = foe.decide(vw, 1, lvB, null); if (p != null) d.play(1, p.slot, p.x, p.y) }
   if (perfect) { if (d.time >= nm) { nm = d.time + lvA.every * (.7f + .6f * r.nextFloat()); val p = me.decide(d, 0, lvA, null); if (p != null) d.play(0, p.slot, p.x, p.y) }; continue }
   val o = todo; if (o != null && d.time >= at) { todo = null; val s = (0..3).firstOrNull { d.deck[0][it] == o.card.id }; if (s != null && d.play(0, s, o.x, o.y)) stat?.let { synchronized(it) { it[0]++ } } else { stat?.let { synchronized(it) { it[1]++ } } } }
   if (d.time >= nf && !d.over) { nf = d.time + 1f / fps; val h = IntArray(4) { s -> a.indexOf(d.deck[0][s]) }
    val hp = IntArray(6) { i -> if (d.hp[i] <= 0f || (i % 3 == 2 && d.hp[i] >= 4823f) || r.nextFloat() < .15f) -1 else d.hp[i].toInt() }
    val clk = if (d.time < 180f) 180f - Math.ceil((180f - d.time).toDouble()).toFloat() else 300f - Math.ceil((300f - d.time).toDouble()).toFloat()
    val rd = Reading(c.spots(d), clk, d.elixir[0].toInt(), hp, BooleanArray(6) { d.hp[it] > 0f }, h, a.indexOf(d.deck[0][4]), BooleanArray(4) { true })
    brain.see(rd, d.time); if (todo == null && d.time >= nm && d.time > hold) { nm = d.time + lvA.every * .5f; val p = brain.decide(rd, lag); if (p != null) { todo = p; at = d.time + lag; hold = d.time + lag + .3f; brain.played(p, lag) } } } }
  return d.winner }
 @JvmStatic fun main(z: Array<String>) { val book = CardBook(File("app/src/main/assets/duel/cards.txt").readText()); val net = File("app/src/main/assets/duel/net.txt").readText(); val N = z[0].toInt()
  val decks = Host.DECKS.values.map { x -> x.split(' ').map { book.cardIx.getValue(it) }.toIntArray() }; val hard = Host.RIVALS[3]; val mid = Host.RIVALS[1]; val good = Host.RIVALS[2]; val easy = Host.RIVALS[0]
  class V(val n: String, val know: Boolean, val rec: Float, val fp: Float, val nm: Float, val fps: Float, val lag: Float, val perf: Boolean, val b: Rival)
  val all = listOf(V("видит всё, без задержки", true, 1f, 0f, 1f, 5f, 0f, true, hard), V("глаза, колода известна", true, .72f, .5f, .82f, 3f, .5f, false, hard), V("глаза, колода неизвестна", false, .72f, .5f, .6f, 3f, .5f, false, hard), V("идеальные глаза, задержка .5", true, 1f, 0f, 1f, 3f, .5f, false, hard),
   V("глаза против Опытного", true, .72f, .5f, .82f, 3f, .5f, false, good), V("глаза против Любителя", true, .72f, .5f, .82f, 3f, .5f, false, mid), V("глаза против Новичка", true, .72f, .5f, .82f, 3f, .5f, false, easy), V("колода неизв. против Новичка", false, .72f, .5f, .6f, 3f, .5f, false, easy), V("колода неизв. против Любителя", false, .72f, .5f, .6f, 3f, .5f, false, mid))
  val cares = z.getOrElse(2) { "0" }.split(',').map { it.toFloat() }
  for (care in cares) for ((i, v) in all.withIndex()) { if (z.size > 1 && i !in z[1].split(',').map { it.toInt() }) continue; val st = LongArray(2); val t = System.currentTimeMillis()
   val w = IntStream.range(0, N).parallel().mapToDouble { g -> val x = game(book, net, 1000L + g, hard.lv, v.b, decks[Random(g * 31L).nextInt(12)], decks[Random(g * 57L + 5).nextInt(12)], v.know, { r -> Cam(book, r, v.rec, v.fp, v.nm, if (v.rec == 1f) 0f else .35f) }, v.fps, v.lag, v.perf, st, care); if (x == 0) 1.0 else if (x < 0) .5 else .0 }.sum() / N
   println("%.1f %-32s побед %.1f%% ±%.1f  ходов %d, не вышло %d, %d с".format(care, v.n, w * 100, 196 * Math.sqrt(w * (1 - w) / N), st[0], st[1], (System.currentTimeMillis() - t) / 1000)); System.out.flush() } } }
/** С какой колодой бот с ошибающимися глазами играет лучше. args: боёв на колоду, соперник */
object ByDeck { @JvmStatic fun main(z: Array<String>) { val book = CardBook(File("app/src/main/assets/duel/cards.txt").readText()); val net = File("app/src/main/assets/duel/net.txt").readText(); val n = z[0].toInt(); val decks = Host.DECKS.values.map { x -> x.split(' ').map { book.cardIx.getValue(it) }.toIntArray() }; val nm = Host.DECKS.keys.toList()
 for (k in decks.indices) { val w = IntStream.range(0, n).parallel().mapToDouble { g -> val x = Blind.game(book, net, 9000L + g * 13 + k, Host.RIVALS[3].lv, Host.RIVALS[z[1].toInt()], decks[k], decks[g % 12], true, { r -> Cam(book, r, .72f, .5f, .82f, .35f) }, 3f, .5f, false, null); if (x == 0) 1.0 else if (x < 0) .5 else .0 }.sum() / n; println("%-24s %.0f%% ±%.0f".format(nm[k], w * 100, 196 * Math.sqrt(w * (1 - w) / n))); System.out.flush() } } }
