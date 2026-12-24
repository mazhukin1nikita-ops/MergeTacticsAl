import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
/** Экзамен: катки и соперники, которых не было в обучении. Старая и новая версии играют одни и те же катки. */
class Builder(seed: Long) { val old = OldMind().also { it.team = METAS[Rng(seed).int(METAS.size)] }; val goal = METAS[Rng(seed).int(METAS.size)]
 fun decide(h: Hand): Turn { val b = goal.troops; val own = HashMap<String, Int>(); for (i in 0 until h.n) own.merge(S12.troops[h.id[i]].id, 1 shl (h.star[i] - 1), Int::plus)
  fun nm(i: Int) = S12.troops[h.id[i]].id
  val room = !h.battle && h.onField() < h.cap
  if (!h.battle && (room || h.left < 6f)) { val s = LineUp.next((0 until h.n).map { LineUnit(it, h.field[it], nm(it), h.star[it], Hand.COST[h.id[it]] * (1 shl (2 * (h.star[it] - 1))) * (if (nm(it) in b) 2 else 1), false) }, h.cap, 0); if (s != null) return if (s.victim == null) Turn(Turn.Kind.PUT, s.bench) else Turn(Turn.Kind.SWAP, s.bench, s.victim!!) }
  val cards = (0..2).filter { h.shop[it] >= 0 }.map { i -> val c = S12.troops[h.shop[i]]; SpinCard(i, c.id, c.cost, c.cost <= h.elixir, h.pair(h.shop[i]), c.id in b) }; val ar = cards.filter { it.arrow }.map { it.id }.toSet()
  fun un(i: Int) = SpinUnit(i, nm(i), Hand.COST[h.id[i]], h.star[i], nm(i) in b, h.star[i] == 1 && nm(i) in ar)
  val be = arrayOfNulls<SpinUnit>(5); var q = 0; for (i in 0 until h.n) if (!h.field[i]) be[q++] = un(i); val fl = if (h.battle) emptyList() else (0 until h.n).filter { h.field[it] }.map { un(it) }
  return when (val a = SpinPlanner.decide(cards, be.toList(), own, h.elixir, fl, h.battle || h.left < 4f)) { is SpinAction.Buy -> Turn(Turn.Kind.BUY, a.index); is SpinAction.Sell -> Turn(Turn.Kind.SELL, a.slot); is SpinAction.SellField -> Turn(Turn.Kind.SELL, a.cell); else -> Turn(Turn.Kind.WAIT) } } }
fun builder(r: Rng, k: Int): Pl { val sd = r.next(); return Pl(BrainParams(), r.range(.9f, 1.6f), r.int(4), "строитель", { val b = Builder(sd); b::decide }, 5f) }
fun load(f: String) = BrainParams.of(java.io.File(f).readText().split(",").map { it.toFloat() }.toFloatArray())
object Exam { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); val sd = a[1].toLong(); val p = load("tools/arena/brain_a.txt"); RMIN = 1f; RMAX = 2.2f; HALL += load("tools/arena/brain_b.txt").toArray()
 fun row(t: String, k: Int, rv: (Rng, Int) -> Pl) { println("— $t ($k каток на каждую версию)"); println("  %-16s %s".format("0.12.0", eval(oldPl(1.1f), sd, k, rv))); println("  %-16s %s".format("0.13.0", eval(lookPl(p, 1.1f, 5) { Lookahead(it) }, sd, k, rv))); System.out.flush() }
 row("случайные стратегии", n) { r, k -> rival(r, k) }; row("трое 0.12.0", n) { r, _ -> oldPl(r.range(.95f, 1.25f), r.int(4)) }; row("строители готовых сборок", n, ::builder)
 row("сильные: трое сестёр 0.13.0 без взгляда вперёд", n) { r, _ -> Pl(BrainParams.of(HALL.last()), r.range(1f, 1.3f), r.int(3) * 0) }
 WIDE = .3f; row("другой мир: сила войск сдвинута до 30 %", n) { r, k -> if (k == 1) builder(r, k) else if (k == 2) oldPl(1.1f) else rival(r, k) }; WIDE = 0f; println("каток ${GAMES.get()}") } }
