import com.mergetacticsai.map.*
import com.mergetacticsai.strategy.*
import java.util.concurrent.atomic.*
import java.util.stream.IntStream
val LENS = floatArrayOf(12f, 19f, 24f, 29f, 34f, 39f, 44f, 44f, 44f, 44f, 44f, 44f)
/** Игрок: стратегия, скорость рук (1 — бот на телефоне), расстановка: 0 — углы, 1 — центр. */
class Pl(val p: BrainParams, val speed: Float, val form: Int, val name: String = "", val mk: (() -> (Hand) -> Turn)? = null, val tail: Float = p.tail, val scout: Int = 0, val cash: Float = 0f, val ahead: Boolean = false, val buyT: Float = .93f) { var kb = false; var i3 = 99; var i2 = 99; var es = 99f; var tax = 0f; var miss = 0f; var cs = -1f }
class Seat(val pl: Pl, seed: Long) { var foe: Team? = null; var sb: Battle? = null; val ru2 = Rules()
 /** Что увидел бот за 9 секунд до боя: часть войск соперник ещё поменяет. */
 fun blur(t: Team, nz: Float = NOISE): Team { val o = t.copy(); for (i in 0 until o.size) { if (r.range(0f, 1f) < nz) { if (r.int(2) == 0) o.star[i] = maxOf(1, o.star[i] - 1) else o.unit[i] = Hand.POOL[r.int(Hand.POOL.size)] }; if (r.range(0f, 1f) < nz) { val to = r.int(20); if (to !in o.cell) o.cell[i] = to } }; return o }
 fun rch(a: Team, es: List<Team>, n: Int): Float { var x = 0f; for (i in 0 until n) x += sb!!.fight(a, es[i % es.size], ru2.random(r)); return x / n }
 fun few(t0: Team): Team { val e0 = foe ?: return t0; if (NOISE < 0f) return t0; if (t0.size == 0) return t0; if (sb == null) sb = Battle(r.next()); val e = if (RBST > 0f) { listOf(e0) + List(5) { blur(e0, RBST) } } else listOf(e0); var b = t0; var s = rch(b, e, 40); val s0 = s; repeat(60) { val t = b.copy(); val i = r.int(t.size); val to = r.int(20); if (to !in t.cell) { t.cell[i] = to; if ((0 until t.size).count { t.cell[it] != t0.cell[it] } <= MV) { val q = rch(t, e, 24); if (q > s + .05f) { val z = rch(t, e, 60); if (z > s + .03f) { b = t; s = z } } } } }; return if (s > s0 + .06f) b else t0 }
 fun ch(a: Team, e: Team, n: Int): Float { var x = 0f; repeat(n) { x += sb!!.fight(a, e, ru2.random(r)) }; return x / n }
 /** Расстановка и состав против соперника, каким его видели в прошлый раз. */
 /** Кого выставить против увиденного: меняем бойцов на скамеечных, если симулятор за это. */
 fun swaps(t0: Team): Team { val e0 = foe ?: return t0; if (t0.size == 0) return t0; if (sb == null) sb = Battle(r.next()); val e = listOf(e0) + List(5) { blur(e0, RBST) }; var b = t0; var s = rch(b, e, 60); val used = BooleanArray(h.n)
  repeat(3) { var bt: Team? = null; var bs = s; var bk = -1; for (k in 0 until h.n) if (!h.field[k] && !h.stuck[k] && !used[k]) for (i in 0 until b.size) { val a0 = Power.unit[h.id[k] * 4 + h.star[k] - 1]; val o = Power.unit[b.unit[i] * 4 + b.star[i] - 1]; if (a0 < o - SWD) continue; val t = b.copy(); t.unit[i] = h.id[k]; t.star[i] = h.star[k]; val q = rch(t, e, 24); if (q > bs + .06f) { val z = rch(t, e, 80); if (z > bs + .05f) { bt = t; bs = z; bk = k } } }; if (bt == null) return b; used[bk] = true; b = bt!!; s = bs }; return b }
 fun tuned(t0: Team): Team { if (pl.scout == 4) return few(t0); if (pl.scout == 5) return few(swaps(t0)); val e = foe ?: return t0; if (t0.size == 0) return t0; if (sb == null) sb = Battle(r.next()); var b = t0; var s = ch(b, e, 40); if (pl.scout and 1 == 1) repeat(60) { val t = b.copy(); val i = r.int(t.size); val to = r.int(20); if (to !in t.cell) { t.cell[i] = to; val q = ch(t, e, 24); if (q > s + .05f) { val z = ch(t, e, 60); if (z > s + .03f) { b = t; s = z } } } }
  if (pl.scout and 2 == 2) { for (k in 0 until h.n) if (!h.field[k] && h.star[k] >= 2) for (i in 0 until b.size) { val t = b.copy(); if (Power.unit[h.id[k] * 4 + h.star[k] - 1] < Power.unit[t.unit[i] * 4 + t.star[i] - 1] - 1f) continue; t.unit[i] = h.id[k]; t.star[i] = h.star[k]; val q = ch(t, e, 24); if (q > s + .1f) { val z = ch(t, e, 60); if (z > s + .06f) { b = t; s = z } } } }; return b } val h = Hand(); val b = Brain(pl.p).also { it.keepBest = pl.kb; it.iron3 = pl.i3; it.iron2 = pl.i2; it.ease = pl.es; if (pl.i3 < 99 || pl.kb) { it.fav = Brain.PRO_MASK; it.favK = Brain.PRO_K } }; val dec: (Hand) -> Turn = pl.mk?.invoke() ?: b::decide; val r = Rng(seed); var place = 0; val mr = IntArray(13); val st = IntArray(13); val un = IntArray(13); var left = 0; var rounds = 0; var wins = 0; var fights = 0
 var again = false
 fun act(): Boolean { val m = dec(h); val s = pl.speed; var ag = false
  when (m.kind) { Turn.Kind.BUY -> { if (!h.canBuy(m.a)) return false; if (pl.miss > 0f && r.range(0f, 1f) < pl.miss) { h.left -= .6f; return true }; h.buy(m.a, r); h.left -= pl.buyT * s; if (pl.ahead) { fresh = false; again = false; if (h.battle || h.left > b.p.tail + pl.cash) { val k = if (h.elixir >= RG) b.ahead(h) else if (h.battle) -1 else if (h.elixir <= 2) b.cash(h) else -1; if (k >= 0) { val e0 = h.elixir; h.sell(k); h.left -= AH * s; again = true; if (DBL > 0f && e0 <= 2 && !h.battle && r.range(0f, 1f) < DBL) { val e1 = h.elixir; h.elixir = e0; val k2 = b.cash(h); h.elixir = e1; if (k2 >= 0) { h.sell(k2); h.left -= .25f * s } } } }; return true }; fresh = true; again = false; if (pl.cash > 0f && !h.battle && h.elixir <= 2 && h.left > b.p.tail + pl.cash) { val k = b.cash(h); if (k >= 0) { h.sell(k); h.left -= .15f * s } }; return true }
   Turn.Kind.SELL -> { h.sell(m.a); h.left -= (if (again) .25f else if (fresh) FS else .65f) * s; fresh = false; ag = true }
   Turn.Kind.PUT -> { h.field[m.a] = true; h.left -= (if (fresh) PF else .6f) * s; fresh = false }
   Turn.Kind.SWAP -> { h.field[m.a] = true; h.field[m.b] = false; h.elixir += Hand.refund(h.id[m.b], h.star[m.b]); h.remove(m.b); h.left -= 1.0f * s }
   else -> return false }; again = ag; return true }
 var fresh = false
 fun turn() { var g = 0; while (h.left > 0f && g++ < 200) { if (!act()) { h.left -= .5f; if (h.left > pl.tail) h.left = pl.tail } }; mr[h.round] = h.merges; var c = 0; var q = 0; for (i in 0 until h.n) if (h.field[i]) { c++; q += h.star[i] }; st[h.round] = q; un[h.round] = c; left += h.elixir; rounds++ }
 fun fight() { h.battle = true; h.left = 17f; var g = 0; while (h.left > 0f && g++ < 60) if (!act()) break; h.battle = false }
 fun team(): Team { val ix = (0 until h.n).filter { h.field[it] }.sortedByDescending { Power.unit[h.id[it] * 4 + h.star[it] - 1] }; val used = BooleanArray(20); val cells = IntArray(ix.size); val cm = FORMS[pl.form]; val cr = FORMR[pl.form]
  ix.forEachIndexed { q, i -> val rg = S12.troops[h.id[i]].range > 1; val rows = if (rg) RB else RF; var c = -1; l@ for (a in rows) for (z in if (rg) cr else cm) if (!used[a * 5 + z]) { c = a * 5 + z; break@l }; used[c] = true; cells[q] = c }
  val t = Team(IntArray(ix.size) { h.id[ix[it]] }, IntArray(ix.size) { h.star[ix[it]] }, cells); LOG?.let { if (h.round in 2..8) synchronized(it) { it.add(t) } }; return t } }
