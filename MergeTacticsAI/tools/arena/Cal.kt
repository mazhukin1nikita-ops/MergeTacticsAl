import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
/** Сверка симулятора с боями из записей. Строка: раунд, итог, потеря, войска. */
class Bat(val m: String, val rd: Int, val win: Boolean, val d: Int, val own: Team, val foe: Team, val unk: Int, val mod: String)
fun parseTeam(s: String): Pair<Team, Int> { val u = ArrayList<Int>(); val z = ArrayList<Int>(); val c = ArrayList<Int>(); var unk = 0; var gift = 0
 for (x in s.trim().split(",")) { val m = Regex("""^(.+?)(\d)\.(\d)(\d)$""").find(x.trim()) ?: continue; val id = m.groupValues[1]; val i = S12.index[id]; if (id == "dummy") continue; if (i == null) { unk++; continue }; val cell = m.groupValues[3].toInt() * 5 + m.groupValues[4].toInt(); u += i; z += m.groupValues[2].toInt(); c += cell }
 return Team(u.toIntArray(), z.toIntArray(), c.toIntArray()) to unk }
fun bats(ms: List<String>): List<Bat> { val o = ArrayList<Bat>(); for (m in ms) { val f = java.io.File("$m/timeline.txt"); if (!f.exists()) continue; var mod = ""; for (l in f.readLines()) { Regex("Модификатор «([^»]*)»").find(l)?.let { mod = it.groupValues[1] }
  val q = Regex("""ИТОГ БОЯ р(\d+): (победа|поражение)(?: −(\d+))?.*?\| свои: (.*?) \| соперник: (.*)""").find(l) ?: continue; val (a, ua) = parseTeam(q.groupValues[4]); val (b, ub) = parseTeam(q.groupValues[5]); o += Bat(m, q.groupValues[1].toInt(), q.groupValues[2] == "победа", q.groupValues[3].toIntOrNull() ?: 0, a, b, ua + ub, mod) } }; return o }
fun prob(b: Bat, n: Int, tweak: (Rules) -> Unit): Float { val bt = Battle(7); val r = Rng(11); var x = 0f; repeat(n) { val u = Rules().random(r); if (b.mod == "Зелье роста") u.potion = true; if (b.mod == "Последний герой") u.lastHero = true; tweak(u); x += bt.fight(b.own, b.foe, u) }; return (x / n) }
object Cal { @JvmStatic fun main(a: Array<String>) { val L = bats((6..20).map { "m$it" }); println("боёв ${L.size}, с незнакомцами ${L.count { it.unk > 0 }}"); var ll = 0.0; var hit = 0; var br = 0.0
 for (b in L) { val p = prob(b, 400) {}; val y = if (b.win) 1f else 0f; val q = p.coerceIn(.03f, .97f); ll -= Math.log((if (b.win) q else 1 - q).toDouble()); br += (p - y) * (p - y); if ((p > .5f) == b.win) hit++
  println("%-4s р%d %s прогноз %3.0f%% %s".format(b.m, b.rd, if (b.win) "+" else "-", p * 100, if ((p > .5f) != b.win) "ОШИБКА" else "")) }
 println("угадано $hit из ${L.size}, логпотеря %.3f, брайер %.3f; доля побед %.2f".format(ll / L.size, br / L.size, L.count { it.win }.toDouble() / L.size)) } }
