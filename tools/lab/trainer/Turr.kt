import com.mergetacticsai.duel.*
import com.mergetacticsai.lab.*
import java.io.File
object J54 { @JvmStatic fun main(z: Array<String>) { val names = File(J3.A + "live/smash_names.txt").readText(); val onnx = File(J3.A + "live/smash.onnx").readBytes(); val book = H.book; val j = Judge(J3.EXE, J3.TAB); val w = Words(book, names, onnx, j); val my = "hog musketeer ice_golem ice_spirit skeletons cannon fireball log".split(' ').map { book.cardIx.getValue(it) }; val he = "royal_giant firecracker skeleton_army wizard mega_knight mini_pekka valkyrie fireball".split(' ').map { book.cardIx.getValue(it) }
  j.forms(arrayOf(IntArray(8) { when (book.cards[my[it]].key) { "musketeer" -> 2; "skeletons", "cannon" -> 1; else -> 0 } }, IntArray(8)), Array(2) { IntArray(8) { 11 } }, intArrayOf(11, 11), intArrayOf(11, 11))
  var seed = 1; while (true) { j.start(seed++, my.map { w.card[it]!! }, he.map { w.card[it]!! }); if ((7..10).any { w.cards[j.obs[0][it]] == book.cardIx.getValue("musketeer") }) break }
  var put = -1f; var act = -1f; var k = 0; while (!j.done && k++ < 200) { val o = j.obs[0]; val t = o[55] / 1000f; var a = 0
   if (put < 0f) { val c = (0..3).first { w.cards[o[7 + it]] == book.cardIx.getValue("musketeer") }; a = action(j.open[0], c, z[0].toFloat(), z[1].toFloat()); if (a != 0) { put = t; println("t %.2f ставлю, эликсир %.1f".format(t, o[2] / 10000f)) } }
   else { val ab = (75..75).first(); if (j.open[0][2305] != 0.toByte() && act < 0f && t > put + z[2].toFloat()) { a = 2305; act = t; println("t %.2f жму способность, эликсир %.1f".format(t, o[2] / 10000f)) } }
   if (!j.step(a, 0)) { println(j.why); break }; val q = j.obs[0]; if (act > 0f && (q[55] / 1000f) < act + 14f || put > 0f && act < 0f) { val s = (0 until q[48]).joinToString(" ") { r -> val b = 224 + r * 34; if (q[b + 2] == 0 && q[b + 1] == 1) "%s(%.1f,%.1f)hp%d/%d".format(j.names.getOrNull(q[b + 3]), q[b + 4] / 1000f, 32 - q[b + 5] / 1000f, q[b + 6], q[b + 7]) else "" }.trim(); println("задержка ${q[51]} ждёт ${q[53]} резерв ${q[3]} " + "%.2f э%.1f откр %d %s | способн. %s".format(q[55] / 1000f, q[2] / 10000f, j.open[0][2305], s, q.slice(108..119))) } }
  System.exit(0) } }
