import com.mergetacticsai.map.*
/** По одному войску: насколько лучше прогноз, если оно сильнее или слабее (HP и урон ×k). */
object Cal11 { @JvmStatic fun main(a: Array<String>) { val L = Cal9.all(); val F = L.map { it.first }; Foe.mul = 1.1f
 fun run(tw: (Rules) -> Unit) = L.map { (f, mod) -> run3(f, 500, if (mod == "") .025f else 0f, 5) { u, _ -> if (mod == "Зелье роста") u.potion = true; if (mod == "Последний герой") u.lastHero = true; tw(u) } }
 fun ll(P: List<Float>) = F.indices.map { val p = P[it].coerceIn(.03f, .97f); -Math.log((if (F[it].win) p else 1 - p).toDouble()) }
 val b = ll(run { }); println("основа (соперник ×1.1) %.4f".format(b.average()))
 val T = "tanks shooters knight giant mega_knight boss_bandit pekka musketeer firecracker archer princess magic_archer bomber golden_knight dark_prince valkyrie".split(" ")
 for (t in T) { val ix = when (t) { "tanks" -> listOf("knight", "giant", "boss_bandit", "mega_knight"); "shooters" -> listOf("archer", "bomber", "firecracker", "dart_goblin", "magic_archer", "musketeer", "princess", "spear_goblin"); else -> listOf(t) }.map { S12.index.getValue(it) }
  println("%-13s ".format(t) + listOf(.8f, .9f, 1.1f, 1.2f, 1.35f).joinToString("  ") { k -> val q = ll(run { u -> for (i in ix) { u.hp[i] *= k; u.dmg[i] *= k } }); val d = q.zip(b) { x, y -> x - y }; val m = d.sum(); val s = Math.sqrt(d.sumOf { (it - m / d.size) * (it - m / d.size) }); "×$k %+.1f±%.1f".format(m, s) }) } } }
