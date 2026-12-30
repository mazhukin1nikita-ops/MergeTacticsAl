import com.mergetacticsai.duel.*
import com.mergetacticsai.lab.*
import com.mergetacticsai.live.*
import java.io.*
import java.nio.*
import java.util.*
/** Одно и то же поле глазами точной модели и глазами телефона. Играет точная, телефон смотрит рядом. args: боёв зерно файл зрение(1 — идеальное) */
class Twin(private val book: CardBook, private val w: Words, net: SmashNet, names: String, seed: Long, val my: IntArray, val cam: Cam, val out: DataOutputStream) : Seat {
 private val m = Smash(book, net, names, seed); private val mb = Smash(book, net, names, seed); private val d = Duel(book); private val r = Random(seed); private val br = Brain(book, H.factory, my, null, Ai.Level(5.5f, 12, 4, 0f, .4f), seed, mb); private val air = IntArray(4) { -1 }; private val airAt = FloatArray(4); var n = 0; private var seen = 0
 fun said() = br.log
 override fun act(j: Judge, s: Int): Int { val o = j.obs[s]; val t = o[55] / 1000f; br.log.indices.forEach { if (it >= seen) br.log[it] = "%.1f ".format(t) + br.log[it] }; seen = br.log.size; w.fill(d, o, emptyList(), emptyList(), 5L)
  val hand = IntArray(4) { if (o[7 + it] >= 0) w.cards[o[7 + it]] else Reading.NONE }; for (i in 0..3) if (air[i] >= 0) { if (hand[i] != air[i] || t - airAt[i] > 2f) air[i] = -1 else hand[i] = Reading.NONE }
  val hp = IntArray(6) { i -> if (d.hp[i] <= 0f || (i % 3 == 2 && d.hp[i] >= 4823f)) -1 else d.hp[i].toInt() }; val clk = if (t < 180f) 180f - Math.ceil((180f - t).toDouble()).toFloat() else 300f - Math.ceil((300f - t).toDouble()).toFloat()
  val rd = Reading(cam.spots(d), clk, o[2] / 10000, hp, BooleanArray(6) { d.hp[it] > 0f }, hand, if (o[19] >= 0) w.cards[o[19]] else -1, air = if (SKY) (0 until o[48].coerceIn(0, 200)).mapNotNull { q -> val a = 224 + q * 34; if (o[a + 1] !in 3..4 || o[a + 2] != 1 || o[a + 3] < 0) null else w.spell(o[a + 3]).takeIf { it >= 0 }?.let { Bolt(it, o[a + 4] / 1000f, 32f - o[a + 5] / 1000f) } } else emptyList()); br.see(rd, t)
  w.smash(o, m.obs); j.open[s].copyInto(m.open); val p = m.decide(0)
  if (t > 6f && (1 until 2305).any { j.open[s][it] != 0.toByte() }) { mb.obs.fill(0); br.decide(rd, .8f); if (mb.obs[0] != 0) { val b = ByteBuffer.allocate(7024 * 8 + 2307 * 2); val i = b.order(ByteOrder.LITTLE_ENDIAN).asIntBuffer(); i.put(m.obs); i.put(mb.obs); b.position(7024 * 8); b.put(m.open); b.put(mb.open); out.write(b.array()); n++ } }
  if (p == null) return 0; val a = action(j.open[s], p.slot, p.x, p.y); if (a != 0) { val c = hand.getOrElse(p.slot) { -1 }; if (c >= 0) { br.played(Order(p.slot, book.cards[c], p.x, p.y, 0f), 1f); air[p.slot] = c; airAt[p.slot] = t } }; return a } }
val SKY = System.getProperty("sky") != null
object Gap { @JvmStatic fun main(z: Array<String>) { if (System.getProperty("whyg") == "2") Brain.WHY = true; val names = File(J3.A + "live/smash_names.txt").readText(); val onnx = File(J3.A + "live/smash.onnx").readBytes(); val book = H.book; val j = Judge(J3.EXE, J3.TAB); val w = Words(book, names, onnx, j); val g = OrtSmash(onnx, 2); val out = DataOutputStream(BufferedOutputStream(FileOutputStream(z[2]), 1 shl 20)); val base = z[1].toLong()
  for (k in 0 until z[0].toInt()) { val r = Random(base * 7919 + k); r.nextInt(); val db = H.deck(r); val s = k % 2; val sd = base * 1000 + k * 2 + 1; val ideal = z[3] == "1"; val cam = if (ideal) Cam(book, Random(sd), 2f, 0f, 1f, 0f, 1f) else Cam(book, Random(sd), .87f, .02f, .92f, .3f, .8f); val me = Twin(book, w, g, names, sd, J45.my, cam, out); val foe = SmashSeat(book, w, g, names, sd + 1)
   val p = runCatching { bout(j, w, (base + k).toInt(), if (s == 0) J45.my else db, if (s == 0) db else J45.my, if (s == 0) me else foe, if (s == 0) foe else me) { _, _, _ -> } }.getOrElse { println(it); -1f }; if (System.getProperty("whyg") != null) { println("колода соперника: " + db.joinToString { book.cards[it].key }); me.said().forEach { println("   " + it) } }; println("бой $k: ${if (s == 0) p else 1 - p}, пар ${me.n}") }; out.close(); System.exit(0) } }
