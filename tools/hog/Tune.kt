import com.mergetacticsai.duel.*
import com.mergetacticsai.lab.*
import com.mergetacticsai.live.*
import java.io.File
import java.util.*
import java.util.concurrent.atomic.*
/**
 * Учёба «Мастера» с «Хогом 2.6» у точного судьи: зрение и задержка как на телефоне, соперник — «Мастер» с колодой из боёв высших лиг.
 * Каждый круг пробует настройки вокруг текущей на одних и тех же раскладах и сдвигается к лучшим. Положения и исход каждого боя пишутся в файл — по ним учится сеть оценки.
 * Аргументы: минут потоков зерно настроек раскладов соперник файл_положений файл_итога начальная_настройка
 */
class Table(val book: CardBook) : AutoCloseable { val top by lazy { OrtSmash(File(System.getProperty("own")!!).readBytes(), 1) }; val words = File("/home/claude/w/own/names_own.txt").readText()
  val j = Judge(J3.EXE, J3.TAB); val w = Words(book, File(J3.A + "live/smash_names.txt").readText(), File(J3.A + "live/smash.onnx").readBytes(), j); override fun close() { j.close() }
  /** Победа, перевес башен; null — сбой. */
  fun play(y: H.Way, foe: H.Way, base: Long, k: Int, note: ArrayList<FloatArray>?): FloatArray? { val r = Random(base * 7919 + k); r.nextInt(); val db = H.deck(r); val s = k % 2; val sd = base * 1000 + k * 2 + 1
    val me = PhoneSeat(book, w, { x -> Brain(book, y.text, H.hog, null, y.lv, x, if (System.getProperty("own") != null) Smash(book, top, words, x) else null).also { it.care = false; it.pace = false; y.tune(it) } }, sd, y.k("rec", .87f), y.k("false", .02f), y.k("name", .92f), y.k("jit", .3f), y.k("fps", 5.5f), y.k("lag", .27f), y.k("told", 1.5f), y.k("wait", 1f), y.k("bar", .8f), 4f, y.k("gap", .3f))
    val he = OurSeat(book, w, H.P(foe, sd + 1), sd + 1); var c = 0
    val p = runCatching { bout(j, w, (base + k).toInt(), if (s == 0) H.hog else db, if (s == 0) db else H.hog, if (s == 0) me else he, if (s == 0) he else me) { _, _, _ -> if (note != null && ++c % 6 == 0 && c > 20) note += FloatArray(Net.N).also { Net.features(me.brain.view, 0, it) } } }.getOrElse { return null }; if (p < 0f) return null
    val o = j.obs[s]; fun hp(a: Int) = (0..2).sumOf { (o[a + it * 2].toDouble() / maxOf(1, o[a + it * 2 + 1])) }.toFloat()
    return floatArrayOf(if (s == 0) p else 1f - p, o[4] - o[5] + (hp(36) - hp(42)) / 3) } }