var LOG: ArrayList<Team>? = null
val CO = intArrayOf(0, 4, 1, 3, 2); val CE = intArrayOf(2, 1, 3, 0, 4); val LE = intArrayOf(0, 1, 2, 3, 4); val MI = intArrayOf(1, 3, 2, 0, 4)
/** Порядок колонок для ближнего боя и для стрелков. */
val FORMS = arrayOf(CO, CE, MI, LE, CE, MI, CO, LE, CE); val FORMR = arrayOf(CO, CE, MI, LE, CO, CO, CE, CO, LE); val RB = intArrayOf(3, 2, 1, 0); val RF = intArrayOf(0, 1, 2, 3)
/** Сколько времени отнимает продажа, пока вылетают карточки. */
/** Копий войска в общем магазине; 0 — без ограничения, как считали до 0.18.0. */
var COPIES = 10
/** Ошибка 0.15–0.19: цифра эликсира отстаёт, и бот продаёт второе войско подряд. */
var DBL = 0f; var AH = .15f; var RG = 6; var MODX: Mod? = null
val MODS = arrayOf(Mod.NONE, Mod.SMART_TRADE, Mod.FIRST_FREE, Mod.MYSTERY_SHOP, Mod.TRAIT_GIFT, Mod.MONSTER_DRINK, Mod.LAST_STAND, Mod.FIRST_CHOICE)
var FS = .65f; var RICH = 0; var SWD = 1.5f; var EXACT = false; var PEEK = 0f; var RBST = 0f; var MV = 99; var NOISE = 0f; var PF = .6f
val FIGHTS = AtomicLong(); val GAMES = AtomicLong()
/** Одна катка. seats[0] — испытуемый. Одинаковое seed — те же соперники, пары и правила боя. */
fun play(seed: Long, pls: List<Pl>): List<Seat> { val g = Rng(seed * 77 + 5); val bt = Battle(seed); val ru = Rules(); val gen = Rng(seed + 9)
 val s = pls.mapIndexed { i, p -> Seat(p, seed * 13 + i * 7919) }; val md = MODX ?: MODS[Rng(seed * 31 + 3).int(MODS.size)]; val cp = if (COPIES < 0) 8 + Rng(seed * 17 + 11).int(6) else COPIES; val pool = if (cp > 0) IntArray(S12.troops.size) { cp } else null; for (q in s) { q.h.pool = pool; q.h.mod = md; q.h.roll(q.r); q.h.add(Hand.POOL[g.int(Hand.POOL.size)].let { u -> if (Hand.COST[u] > 2) Hand.POOL.filter { Hand.COST[it] == 2 }[u % 6] else u }, 1, true) }
 val rich = if (RICH < 0) ((seed * 2654435761L ushr 7) % 8).toInt().let { if (it < 0) it + 8 else it } else RICH; val seen = HashMap<Pair<Seat, Seat>, Team>()
 val rul = List(12) { Rules().random(gen).also { it.potion = md == Mod.MONSTER_DRINK; it.lastHero = md == Mod.LAST_STAND } }; if (WIDE > 0f) { val kh = FloatArray(S12.troops.size) { gen.range(1 - WIDE, 1 + WIDE) }; val kd = FloatArray(S12.troops.size) { gen.range(1 - WIDE, 1 + WIDE) }; for (q in rul) for (i in kh.indices) { q.hp[i] *= kh[i]; q.dmg[i] *= kd[i] } }
 for (rd in 1..12) { val al = s.filter { it.h.hp > 0 }; if (al.size < 2) break
  val o = al.toMutableList(); for (i in o.indices.reversed()) { val j = g.int(i + 1); val x = o[i]; o[i] = o[j]; o[j] = x }
  for (p in al) { p.h.startRound(rd, LENS[rd - 1] - p.pl.tax); if (rd > 1) p.h.elixir += 1 + rich; if (p.pl.scout >= 4 && rd > 1) p.h.left -= PEEK; p.turn() }
  for (i in o.indices) { val v = if (i % 2 == 0) (if (i + 1 < o.size) o[i + 1] else o[0]) else o[i - 1]; o[i].foe = if (EXACT || o[i].pl.scout >= 4) o[i].blur(v.team()) else seen[o[i] to v] }; val tm = al.associateWith { if (it.pl.scout > 0) it.tuned(it.team()) else it.team() }; val lost = HashMap<Seat, Int>()
  fun duel(a: Seat, b: Seat, both: Boolean) { val x = bt.fight(tm[a]!!, tm[b]!!, rul[rd - 1]); FIGHTS.incrementAndGet(); seen[a to b] = tm[b]!!; seen[b to a] = tm[a]!!; a.fights++; if (both) b.fights++; if (x < .5f) { lost[a] = 1 + bt.survivors(1); if (both) b.wins++ } else if (x > .5f) { a.wins++; if (both) lost[b] = 1 + bt.survivors(0) } }
  for (i in 0 until o.size - 1 step 2) duel(o[i], o[i + 1], true); if (o.size % 2 == 1) duel(o.last(), o[0], false)
  val before = al.size; for ((p, d) in lost) p.h.hp -= d; val dead = al.filter { it.h.hp <= 0 }.sortedBy { it.h.hp }; dead.forEachIndexed { i, p -> p.place = before - i; pool?.let { for (k in 0 until p.h.n) it[p.h.id[k]] += 1 shl (p.h.star[k] - 1) } }
  for (p in al) if (p.h.hp > 0) p.fight() }
 s.filter { it.h.hp > 0 }.sortedByDescending { it.h.hp }.forEachIndexed { i, p -> p.place = i + 1 }; GAMES.incrementAndGet(); return s }
