import com.mergetacticsai.map.*
/** Честная проверка: числа подбираем без катки, на которой проверяем (по очереди каждая из 13). */
object Cal7 { @JvmStatic fun main(a: Array<String>) { val L = facts(); val pk = S12.index.getValue("pekka")
 fun tw(n: Float, p: Float, me: Float): (Rules, Rng) -> Unit = { u, r -> u.melee = me * r.range(.88f, 1.12f); for (i in u.hp.indices) { u.hp[i] = r.range(1 - n, 1 + n); u.dmg[i] = r.range(1 - n, 1 + n) }; val s = Math.sqrt(p.toDouble()).toFloat(); u.dmg[pk] *= r.range(.42f, .66f) * s; u.hp[pk] *= s }
 val G = ArrayList<Triple<Float, Float, Float>>(); for (n in listOf(.08f, .2f, .35f, .5f)) for (p in listOf(1f, .8f, .65f, .5f)) for (m in listOf(1f, .85f, .7f)) G += Triple(n, p, m)
 val P = G.map { g -> L.map { run3(it, 200, .025f, 5, tw(g.first, g.second, g.third)) } }
 fun ll(P: List<Float>, ix: List<Int>) = ix.sumOf { val p = P[it].coerceIn(.02f, .98f); -Math.log((if (L[it].win) p else 1 - p).toDouble()) } / ix.size
 val out = FloatArray(L.size); for (m in L.map { it.m }.distinct()) { val tr = L.indices.filter { L[it].m != m }; val b = G.indices.minByOrNull { ll(P[it], tr) }!!; println("без m$m: ${G[b]}"); for (i in L.indices) if (L[i].m == m) out[i] = P[b][i] }
 println("прежние числа: " + score(L, P[G.indexOf(Triple(.08f, 1f, 1f))])); println("подбор без проверочной катки: " + score(L, out.toList())); println("выбранные: " + score(L, P[G.indexOf(Triple(.35f, .65f, .85f))])) } }
