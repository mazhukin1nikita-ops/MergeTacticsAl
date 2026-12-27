import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
private const val U0 = """
knight 0.490 1.107 1.839 2.680
archer 0.731 1.614 2.659 4.969
goblins 0.562 1.194 2.009 2.960
spear_goblin 0.497 0.998 1.800 2.657
bomber 1.012 1.867 2.951 4.251
barbarian 0.600 1.300 2.200 3.400
firecracker 0.792 1.544 2.590 4.153
dart_goblin 0.866 1.815 3.078 4.777
magic_archer 0.733 1.753 2.992 4.646
royal_ghost 0.376 1.225 2.781 6.973
musketeer 0.928 1.849 3.144 5.245
valkyrie 0.865 1.707 2.844 5.259
pekka 1.973 3.742 6.413 11.998
dark_prince 1.169 2.115 3.293 4.929
executioner 0.900 1.800 3.000 4.600
giant_skeleton 0.900 1.700 2.800 4.400
goblin_demolisher 0.700 1.400 2.400 3.800
mini_pekka 0.385 1.196 2.478 4.293
mega_knight 1.569 3.307 6.492 12.573
giant 1.378 2.463 3.963 5.999
witch 0.805 1.626 2.783 4.432
princess 0.789 1.955 3.595 6.020
bandit 0.463 1.441 2.884 5.477
goblin_machine 0.995 1.993 3.426 5.571
royal_giant 1.400 2.700 4.500 7.000
skeleton_king 1.032 2.183 3.844 6.528
golden_knight 1.130 2.880 5.311 9.274
archer_queen 0.701 1.827 3.497 6.559
boss_bandit 0.928 2.245 4.169 7.114
"""
private const val T0 = """
NOBLE 0.869 2.947 4.126
CLAN 0.706 2.170 3.038
FOREST 0.715 1.902 2.663
UNDEAD 0.130 0.573 0.802
GOBLIN 0.045 0.045 0.063
ACE 0.694 1.755 2.457
WARRIOR 0.167 0.570 0.798
TANK 0.662 2.292 3.209
RANGER 1.141 2.746 3.844
ASSASSIN 0.653 1.386 1.940
SUPERSTAR 0.673 1.593 2.230
BLASTER 1.375 3.197 4.476
"""
private fun tb(s: String) = s.trim().lines().associate { l -> l.split(' ').let { p -> p[0] to FloatArray(p.size - 1) { p[it + 1].toFloat() } } }
val OU = tb(U0).let { t -> FloatArray(S12.troops.size * 4) { t.getValue(S12.troops[it / 4].id)[it % 4] } }
val OT = tb(T0).let { t -> FloatArray(48) { if (it % 4 == 0) 0f else t.getValue(S12.T.values()[it / 4].name)[it % 4 - 1] } }
val NU = Power.unit.clone(); val NT = Power.trait.clone()
/** Бот 0.16.0 целиком: прежняя оценка силы, модификаторов не знает. Только в один поток. */
fun v16(p: BrainParams, bt: Float) = Pl(p, 1.1f, 0, "0.16.0", { val b = Brain(p); { h: Hand -> OU.copyInto(Power.unit); OT.copyInto(Power.trait); val m = h.mod; h.mod = Mod.NONE; val t = b.decide(h); h.mod = m; NU.copyInto(Power.unit); NT.copyInto(Power.trait); t } }, cash = 3f, buyT = bt)
fun v18(bt: Float) = Pl(BrainParams(), 1.1f, 0, "0.18.0", { val b = Brain(); b.fav = Brain.PRO_MASK; b.favK = Brain.PRO_K; b::decide }, cash = 3f, ahead = true, buyT = bt)
fun v17(bt: Float, p: BrainParams) = Pl(p, 1.1f, 0, "0.17.0", { val b = Brain(p); b.fav = Brain.PRO_MASK; b.favK = Brain.PRO_K; b::decide }, cash = 3f, ahead = true, buyT = bt)
/** 0.17.0 против 0.18.0 при конечном запасе магазина. [a]: каток, зерно, лишний эликсир, запас. */
object Whole { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val q = a[1].toLong(); val o = load(a[3]); RMIN = 1f; RMAX = 2.2f; HALL += o.toArray(); PF = .4f; RG = 6
 val rv = { r: Rng, k: Int -> when (r.int(3)) { 0 -> Pl(o, r.range(1f, 1.3f), 0, cash = 3f); 1 -> oldPl(r.range(.95f, 1.4f), r.int(4)); else -> builder(r, k) } }
 for (c in a[4].split(",").map { it.toInt() }) for (rich in a[2].split(",").map { it.toInt() }) { COPIES = c; RICH = rich; val me = v17(1.0f, o); println("запас $c, лишнего $rich, 0.17.0: " + eval(me, q, n, rv)); val x = plc(me, q, n, rv); for (bt in listOf(1.0f, .75f)) { val t = System.currentTimeMillis(); cmp("0.18.0, покупка $bt", x, plc(v18(bt), q, n, rv), t); println("   " + eval(v18(bt), q, n, rv)); System.out.flush() } } } }
