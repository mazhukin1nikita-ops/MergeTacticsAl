package com.mergetacticsai.live

import com.mergetacticsai.duel.Ai
import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.CardDef
import com.mergetacticsai.duel.Duel
import com.mergetacticsai.duel.Memory
import com.mergetacticsai.duel.Net
import com.mergetacticsai.duel.Shown
import com.mergetacticsai.duel.Smash
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Войско, за которым следим от кадра к кадру. */
class Track(@JvmField val id: Int, @JvmField val side: Int, @JvmField var x: Float, @JvmField var y: Float, @JvmField val born: Float) {
    @JvmField var vx = 0f; @JvmField var vy = 0f; @JvmField var last = born; @JvmField var hits = 1; @JvmField var top = 0f; @JvmField val name = FloatArray(110)
    /** Войско сети ([Names.UNITS]) и насколько мы в этом уверены. */
    @JvmField var unit = -1; @JvmField var sure = 0f; /** Уже учтено в эликсире соперника. */ @JvmField var paid = false
    /** Сколько кадров прошло с появления: вместе с [hits] говорит, насколько войско заметно. */
    @JvmField var frames = 1
    /** Насколько лучшее имя вообще обходит лучшее из разрешённых, и сколько весят голоса: если намного, колода соперника названа неверно. */
    @JvmField var odd = 0f; @JvmField var weight = 0f
    val firm get() = hits >= 2 || top >= .75f
}

/**
 * Склеивает кадры: одно войско — один след. Сеть на отдельном кадре пропускает примерно каждое четвёртое войско и путает имена,
 * а за несколько кадров подряд ошибки гасят друг друга.
 */
class Tracker(private val still: (Int) -> Boolean) {
    companion object { const val OPEN = .42f; const val KEEP = .22f }
    val list = ArrayList<Track>(); private var next = 1
    /** Недавно пропавшие. */
    val lost = ArrayList<Track>()
    /** Какие войска вообще могут быть у стороны; null — любые. */
    val allowed = arrayOfNulls<BooleanArray>(2)
    /** Кого за бой уже видели у каждой стороны: в колоде всего восемь карт, поэтому виденное вероятнее нового. */
    private val met = Array(2) { FloatArray(110) }
    private fun bonus(i: Int, s: Int) = if (met[s][i] <= 0f) 0f else min(2.5f, .8f * Math.log(1.0 + met[s][i]).toFloat())
    /** Имена стороны [s] набираем заново: прежние выбирали не из тех войск. */
    fun forget(s: Int) { for (t in list) if (t.side == s) { t.unit = best(t.name, s); t.odd = 0f; t.weight = 0f; t.paid = false }; met[s].fill(0f) }
    fun reset() { list.clear(); lost.clear(); met.forEach { it.fill(0f) } }

