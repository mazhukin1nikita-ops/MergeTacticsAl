import com.mergetacticsai.live.*
import com.mergetacticsai.duel.*
import java.io.File
/** Куда хотят Хога модель и просчёт в те секунды боя, когда бот его ставил. args: запись */
object Rep10 { @JvmStatic fun main(a: Array<String>) { val n = PyNets(); val A = "/home/claude/w/MergeTacticsAI/app/src/main/assets/"; fun text(f: String) = File(A + f).readText()
  val (nm, v) = vecs("cards_vec.txt"); val b = a[0]; val book = CardBook(text("duel/cards.txt") + "\n" + text("live/cards_extra.txt")); val R = "/home/claude/w/$b/"; val at = java.util.TreeMap<Int, Float>(); val play = ArrayList<Triple<Float, String, FloatArray>>(); fun tm(g: List<String>) = (g[1].toInt() + (if (g[1].toInt() < 12) 24 else 0)) * 3600f - 43200f + g[2].toInt() * 60 + g[3].toFloat()
  for (l in File(R + "battle.txt").readLines()) { Regex("\\[(\\d+):(\\d+):([\\d.]+)] f(\\d+) \\| ВИЖУ").find(l)?.let { at[it.groupValues[4].toInt()] = tm(it.groupValues) }; Regex("\\[(\\d+):(\\d+):([\\d.]+)] f\\d+ \\| Ставлю «(.*?)» в клетку (\\d+), (\\d+)").find(l)?.let { val g = it.groupValues; play += Triple(tm(g), g[4], floatArrayOf(g[5].toFloat() + .5f, g[6].toFloat() + .5f)) } }
  val ms = Master(text("live/master_hog.txt")); val g = Smash(book, OrtSmash(File(A + "live/smash.onnx").readBytes()), text("live/smash_names.txt"), 5L); val ai = Ai(book, seed = 5L, net = Net(text("duel/net.txt"))).also { it.pro = 3; it.blend = .25f }
  val c = LiveCore(book, null, n, nm, v, null, Host.RIVALS.last(), null, {}, {}, null, null, Decks(text("live/decks.txt"), book)); c.mute = true; var k = 0; val hog = book.cardIx.getValue("hog")
  for ((i, t) in at) { val p = File(R + "raw/%04d.raw".format(i)); if (!p.exists()) continue; c.frame(raw(p.path), t, .6f); val br = c.brain ?: continue; val hand = c.palm(); if (hand.none { it >= 0 }) continue; val d = br.world(hand, -1)
   while (k < play.size && play[k].first <= t + 1f) { val q = play[k++]; if (q.first < t - 1.5f) continue; val card = book.cards.first { it.name == q.second }
    if (card.id == hog && hog in hand) { val e = maxOf(br.elixir, 4f); g.view(d, 0, e, br.rival, emptyList()); g.decide(0, 0f); val s = hand.indexOf(hog); val l = g.ideas(0, 40).filter { it.slot == s }; val dd = Duel(book).copyFrom(d); dd.elixir[0] = e
     val w = ai.plays(dd, 0, ms.lv, null, listOf(Play(s, 1.5f, 17.5f, 0f), Play(s, 3.5f, 17.5f, 0f), Play(s, 14.5f, 17.5f, 0f), Play(s, 16.5f, 17.5f, 0f))).filter { it.slot == s }
     println("$b f$i бот: ${q.third[0]} ${q.third[1]}; модель: сходить ${"%.0f".format(g.play * 100)}%%, Хог лучше всего ${l.firstOrNull()?.let { "${it.x} ${it.y}" }}, вкус слева %.1f справа %.1f".format(g.taste(0, Play(s, 1.5f, 17.5f, 0f)), g.taste(0, Play(s, 16.5f, 17.5f, 0f))) + "; просчёт: " + w.sortedByDescending { it.v }.take(6).joinToString { "%.1f %.1f=%.1f".format(it.x, it.y, it.v) }) }
    br.played(Order(maxOf(0, hand.indexOf(card.id)), card, q.third[0], q.third[1], 0f), .55f) } }
  System.exit(0) } }
