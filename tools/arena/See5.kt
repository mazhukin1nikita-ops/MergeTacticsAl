import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
object See5 { @JvmStatic fun main(a: Array<String>) { val c = IntArray(12); var b = 0.0; val bins = Array(5) { IntArray(2) }
 for ((i, z) in ALL2.withIndex()) { val (o, e, r) = z; val bt = Battle(5L + i); val ru = Rules(); val g = Rng(9L + i); var x = 0f; repeat(400) { x += bt.fight(o, e, ru.random(g)) }; x /= 400f; val ps = { t: Team -> Power.of(t.unit, t.star, t.size, (1 shl t.size) - 1, c) }
  bins[(x * 4.999f).toInt()][if (r == 0) 0 else 1]++
  if (i >= ALL2.size - 10) println("${if (r == 0) "победа" else "проигрыш"} симулятор %.0f%% сила %.1f против %.1f".format(x * 100, ps(o), ps(e))) }
 println("прогноз 0-20/…/80-100: победы/поражения " + bins.joinToString { "${it[0]}/${it[1]}" }) } }
