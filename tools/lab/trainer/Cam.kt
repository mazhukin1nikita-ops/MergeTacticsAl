import com.mergetacticsai.duel.*
import com.mergetacticsai.live.*
import java.util.*
class Cam(val book: CardBook, val r: Random, val rec: Float, val falseP: Float, val nameOk: Float, val jit: Float, val bars: Float = 0f) {
 val back = HashMap<String, Int>().also { m -> Names.UNITS.forEachIndexed { i, n -> if (Names.exact(n)) Names.sim(n)?.let { s -> m.putIfAbsent(s, i) } } }
 val q = HashMap<Int, Float>()
 /** Войска, которых зрение не знает (Ронин, Гигантский миньон), на телефоне не исчезают: сеть зовёт их кем-то похожим. */
 private val like = HashMap<Int, Int?>()
 private fun near(u: Int): Int? = if (!ALIAS) null else like.getOrPut(u) { val m = book.units[u]; if (m.building || m.name.endsWith("Tower") || m.name == "PhoenixEgg") null else back.entries.filter { (n, _) -> book.units[book.unitIx[n] ?: return@filter false].let { it.fly == m.fly && !it.building } }.minByOrNull { (n, _) -> val o = book.units[book.unitIx.getValue(n)]; Math.abs(Math.log((o.hp + 1.0) / (m.hp + 1.0))) + Math.abs(o.range - m.range) * .3 + Math.abs(o.speed - m.speed) * .7 }?.value }
 companion object { @JvmField var ALIAS = System.getProperty("alias") != "0" }
 fun whole(d: Duel, i: Int) = d.hp[i] >= d.u(i).hp * .995f && d.shield[i] >= d.u(i).shield * .995f
 /** Полоса здоровья: читается не всегда и с точностью около 4%. */
 fun life(d: Duel, i: Int): Float = if (bars <= 0f) -1f else if (whole(d, i)) (if (d.side[i] == 0) -1f else 1f) else if (d.hp[i] >= d.u(i).hp * .995f) 1f else if (r.nextFloat() > bars) -1f else (d.hp[i] / d.u(i).hp + r.nextGaussian().toFloat() * (if (bars >= 1f) 0f else .025f)).coerceIn(0f, .99f)
 fun spots(d: Duel): List<Spot> { val o = ArrayList<Spot>()
  for (i in 6 until d.n) { if (d.hp[i] <= 0f) continue; var n = d.u(i).name; n = when (n) { "Goblin", "BarrelGoblin" -> "Goblin_Stab"; "DeliveryRecruit" -> "Recruit"; "ThreeMusk" -> "Musketeer"; else -> n }; val u = back[n] ?: near(d.def[i]) ?: continue
   // У каждого войска своя заметность: одно видно почти всегда, другое — через раз.
   val z = q.getOrPut(d.uid[i]) { (rec + (r.nextFloat() - .5f) * .5f).coerceIn(.2f, .98f) }; if (r.nextFloat() > z) continue
   val nm = FloatArray(Names.N) { -6f + r.nextGaussian().toFloat() * 1.2f }; nm[u] = 1.5f + r.nextGaussian().toFloat(); if (r.nextFloat() > nameOk) nm[r.nextInt(Names.N)] = nm[u] + 1f + r.nextFloat()
   val p = (.3f + .65f * r.nextFloat() * z + .1f).coerceIn(.25f, .97f); if (o.any { it.side == d.side[i] && Math.abs(it.x - d.x[i]) < .8f && Math.abs(it.y - d.y[i]) < .8f }) continue
   o += Spot(d.side[i], (d.x[i] + r.nextGaussian().toFloat() * jit).coerceIn(.5f, 17.5f), (d.y[i] + r.nextGaussian().toFloat() * jit).coerceIn(.5f, 31.5f), p, nm, if (bars > 0f && whole(d, i) && d.side[i] == 0) 0 else 1, false, life(d, i)) }
  var k = falseP; while (r.nextFloat() < k) { k -= 1f; o += Spot(r.nextInt(2), .5f + 17 * r.nextFloat(), .5f + 31 * r.nextFloat(), .25f + .4f * r.nextFloat() * r.nextFloat(), FloatArray(Names.N) { -5f + r.nextGaussian().toFloat() * 1.5f }) }
  return o } }
