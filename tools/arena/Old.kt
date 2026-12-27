import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
/** Стратегия версии 0.12.0: круг в раундах 1–5 и начале 6-го, затем сборка состава. Решения принимает её же код (SpinPlanner, LineUp, MetaAdvisor). */
val METAS = MetaAdvisor.parse(java.io.File(System.getenv("META") ?: "tools/arena/meta_0120.json").readText())
val GOBL = setOf("goblins", "spear_goblin", "dart_goblin", "goblin_machine", "goblin_demolisher")
class OldMind { var team: MetaTeam? = null
 fun decide(h: Hand): Turn { val own = HashMap<String, Int>(); for (i in 0 until h.n) own.merge(S12.troops[h.id[i]].id, 1 shl (h.star[i] - 1), Int::plus); team = MetaAdvisor.pick(METAS, own, team) { true }; val b = team!!.troops; val rd = h.round
  val circle = h.merges < 45 && (rd <= 5 || rd == 6 && h.left > 20f); val tail = if (rd >= 4) 5.5f else 4.5f; val spin = h.battle || !circle || h.left > tail; val room = !h.battle && h.onField() < h.cap; val full = h.onBench() >= 5
  fun nm(i: Int) = S12.troops[h.id[i]].id
  fun sc(i: Int) = Hand.COST[h.id[i]] * (1 shl (2 * (h.star[i] - 1))) * (if (rd >= 4 && nm(i) in b) 2 else 1)
  if (!h.battle && (!spin || full || (!circle && (room || h.left < 6f)))) { val s = LineUp.next((0 until h.n).map { LineUnit(it, h.field[it], nm(it), if (h.stuck[it]) 4 else h.star[it], sc(it), nm(it) in GOBL) }, h.cap, if (rd <= 2) 2 else 0)
   if (s != null) { if (s.victim == null) return Turn(Turn.Kind.PUT, s.bench); if (!spin || !circle) return Turn(Turn.Kind.SWAP, s.bench, s.victim!!) } }
  val k = (0 until h.n).map { nm(it) }.filter { it in GOBL }.toSet()
  val cards = (0..2).filter { h.shop[it] >= 0 }.map { i -> val c = S12.troops[h.shop[i]]; SpinCard(i, c.id, c.cost, c.cost <= h.elixir, h.pair(h.shop[i]), c.id in b, if (c.id == "spear_goblin") 2 else if (rd <= 2 && c.id in GOBL && c.id !in k && k.size < 2) 1 else 0) }; val ar = cards.filter { it.arrow }.map { it.id }.toSet()
  fun un(i: Int) = SpinUnit(i, nm(i), Hand.COST[h.id[i]], h.star[i], nm(i) in b, h.star[i] == 1 && nm(i) in ar, h.stuck[i] || (rd <= 2 && nm(i) in GOBL && (h.star[i] == 1 || h.left < 8f) && k.size <= 2) || (rd >= 5 && h.star[i] >= 2 && nm(i) in b), !h.stuck[i] && (h.star[i] == 1 || h.left > 12f))
  val be = arrayOfNulls<SpinUnit>(5); var q = 0; for (i in 0 until h.n) if (!h.field[i]) be[q++] = un(i); val fl = if (h.battle) emptyList() else (0 until h.n).filter { h.field[it] }.map { un(it) }
  if (circle && !spin) return Turn(Turn.Kind.WAIT)
  val save = h.left < 8f || (h.hp <= 4 && h.left < 14f)
  val a = if (if (h.battle) rd <= 5 && h.merges < 45 else circle) SpinPlanner.cycle(cards, be.toList(), fl, h.elixir, room, save, rd >= 4) else SpinPlanner.decide(cards, be.toList(), own, h.elixir, fl, h.battle || h.left < 4f)
  return when (a) { is SpinAction.Buy -> Turn(Turn.Kind.BUY, a.index); is SpinAction.Sell -> Turn(Turn.Kind.SELL, a.slot); is SpinAction.SellField -> Turn(Turn.Kind.SELL, a.cell); else -> Turn(Turn.Kind.WAIT) } } }
fun oldPl(speed: Float = 1f, form: Int = 0) = Pl(BrainParams(), speed, form, "0.12.0", { val m = OldMind(); m::decide }, 5f)
object Old { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); for ((mn, mx) in listOf(1.2f to 3f, 1.6f to 4f, 3f to 7f)) { RMIN = mn; RMAX = mx; println("соперники $mn-$mx"); for (sp in listOf(1f, 1.15f)) println(" 0.12.0 x$sp    " + eval(oldPl(sp), 1, n)); for (f in 0..3) println(" новый форма $f " + eval(Pl(BrainParams(), 1f, f), 1, n)) } } }
