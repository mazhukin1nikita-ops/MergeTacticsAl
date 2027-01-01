import com.mergetacticsai.duel.*
import com.mergetacticsai.lab.*
import java.io.File
import java.util.*
/** Карты размещения: соперник делает один ход, я отвечаю одной картой в каждую клетку своей половины, дальше судья доигрывает сам. */
object J62 {
 /** Откуда тренер обычно нападает, глазами моего экрана. Левую сторону считаем, правая — зеркало. */
 val THREATS0 = listOf("royal_giant 3.5 14.5", "mega_knight 3.5 14.5", "royal_hogs 2.5 14.5", "giant_skeleton 3.5 14.5", "valkyrie 3.5 14.5", "mini_pekka 3.5 14.5", "barbarian_king 3.5 14.5", "firecracker 6.5 14.5", "wizard 3.5 14.5", "witch 3.5 14.5", "knight 3.5 14.5", "princess 3.5 14.5", "xbow 3.5 12.5", "goblin_gang 3.5 14.5", "skeleton_army 3.5 14.5", "archers 3.5 14.5", "bats 3.5 14.5", "goblin_giant 3.5 14.5", "sparky 3.5 14.5", "dark_prince 3.5 14.5", "elite_barbarians 3.5 14.5", "electro_wizard 3.5 14.5", "hog 3.5 14.5", "balloon 3.5 14.5", "pekka 3.5 14.5", "goblin_barrel 3.5 25.5").map { val z = it.split(' '); J60.Th(z[0], z[1].toFloat(), z[2].toFloat()) }
 @JvmStatic fun main(z: Array<String>) { val PH = floatArrayOf(.75f, 2f, 3.5f, 5f, 7f, 9.5f); val out = File(z[0]).printWriter(); val cards = z[1].split(','); val part = z[2].toInt(); val parts = z[3].toInt(); val only = z.getOrNull(4)?.split(','); val names = File(J3.A + "live/smash_names.txt").readText(); val onnx = File(J3.A + "live/smash.onnx").readBytes(); val book = H.book; val j = Judge(J3.EXE, J3.TAB); val w = Words(book, names, onnx, j); val seed = 5; fun id(k: String) = book.cardIx.getValue(k)
  // раздача судьи при этом зерне: какая по счёту карта списка приходит i-й
  val p0 = "hog musketeer ice_golem ice_spirit skeletons knight fireball log".split(' ').map(::id).toIntArray(); val f0 = "royal_giant firecracker skeleton_army wizard mega_knight mini_pekka valkyrie fireball".split(' ').map(::id).toIntArray(); val need = listOf(Mv(0f, 0f, 0f, p0[0])); val t0 = Tape("x", p0, f0); t0.m += need; t0.f += Mv(0f, 0f, 0f, f0[0]); val (dk, _, _) = J50.deal(j, w, book, t0, seed)
  val first = intArrayOf(dk[0].indexOf(p0[0]), dk[1].indexOf(f0[0])); val fill = "ice_golem ice_spirit skeletons knight log musketeer cannon fireball hog".split(' ').map(::id); val ffill = "zap arrows knight archers minions giant musketeer bomber baby_dragon".split(' ').map(::id)
  fun deck(k: Int, at: Int, f: List<Int>) = IntArray(8).also { d -> val r = f.filter { it != k }.iterator(); for (i in 0..7) d[i] = if (i == at) k else r.next() }
  val evo = mapOf("skeletons" to 1, "cannon" to 1, "knight" to 1, "musketeer" to 2); var n = 0; val st = System.nanoTime(); val d = Duel(book)
  for ((ti, th) in J60.THREATS.withIndex()) { if (only != null && th.key !in only || ti % parts != part) continue
   for (cn in cards) { val me = deck(id(cn), first[0], fill); val he = deck(id(th.key), first[1], ffill); val f = IntArray(8) { evo[book.cards[me[it]].key] ?: 0 }; val lv = IntArray(8) { if (book.cards[me[it]].key == "cannon") 9 else 11 }
    j.forms(arrayOf(f, IntArray(8)), arrayOf(lv, IntArray(8) { 11 }), intArrayOf(11, 11), intArrayOf(11, 11)); if (!j.start(seed, me.map { w.card[it]!! }, he.map { w.card[it]!! })) { println("${th.key}: ${j.why.take(100)}"); break }
    while (j.obs[0][55] < 14_000) j.idle(1); val si = (0..3).firstOrNull { w.cards[j.obs[1][7 + it]] == id(th.key) }; val sm = (0..3).firstOrNull { w.cards[j.obs[0][7 + it]] == id(cn) }; if (si == null || sm == null) { println("${th.key} $cn: нет в руке"); continue }
    val fx = 18f - th.x; val fy = 32f - th.y; val a = action(j.open[1], si, fx, fy); if (a == 0) { println("${th.key}: некуда"); break }; j.step(0, a)
    fun hp(): FloatArray { val o = j.obs[0]
     return FloatArray(6) { i -> o[36 + i * 2].toFloat() / maxOf(1, o[37 + i * 2]) } }
    fun left(s: Int): Float { w.fill(d, j.obs[0], emptyList(), emptyList(), 5L)
     return (6 until d.n).filter { d.side[it] == s && d.hp[it] > 0f }.sumOf { (d.u(it).worth * d.hp[it] / d.u(it).hp).toDouble() }.toFloat() }
    // Ответ ложится через PH секунд после появления чужой карты; у судьи от хода до карты секунда.
    var at = 0; for (p in PH.indices) { val k = (PH[p] * 4).toInt(); j.idle(k - at); at = k; j.keep(p) }
    for (p in PH.indices) { j.back(p); j.idle(4); w.fill(d, j.obs[0], emptyList(), emptyList(), 5L); val u = (6 until d.n).filter { d.side[it] == 1 && d.hp[it] > 0f }.maxByOrNull { d.u(it).worth * 100 + d.y[it] }; val ux = if (u == null) -1f else d.x[u]; val uy = if (u == null) -1f else d.y[u]
     val end = 100 - (PH[p] * 4).toInt() - 4; j.idle(end); val h0 = hp(); val l0 = left(1); out.println("${th.key} $cn $p - - %.3f %.3f %.2f %.2f %.2f %.2f".format(Locale.US, 3 - h0[0] - h0[1] - h0[2], 3 - h0[3] - h0[4] - h0[5], left(0), l0, ux, uy)); if (u == null) continue
     j.back(p); val open = j.open[0].clone(); for (c in 0 until 576) { if (open[1 + sm * 576 + c] == 0.toByte()) continue; val x = c % 18; val y = 31 - c / 18; if (y < 15 || Math.abs(x - ux) > 10f && y < 24) continue; j.back(p); j.step(1 + sm * 576 + c, 0); j.idle(end + 3); val h = hp(); n++; out.println("${th.key} $cn $p $x $y %.3f %.3f %.2f %.2f".format(Locale.US, 3 - h[0] - h[1] - h[2], 3 - h[3] - h[4] - h[5], left(0), left(1))) } } }
   out.flush(); println("${th.key}: всего $n, %.0f в секунду".format(n / ((System.nanoTime() - st) / 1e9))) }
  out.close(); System.exit(0) } }
