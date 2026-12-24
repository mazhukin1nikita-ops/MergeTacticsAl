import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
import java.util.stream.IntStream
fun plc(p: Pl, from: Long, n: Int, rv: (Rng, Int) -> Pl) = IntStream.range(0, n).parallel().map { i -> val r = Rng(from * 1000003 + i); play(from * 7919 + i, listOf(p) + (1..3).map { rv(r, it) })[0].place }.toArray()
fun cmp(t: String, x: IntArray, y: IntArray, t0: Long) { val n = x.size; val d = DoubleArray(n) { (y[it] - x[it]).toDouble() }; val m = d.average(); println("%-34s место %.3f разница %+.4f ±%.4f  %d с".format(t, y.average(), m, 1.96 * Math.sqrt(d.sumOf { (it - m) * (it - m) } / n / n), (System.currentTimeMillis() - t0) / 1000)); System.out.flush() }

