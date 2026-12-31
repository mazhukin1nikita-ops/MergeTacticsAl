package com.mergetacticsai.duel

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Ход: карта из слота [slot] в точку. slot = −1 — подождать. */
class Play(@JvmField val slot: Int, @JvmField val x: Float, @JvmField val y: Float, @JvmField var v: Float = 0f) { val wait get() = slot < 0; /** Ход хорош не сейчас, а через столько секунд: до тех пор ждём и карту бережём. */ @JvmField var after = 0f }

/** Чем измеряем позицию: всё в каплях эликсира. Числа подобраны самоигрой (tools/duel). */
class Weights(@JvmField val w: FloatArray = DEFAULT.clone()) {
    companion object { val DEFAULT = floatArrayOf(15.5f, 1f, 10.5f, 9f, .6f, 1f, .25f, 2.1f, .45f, .32f)
        val NAMES = listOf("башня", "изгиб", "корона", "король", "войска", "эликсир", "вперёд", "порог", "ответ", "сеть") }
}

/**
 * Соперник и тренер в одном лице. Перебирает карты руки и разумные точки, проигрывает каждую на [Duel] вперёд и сравнивает с ожиданием.
 * Для лучших ходов смотрит ещё и ответ соперника. Руку соперника не подглядывает: знает только те карты, которые тот уже показал.
 */
class Ai(private val book: CardBook, val weights: Weights = Weights(), seed: Long = 1, private val net: Net? = null) {
    private val a = Duel(book); private val b = Duel(book); private val c = Duel(book)
    private var rng = seed * 6364136223846793005L + 1442695040888963407L
    fun reseed(s: Long) { rng = s * 6364136223846793005L + 1442695040888963407L; if (rng == 0L) rng = 1L }
    fun rnd(): Float { rng = rng xor (rng shl 13); rng = rng xor (rng ushr 7); rng = rng xor (rng shl 17); return (rng ushr 40).toFloat() / (1 shl 24) }
    /** Сколько даёт к шансу победы одна капля перевеса. */
    val perDrop get() = net?.drop ?: .12f
    /** Сколько боёв вперёд проиграно за последнее решение. */
    @JvmField var sims = 0

    // ───────── Оценка ─────────

    private fun tower(h: Float, full: Float, w: FloatArray) = if (h <= 0f) 0f else w[0] * (h / full).pow(w[1]) + w[2]
    /** Перевес стороны [s] в каплях эликсира. */
    fun value(d: Duel, s: Int): Float {
        val w = weights.w; var v = 0f
        if (d.over) { if (d.winner == s) return 200f - d.time * .1f; if (d.winner >= 0) return -200f + d.time * .1f; return 0f }
        // Сеть и ручная оценка ошибаются по-разному, поэтому берём обе.
        val g0 = if (net != null) net.logit(d, s) / net.drop else 0f; if (net != null && w[9] >= 1f) return g0
        for (k in 0..1) { val g = if (k == s) 1f else -1f
            v += g * (tower(d.hp[k * 3], 3052f, w) + tower(d.hp[k * 3 + 1], 3052f, w) + w[3] * (d.hp[k * 3 + 2] / 4824f) + w[5] * d.elixir[k])
        }
        for (i in 6 until d.n) { val u = d.u(i); if (d.hp[i] <= 0f) continue
            val g = if (d.side[i] == s) 1f else -1f; val f = if (d.side[i] == 0) 1f - d.y[i] / Duel.H else d.y[i] / Duel.H
            val q = ((d.hp[i] + d.shield[i]) / (u.hp + u.shield)).coerceIn(0f, 1f)
            v += g * u.worth * w[4] * (if (u.building) .7f * q else (.35f + .65f * q) * (1f + w[6] * (f - .5f)))
        }
        for (i in 0 until d.zn) if (d.book.cards[d.zc[i]].type == "grave") v += (if (d.zs[i] == s) 1f else -1f) * 3f * (1f - d.zt[i] / 9f)
        return if (net != null) w[9] * g0 + (1f - w[9]) * v else v
    }

    /** Шанс стороны 0 выиграть из этого положения. */
    fun chance(d: Duel) = (1.0 / (1.0 + Math.exp((-value(d, 0) * perDrop).toDouble()))).toFloat()

