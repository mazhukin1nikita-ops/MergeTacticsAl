import com.mergetacticsai.duel.*
import com.mergetacticsai.lab.*
import com.mergetacticsai.live.*
import java.io.File
import java.util.*
/** Какие клетки бот вообще пробует и какую выберет сам просчёт в тех же положениях, что и [J60]. */
object J61 { @JvmStatic fun main(z: Array<String>) { val out = File(z[0]).printWriter(); val cards = z[1].split(','); val names = File(J3.A + "live/smash_names.txt").readText(); val onnx = File(J3.A + "live/smash.onnx").readBytes(); val book = H.book; val j = Judge(J3.EXE, J3.TAB); val w = Words(book, names, onnx, j); val seed = 5; fun id(k: String) = book.cardIx.getValue(k)
  val p0 = "hog musketeer ice_golem ice_spirit skeletons knight fireball log".split(' ').map(::id).toIntArray(); val f0 = "royal_giant firecracker skeleton_army wizard mega_knight mini_pekka valkyrie fireball".split(' ').map(::id).toIntArray(); val t0 = Tape("x", p0, f0); t0.m += Mv(0f, 0f, 0f, p0[0]); t0.f += Mv(0f, 0f, 0f, f0[0]); val (dk, _, _) = J50.deal(j, w, book, t0, seed)
  val first = intArrayOf(dk[0].indexOf(p0[0]), dk[1].indexOf(f0[0])); val fill = "ice_golem ice_spirit skeletons knight log musketeer cannon fireball hog".split(' ').map(::id); val ffill = "zap arrows knight archers minions giant musketeer bomber baby_dragon".split(' ').map(::id)
  fun deck(k: Int, at: Int, f: List<Int>) = IntArray(8).also { d -> val r = f.filter { it != k }.iterator(); for (i in 0..7) d[i] = if (i == at) k else r.next() }
  val evo = mapOf("skeletons" to 1, "cannon" to 1, "knight" to 1, "musketeer" to 2); val d = Duel(book); val y = H.Way("x;gs=1;r=0;e=.7;m=.25;tr=1;ln=.7;hi=4;fu=9.5;pr=1"); val ai = Ai(book, seed = 3, net = com.mergetacticsai.duel.Net(y.text)).also { it.pro = 3; it.blend = .25f }
  for (th in J60.THREATS) for (cn in cards) { val me = deck(id(cn), first[0], fill); val he = deck(id(th.key), first[1], ffill); val f = IntArray(8) { evo[book.cards[me[it]].key] ?: 0 }; val lv = IntArray(8) { if (book.cards[me[it]].key == "cannon") 9 else 11 }
    j.forms(arrayOf(f, IntArray(8)), arrayOf(lv, IntArray(8) { 11 }), intArrayOf(11, 11), intArrayOf(11, 11)); if (!j.start(seed, me.map { w.card[it]!! }, he.map { w.card[it]!! })) continue
    while (j.obs[0][55] < 14_000) j.idle(1); val si = (0..3).firstOrNull { w.cards[j.obs[1][7 + it]] == id(th.key) } ?: continue; val sm = (0..3).first { w.cards[j.obs[0][7 + it]] == id(cn) }; val a = action(j.open[1], si, 18f - th.x, 32f - th.y); if (a == 0) continue; j.step(0, a)
    for (v in 1..2) { j.idle(if (v == 1) 8 else 10); w.fill(d, j.obs[0], emptyList(), emptyList(), 5L)
     // Карта ложится через секунду: просчёт смотрит на поле, каким оно тогда будет.
     val s = Duel(book); s.copyFrom(d); repeat(10) { s.elixir[0] = 9f; s.step() }; s.elixir[0] = 10f; val l = ai.plays(s, 0, Ai.Level(5.5f, 0, 4, 0f, .7f), null); for (p in l) if (p.slot == sm) out.println("${th.key} $cn $v ${p.x.toInt()} ${p.y.toInt()} %.3f".format(Locale.US, p.v)) } }
  out.close(); System.exit(0) } }
