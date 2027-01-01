import com.mergetacticsai.duel.*
import com.mergetacticsai.lab.*
import com.mergetacticsai.live.*
import java.io.File
/** Бой целиком идёт по записи, а бот со стендовыми глазами каждую секунду говорит, что бы он сделал. */
object J53 { @JvmStatic fun main(z: Array<String>) { val names = File(J3.A + "live/smash_names.txt").readText(); val onnx = File(J3.A + "live/smash.onnx").readBytes(); val book = H.book; Brain.STRICT = false; Brain.DIAL = false; Brain.WHY = true
  val j = Judge(J3.EXE, J3.TAB); val w = Words(book, names, onnx, j); val gn = OrtSmash(onnx, 1); val y = H.Way(z[0])
  for (r in J50.load(book, "/home/claude/w/both.txt")) { if (r.name !in z.drop(1)) continue; val (decks, f, l) = J50.deal(j, w, book, r, 5); j.forms(f, l, intArrayOf(11, 11), intArrayOf(11, 11)); j.start(5, decks[0].map { w.card[it]!! }, decks[1].map { w.card[it]!! })
   val me = PhoneSeat(book, w, { x -> Brain(book, y.text, r.my, null, y.lv, x, Smash(book, gn, names, x).also { it.heat = y.k("heat", .25f) }).also { it.trust = y.k("tr", 0f); y.tune(it) } }, 7, y.k("rec", .87f), y.k("false", .02f), y.k("name", .92f), y.k("jit", .3f), y.k("fps", 5.5f), y.k("lag", .27f), y.k("told", 1.5f), y.k("wait", 0f), y.k("bar", .8f), y.k("from", 4f), y.k("gap", 0f), SwapNet(gn), 0, y.k("air", 0f)); me.reset(); me.upto = 999f
   val out = File("/tmp/pk_${r.name}.txt").printWriter(); me.peek = { t, o, b -> out.println("%.1f э%.1f р%.1f ".format(t, b.elixir, b.rival) + (if (o != null) "ХОД ${o.card.name} ${o.x.toInt()},${o.y.toInt()} " else "") + b.why + "\n      " + b.plan) }
   val A = J50.Side(w, r.m); val B = J50.Side(w, r.f); var ti = 0; while (!j.done) { val t = j.obs[0][55] / 1000f; while (ti < r.m.size && r.m[ti].t - 1.4f <= t) { val m = r.m[ti++]; me.told(book.cards[m.card], m.x, m.y) }; val x = A.act(j, 0); me.act(j, 0); val v = B.act(j, 1); if (!j.step(x, v)) break }; out.close() }; System.exit(0) } }