    /** Доля оценки на полпути: на одном мгновении просчёт легко ошибается, а два взгляда сглаживают ошибку. 0 — как раньше. */ @JvmField var blend = 0f
    /** Проигрывает поле [a] до горизонта и оценивает. */
    private fun look(h: Float, s: Int): Float { if (blend <= 0f) { roll(a, h); return value(a, s) }; roll(a, h * .5f); val v = value(a, s); roll(a, h * .5f); return blend * v + (1f - blend) * value(a, s) }
    /** То же для хода, сделанного через [w] секунд: смотрим в те же мгновения. */
    private fun rest(h: Float, w: Float, s: Int): Float { if (blend <= 0f || w > h * .5f) { roll(a, h - w); return value(a, s) }; roll(a, h * .5f - w); val v = value(a, s); roll(a, h * .5f); return blend * v + (1f - blend) * value(a, s) }
    private fun roll(d: Duel, secs: Float) { var k = (secs / Duel.DT).toInt(); while (k-- > 0 && !d.over) d.step() }

    // ───────── Кандидаты ─────────

    private val cx = FloatArray(64); private val cy = FloatArray(64); private var cn = 0
    /** Знать ли точки, куда ставят карты сильные игроки (сняты с видео Mohamed Light, tools/pro): 1 — кладбище, 2 — здания. */
    @JvmField var pro = 0
    /** Точка в координатах «я внизу»; [s] = 1 — отразить. [exact] — не сдвигать в середину клетки: здания 2 × 2 стоят на стыке. */
    private fun pt(d: Duel, s: Int, card: CardDef, x0: Float, y0: Float, exact: Boolean = false) {
        if (cn >= 64) return
        val fx = if (exact) x0 else if (card.spell) x0.coerceIn(.5f, 17.5f) else (x0.coerceIn(.5f, 17.5f) - .5f).let { Math.round(it) + .5f }
        val fy = if (exact) y0 else if (card.spell) y0.coerceIn(.5f, 31.5f) else (y0.coerceIn(.5f, 31.5f) - .5f).let { Math.round(it) + .5f }
        val x = if (s == 0) fx else Duel.W - fx; val y = if (s == 0) fy else Duel.H - fy
        for (i in 0 until cn) if (abs(cx[i] - x) < .6f && abs(cy[i] - y) < .6f) return
        if (!d.canPlace(s, card, x, y)) return
        cx[cn] = x; cy[cn] = y; cn++
    }

    /** Чужая Бочка с гоблинами в полёте: куда упадёт (в координатах «я внизу») и через сколько секунд. */
    class Falling(@JvmField val x: Float, @JvmField val y: Float, @JvmField val left: Float)
    /** Отвечать ли на Бочку, пока она летит. */ @JvmField var early = true
    fun falling(d: Duel, s: Int): List<Falling> { if (!early) return emptyList(); var o: ArrayList<Falling>? = null
        for (i in 0 until d.pn) { val c = d.pc[i]; if (c < 0 || d.ps[i] == s || book.cards[c].type != "barrel" || d.pv[i] <= 0f) continue; val dx = d.tx[i] - d.px[i]; val dy = d.ty[i] - d.py[i]
            (o ?: ArrayList<Falling>(2).also { o = it }) += Falling(if (s == 0) d.tx[i] else Duel.W - d.tx[i], if (s == 0) d.ty[i] else Duel.H - d.ty[i], max(0f, d.pw[i]) + Math.sqrt((dx * dx + dy * dy).toDouble()).toFloat() / d.pv[i]) }
        return o ?: emptyList() }
    /** Куда бросить заклинание по гоблинам, которые вот-вот выпадут: Бревно катится вперёд, поэтому ставим его за башню. */
    private fun under(d: Duel, s: Int, card: CardDef, f: Falling) { if (card.dmg <= 0f || card.pull) return; if (card.type == "log") for (k in 1..3) pt(d, s, card, f.x, f.y + k) else if (card.type == "hit" || card.type == "deliv") pt(d, s, card, f.x, f.y) }

