import com.mergetacticsai.map.*
/** Один и тот же состав с кинжалом у разных войск: сколько боёв выигрывает. */
object DagF { @JvmStatic fun main(a: Array<String>) { fun x(s: String) = S12.index.getValue(s)
 val r = Rng(5); val bt = Battle(9); val foes = listOf("knight giant mega_knight princess firecracker archer", "boss_bandit knight giant mega_knight firecracker musketeer", "pekka dark_prince giant mini_pekka archer firecracker", "pekka valkyrie knight dark_prince princess archer")
 for (sp in listOf(9f, .5f)) { Rules.SPIN = sp; for (z in 2..3) for (us in listOf("mega_knight giant valkyrie knight firecracker princess", "mega_knight pekka valkyrie dark_prince firecracker mini_pekka")) { val u = us.split(" "); val cell = intArrayOf(1, 3, 2, 0, 17, 19)
  val res = (listOf(-1) + u.indices.toList()).map { g -> var w = 0f; val n = 12000; repeat(n) { q -> val t = Team(IntArray(6) { x(u[it]) }, IntArray(6) { z }, cell.clone()); if (g >= 0) t.gear = IntArray(6).also { it[g] = 5 }; val f = foes[q % 4].split(" "); val e = Team(IntArray(6) { x(f[it]) }, IntArray(6) { z }, intArrayOf(1, 3, 2, 0, 17, 19)); w += bt.fight(t, e, Rules().random(r)) }; (if (g < 0) "без" else u[g]) + " %.0f%%".format(100 * w / n) }
  println("раскрутка $sp, все ${z}★: " + res.joinToString(", ")) } } } }
