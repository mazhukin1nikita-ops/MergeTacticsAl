import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
import java.util.stream.IntStream
fun plc(p: Pl, from: Long, n: Int, rv: (Rng, Int) -> Pl) = IntStream.range(0, n).parallel().map { i -> val r = Rng(from * 1000003 + i); play(from * 7919 + i, listOf(p) + (1..3).map { rv(r, it) })[0].place }.toArray()
fun cmp(t: String, x: IntArray, y: IntArray, t0: Long) { val n = x.size; val d = DoubleArray(n) { (y[it] - x[it]).toDouble() }; val m = d.average(); println("%-34s место %.3f разница %+.4f ±%.4f  %d с".format(t, y.average(), m, 1.96 * Math.sqrt(d.sumOf { (it - m) * (it - m) } / n / n), (System.currentTimeMillis() - t0) / 1000)); System.out.flush() }


fun ed(p: BrainParams, vararg c: Pair<Int, Float>) = BrainParams.of(p.toArray().also { x -> for ((i, v) in c) x[i] = v })
fun pl9(p: BrainParams, i3: Int, i2: Int, bt: Float, nm: String = "", es: Float = 99f, cs: Float = 3f) = Pl(p, 1.1f, 0, nm, { val b = Brain(p); b.fav = Brain.PRO_MASK; b.favK = Brain.PRO_K; b.keepBest = true; b.iron3 = i3; b.iron2 = i2; b.ease = es; b::decide }, cash = cs, ahead = true, buyT = bt).also { it.kb = true; it.i3 = i3; it.i2 = i2; it.es = es }