    /** Разумные точки для карты [card]. */
    private fun spots(d: Duel, s: Int, card: CardDef) {
        cn = 0
        fun mx(i: Int) = if (s == 0) d.x[i] else Duel.W - d.x[i]
        fun my(i: Int) = if (s == 0) d.y[i] else Duel.H - d.y[i]
        if (card.spell && card.type != "barrel" && card.type != "grave" && !card.rage) {
            for (f in falling(d, s)) under(d, s, card, f)
            for (i in 0 until d.n) if (d.side[i] != s && d.alive(i) && !(i >= 6 && d.u(i).worth < .3f && cn > 10)) {
                if (i < 6 && (i % 3 == 2 || card.type == "log" || card.type == "deliv" || card.pull)) continue
                val u = d.u(i); val lead = if (i < 6 || u.speed <= 0f || d.busy[i]) 0f else u.speed * (if (card.type == "log") 1.2f else if (card.proj > 0f) .1f + abs(my(i) - 29f) / card.proj else .3f)
                val yy = my(i) + lead
                if (card.type == "log") { pt(d, s, card, mx(i), max(17.5f, yy + 1.5f)); continue }
                if (card.pull) { pt(d, s, card, (mx(i) + 9f) / 2f, min(27.5f, yy + 2.5f)); pt(d, s, card, 9f, 25.5f); pt(d, s, card, mx(i), yy); continue }
                pt(d, s, card, mx(i), yy)
                if (i >= 6) { val e = Duel.H - 25.5f; val tx = if (mx(i) < 9f) 3.5f else 14.5f; if (abs(yy - e) + abs(mx(i) - tx) < card.r * 2f) pt(d, s, card, (mx(i) + tx) / 2f, (yy + e) / 2f) }
            }
            return
        }
        if (card.rage) { for (i in 6 until d.n) if (d.side[i] == s && d.u(i).worth > 1.5f) pt(d, s, card, mx(i), my(i) - 1.5f); return }
        val solo = card.squads.firstOrNull()?.let { book.units[it.unit] }
        if (pro != 0) { proSpots(d, s, card); if (cn > 0 && card.type == "grave") return }
        if (card.anywhere) {
            for (r in 0..1) { val tx = if (r == 0) 3.5f else 14.5f; val out = if (r == 0) -1f else 1f
                val t = d.princess(1 - s, if (s == 0) r == 1 else r == 0); if (!d.alive(t)) { pt(d, s, card, 9f, 5.5f); continue }
                if (card.type == "barrel") { pt(d, s, card, tx, 6.5f); pt(d, s, card, tx + out, 5.5f) }
                else if (card.type == "grave") { pt(d, s, card, tx + out, 5.5f); pt(d, s, card, tx, 7.5f) }
                else { pt(d, s, card, tx + out * 2f, 6.5f); pt(d, s, card, tx - out * 2f, 6.5f); pt(d, s, card, tx, 8.5f); pt(d, s, card, tx, 4.5f) } }
            if (card.spell) return
        }
        // Угрозы: чужие войска, которые уже у реки или у нас.
        var k = 0
        for (i in 6 until d.n) if (d.side[i] != s && d.alive(i) && my(i) > 9f && k < 5 && !(d.u(i).worth < .3f && k > 1)) { k++
            val x = mx(i); val y = my(i); val c0 = if (x < 9f) 1f else -1f
            if (card.kind == CardDef.Kind.BUILDING) continue
            pt(d, s, card, x, max(17.5f, y + 1f)); pt(d, s, card, x, max(18.5f, y + 4f)); pt(d, s, card, x + c0 * 3f, max(18.5f, y + 3f))
            if (solo != null && solo.ranged) { pt(d, s, card, x + c0 * 4f, max(20.5f, y + 6f)); pt(d, s, card, x, max(22.5f, y + 6.5f)) }
        }
        if (card.kind == CardDef.Kind.BUILDING) {
            if (solo != null && solo.range > 9f) { pt(d, s, card, 4.5f, 18.5f); pt(d, s, card, 13.5f, 18.5f); pt(d, s, card, 3.5f, 20.5f); pt(d, s, card, 14.5f, 20.5f) }
            for (x in SPOT) { pt(d, s, card, 9f + x, 20.5f); pt(d, s, card, 9f + x, 22.5f) }; pt(d, s, card, 5.5f, 21.5f); pt(d, s, card, 12.5f, 21.5f); pt(d, s, card, 8.5f, 24.5f)
            return
        }
        for (f in falling(d, s)) { val c0 = if (f.x < 9f) 1f else -1f; pt(d, s, card, f.x, f.y + 2f); pt(d, s, card, f.x, f.y - 2f); pt(d, s, card, f.x + c0 * 2f, f.y) }
        if (k > 0) { pt(d, s, card, 8.5f, 21.5f); pt(d, s, card, 9.5f, 21.5f) }
        // Атака: у моста, за своим танком, издалека.
        for (x in LANE) { pt(d, s, card, x, 17.5f); pt(d, s, card, x, 21.5f); if (card.cost >= 4 || solo?.ranged == true) pt(d, s, card, x, 28.5f) }
        var big = -1; for (i in 6 until d.n) if (d.side[i] == s && d.alive(i) && !d.u(i).building && d.u(i).worth >= 2f && (big < 0 || d.hp[i] > d.hp[big])) big = i
        if (big >= 0) { pt(d, s, card, mx(big), my(big) + 2.5f); pt(d, s, card, mx(big) + 1f, my(big) + 4.5f); pt(d, s, card, mx(big), my(big) - 1.5f) }
        if (card.cost >= 5) { pt(d, s, card, 8.5f, 31.5f); pt(d, s, card, 9.5f, 31.5f) }
    }
    /**
     * Излюбленные места: кладбище за углом башни, тесла и пушка по центру. Для кладбища других и не пробуем: колода с ним берёт в симуляторе 57 % вместо 28 %.
     * Бур и дешёвые карты за королём проверены и не взяты: побед не прибавили (tools/pro/Pro.kt).
     */
    private fun proSpots(d: Duel, s: Int, card: CardDef) {
        fun both(x: Float, y: Float) { pt(d, s, card, x, y, true); pt(d, s, card, Duel.W - x, y, true) }
        when {
            card.type == "grave" -> if (pro and 1 != 0) { both(1.5f, 5.5f); both(1.5f, 7.5f) }
            card.anywhere || card.spell -> {}
            card.kind == CardDef.Kind.BUILDING -> if (pro and 2 != 0) { val u = book.units[card.squads[0].unit]; if (u.dmg > 0f && u.range < 9f) { if (card.key == "tesla") { pt(d, s, card, 9f, 21f, true); pt(d, s, card, 9f, 22f, true) } else both(8.5f, 21.5f) } }
        }
    }
    private val SPOT = floatArrayOf(-.5f, .5f); private val LANE = floatArrayOf(3.5f, 14.5f); private val STEP = .2f