class Stat { var n = 0; var sum = 0.0; var sq = 0.0; val pl = IntArray(5); var w = 0; var f = 0; val st = DoubleArray(13); val un = DoubleArray(13); val mr = DoubleArray(13); val cn = IntArray(13); var left = 0; var rd = 0
 fun add(s: Seat) { n++; sum += s.place; sq += s.place * s.place; pl[s.place]++; w += s.wins; f += s.fights; left += s.left; rd += s.rounds; for (r in 1..12) if (s.un[r] > 0) { cn[r]++; st[r] += s.st[r].toDouble(); un[r] += s.un[r].toDouble(); mr[r] += s.mr[r].toDouble() } }
 val avg get() = sum / n; val se get() = Math.sqrt((sq / n - avg * avg) / n)
 override fun toString() = "место %.3f ±%.3f | 1-е %.1f%% топ2 %.1f%% топ3 %.1f%% | боёв выиграно %.1f%% | остаток эл. %.1f | слияний р3/5/7 %.0f/%.0f/%.0f | звёзд ".format(avg, 1.96 * se, 100.0 * pl[1] / n, 100.0 * (pl[1] + pl[2]) / n, 100.0 * (n - pl[4]) / n, 100.0 * w / f, left.toDouble() / rd, mr[3] / cn[3].coerceAtLeast(1), mr[5] / cn[5].coerceAtLeast(1), mr[7] / cn[7].coerceAtLeast(1)) + (1..7).joinToString("/") { "%.1f".format(st[it] / cn[it].coerceAtLeast(1)) } }
