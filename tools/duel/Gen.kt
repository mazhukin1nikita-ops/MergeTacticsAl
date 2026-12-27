import com.mergetacticsai.duel.*
import java.util.stream.IntStream
/** Бои для обучения сети: признаки каждую секунду и чем кончилось. args: боёв, зерно, файл[, сеть] */
object Gen { fun deck(r: java.util.Random): IntArray { val d = DK[r.nextInt(DK.size)].clone(); repeat(r.nextInt(5)) { var c: Int; do { c = r.nextInt(BOOK.cards.size) } while (c in d); d[r.nextInt(8)] = c }; return d }
 @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val q = a[1].toLong(); val nt = a.getOrNull(3)?.let { java.io.File(it).readText() }; val out = java.io.DataOutputStream(java.io.BufferedOutputStream(java.io.FileOutputStream(a[2]), 1 shl 20)); val t0 = System.currentTimeMillis(); var rows = 0L; val done = java.util.concurrent.atomic.AtomicInteger()
  IntStream.range(0, n).parallel().forEach { g -> val r = java.util.Random(q * 1000003 + g); val d = Duel(BOOK); d.start(deck(r), deck(r), r.nextLong()); d.shuffle(0); d.shuffle(1); val ai = Array(2) { Ai(BOOK, Weights(), r.nextLong() or 1L, nt?.let { Net(it) }) }
   val lv = Array(2) { Ai.Level(3f + 2.5f * r.nextFloat(), 0, 1, (if (r.nextInt(3) == 0) 3f else 1f) * r.nextFloat(), .5f + .6f * r.nextFloat()) }; val nx = floatArrayOf(1f, 1f); val rec = ArrayList<FloatArray>(); val own = ArrayList<Int>(); var at = 2f + r.nextFloat()
   if (r.nextInt(3) == 0) { val s = r.nextInt(2); d.elixir[s] = r.nextInt(11).toFloat(); if (r.nextBoolean()) d.hp[s * 3 + r.nextInt(2)] = 200f + 2800f * r.nextFloat() }
   while (!d.over) { d.step(); for (s in 0..1) if (d.time >= nx[s]) { nx[s] = d.time + lv[s].every; ai[s].decide(d, s, lv[s], null)?.let { d.play(s, it.slot, it.x, it.y) } }; if (d.time >= at && !d.over) { at = d.time + 1.5f; val s = r.nextInt(2); val f = FloatArray(Net.N); Net.features(d, s, f); rec += f; own += s } }
   synchronized(out) { for (i in rec.indices) { out.writeInt(g); out.writeFloat(if (d.winner < 0) .5f else if (d.winner == own[i]) 1f else 0f); for (v in rec[i]) out.writeFloat(v); rows++ } }
   val k = done.incrementAndGet(); if (k % 1000 == 0) { println("$k боёв, $rows строк, ${(System.currentTimeMillis() - t0) / 1000} с"); System.out.flush() } }
  out.close(); println("готово $rows строк, ${(System.currentTimeMillis() - t0) / 1000} с") } }
