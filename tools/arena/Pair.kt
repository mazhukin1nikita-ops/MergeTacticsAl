import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
import java.util.stream.IntStream
fun plc(p: Pl, from: Long, n: Int, rv: (Rng, Int) -> Pl) = IntStream.range(0, n).parallel().map { i -> val r = Rng(from * 1000003 + i); play(from * 7919 + i, listOf(p) + (1..3).map { rv(r, it) })[0].place }.toArray()
fun cmp(t: String, x: IntArray, y: IntArray, t0: Long) { val n = x.size; val d = DoubleArray(n) { (y[it] - x[it]).toDouble() }; val m = d.average(); println("%-34s место %.3f разница %+.4f ±%.4f  %d с".format(t, y.average(), m, 1.96 * Math.sqrt(d.sumOf { (it - m) * (it - m) } / n / n), (System.currentTimeMillis() - t0) / 1000)); System.out.flush() }


fun ed(p: BrainParams, vararg c: Pair<Int, Float>) = BrainParams.of(p.toArray().also { x -> for ((i, v) in c) x[i] = v })
val TANKS = listOf("knight", "mega_knight", "giant", "boss_bandit").fold(0L) { m, id -> m or (1L shl S12.index.getValue(id)) }
fun pl9(p: BrainParams, i3: Int, i2: Int, bt: Float, nm: String = "", es: Float = 99f, cs: Float = 3f, fm: Long = Brain.PRO_MASK, fk: Float = Brain.PRO_K, ek: Float = 0f, h3: Boolean = false, bk: Float = 1f, bb: Float = 0f, tb: Float = 0f, bf: Int = 3, sl: Float = 99f, sk: Float = 1f): Pl { val set = { b: Brain -> b.fav = fm; b.favK = fk; b.keepBest = true; b.iron3 = i3; b.iron2 = i2; b.ease = es; b.endK = ek; b.hold3 = h3; b.bossK = bk; b.bossBuy = bb; b.tankBuy = tb; b.bossFrom = bf; b.stirLeft = sl; b.stirK = sk }
 return Pl(p, 1.1f, 0, nm, { val b = Brain(p); set(b); b::decide }, cash = cs, ahead = true, buyT = bt).also { it.set = set } }
/** Насколько настойчиво собирать четырёх танков с Босс-бандиткой. Треть соперников делает то же самое, как живые игроки. */
fun real(p: Pl) = p.also { it.tax = 2.6f; it.miss = .05f }
val HUM = { w: BrainParams -> { r: Rng, k: Int -> when (r.int(4)) { 0 -> Pl(w, r.range(1f, 1.3f), 0, cash = 3f); 1 -> oldPl(r.range(.95f, 1.4f), r.int(4)); 2 -> pl9(w, 1, 5, r.range(.95f, 1.5f), "", 18f, 3f, Brain.PRO_MASK, r.range(1.3f, 2.2f)); else -> builder(r, k) } } }
