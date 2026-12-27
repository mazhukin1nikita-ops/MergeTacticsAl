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
var SMASHP: Int? = null; var HEAT = .25f; val SMN by lazy { File("../MergeTacticsAI/app/src/main/assets/live/smash_names.txt").readText() }
object Blind {
 fun game(book: CardBook, net: String, seed: Long, lvA: Ai.Level, rv: Rival, a: IntArray, b: IntArray, know: Boolean, cam: (Random) -> Cam, fps: Float, lag: Float, perfect: Boolean, stat: LongArray?, care: Float = 0f): Int {
  val r = Random(seed); val d = Duel(book); d.start(a, b, r.nextLong()); d.shuffle(0); d.shuffle(1); val foe = Ai(book, seed = r.nextLong() or 1L, net = Net(net)); val me = Ai(book, seed = r.nextLong() or 1L, net = Net(net)); val sm = SMASHP?.let { Smash(book, SmashLink(it), SMN, r.nextLong() or 1L).also { it.heat = HEAT } }; val brain = Brain(book, net, a, if (know) b else null, lvA, r.nextLong() or 1L, sm); val c = cam(r)
  var nf = 1.5f; var nm = 1.5f; var nb = 1.3f; var todo: Order? = null; var at = 0f; var hold = 0f; val mine = Memory(book)
  val lvB = rv.lv; val old = ArrayDeque<Duel>()
  while (!d.over) { d.step(); old.addLast(Duel(book).copyFrom(d)); while (old.size > 20) old.removeFirst()
   if (d.time >= nb && !d.over) { nb = d.time + lvB.every * (.7f + .6f * r.nextFloat()); val vw = Duel(book).copyFrom(d); old.elementAtOrNull(old.size - 1 - (rv.lag * 10).toInt())?.let { q -> val ids = (0 until q.n).map { q.uid[it] }.toSet(); vw.hide(0) { it !in ids } }; val p = foe.decide(vw, 1, lvB, null); if (p != null) d.play(1, p.slot, p.x, p.y) }
   if (perfect) { if (d.time >= nm) { nm = d.time + lvA.every * (.7f + .6f * r.nextFloat()); val p = me.decide(d, 0, lvA, null); if (p != null) d.play(0, p.slot, p.x, p.y) }; continue }
   val o = todo; if (o != null && d.time >= at) { todo = null; val s = (0..3).firstOrNull { d.deck[0][it] == o.card.id }; if (s != null && d.play(0, s, o.x, o.y)) stat?.let { synchronized(it) { it[0]++ } } else { stat?.let { synchronized(it) { it[1]++ } } } }
   if (d.time >= nf && !d.over) { nf = d.time + 1f / fps; val h = IntArray(4) { s -> d.deck[0][s] }
    val hp = IntArray(6) { i -> if (d.hp[i] <= 0f || (i % 3 == 2 && d.hp[i] >= 4823f) || r.nextFloat() < .15f) -1 else d.hp[i].toInt() }
    val clk = if (d.time < 180f) 180f - Math.ceil((180f - d.time).toDouble()).toFloat() else 300f - Math.ceil((300f - d.time).toDouble()).toFloat()
    val rd = Reading(c.spots(d), clk, d.elixir[0].toInt(), hp, BooleanArray(6) { d.hp[it] > 0f }, h, d.deck[0][4])
    brain.see(rd, d.time); if (todo == null && d.time >= nm && d.time > hold) { nm = d.time + (if (sm != null) .2f else lvA.every * .5f); val p = brain.decide(rd, lag); if (p != null) { todo = p; at = d.time + lag; hold = d.time + lag + .3f; brain.played(p, lag) } } } }
  return d.winner }
}

/** Сила бота с ошибающимися глазами по колодам. args: боёв, соперники через запятую, номера колод */
object Fin { val my = linkedMapOf("Мегарыцарь" to Host.DECKS["Мегарыцарь"]!!, "Бочка гоблинов" to Host.DECKS["Бочка гоблинов"]!!, "Бур и Пустота" to "goblin_drill knight snowball void bomber fire_spirit skeletons cannon", "Кладбище и Яд" to "graveyard poison knight little_prince tesla skeletons ice_spirit barb_barrel", "Бур и Хижина" to "goblin_drill spear_goblins arrows magic_archer goblin_hut bomber skeletons knight", "Арбалет" to Host.DECKS["Арбалет"]!!)
 @JvmStatic fun main(z: Array<String>) { val R = "../MergeTacticsAI/app/src/main/assets/"; val book = CardBook(File(R + "duel/cards.txt").readText() + "\n" + File(R + "live/cards_extra.txt").readText()); val net = File(R + "duel/net.txt").readText(); val n = z[0].toInt(); val foe = Host.DECKS.values.map { x -> x.split(' ').map { book.cardIx.getValue(it) }.toIntArray() }
 for (k in (z.getOrNull(2)?.split(',')?.map { it.toInt() } ?: my.keys.indices.toList())) { val e = my.entries.toList()[k]; val a = e.value.split(' ').map { book.cardIx.getValue(it) }.toIntArray(); for (r in z[1].split(',').map { it.toInt() }) { val w = IntStream.range(0, n).parallel().mapToDouble { g -> val x = Blind.game(book, net, 700000L + g * 7 + r, Host.RIVALS[3].lv, Host.RIVALS[r], a, foe[g % 12], false, { m -> Cam(book, m, .75f, .3f, .58f, .35f) }, 3f, .5f, false, null); if (x == 0) 1.0 else if (x < 0) .5 else .0 }.sum() / n
  println("%-16s против %-9s %.0f%% ±%.0f".format(e.key, Host.RIVALS[r].title, w * 100, 196 * Math.sqrt(w * (1 - w) / n))); System.out.flush() } } } }

/** Бот глазами: GolemSmash против нашего ИИ. args: боёв, соперник, порты через запятую, колоды, знает ли колоду, задержка */
object FinS { @JvmStatic fun main(z: Array<String>) { val R = "../MergeTacticsAI/app/src/main/assets/"; val book = SmashT.load(); val net = File(R + "duel/net.txt").readText(); val n = z[0].toInt(); val rv = Host.RIVALS[z[1].toInt()]; val foe = Host.DECKS.values.map { x -> x.split(' ').map { book.cardIx.getValue(it) }.toIntArray() }; val keys = SmashT.DECKS.keys.toList()
 for (k in z[3].split(',').map { it.toInt() }) { val a = SmashT.DECKS[keys[k]]!!.split(' ').map { book.cardIx.getValue(it) }.toIntArray(); for (m in (z.getOrNull(6) ?: "01").map { it - '0' }) { HEAT = (z.getOrNull(7) ?: ".25").toFloat(); SMASHP = if (m == 0) z[2].toInt() else null; val st = LongArray(2)
  val w = IntStream.range(0, n).parallel().mapToDouble { g -> val x = Blind.game(book, net, 300000L + g * 7, Host.RIVALS[3].lv, rv, a, foe[g % 12], z[4] == "1", { q -> Cam(book, q, .75f, .3f, .58f, .35f) }, 3f, z[5].toFloat(), false, st); if (x == 0) 1.0 else if (x < 0) .5 else .0 }.sum() / n
  println("глазами %-22s %-6s против %-8s %3.0f%% ±%.0f  карт %.0f, не легло %.0f".format(keys[k], if (m == 0) "smash" else "ai", rv.title, w * 100, 196 * Math.sqrt(w * (1 - w) / n), st[0].toFloat() / n, st[1].toFloat() / n)); System.out.flush() } }; System.exit(0) } }