    // ───────── Решение ─────────

    /** Насколько глубоко думать. */
    class Level(val horizon: Float, val replies: Int, val top: Int, val noise: Float, val every: Float, /** Сколько точек пробовать для каждой карты. */ val wide: Int = 64)

    private val best = ArrayList<Play>()

    /** Все разумные ходы стороны [s] с оценкой, лучшие первыми. Оценка — прибавка к ожиданию, в каплях. [foe] — карты, которые соперник может сыграть сейчас. */
    fun plays(d: Duel, s: Int, lv: Level, foe: IntArray?, given: List<Play> = emptyList()): List<Play> {
        best.clear(); sims = 0
        a.copyFrom(d); sims++
        val base = look(lv.horizon, s); val w = weights.w
        for (slot in 0..3) { if (!d.affordable(s, slot)) continue
            val card = book.cards[d.deck[s][slot]]; spots(d, s, card); val m = min(cn, lv.wide); val xs = cx.copyOf(m); val ys = cy.copyOf(m)
            for (q in 0 until m) { a.copyFrom(d); if (!a.play(s, slot, xs[q], ys[q])) continue; sims++; best += Play(slot, xs[q], ys[q], look(lv.horizon, s) - base) }
        }
        // Бочка ещё летит: заклинание по гоблинам часто лучше бросить чуть позже. Такой ход тоже сравниваем — чтобы не потратить на неё раньше времени что попало.
        // Карта ложится не секунда в секунду, поэтому берём не лучшее мгновение, а середину окна: смотрим и чуть раньше, и чуть позже.
        val air = falling(d, s); if (air.isNotEmpty()) { val left = air.minOf { it.left }; val m0 = ((left + .7f) / STEP).toInt().coerceIn(1, 18)
            for (slot in 0..3) { val card = book.cards[d.deck[s][slot]]; if (!card.spell || card.anywhere && card.cost > 4 || s == 0 && d.shut shr slot and 1 == 1) continue; cn = 0; for (f in air) under(d, s, card, f); val m = cn; val xs = cx.copyOf(m); val ys = cy.copyOf(m)
                for (q in 0 until m) { val v = FloatArray(m0 + 1) { Float.NaN }
                    for (k in 0..m0) { if (card.cost > d.elixir[s] + k * STEP / 2.8f) continue; a.copyFrom(d); roll(a, k * STEP); if (!a.play(s, slot, xs[q], ys[q])) continue; sims++; v[k] = rest(lv.horizon, k * STEP, s) - base }
                    for (k in 0..m0) { if (v[k].isNaN()) continue; val b = if (k > 0 && !v[k - 1].isNaN()) v[k - 1] else v[k]; val c = if (k < m0 && !v[k + 1].isNaN()) v[k + 1] else v[k]; val g = (b + 2 * v[k] + c) / 4
                        if (k == 0) best.removeAll { it.slot == slot && it.after == 0f && abs(it.x - xs[q]) < .1f && abs(it.y - ys[q]) < .1f }; best += Play(slot, xs[q], ys[q], g).also { it.after = k * STEP } } } } }
        // Ход игрока оцениваем так же строго, как свои: он всегда попадает во второй круг.
        for (g in given) { a.copyFrom(d); if (a.play(s, g.slot, g.x, g.y)) { g.v = look(lv.horizon, s) - base; best += g } }
        best.sortByDescending { it.v }
        if (lv.replies > 0 && foe != null && foe.isNotEmpty() && best.isNotEmpty()) {
            // Ответ соперника: что он сделает через секунду. У ожидания тоже есть ответ, поэтому сравниваем одно с другим.
            val hold = reply(d, s, null, lv, foe)
            val k = min(lv.top, best.size)
            for (i in 0 until k) { val p = best[i]; val r = reply(d, s, p, lv, foe); p.v = (1f - w[8]) * p.v + w[8] * (r - hold) }
            val last = best[k - 1].v
            for (i in k until best.size) { val p = best[i]; if (p in given) { val q = reply(d, s, p, lv, foe); p.v = (1f - w[8]) * p.v + w[8] * (q - hold) } else p.v = min(p.v, last) - .5f }
            best.sortByDescending { it.v }
        }
        return best
    }

