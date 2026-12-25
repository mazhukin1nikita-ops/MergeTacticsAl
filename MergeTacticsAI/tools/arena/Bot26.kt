import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
/** Бот 0.26.0 целиком: свой стратег, свои числа и своя таблица силы. Продажу вдогонку за покупкой обе версии решают кодом новой. */
fun bot26(): Pl { val z = phone(BrainParams.of(old26.BrainParams().toArray()), two = BrainParams.of(old26.BrainParams.RICH.toArray())) { b -> b.favK = 2.2f; b.endK = 1.5f; b.bossBuy = 10f; b.tankBuy = 5f; b.bossFrom = 5; b.ironTank = 5 }
 return Pl(z.p, z.speed, z.form, "", { val b = old26.Brain(old26.BrainParams(), old26.BrainParams.RICH); b.fav = old26.Brain.PRO_MASK; b.favK = 2.2f; b.keepBest = true; b.iron3 = 1; b.iron2 = 5; b.ease = 18f; b.endK = 1.5f; b.bossK = 3f; b.bossBuy = 10f; b.tankBuy = 5f; b.bossFrom = 5; b.ironTank = 5; b.firstFav = .6f; { h: Hand -> b.decide(h).let { Turn(Turn.Kind.valueOf(it.kind.name), it.a, it.b) } } }, cash = z.cash, ahead = z.ahead, buyT = z.buyT).also { it.set = z.set; it.tax = z.tax; it.miss = z.miss; it.rw = 1; it.mk2 = 1; it.echo = 1 } }