/** Соперники: случайная стратегия и скорость. Подобраны так, чтобы звёзд на поле было столько же, сколько у живых на записях. */
fun rival(r: Rng, k: Int): Pl { val x = FloatArray(16); val greedy = r.range(.1f, 1.2f); for (i in 0..7) x[i] = greedy * r.range(.6f, 1.3f); x[8] = r.range(3f, 8f); x[9] = r.range(3f, 12f); x[10] = r.range(.4f, 1f); x[11] = r.range(.05f, .6f); x[12] = r.range(0f, 1f); x[13] = r.range(.2f, 1.2f); x[14] = r.range(.1f, 1.2f); x[15] = r.range(0f, .6f); return Pl(BrainParams.of(x), r.range(RMIN, RMAX), 1 + r.int(3), "соперник") }
/** Насколько мир отличается от того, на котором учились: здоровье и урон каждого войска сдвинуты на всю катку. */
var WIDE = 0f
var RMIN = 1.6f; var RMAX = 4f
fun eval(me: Pl, from: Long, n: Int, rv: (Rng, Int) -> Pl = ::rival, opp: Stat? = null): Stat { val a = IntStream.range(0, n).parallel().mapToObj { i -> val r = Rng(from * 1000003 + i); play(from * 7919 + i, listOf(me) + (1..3).map { rv(r, it) }) }.toList(); val s = Stat(); for (x in a) { s.add(x[0]); opp?.let { o -> for (q in 1..3) o.add(x[q]) } }; return s }
object Arena { @JvmStatic fun main(a: Array<String>) { val n = a[0].toInt(); for ((mn, mx) in listOf(1.6f to 4f, 2f to 5f, 3f to 7f)) { RMIN = mn; RMAX = mx; val o = Stat(); val t = System.currentTimeMillis(); println(eval(Pl(BrainParams(), 1f, 0), 1, n, opp = o)); println("  соперники $mn-$mx: $o  ${(System.currentTimeMillis() - t)} мс") } } }
