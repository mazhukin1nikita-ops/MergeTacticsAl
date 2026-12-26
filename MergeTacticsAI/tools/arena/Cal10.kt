import com.mergetacticsai.map.*
/** Подбор силы танков и стрелков по 212 боям с телефона; проверка — на катках, не участвовавших в подборе (5 частей). */
object Cal10 { @JvmStatic fun main(a: Array<String>) { val L = Cal9.all()
 fun ix(s: String) = S12.index.getValue(s)
 val sh = listOf("archer", "bomber", "firecracker", "dart_goblin", "magic_archer", "musketeer", "princess", "spear_goblin").map(::ix)
class G(val hp: Float, val dm: Float, val mk: Float, val sd: Float, val foe: Float) { override fun toString() = "танк hp×$hp урон×$dm мегарыцарь×$mk стрелки×$sd соперник×$foe" }
 val gs = ArrayList<G>(); for (hp in listOf(1f, 1.2f, 1.4f, 1.6f)) for (dm in listOf(1f, 1.3f)) for (mk in listOf(0f, 1f)) for (sd in listOf(1f, .85f)) for (foe in listOf(1f, 1.1f, 1.2f)) if (hp > 1f || mk == 0f) gs += G(hp, dm, mk, sd, foe)
 val P = gs.map { g -> L.map { (f, mod) -> val t = listOf("knight", "giant", "boss_bandit").map(::ix); val m = ix("mega_knight")
  val ff = Fact(f.key, f.win, f.own, f.foe, f.lo, IntArray(f.lf.size) { if (mod == "") f.lf[it] else 15 })
  val lev = if (f.lo.all { it == 15 } && f.lf.all { it == 15 }) 0f else .025f
  // соперник сильнее: предметы, правитель и свойства, которых бот не видит
  Foe.mul = g.foe
  run3(ff, 200, lev, 5) { u, _ -> if (mod == "Зелье роста") u.potion = true; if (mod == "Последний герой") u.lastHero = true; for (i in t) { u.hp[i] *= g.hp; u.dmg[i] *= g.dm }; if (g.mk > 0f) { u.hp[m] *= g.hp; u.dmg[m] *= g.dm }; for (i in sh) u.dmg[i] *= g.sd } } }
 val F = L.map { it.first }
 fun ll(k: Int, ix: List<Int>) = ix.sumOf { val p = P[k][it].coerceIn(.02f, .98f); -Math.log((if (F[it].win) p else 1 - p).toDouble()) } / ix.size
 val all = F.indices.toList(); println("сейчас: " + score(F, P[0])); gs.indices.sortedBy { ll(it, all) }.take(12).forEach { println("%.4f %s | %s".format(ll(it, all), gs[it], score(F, P[it]))) }
 val ks = F.map { it.m }.distinct(); val out = FloatArray(F.size); for (q in 0 until 5) { val te = ks.filterIndexed { i, _ -> i % 5 == q }.toSet(); val b = gs.indices.minByOrNull { ll(it, all.filter { F[it].m !in te }) }!!; println("часть $q: ${gs[b]}"); for (i in all) if (F[i].m in te) out[i] = P[b][i] }
 println("честная проверка: " + score(F, out.toList())); for (g in listOf(1f, 1.2f, 1.4f, 1.6f)) println("hp×$g лучший: %.4f".format(gs.indices.filter { gs[it].hp == g }.minOf { ll(it, all) })) } }