    fun update(spots: List<Spot>, t: Float) {
        class Pair3(val c: Float, val i: Int, val k: Int)
        val pairs = ArrayList<Pair3>()
        for ((i, s) in spots.withIndex()) for ((k, r) in list.withIndex()) { if (r.side != s.side) continue
            val dt = min(1f, t - r.last); val d = dist(s.x, s.y, r.x + r.vx * dt, r.y + r.vy * dt); if (d > 1.5f + 1.4f * dt) continue
            val b = best(s.name, s.side); pairs += Pair3(d + (if (r.unit >= 0 && b != r.unit) .7f else 0f), i, k) }
        for (q in list) q.frames++
        pairs.sortBy { it.c }; val us = BooleanArray(spots.size); val ur = BooleanArray(list.size)
        for (p in pairs) { if (us[p.i] || ur[p.k]) continue; us[p.i] = true; ur[p.k] = true; val s = spots[p.i]; val r = list[p.k]; val dt = max(.05f, t - r.last)
            val nx = r.x + r.vx * dt; val ny = r.y + r.vy * dt; val a = .65f; val x = nx + (s.x - nx) * a; val y = ny + (s.y - ny) * a
            val vx = ((x - r.x) / dt).coerceIn(-2.5f, 2.5f); val vy = ((y - r.y) / dt).coerceIn(-2.5f, 2.5f); r.vx += (vx - r.vx) * .35f; r.vy += (vy - r.vy) * .35f
            r.x = x; r.y = y; r.last = t; r.hits++; r.top = max(r.top, s.p); vote(r, s) }
        for ((i, s) in spots.withIndex()) if (!us[i] && s.p >= OPEN) { val r = Track(next++, s.side, s.x, s.y, t); r.top = s.p; vote(r, s); list += r }
        // Заметное войско пропало — значит, погибло; плохо заметному даём больше времени показаться снова.
        lost.removeAll { t - it.last > 6f }
        for (s in spots) { var top = -1e9f; for (i in 0 until 110) if (s.name[i] > top) top = s.name[i]
            var z = 0f; for (i in 0 until 110) z += Math.exp(((s.name[i] - top) * 2f).toDouble()).toFloat(); for (i in 0 until 110) { val d = s.name[i] - top; if (d > -3f) met[s.side][i] += Math.exp((d * 2f).toDouble()).toFloat() / z * s.p * .25f } }
        list.removeAll { r -> val dim = 1f - (r.hits + 1f) / (r.frames + 1f); val out = t - r.last > (if (!r.firm) .55f else if (r.unit >= 0 && still(r.unit)) .7f + 2.5f * dim else .4f + 2f * dim); if (out && r.firm) lost += r; out }
    }
    private fun vote(r: Track, s: Spot) { if (allowed[r.side] != null) { var a = -1e9f; var b = -1e9f; for (i in 0 until 110) { if (s.name[i] > a && Names.UNITS[i] !in Names.IGNORE) a = s.name[i]; if (ok(i, r.side) && s.name[i] > b) b = s.name[i] }; r.odd = r.odd * .9f + max(0f, a - b) * s.p; r.weight = r.weight * .9f + s.p }; for (i in 0 until 110) r.name[i] = r.name[i] * .9f + s.name[i] * s.p; r.unit = best(r.name, r.side)
        var o = -1e9f; for (i in 0 until 110) if (i != r.unit && ok(i, r.side) && r.name[i] > o) o = r.name[i]; r.sure = if (r.unit >= 0) r.name[r.unit] - o else 0f }
    private fun ok(i: Int, s: Int) = allowed[s]?.get(i) ?: true
    private fun best(n: FloatArray, s: Int): Int { var b = -1; for (i in 0 until 110) if (ok(i, s) && (b < 0 || n[i] + bonus(i, s) > n[b] + bonus(b, s))) b = i; return b }
    private fun dist(a: Float, b: Float, c: Float, d: Float) = sqrt((a - c) * (a - c) + (b - d) * (b - d))
}

/** Что прочитано с одного кадра. −1 — не видно. */
class Reading(val spots: List<Spot>, val clock: Float, val elixir: Int, val towers: IntArray, val bars: BooleanArray, /** Карты в руке и следующая: номера в [CardBook]. [NONE] — пустое место, [ODD] — карта, которой у нас нет. */ val hand: IntArray, val next: Int,
    /** На какие башни смотрели в этом кадре; null — на все. */ val looked: BooleanArray? = null,
    /** Насколько закрашена полоса здоровья башни; −1 или null — не видно. */ val fill: FloatArray? = null) {
    companion object { const val NONE = -1; const val ODD = -2 }
}

/** Ход бота: какую карту руки и в какую клетку. */
class Order(val slot: Int, val card: CardDef, val x: Float, val y: Float, val gain: Float)

/**
 * Играет настоящий бой: копит прочитанное с экрана, складывает из этого положение для [Duel] и спрашивает у [Ai], что делать.
 * Свою колоду узнаёт по ходу боя ([learn]). [foe] — колода соперника, если она известна: тогда войска узнаются лучше. Время везде в секундах боя.
 */