object Tune { class G(val n: String, var m: Float, var s: Float, val lo: Float, val hi: Float)
  @JvmStatic fun main(z: Array<String>) { val end = System.currentTimeMillis() + z[0].toLong() * 60_000; val th = z[1].toInt(); var base = z[2].toLong(); val lam = z[3].toInt(); val deals = z[4].toInt(); val foe = H.Way(z[5]); val dump = java.io.DataOutputStream(java.io.BufferedOutputStream(java.io.FileOutputStream(z[6], true), 1 shl 20)); val res = File(z[7]); val start = H.Way(z.getOrElse(8) { "x=1" }); val rnd = Random(base)
    val g = listOf(G("w0", 15.5f, 2.5f, 4f, 40f), G("w1", 1f, .15f, .4f, 2f), G("w2", 10.5f, 2.5f, 0f, 30f), G("w4", .6f, .12f, .1f, 2f), G("w5", 1f, .2f, .1f, 3f), G("w6", .25f, .12f, -.6f, 1.2f), G("w7", 3f, .9f, -1f, 12f), G("w8", .45f, .12f, 0f, .95f), G("w9", .32f, .12f, 0f, .95f), G("h", 5.5f, .7f, 2.5f, 10f), G("told", 1.5f, .15f, 1.25f, 2.5f), G("m", .25f, .15f, 0f, .8f), G("tr", .3f, .12f, .02f, 3f), G("ln", .15f, .15f, -1f, 2f)); for (q in g) q.m = start.k(q.n, q.m)
    val nets = z.drop(9).ifEmpty { listOf("") }; val pw = FloatArray(nets.size) { 1f / nets.size }; val tabs = (0 until th).map { Table(H.book) }; var no = 0; var games = 0; val t0 = System.currentTimeMillis()
    fun name(v: FloatArray, net: Int) = g.indices.joinToString(";") { "%s=%.3f".format(Locale.US, g[it].n, v[it]) } + ";r=0;e=.4;wait=1;gap=.35" + (if (nets[net].isEmpty()) "" else ";net=" + nets[net])
    while (System.currentTimeMillis() < end) { no++; base += 1000; val vs = ArrayList<FloatArray>(); val ns = IntArray(lam + 1)
      for (i in 0..lam) { vs += FloatArray(g.size) { q -> (if (i == 0) g[q].m else g[q].m + (rnd.nextGaussian() * g[q].s).toFloat()).coerceIn(g[q].lo, g[q].hi) }; ns[i] = if (i == 0) pw.indices.maxByOrNull { pw[it] }!! else { var u = rnd.nextFloat(); var c = 0; while (c < pw.size - 1 && u > pw[c]) { u -= pw[c]; c++ }; c } }
      val ys = vs.indices.map { H.Way(name(vs[it], ns[it])) }; val out = Array(lam + 1) { Array<FloatArray?>(deals) { null } }; val at = AtomicInteger()
      tabs.map { t -> kotlin.concurrent.thread { while (true) { val q = at.getAndIncrement(); if (q >= deals * (lam + 1)) break; val i = q % (lam + 1); val k = q / (lam + 1); val l = ArrayList<FloatArray>(); val p = t.play(ys[i], foe, base, k, l) ?: continue; out[i][k] = p; synchronized(dump) { val b = java.nio.ByteBuffer.allocate((Net.N + 2) * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN); for (x in l) { b.clear(); x.forEach { b.putFloat(it) }; b.putFloat(p[0]); b.putFloat((base % 1_000_000 + k).toFloat()); dump.write(b.array()) } } } } }.forEach { it.join() }; dump.flush()
      val ok = (0 until deals).filter { k -> out.all { it[k] != null } }; games += ok.size * (lam + 1); if (ok.size < 4) continue
      val sc = out.map { o -> ok.map { (o[it]!![0] + .3f * o[it]!![1]).toDouble() }.average() }; val win = out.map { o -> ok.map { o[it]!![0].toDouble() }.average() }; val ord = (1..lam).sortedByDescending { sc[it] }; val mu = lam / 2; val wt = DoubleArray(mu) { Math.log(mu + .5) - Math.log(it + 1.0) }.let { a -> val s = a.sum(); DoubleArray(mu) { a[it] / s } }
      for (q in g.indices) { val m0 = g[q].m; var m1 = 0.0; var v1 = 0.0; for (i in 0 until mu) { m1 += wt[i] * vs[ord[i]][q]; v1 += wt[i] * (vs[ord[i]][q] - m0).toDouble().let { it * it } }; g[q].m = (m0 + .8 * (m1 - m0)).toFloat(); g[q].s = Math.sqrt(.8 * g[q].s * g[q].s + .2 * v1).toFloat().coerceAtLeast(.02f) }
      val got = FloatArray(nets.size); for (i in 0 until mu) got[ns[ord[i]]] += wt[i].toFloat(); for (i in pw.indices) pw[i] = .75f * pw[i] + .25f * got[i]
      val line = "круг $no боёв $games (%.2f в с): середина побед %.0f%% счёт %.2f | лучшая %.0f%% %.2f | все %.0f%%; сети ${pw.joinToString(" ") { "%.2f".format(Locale.US, it) }}".format(Locale.US, games * 1000.0 / (System.currentTimeMillis() - t0), win[0] * 100, sc[0], win[ord[0]] * 100, sc[ord[0]], win.average() * 100); println(line)
      res.writeText(name(FloatArray(g.size) { g[it].m }, pw.indices.maxByOrNull { pw[it] }!!) + "\n"); println("  " + res.readText().trim()) }
    dump.close(); tabs.forEach { it.close() }; System.exit(0) } }
