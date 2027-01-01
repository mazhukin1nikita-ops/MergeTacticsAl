import com.mergetacticsai.duel.*
import com.mergetacticsai.lab.*
import java.util.*
import kotlin.math.*
/**
 * Тренер игры по восьми разобранным записям (повторены в судье шаг в шаг, видно его эликсир и поле в каждый ход):
 * - заклинаний не тратит, они лежат мёртвым грузом в руке;
 * - перешёл реку бегун (Всадник) — почти всегда через долю секунды защитная карта перед башней, иногда и вторая, если бегун ещё жив;
 * - на остальных отвечает через раз;
 * - сам нападает с 8–10 эликсира и часто ещё ждёт с полной шкалой; если его войско уже идёт, поддерживает и с пяти;
 * - клетки у каждой карты свои и почти не меняются.
 */
class Coach2Seat(private val book: CardBook, private val w: Words, private val seed: Long, /** Паузы между нападениями. */ private val slow: Float = 1f, /** Как часто отвечает на бегуна. */ private val alert: Float = .88f, /** …и на остальных. */ private val care: Float = .4f) : Seat {
 private val d = Duel(book); private var r = Random(seed); private var next = 0f; private var last = -9f; private val asked = HashMap<Int, Float>(); private val again = HashMap<Int, Float>(); private var lane = true
 override fun reset() { r = Random(seed * 69621 + 11); r.nextInt(); next = 7.6f + 5f * r.nextFloat(); last = -9f; asked.clear(); again.clear(); lane = r.nextBoolean() }
 private fun f() = r.nextFloat()
 private fun guard(k: String) = when (k) { "bats", "skeleton_army", "mini_pekka", "valkyrie", "goblin_gang", "ice_spirit", "electro_spirit", "skeletons", "knight", "mega_knight", "barbarian_king", "dark_prince", "elite_barbarians", "royal_hogs" -> 1; "inferno_tower", "tesla" -> 2; "archers", "wizard", "electro_wizard", "princess", "firecracker", "witch" -> 3; else -> 0 }
 private fun weight(k: String) = when (k) { "bats", "skeleton_army", "mini_pekka", "inferno_tower", "tesla" -> 4f; "goblin_gang", "knight", "valkyrie" -> 2f; "skeletons", "archers", "electro_spirit", "ice_spirit", "dark_prince", "elite_barbarians" -> 1.2f; "mega_knight", "wizard", "electro_wizard", "barbarian_king" -> .5f; else -> .15f }
 private fun put(j: Judge, s: Int, i: Int, x: Float, y: Float): Int { var a = action(j.open[s], i, x, y); if (a == 0) a = action(j.open[s], i, x, y + 1.5f); return a }
 override fun act(j: Judge, s: Int): Int { val o = j.obs[s]; val t = o[55] / 1000f; if (t < 5f) return 0; val e = o[2] / 10000f; w.fill(d, o, emptyList(), emptyList(), 5L)
  val can = (0..3).filter { i -> o[7 + i] >= 0 && book.cards[w.cards[o[7 + i]]].let { !it.spell && it.cost <= e + .01f } }; if (can.isEmpty()) return 0
  fun key(i: Int) = book.cards[w.cards[o[7 + i]]].key
  // Защита. В его кадре своё внизу: y растёт к его королю, река на 16.
  for (q in 6 until d.n) { if (d.side[q] != 1 || d.hp[q] <= 0f || d.u(q).building || d.y[q] < 17f) continue; val id = d.uid[q]; val run = d.u(q).bldOnly && d.u(q).worth >= 3f
   if (id !in asked) asked[id] = if (f() < (if (run) alert else if (d.u(q).worth < 1.5f) .08f else care)) t + .15f + .9f * f() else 999f
   val at = asked.getValue(id); if (t < at || t > at + 4f && at < 900f) continue
   val g = can.filter { guard(key(it)) > 0 }; if (g.isEmpty()) continue
   var z = f() * g.sumOf { weight(key(it)).toDouble() }.toFloat(); var i = g.last(); for (c in g) { z -= weight(key(c)); if (z <= 0f) { i = c; break } }
   val left = d.x[q] < 9f; val (x, y) = when (guard(key(i))) { 2 -> (if (left) 8.5f else 9.5f) to 21.5f; 3 -> (if (left) (if (f() < .5f) 1.5f else 7.5f) else (if (f() < .5f) 16.5f else 10.5f)) to (if (f() < .5f) 24.5f else 25.5f); else -> (if (left) 3.5f else 14.5f) to 23.5f }
   val a = put(j, s, i, x, y); if (a == 0) continue; asked[id] = if (run && id !in again && f() < .3f) t + 1.2f + 2f * f() else 999f; again[id] = t; last = t; next = max(next, t + 1.5f + 3f * f()); return a }
  // Нападение.
  if (t < next) return 0; val push = (6 until d.n).any { d.side[it] == 0 && d.hp[it] > 0f && d.y[it] < 21f && !d.u(it).building && d.u(it).worth >= 2f }
  if (e < (if (push) 5f + 2f * f() else 8.6f + 1.3f * f())) { next = t + .5f; return 0 }
  val i = can[r.nextInt(can.size)]; val k = key(i); val down = (0..1).filter { d.hp[3 + it] <= 0f }
  if (!push && f() < .45f) lane = !lane; val lx = if (lane) 3.5f else 14.5f
  val (x, y) = if (down.isNotEmpty() && guard(k) != 2 && f() < .75f) (if (down[0] == 0) 8.5f else 9.5f) to 11.5f else when (k) { "witch", "princess", "electro_wizard" -> if (k == "princess" && f() < .5f) lx to 17.5f else (if (lane) 8.5f else 9.5f) to 31.5f; "wizard" -> if (push && f() < .5f) (if (lane) 1.5f else 16.5f) to 25.5f else (if (lane) 8.5f else 9.5f) to 31.5f; "firecracker" -> if (push) (if (lane) 6.5f else 11.5f) to 17.5f else (if (lane) 8.5f else 9.5f) to 31.5f; "xbow" -> lx to 19.5f; "tesla" -> if (push) (if (lane) 6.5f else 11.5f) to 18.5f else 8.5f to 21.5f; "inferno_tower" -> 8.5f to 21.5f; "archers" -> (if (lane) 6.5f else 10.5f) to 24.5f; else -> if (f() < .1f) (if (lane) 8.5f else 9.5f) to 31.5f else lx to 17.5f }
  val a = put(j, s, i, x, y); if (a == 0) { next = t + .5f; return 0 }; last = t
  next = t + slow * exp(ln(5.5f) + .6f * r.nextGaussian().toFloat()).coerceIn(2f, 20f); return a } }
