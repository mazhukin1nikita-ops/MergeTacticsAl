import com.mergetacticsai.live.*
import com.mergetacticsai.duel.*
import java.io.File
/** Что лежит у бота в просчёте, если на записи повторить те ходы, которые он сделал на самом деле. args: файл записи… */
object Rep9 { @JvmStatic fun main(a: Array<String>) { val n = PyNets(); val A = "/home/claude/w/MergeTacticsAI/app/src/main/assets/"; fun text(f: String) = File(A + f).readText()
  val (nm, v) = vecs("cards_vec.txt")
  val out = File(a[0]).printWriter(); 
  for (b in a.drop(1)) { val book = CardBook(text("duel/cards.txt") + "\n" + text("live/cards_extra.txt")); val R = "/home/claude/w/$b/"; val at = java.util.TreeMap<Int, Float>(); val play = ArrayList<Triple<Float, String, FloatArray>>(); fun tm(g: List<String>) = (g[1].toInt() + (if (g[1].toInt() < 12) 24 else 0)) * 3600f - 43200f + g[2].toInt() * 60 + g[3].toFloat()
   for (l in File(R + "battle.txt").readLines()) { Regex("\\[(\\d+):(\\d+):([\\d.]+)] f(\\d+) \\| ВИЖУ").find(l)?.let { at[it.groupValues[4].toInt()] = tm(it.groupValues) }; Regex("\\[(\\d+):(\\d+):([\\d.]+)] f\\d+ \\| Ставлю «(.*?)» в клетку (\\d+), (\\d+)").find(l)?.let { val g = it.groupValues; play += Triple(tm(g), g[4], floatArrayOf(g[5].toFloat() + .5f, g[6].toFloat() + .5f)) } }
   val c = LiveCore(book, null, n, nm, v, null, Host.RIVALS.last(), null, {}, {}, null, null, Decks(text("live/decks.txt"), book)); c.mute = true; var k = 0
   for ((i, t) in at) { val p = File(R + "raw/%04d.raw".format(i)); if (!p.exists()) continue; c.frame(raw(p.path), t, .6f); val br = c.brain ?: continue; val hand = c.palm(); if (hand.none { it >= 0 }) continue
    val d = br.world(hand, -1); while (k < play.size && play[k].first <= t + 1f) { val q = play[k++]; if (q.first < t - 1.5f) continue; val card = book.cards.first { it.name == q.second }; br.played(Order(maxOf(0, hand.indexOf(card.id)), card, q.third[0], q.third[1], 0f), .55f) }
    out.println("{\"b\":\"$b\",\"f\":$i,\"units\":[" + (6 until d.n).filter { d.hp[it] > 0f }.joinToString(",") { "[${d.side[it]},${"%.2f,%.2f".format(java.util.Locale.US, d.x[it], d.y[it])},\"${d.u(it).name}\",${"%.2f".format(java.util.Locale.US, d.hp[it] / d.u(it).hp)}]" } + "]}") } }
  out.close(); System.exit(0) } }