    /** Наша оценка после лучшего ответа соперника на ход [p]. */
    private fun reply(d: Duel, s: Int, p: Play?, lv: Level, foe: IntArray): Float {
        b.copyFrom(d); if (p != null) b.play(s, p.slot, p.x, p.y); roll(b, 1f)
        a.copyFrom(b); roll(a, lv.horizon); sims++
        var worst = value(a, s); var left = lv.replies
        for (ci in foe) { val card = book.cards[ci]; if (card.cost > b.elixir[1 - s] || left <= 0) continue
            spots(b, 1 - s, card); val m = min(cn, 3); val xs = cx.copyOf(m); val ys = cy.copyOf(m)
            for (q in 0 until m) { if (left-- <= 0) break; a.copyFrom(b); a.elixir[1 - s] -= card.cost; a.cast(1 - s, card, xs[q], ys[q]); roll(a, lv.horizon); sims++; val v = value(a, s); if (v < worst) worst = v }
        }
        return worst
    }

    /** Порог: при полной шкале ждать нельзя, при пустой — карта должна окупаться. */
    fun bar(d: Duel, s: Int) = weights.w[7] * (1f - ((d.elixir[s] - 6f) / 3.5f).coerceIn(0f, 1f) * 1.4f)

    fun decide(d: Duel, s: Int, lv: Level, foe: IntArray?): Play? {
        val l = plays(d, s, lv, foe); if (l.isEmpty()) return null
        if (lv.noise > 0f) for (p in l) p.v += (rnd() + rnd() - 1f) * lv.noise
        val p = l.maxByOrNull { it.v }!!
        return if (p.v > bar(d, s)) p else null
    }
}

/** Что известно о сопернике: какие карты показал и какие сейчас точно не в руке. То же самое видит и живой игрок. */
class Memory(private val book: CardBook) {
    val seen = ArrayList<Int>()
    /** Порядок розыгрыша: последние четыре карты точно ещё в очереди. */
    val order = ArrayList<Int>()
    fun played(card: Int) { if (card !in seen) seen += card; order += card }
    fun hand(): IntArray { val gone = order.takeLast(4); val known = seen.filter { it !in gone }; return known.toIntArray() }
}