class Brain(private val book: CardBook, net: String?, deck: IntArray, private var foe: IntArray?, private val level: Ai.Level, seed: Long = 7,
            /** Если задана, ходы выбирает она, а не [Ai]. */ private val smash: Smash? = null) {
    private val units = Names.UNITS; private val sim = IntArray(110) { i -> Names.sim(units[i])?.let { book.unitIx[it] } ?: -1 }
    /** Узнанные карты своей колоды. */
    var mine: IntArray = deck; private set
    private val ai = Ai(book, seed = seed, net = net?.let { Net(it) }).also { it.pro = 3 }
    val tracks = Tracker({ sim[it] >= 0 && book.units[sim[it]].building })
    private val now = Duel(book); private val tmp = Duel(book)
    /** Здоровье башен: сейчас и полное. */
    val hp = FloatArray(6); private val full = FloatArray(6); private val gone = FloatArray(6); private val low = IntArray(6)
    /** Время боя по часам игры и своё, по часам телефона: по второму следим за войсками, оно не замирает, если часы не прочитались. */
    var time = 0f; private set
    var tick = 0f; private set
    var elixir = 5f; private set
    var rival = 5f; private set
    val memory = Memory(book)
    private var lastSeen = -1f; private var eInt = -1; private var eAt = 0f
    private class Cast(val card: CardDef, val x: Float, val y: Float, val at: Float)
    private val casts = ArrayList<Cast>(); private val lastPaid = FloatArray(book.cards.size) { -99f }
    val log = ArrayList<String>()
    companion object { /** Во столько логитов чужое имя должно обходить своё. */ var ALIEN = 2.8f }
    /** Очередь карт бота: что уже сыграно, появится нескоро. */
    private val queue = ArrayList<Int>()
    private var full10 = 0f; private val spell = foe?.map { book.cards[it] }?.filter { it.spell }?.map { it.cost }?.average()?.toFloat()?.takeIf { !it.isNaN() } ?: 3f

    init { hp.fill(1f); full.fill(0f); gone.fill(-1f); tracks.allowed[0] = allow(mine); tracks.allowed[1] = foe?.let { allow(it) } ?: any() }

    /** Уточняет свою колоду: чего в ней нет, то своим войском быть не может. */
    fun learn(cards: IntArray) { if (cards.toSet() == mine.toSet()) return; mine = cards; tracks.allowed[0] = allow(cards) }

    /** Какие войска может выставить колода, вместе с теми, кого они порождают. */
    private fun allow(d: IntArray): BooleanArray {
        val s = HashSet<Int>(); fun add(u: Int) { if (u >= 0 && s.add(u)) { add(book.units[u].spawn); add(book.units[u].death) } }
        for (c in d) { book.cards[c].squads.forEach { add(it.unit) }; add(book.cards[c].unit); if (book.cards[c].key == "goblin_drill") add(book.unitIx.getValue("Goblin_Stab")); if (book.cards[c].key == "goblin_giant") add(book.unitIx.getValue("SpearGoblin")) }
        fun plain(n: String) = when (n) { "Goblin", "BarrelGoblin" -> "Goblin_Stab"; "DeliveryRecruit" -> "Recruit"; "ThreeMusk" -> "Musketeer"; else -> n }
        val t = s.map { book.unitIx[plain(book.units[it].name)] ?: it }.toSet()
        return BooleanArray(110) { sim[it] in t && (Names.exact(units[it]) || units[it] == "hog") && units[it] !in Names.IGNORE }
    }
    /** Карта соперника, которая ставит это войско сама (а не порождает). */
    private fun cardOf(t: Track): CardDef? { val n = book.units[sim[t.unit]].name; val pool = foe?.map { book.cards[it] } ?: book.cards.toList()
        val c = pool.filter { k -> k.squads.any { book.units[it.unit].name == n } || (k.key == "goblin_barrel" && n == "Goblin_Stab") || (k.key == "royal_delivery" && n == "Recruit") || (k.key == "barb_barrel" && n == "Barbarian") || (k.key == "three_musketeers" && n == "Musketeer") }
        if (c.size < 2) return c.firstOrNull()
        // Одних и тех же гоблинов ставят разные карты: бочка падает у наших башен, банда приходит вместе с копейщиками.
        val deep = t.y > 19f; val pack = tracks.list.count { it.side == 1 && it.unit == t.unit && abs(it.born - t.born) < 1.2f }
        return c.minByOrNull { k -> val n0 = k.squads.sumOf { it.n }; (if (k.anywhere != deep) 6 else 0) + abs(n0 - pack) + (if (k.squads.size > 1) (if (tracks.list.any { o -> o.side == 1 && o.unit >= 0 && o.unit != t.unit && abs(o.born - t.born) < 1.5f && k.squads.any { q -> sim[o.unit] == q.unit } }) -2 else 2) else 0) + (if (tick - lastPaid[k.id] < 8f) 5 else 0) } }

    /** Русское имя войска для картинки «что видит бот». */
    fun title(u: Int): String { val n = sim[u]; if (n < 0) return units[u]; val c = book.cards.filter { k -> k.squads.any { it.unit == n } }.minByOrNull { it.squads.size * 10 + it.cost }; return c?.name ?: units[u].replace('_', ' ') }

    fun see(r: Reading, wall: Float) {
        val dt = if (lastSeen < 0f) 0f else (wall - lastSeen).coerceIn(0f, 3f); lastSeen = wall
        // Часы идут целыми секундами: между ними считаем сами.
        tick += dt; time += dt; if (r.clock >= 0f && (r.clock > time + .2f || r.clock < time - 1.2f)) time = r.clock
        val rate = 1f / now.rate(time)
        if (r.elixir >= 0) { if (r.elixir != eInt) { eInt = r.elixir; eAt = time }; elixir = min(10f, r.elixir + min(.9f, (time - eAt) * rate)) }
        rival = min(10f, rival + dt * rate)
        // Заклинания на поле не видны. Если по расчёту соперник давно сидит с полной шкалой, он, скорее всего, что-то кинул.
        if (rival > 9.7f) { full10 += dt; if (full10 > 1.5f) { full10 = 0f; rival -= spell } } else full10 = 0f
        for (i in 0 until 6) { val v0 = r.towers[i]; val part = r.fill?.get(i) ?: -1f
            // Число, которое спорит с полосой здоровья, прочитано неверно: из «2787» получается «27».
            val v = if (v0 > 0 && part >= 0f && full[i] > 0f && abs(v0 / full[i] - part) > .13f) -1 else v0
            if (v > 0 && hp[i] > 0f) {
                if (full[i] == 0f) { full[i] = v.toFloat(); val m = if (i % 3 == 2) -1 else i / 3 * 3 + 1 - i % 3; if (m >= 0 && full[m] > full[i]) full[i] = full[m]; if (i % 3 == 2) full[i] = max(full[i], 4824f * (full[i / 3 * 3].takeIf { it > 0f } ?: 3052f) / 3052f) }
                health(i, v); gone[i] = -1f; mute[i] = 0
            } else if (part >= .02f && hp[i] > 0f && full[i] > 0f) { gone[i] = -1f; low[i] = 0
                // Числа не видно, полосу видно: верим ей, когда она дважды подряд показала одно и то же.
                if (abs(part - hp[i]) > .035f && mute[i] > 0 && abs(part - bar[i]) < .03f) hp[i] = part; bar[i] = part; mute[i]++
            } else if (i % 3 != 2 && hp[i] > 0f && r.looked?.get(i) != false) { if (r.bars[i]) gone[i] = -1f else { if (gone[i] < 0f) gone[i] = time; if (time - gone[i] > 2.5f && full[i] > 0f) { hp[i] = 0f; log += "упала башня " + (if (i < 3) "бота" else "соперника") } } } }
        tracks.update(r.spots, tick); doubt(); charge()
    }

    /**
     * Новое число над башней. Надпись сыгранной карты закрывает часть цифр: из 3588 остаётся «35». Поэтому резкому падению верим не сразу,
     * а если цифр стало меньше на две и больше — только когда за три секунды число не вернулось. Ошиблись — поправляемся вверх.
     */
    private fun health(i: Int, v: Int) {
        val q = min(1f, v / full[i]); val was = (hp[i] * full[i]).toInt()
        if (q > hp[i] + .02f) { if (up[i] > 0 && abs(up[i] - v) < full[i] * .15f) { hp[i] = q; up[i] = 0 } else up[i] = v; low[i] = 0; return }
        up[i] = 0; if (q > hp[i]) return
        if (hp[i] - q <= .3f) { hp[i] = q; low[i] = 0; return }
        val cut = v.toString().length <= was.toString().length - 2
        if (low[i] == 0 || v > low[i] * 1.1f + 5) { low[i] = v; lowAt[i] = tick; return }
        if (!cut || tick - lowAt[i] >= 3f) { hp[i] = q; low[i] = 0 }
    }
    private val mute = IntArray(6); private val bar = FloatArray(6)
    private val up = IntArray(6); private val lowAt = FloatArray(6)

    /** Сколько разных войск соперника явно не из названной колоды. */
    private val alien = HashSet<Int>(); private val met = HashSet<Int>(); private var owed = 0f
    /** Колода соперника названа неверно? Тогда чужие войска получают чужие имена: Спарки становится Пушкой. Два таких случая — и колоду забываем. */
    private fun doubt() {
        if (foe == null) return
        for (t in tracks.list) if (t.side == 1 && t.firm && t.hits >= 3) { met += t.id; if (t.odd > ALIEN * t.weight) alien += t.id else alien -= t.id }
        if (alien.size >= 2 && alien.size * 3 >= met.size) { foe = null; tracks.allowed[1] = any(); tracks.forget(1)
            // Списанное под чужими именами возвращаем: сейчас те же войска посчитаются заново.
            rival = min(10f, rival + owed); owed = 0f; memory.seen.clear(); memory.order.clear(); shown.clear(); lastPaid.fill(-99f); log += "похоже, у соперника другая колода: дальше узнаю его карты сам" }
    }
    private fun any() = BooleanArray(110) { units[it] !in Names.IGNORE && sim[it] >= 0 }

    /** Карты соперника по порядку: какая, когда и где. */
    private val shown = ArrayList<Shown>()

    /** Соперник что-то выставил: списываем эликсир и запоминаем карту. */
    private fun charge() {
        for (t in tracks.list) { if (t.side != 1 || t.paid || !t.firm || t.unit < 0 || tick - t.born < .15f) continue
            val c = cardOf(t)
            // Скелеты ведьмы и гробницы, потерянный и найденный след — не новая карта.
            val born = tracks.list.any { o -> o !== t && o.side == 1 && o.firm && o.unit >= 0 && sim[o.unit] >= 0 && (book.units[sim[o.unit]].spawn == sim[t.unit]) && abs(o.x - t.x) + abs(o.y - t.y) < 5f }
            val again = tracks.lost.any { o -> o.side == 1 && o.paid && o.unit == t.unit && o.last < t.born + .1f && t.born - o.last < 5f && abs(o.x - t.x) + abs(o.y - t.y) < 1.5f + 1.5f * (t.born - o.last) } ||
                tracks.lost.any { o -> o.side == 1 && o.unit >= 0 && sim[o.unit] >= 0 && book.units[sim[o.unit]].death == sim[t.unit] && abs(o.x - t.x) + abs(o.y - t.y) < 4f }
            t.paid = true; if (c == null || !Names.exact(units[t.unit])) continue
            if (tick - lastPaid[c.id] < 4f || born || again || c.id in memory.order.takeLast(2)) continue
            if (foe == null && t.sure < 1.5f) { t.paid = false; continue }
            lastPaid[c.id] = tick; memory.played(c.id); shown += Shown(c.id, time - (tick - t.born), t.x, t.y); rival = max(0f, rival - c.cost); owed += c.cost; log += "соперник: ${c.name}, эликсира у него около ${"%.0f".format(java.util.Locale.US, rival)}"
            if (foe == null) { if (memory.seen.size == 8) tracks.allowed[1] = allow(memory.seen.toIntArray()) }
        }
    }

    /** Бот сыграл карту: в просчёте она появится через [lag] секунд, глаза её потом подтвердят. */
    fun played(o: Order, lag: Float = .3f) { casts += Cast(o.card, o.x, o.y, tick + lag); val c = o.card.id; queue.remove(c); queue += c; elixir = max(0f, elixir - o.card.cost) }

    /** Когда войско просчёта (по его номеру) в последний раз видели глазами. */
    private val seenAt = HashMap<Int, Float>()

    /**
     * Положение на поле. Просчёт боя идёт рядом с настоящим всё время: он помнит здоровье войск, летящие стрелы и цели, которых на экране не
     * прочитать. Глаза его поправляют: двигают войска, добавляют новых и убирают тех, кого на экране уже нет.
     */
    fun world(hand: IntArray, next: Int): Duel {
        val d = now; if (!begun) { begun = true; val z = IntArray(8) { it }; d.start(z, z, 1); d.time = time; done = tick }
        val known = memory.seen.take(8); val all = (foe?.toList() ?: known); val back = memory.order.takeLast(4)
        val pool = (all.filter { it !in back } + back + all).distinct().toMutableList(); var z = 0; while (pool.size < 8) { if (z !in pool) pool += z; z++ }
        deckOrder(hand, next).copyInto(d.deck[0]); d.shut = (0..3).fold(0) { a, i -> if (hand[i] < 0) a or (1 shl i) else a }; for (i in 0..7) d.deck[1][i] = pool[i]
        var k = ((tick - done) / Duel.DT + .5f).toInt().coerceIn(0, 30); d.time = time - k * Duel.DT
        while (k-- > 0) {
            val q = casts.iterator(); while (q.hasNext()) { val c = q.next(); if (done >= c.at) { val m = d.n; d.cast(0, c.card, c.x, c.y); for (i in m until d.n) seenAt[d.uid[i]] = done + 1.1f; q.remove() } }
            d.over = false; d.winner = -1; d.elixir[0] = 5f; d.elixir[1] = 5f; towers(d); d.step(); done += Duel.DT
        }
        d.time = time; done = tick; d.over = false; d.winner = -1; d.elixir[0] = elixir; d.elixir[1] = rival; towers(d)
        val used = BooleanArray(Duel.MAX); val n0 = d.n
        class M(val c: Float, val t: Track, val j: Int)
        val pairs = ArrayList<M>(); val hit = HashSet<Track>(); val firm = tracks.list.filter { it.firm && it.unit >= 0 && sim[it.unit] >= 0 }
        for (t in firm) { val g = tick - t.last; val x = t.x + t.vx * g; val y = t.y + t.vy * g
            for (j in 6 until n0) { if (d.side[j] != t.side) continue; val same = kind(d.def[j]) == kind(sim[t.unit]); val q = abs(d.x[j] - x) + abs(d.y[j] - y); if (q < (if (same) 4f else 1.4f)) pairs += M(q + (if (same) 0f else 3f), t, j) } }
        pairs.sortBy { it.c }
        for (m in pairs) { val t = m.t; val j = m.j; if (used[j] || t in hit) continue
            // Имя на экране ещё неуверенное, а просчёт знает, кто здесь был, — верим просчёту.
            if (kind(d.def[j]) != kind(sim[t.unit]) && t.sure > 2f && t.hits >= 3) continue
            used[j] = true; hit += t; if (t.last > tick - .05f || (seenAt[d.uid[j]] ?: 0f) < t.last) seenAt[d.uid[j]] = max(seenAt[d.uid[j]] ?: 0f, t.last)
            val g = tick - t.last; val x = t.x + t.vx * g; val y = t.y + t.vy * g; val a = if (d.u(j).building) .2f else if (d.deploy[j] > 0f) .3f else (.55f - g).coerceIn(.1f, .55f); val dx = x - d.x[j]; val dy = y - d.y[j]
            if (abs(dx) + abs(dy) > .5f) { d.x[j] = (d.x[j] + dx * a).coerceIn(.4f, 17.6f); d.y[j] = land(j.let { d.u(it).fly || d.u(it).jump }, d.x[j], (d.y[j] + dy * a).coerceIn(.4f, 31.6f)) } }
        d.hide(0) { gone(it) }; d.hide(1) { gone(it) }
        for (t in firm) { if (t in hit || tick - t.last > .06f) continue; val u = sim[t.unit]
            val i = d.seen(u, t.side, t.x, land(book.units[u].fly || book.units[u].jump, t.x, t.y), if (tick - t.born > 2f) .6f else 1f, max(0f, .6f - (tick - t.born))); if (i < 0) break; seenAt[d.uid[i]] = t.last }
        if (seenAt.size > 400) { val ids = (0 until d.n).map { d.uid[it] }.toSet(); seenAt.keys.retainAll(ids) }
        return d
    }
    private var begun = false; private var done = 0f
    /** Войско просчёта давно не подтверждали глазами. Порождённых и мелких глаза видят хуже, им даём больше времени. */
    private fun gone(id: Int): Boolean { val t = seenAt.getOrPut(id) { tick + .6f }; return tick - t > .8f }
    private fun land(free: Boolean, x: Float, y: Float) = if (free || y <= Duel.RIVER_TOP || y >= Duel.RIVER_BOT || abs(x - 3.5f) < 1.4f || abs(x - 14.5f) < 1.4f) y else if (y < 16f) Duel.RIVER_TOP - .05f else Duel.RIVER_BOT + .05f
    private val kinds = IntArray(book.units.size) { i -> val n = book.units[i].name; book.unitIx[when (n) { "Goblin", "BarrelGoblin" -> "Goblin_Stab"; "DeliveryRecruit" -> "Recruit"; "ThreeMusk" -> "Musketeer"; else -> n }] ?: i }
    private fun kind(u: Int) = kinds[u]
    private fun towers(d: Duel) {
        for (i in 0 until 6) { val f = book.units[if (i % 3 == 2) book.king else book.princess].hp; d.hp[i] = f * hp[i] }
        for (s in 0..1) { d.crowns[s] = (if (hp[(1 - s) * 3] <= 0f) 1 else 0) + (if (hp[(1 - s) * 3 + 1] <= 0f) 1 else 0); d.awake[s] = hp[s * 3 + 2] < .999f || hp[s * 3] <= 0f || hp[s * 3 + 1] <= 0f }
    }
    /** Порядок карт для симулятора: четыре места руки, следующая, потом недавно сыгранные — последними. Неизвестное заполняем чем угодно. */
    private fun deckOrder(hand: IntArray, next: Int): IntArray {
        val r = IntArray(8) { -1 }; for (i in 0..3) if (hand[i] >= 0) r[i] = hand[i]; if (next >= 0 && next !in r) r[4] = next
        val rest = ArrayDeque(mine.filter { it !in r }.sortedBy { queue.indexOf(it) }); var z = 0
        for (i in intArrayOf(4, 5, 6, 7, 0, 1, 2, 3)) if (r[i] < 0) { r[i] = rest.removeFirstOrNull() ?: run { while (z in r || z in rest) z++; z } }
        return r
    }

    /** Что делать сейчас. [lag] — сколько пройдёт от кадра до появления карты на поле. */
    fun decide(r: Reading, lag: Float = .5f): Order? {
        val hand = r.hand; if (hand.none { it >= 0 }) return null
        if (smash != null) return strong(smash, r)
        val d = tmp.copyFrom(world(hand, r.next)); for (c in casts) if (c.at > tick) d.cast(0, c.card, c.x, c.y); var k = (lag / Duel.DT).toInt(); while (k-- > 0 && !d.over) d.step(); if (d.over) return null
        d.elixir[0] = min(d.elixir[0], elixir)
        val seen = memory.hand(); val p = ai.decide(d, 0, level, if (seen.isEmpty()) null else seen) ?: return null
        if (hand[p.slot] < 0) return null
        val c = book.cards[hand[p.slot]]; if (c.cost > r.elixir.let { if (it < 0) elixir.toInt() else it }) return null
        return Order(p.slot, c, p.x, p.y, p.v)
    }

    /** Ход модели GolemSmash. Задержку она учитывает сама, поэтому поле даём как есть, а карты в пути — отдельно. */
    private fun strong(m: Smash, r: Reading): Order? {
        val d = world(r.hand, r.next); val e = if (r.elixir < 0) elixir else elixir.coerceIn(r.elixir.toFloat(), r.elixir + .99f)
        val waits = casts.filter { it.at > tick }.mapNotNull { c -> val i = r.hand.indexOf(c.card.id); if (i < 0) null else Smash.Wait(i, c.card.id, c.x, c.y, c.at - tick) }
        // Пока карта видна в руке, на экране её цена ещё не списана: модель вычтет её сама.
        m.view(d, 0, e, rival, shown, waits); val p = m.decide(0) ?: return null
        if (r.hand[p.slot] < 0) return null
        return Order(p.slot, book.cards[r.hand[p.slot]], p.x, p.y, p.v)
    }

}
