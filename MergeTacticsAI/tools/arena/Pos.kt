import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
/** Один раунд из настоящей позиции записи: насколько прокрутка усиливает состав. */
class P0(val name: String, val round: Int, val el: Int, val left: Float, val merges: Int, val units: String, val shop: String, val hp: Int, val mod: Mod)
val POSN = listOf(
 P0("m13 р5", 5, 8, 36f, 28, "f dark_prince2,f pekka3,f pekka1,f mega_knight2,f bomber2,f princess2,b princess1,b knight1", "mini_pekka,goblin_machine,dart_goblin", 4, Mod.NONE),
 P0("m13 р4", 4, 6, 36f, 13, "f mega_knight1,f mega_knight2,f bomber2,f princess1,b dart_goblin1,b archer1,b dark_prince1", "giant,dart_goblin,musketeer", 6, Mod.NONE),
 P0("m11 р5", 5, 13, 34.5f, 25, "f pekka2,f mega_knight2,f giant2,f princess1,f firecracker3,b archer1,b musketeer2,b valkyrie1,b pekka1", "skeleton_king,goblins,mini_pekka", 2, Mod.FIRST_FREE),
 P0("m11 р4", 4, 6, 28f, 15, "f pekka2,f mega_knight2,f boss_bandit1,f giant2,b bomber1,b spear_goblin1,b magic_archer2", "knight,firecracker,goblins", 5, Mod.FIRST_FREE),
 P0("m10 р5", 5, 22, 30f, 22, "f mega_knight2,f golden_knight1,f pekka3,f bomber3,f firecracker2,b pekka1", "spear_goblin,magic_archer,dark_prince", 8, Mod.SMART_TRADE),
 P0("m9 р6", 6, 20, 38f, 40, "f golden_knight3,f giant2,f mega_knight2,f pekka2,f archer2,f musketeer1,b dark_prince1,b bomber1", "giant,witch,princess", 1, Mod.TRAIT_GIFT))
fun hand(p: P0): Hand = Hand().apply { round = p.round; elixir = p.el; left = p.left; merges = p.merges; hp = p.hp; mod = p.mod; first = false; cap = intArrayOf(2, 3, 4, 5, 6, 6)[p.round - 1]; for (u in p.units.split(",")) { val (w, x) = u.split(" "); add(S12.index.getValue(x.dropLast(1)), x.last() - '0', w == "f") }; p.shop.split(",").forEachIndexed { i, s -> shop[i] = S12.index.getValue(s) } }
val PW = Brain()
fun str(h: Hand) = PW.power(h, PW.best(h))
fun one(u: String) { val h = Hand(); for (x in u.split(",")) h.add(S12.index.getValue(x.dropLast(1)), x.last() - '0', true); println("на деле: %.1f".format(PW.power(h, (1 shl h.n) - 1))) }
object Pos { @JvmStatic fun main(a: Array<String>) { PF = .4f; one("golden_knight1,mega_knight2,royal_ghost1,giant2,princess2,firecracker3"); one("pekka2,mega_knight2,goblin_machine1,giant2,princess1,firecracker3"); val pls = a.map { it }
 for (p in POSN) { val h0 = hand(p); println("${p.name}: сила в начале %.1f".format(str(h0)))
  for ((nm, prm) in listOf("0.17.0" to load("tools/arena/brain_d.txt")) + a.map { it to load(it) }) for (bt in listOf(1.05f, .75f)) { var s = 0.0; var st = 0.0; var bu = 0.0; var mg = 0.0; var el = 0.0; val n = 1500; val all = FloatArray(n); for (k in 0 until n) { val pl = Pl(prm, 1f, 0, "", { val b = Brain(prm); b.fav = Brain.PRO_MASK; b.favK = Brain.PRO_K; b::decide }, cash = 3f, ahead = true, buyT = bt); RG = 6; val seat = Seat(pl, 77L + k); seat.h.set(h0); seat.h.pool = IntArray(S12.troops.size) { u -> maxOf(0, 10 - (0 until h0.n).sumOf { if (h0.id[it] == u) 1 shl (h0.star[it] - 1) else 0 } - seat.r.int(4)) }; seat.turn(); s += str(seat.h); all[k] = str(seat.h); val m = PW.best(seat.h); for (i in 0 until seat.h.n) if (seat.h.field[i]) st += seat.h.star[i]; bu += seat.h.buys; mg += seat.h.merges - p.merges; el += seat.h.elixir }
   println("   %-10s покупка %.2f: сила %.1f, звёзд на поле %.1f, покупок %.1f, слияний %.1f, остаток %.1f | сила 1%%/5%%/25%%: %.1f %.1f %.1f".format(nm, bt, s / n, st / n, bu / n, mg / n, el / n, all.sorted()[15], all.sorted()[75], all.sorted()[375])) } } } }
