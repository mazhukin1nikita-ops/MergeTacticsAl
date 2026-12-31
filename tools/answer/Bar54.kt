// Собирается вместе с tools/lab/Judge.kt и просчётом приложения; таблицы карт для судьи в архив не входят.
import com.mergetacticsai.duel.*
import com.mergetacticsai.lab.*
import java.io.File
import java.util.Locale
/** Бочка с гоблинами летит в башню: что проходит при каждом ответе и моменте. У точного судьи и в нашем просчёте. args: файл */
object Bar54 { @JvmStatic fun main(z: Array<String>) { val out = File(z[0]).printWriter(); val names = File(J3.A + "live/smash_names.txt").readText(); val onnx = File(J3.A + "live/smash.onnx").readBytes(); val book = J3.load(); val j = Judge(J3.EXE, J3.TAB); val w = Words(book, names, onnx, j); val d = Duel(book); fun id(k: String) = book.cardIx.getValue(k)
 val my = "hog musketeer ice_golem ice_spirit skeletons knight fireball log".split(' ').map { id(it) }.toIntArray(); val foe = "goblin_barrel princess goblin_gang knight inferno_tower ice_spirit rocket log".split(' ').map { id(it) }.toIntArray()
 fun hand(s: Int, c: Int) = (7..10).indexOfFirst { j.obs[s][it] >= 0 && w.cards[j.obs[s][it]] == c }
 /** Бой до начала опыта: у соперника Бочка, у нас карта [c] и (если надо) [c2]. */
 fun begin(c: Int?, c2: Int?): Boolean { for (seed in 1..400) { if (!j.start(seed, my.map { w.card[it]!! }, foe.map { w.card[it]!! })) return false; if (hand(1, foe[0]) >= 0 && (c == null || hand(0, c) >= 0) && (c2 == null || hand(0, c2) >= 0)) { while (!j.done && (minOf(j.obs[0][2], j.obs[1][2]) < 60000 || j.obs[0][55] < 5000)) j.step(0, 0); return true } }; return false }
 class Do(val card: String, val x: Float, val y: Float, val at: Float)
 fun run(l: List<Do>): String { if (!begin(l.getOrNull(0)?.let { id(it.card) }, l.getOrNull(1)?.let { id(it.card) })) return "нет"; val b = action(j.open[1], hand(1, foe[0]), 14.5f, 6.5f); if (b == 0) return "клетка бочки: места " + (0..3).joinToString { q -> "" + (7..10).toList()[q].let { i -> if (j.obs[1][i] >= 0) book.cards[w.cards[j.obs[1][i]]].key else "-" } + ":" + (1 + q * 576 until 1 + (q + 1) * 576).count { j.open[1][it] != 0.toByte() } } + " эл ${j.obs[1][2]} ждёт ${j.obs[1][53]} конец ${j.done} ${j.why}"; val h0 = j.obs[0].let { o -> w.fill(d, o, emptyList(), emptyList(), 1L, j.obs[1]); d.hp[0] }; var t = 0f; val done = BooleanArray(l.size); var first = true; val say = StringBuilder(); var land = -1f
  while (t < 9f && !j.done) { var a = 0; for ((i, q) in l.withIndex()) if (!done[i] && a == 0 && t >= q.at - .01f) { val s = hand(0, id(q.card)); a = if (s < 0) 0 else action(j.open[0], s, q.x, q.y); if (a != 0) done[i] = true }; if (!j.step(a, if (first) b else 0)) return "отказ ${j.why.take(80)}"; first = false; t += .25f; w.fill(d, j.obs[0], emptyList(), emptyList(), 1L, j.obs[1]); if (land < 0f && (6 until d.n).any { d.side[it] == 1 }) land = t; if (z.size > 1) say.append(" %.2f:%.0f/%d".format(Locale.US, t, d.hp[0], (6 until d.n).count { d.side[it] == 1 })) }
  return "урон %.0f из %.0f (%.1f%%), упала на %.2f с%s%s".format(Locale.US, h0 - d.hp[0], h0, 100 * (h0 - d.hp[0]) / h0, land, if (done.all { it }) "" else " НЕ СТАВИЛ", say) }
 fun row(n: String, l: List<Do>) { val r = run(l); out.println("$n | $r"); out.flush() }
 row("ничего", emptyList()); for (y in listOf(24.5f, 26.5f, 27.5f, 28.5f)) for (t in listOf(1.5f, 2f, 2.25f, 2.5f, 2.75f, 3f, 3.5f, 4f)) row("Бревно 3.5;$y на $t", listOf(Do("log", 3.5f, y, t)))
 for (c in listOf("ice_spirit", "skeletons", "knight", "ice_golem", "musketeer")) for (y in listOf(23.5f, 27.5f)) for (t in listOf(.75f, 1.5f, 2.25f, 3f)) row("$c 3.5;$y на $t", listOf(Do(c, 3.5f, y, t)))
 row("фаербол 2.25", listOf(Do("fireball", 3.5f, 25.5f, 1.25f)))
 for (t in listOf(1f, 2f)) row("Скелеты+дух $t", listOf(Do("skeletons", 3.5f, 27.5f, t), Do("ice_spirit", 3.5f, 23.5f, t + .5f)))
 out.close(); j.close(); System.exit(0) } }
