package com.mergetacticsai.duel

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Сеть GolemSmash: на входе 7024 числа о поле и список разрешённых ходов, на выходе логарифмы вероятностей. */
interface SmashNet { /** Семь чисел «ждать, карта 1–4, способность 1–2», потом 4 × 576 клеток. */ fun run(obs: IntArray, open: ByteArray): FloatArray }

/** Карта соперника, показанная на поле: номер карты, когда и где. */
class Shown(@JvmField val card: Int, @JvmField val at: Float, @JvmField val x: Float, @JvmField val y: Float, /** Когда долетит брошенное заклинание: до этого никто не знает, куда оно летит. */ @JvmField val land: Float = at)

/**
 * Играет моделью GolemSmash (автор willyy5, лицензия MIT, первое место в рейтинге TowerBench на декабрь 2026-го).
 * Она училась в другом симуляторе и ждёт поле в его виде: расстояния в тысячных клетки, время в тиках по 50 мс, своя сторона внизу и y растёт от себя.
 * Памяти между ходами у модели нет, поэтому каждый раз поле описывается заново.
 *
 * [text] — номера карт и войск из assets/live/smash_names.txt.
 */
class Smash(private val book: CardBook, private val net: SmashNet, text: String, private val seed: Long = 1) {
    companion object {
        const val OBS = 7024; const val HEAD = 224; const val ROW = 34; const val ROWS = 200; const val ACTS = 2307
        /** Сколько секунд проходит от решения до карты на поле в симуляторе, где модель училась. */
        const val DELAY = 1f
        /** В первые секунды карты ещё нельзя ставить. */ const val START = 3.95f
        /** Показывать ли модели, к какой башне идёт войско без противника: выключается только для сравнений. */ @JvmField var HEADING = true
        /** Не давать заклинаниям будить чужого короля. */ @JvmField var CALM = true
    }
    private val card = IntArray(book.cards.size) { -1 }; private val unit = IntArray(book.units.size) { -1 }; private val proj = IntArray(book.units.size) { -1 }; private val spell = IntArray(book.cards.size) { -1 }; private val buff = HashMap<String, Int>()
    init { for (l in text.lineSequence()) { val z = l.trim().split(' '); if (z.size < 3) continue; val v = z[2].toInt()
        when (z[0]) { "C" -> book.cardIx[z[1]]?.let { card[it] = v }; "U" -> book.unitIx[z[1]]?.let { unit[it] = v }; "P" -> book.unitIx[z[1]]?.let { proj[it] = v }; "S" -> book.cardIx[z[1]]?.let { spell[it] = v }; "B" -> buff[z[1]] = v } } }
    /** Знает ли модель карту. */
    fun knows(c: Int) = card[c] >= 0
    val obs = IntArray(OBS); val open = ByteArray(ACTS)
    /** Где войска были в прошлый раз: из этого модель узнаёт скорость. */
    private val was = HashMap<Int, FloatArray>(); private var wasAt = -1f; private val ids = HashMap<Int, Int>()
    private var rng = seed * 2862933555777941757L + 3037000493L
    private fun rnd(): Float { rng = rng xor (rng shl 13); rng = rng xor (rng ushr 7); rng = rng xor (rng shl 17); return ((rng ushr 40) and 0xFFFFFF) / 16777216f }
    fun reset() { was.clear(); ids.clear(); wasAt = -1f; own = null; face.fill(false) }
    /** Своя колода в неизменном порядке: в бою карты крутятся, а у модели этот список весь бой один и тот же. */
    private var own: IntArray? = null
    private fun order(k: IntArray): IntArray { val o = own ?: k.clone().also { own = it }; val gone = o.indices.filter { o[it] !in k }; if (gone.isNotEmpty()) { val add = k.filter { it !in o }; gone.zip(add).forEach { (i, c) -> o[i] = c } }; return o }

    /** Своя команда, которая ещё не сработала. */
    class Wait(val slot: Int, val card: Int, val x: Float, val y: Float, val left: Float)

    /** Через сколько тысячных секунды придёт следующая карта вместо сыгранной; −1 — неизвестно. */ @JvmField var draw = -1
    /**
     * Описывает поле глазами стороны [s]. [elixir] — свой эликсир, [foeElixir] — расчётный эликсир соперника, [shown] — его карты по порядку,
     * [waits] — свои карты в пути.
     */
    fun view(d: Duel, s: Int, elixir: Float, foeElixir: Float, shown: List<Shown>, waits: List<Wait> = emptyList()) {
        val o = obs; o.fill(0); val e = 1 - s
        fun fx(x: Float) = ((if (s == 0) x else Duel.W - x) * 1000f).toInt().coerceIn(0, 18000)
        fun fy(y: Float) = ((if (s == 0) Duel.H - y else y) * 1000f).toInt().coerceIn(0, 32000)
        val t = d.time; val tick = Math.round(t * 20f) + 1; o[0] = tick; o[2] = (elixir * 10000f).toInt(); o[3] = waits.sumOf { book.cards[it.card].cost } * 10000; o[4] = d.crowns[s]; o[5] = d.crowns[e]
        val dk = d.deck[s]
        for (i in 0..3) { val shut = s == 0 && d.shut shr i and 1 == 1; o[7 + i] = if (shut) -1 else card[dk[i]]; o[11 + i] = if (shut) 0 else book.cards[dk[i]].cost; o[15 + i] = if (waits.any { it.slot == i }) 1 else 0 }
        o[6] = if (draw >= 0) draw else if ((0..3).any { o[7 + it] < 0 }) 500 else 0; val same = order(dk); o[19] = card[dk[4]]; for (i in 0..7) { o[20 + i] = card[same[i]]; o[192 + i] = 11; o[200 + i] = -1 }
        val seen = shown.map { it.card }.distinct().take(8); for (i in 0..7) o[28 + i] = if (i < seen.size) card[seen[i]] else -1
        // Левая и правая — как их видит игрок: у стороны 1 поле повёрнуто.
        fun tower(at: Int, k: Int) { o[at] = d.hp[k].toInt().let { if (d.hp[k] > 0f) max(1, it) else 0 }; o[at + 1] = d.u(k).hp.toInt() }
        for (q in 0..1) { val w = if (q == 0) s else e; val at = 36 + q * 6; tower(at, w * 3 + 2); tower(at + 2, w * 3 + s); tower(at + 4, w * 3 + 1 - s) }
        o[50] = 5; o[51] = 20; o[52] = s; o[53] = min(4, waits.size); o[54] = tick / 5; o[61] = max(0, 80 - tick); o[55] = (t * 1000f).toInt()
        val over = t >= Duel.NORMAL; o[56] = if (over) 1 else 0; o[57] = o[56]; o[58] = ((if (over) Duel.TOTAL else Duel.NORMAL) * 1000f - t * 1000f).toInt().coerceAtLeast(0); o[59] = if (t < 120f) 28000 else if (t < 240f) 14000 else 9300; o[60] = o[56]
        for (i in 0..3) { val a = 65 + i * 4; val w = waits.getOrNull(i); if (w == null) o[a] = -1 else { o[a] = card[w.card]; o[a + 1] = fx(w.x); o[a + 2] = fy(w.y); o[a + 3] = (w.left * 20f).toInt() } }
        for (k in 0..1) { o[101 + k * 6] = -1; o[102 + k * 6] = -1; o[103 + k * 6] = 0; o[105 + k * 6] = -1 }
        o[114] = shown.size; o[115] = (foeElixir.coerceIn(0f, 10f) * 10000f).toInt()
        for (i in 0..7) { val a = 116 + i * 9; val p = shown.getOrNull(shown.size - 1 - i); if (p == null) { o[a] = -1; o[a + 1] = -1; continue }
            val c = book.cards[p.card]; o[a] = card[p.card]; o[a + 1] = card[p.card]; o[a + 3] = max(1, Math.round((t - p.at) * 20f)); val up = t < p.land; o[a + 4] = if (up) -1 else fx(p.x); o[a + 5] = if (up) -1 else fy(p.y); o[a + 6] = kind(c); o[a + 7] = if (up) 1 else 3; o[a + 8] = o[a + 3] - Math.round((p.land - p.at) * 20f) }
        for (i in 0..3) o[188 + i] = card[dk[4 + i]]
        rows(d, s, ::fx, ::fy); mask(d, s, elixir, waits)
    }

    /** Как карта ложится на поле: войско, область, снаряд от короля, снаряд с места, под землёй. */
    private fun kind(c: CardDef) = if (!c.spell) (if (c.anywhere) 5 else 1) else if (c.type == "log" || c.type == "deliv" || c.pull) 4 else if (c.proj > 0f) 3 else 2

    private fun id(u: Int) = ids.getOrPut(u) { ids.size }
    private fun rows(d: Duel, s: Int, fx: (Float) -> Int, fy: (Float) -> Int) {
        val o = obs; var n = 0; val step = if (wasAt < 0f) 0f else d.time - wasAt; val fresh = HashMap<Int, FloatArray>()
        for (i in 0 until d.n) { if (n >= ROWS || d.hp[i] <= 0f || unit[d.def[i]] < 0) continue
            val a = HEAD + n++ * ROW; val u = d.u(i); val tw = i < 6; val king = tw && i % 3 == 2; val x = fx(d.x[i]); val y = fy(d.y[i])
            o[a] = id(d.uid[i]); o[a + 1] = if (tw) 2 else 1; o[a + 2] = if (d.side[i] == s) 0 else 1; o[a + 3] = unit[d.def[i]]; o[a + 4] = x; o[a + 5] = y; o[a + 6] = max(1, d.hp[i].toInt()); o[a + 7] = u.hp.toInt(); o[a + 8] = d.shield[i].toInt(); if (d.side[i] != s && u.shield > 0f && d.shield[i] >= u.shield && d.hp[i] >= u.hp) { o[a + 6] = -1; o[a + 8] = -1 } // Пока щит чужого цел, полосы над ним нет.
            val dep = d.deploy[i] > 0f; o[a + 9] = if (dep) 4 else if (d.dashT[i] < 0f) 3 else if (d.busy[i]) 2 else if (u.building || u.speed <= 0f || tw) 0 else 1
            val awake = !king || d.awake[d.side[i]]; val low = u.hides && !d.busy[i] && !dep && d.stun[i] <= 0f; val faint = u.invis > 0f && d.quiet[i] >= u.invis; val run = u.charge > 0f && d.run[i] >= u.charge
            o[a + 10] = 1 or (if (low) 2 else 0) or (if (faint) 4 else 0) or (if (u.fly) 16 else 0) or (if (u.building) 32 else 0) or (if (king) 64 else 0) or (if (tw && awake) 256 else 0) or (if (d.stun[i] > 0f) 1536 else 0) or (if (run) 2048 else 0)
            o[a + 11] = 11
            // Скорость модель видит как сдвиг за одно решение, то есть за 0,25 с.
            val p = was[d.uid[i]]; if (p != null && step > .01f) { val k = .25f / step; o[a + 12] = ((x - p[0]) * k).toInt().coerceIn(-1500, 1500); o[a + 13] = ((y - p[1]) * k).toInt().coerceIn(-1500, 1500) }; fresh[d.uid[i]] = floatArrayOf(x.toFloat(), y.toFloat())
            var g = -1; if (d.target[i] >= 0) for (j in 0 until d.n) if (d.uid[j] == d.target[i] && d.hp[j] > 0f) { g = j; break }
            // Никого рядом — цель всё равно есть: башня на своей стороне поля, а если та упала — король. Без цели модель считает войско застывшим.
            if (king && g >= 0) face[d.side[i]] = fx(d.x[g]) > 9000
            if (g < 0 && !dep && HEADING) g = ahead(d, i, if (king) face[d.side[i]] else x > 9000, fx)
            if (g < 0) o[a + 14] = -1 else { o[a + 14] = id(d.uid[g]); o[a + 15] = fx(d.x[g]); o[a + 16] = fy(d.y[g]) }
            o[a + 17] = max(0f, d.deploy[i] * 1000f).toInt(); val cd = max(0f, d.cd[i])
            if (d.busy[i]) o[a + 18] = ((u.load + d.focus[i]) * 1000f).toInt(); o[a + 19] = (max(0f, cd - (u.hit - u.load)) * 1000f).toInt()
            val stop = d.stun[i] > 0f; val sp = if (stop) 0f else (if (d.slowT[i] > 0f) 1f - d.slowV[i] else 1f) * (if (d.rage[i] > 0f) 1.3f else 1f); o[a + 20] = (sp * 100f).toInt(); o[a + 21] = (sp * 100f).toInt()
            var b = 0; for (q in 0..2) o[a + 23 + q * 2] = -1
            fun add(k: String, left: Float) { if (left <= 0f || b > 2) return; o[a + 23 + b * 2] = buff[k] ?: return; o[a + 24 + b * 2] = (left * 1000f).toInt(); b++ }
            add(if (d.stun[i] > 1.5f) "freeze" else "stun", d.stun[i]); add(if (d.slowV[i] < .2f) "poison" else if (d.slowV[i] > .45f) "quake" else "slow", d.slowT[i]); add("rage", d.rage[i]); if (faint) add("hidden", 100f - min(1f, d.quiet[i] - u.invis)); o[a + 22] = b; o[a + 33] = -1
        }
        for (z in 0 until d.zn) { val c = book.cards[d.zc[z]]; val v = spell[c.id]; if (v < 0 || n >= ROWS) continue; blank(HEAD + n++ * ROW, 4, d.zs[z] == s, v, fx(d.zx[z]), fy(d.zy[z])).let { a -> o[a] = id(-1000 - d.zc[z]); o[a + 31] = (max(0f, c.life - d.zt[z]) * 1000f).toInt(); o[a + 32] = (c.r * 1000f).toInt() } }
        for (i in d.pn - 1 downTo 0) { if (n >= ROWS || d.pw[i] > 0f) continue; val v = if (d.pc[i] >= 0) spell[d.pc[i]] else if (d.pu[i] >= 0) proj[d.pu[i]] else -1; if (v < 0) continue; val mine = d.ps[i] == s
            val a = blank(HEAD + n++ * ROW, 3, mine, v, fx(d.px[i]), fy(d.py[i])); o[a] = 5000 + i; if (mine || d.pc[i] < 0) { o[a + 29] = fx(d.tx[i]); o[a + 30] = fy(d.ty[i]) } else { o[a + 29] = -1; o[a + 30] = -1 }
            if (d.pt[i] >= 0) for (j in 0 until d.n) if (d.uid[j] == d.pt[i]) { o[a + 14] = id(d.uid[j]); o[a + 15] = fx(d.x[j]); o[a + 16] = fy(d.y[j]); break } }
        o[48] = n; was.clear(); was.putAll(fresh); wasAt = d.time
    }
    /** Куда король смотрел в последний раз: вправо или влево. */
    private val face = BooleanArray(2)
    /** Башня, к которой войско идёт без противника рядом. */
    private fun ahead(d: Duel, i: Int, right: Boolean, fx: (Float) -> Int): Int {
        val e = (1 - d.side[i]) * 3; val a = if (fx(d.x[e]) > 9000 == right) e else e + 1; val b = if (a == e) e + 1 else e
        if (d.hp[a] <= 0f) return if (d.hp[e + 2] > 0f) e + 2 else -1
        if (i < 6 || d.hp[b] <= 0f) return a
        fun far(k: Int) = (d.x[k] - d.x[i]) * (d.x[k] - d.x[i]) + (d.y[k] - d.y[i]) * (d.y[k] - d.y[i])
        return if (far(b) < far(a) - .01f) b else a
    }
    private fun blank(a: Int, kind: Int, mine: Boolean, row: Int, x: Int, y: Int): Int { val o = obs; o[a + 1] = kind; o[a + 2] = if (mine) 0 else 1; o[a + 3] = row; o[a + 4] = x; o[a + 5] = y; o[a + 9] = -1; o[a + 10] = 1; o[a + 11] = 11; o[a + 14] = -1; o[a + 23] = -1; o[a + 25] = -1; o[a + 27] = -1; o[a + 33] = -1; return a }

    /** Клетка модели → точка нашего поля. */
    private fun px(s: Int, c: Int) = if (s == 0) c + .5f else 17.5f - c
    private fun py(s: Int, r: Int) = if (s == 0) 31.5f - r else r + .5f
    /** Свободные клетки поля глазами стороны, строка 31 — своя задняя; и клетки, где открыта своя сторона. */
    private val free = BooleanArray(576); private val open0 = BooleanArray(576)
    private fun block(cx: Float, cy: Float, n: Int) { val a = Math.round(cx - n / 2f); val b = Math.round(cy - n / 2f); for (r in b until b + n) for (c in a until a + n) if (r in 0..31 && c in 0..17) free[r * 18 + c] = false }
    /** Сколько клеток занимает здание: 2 × 2, 3 × 3, король 4 × 4. */
    private fun size(u: UnitDef) = (Math.round(u.rad * 1000f) + 499) / 500 + 1
    /**
     * Клетки, из которых модель выбирала, когда училась: только те, куда карта ляжет ровно, без сдвига. Наши правила ([Duel.canPlace]) разрешают больше,
     * но на лишних клетках модель ни разу не была, и её выбор там случаен. Для края поля, мостов и зданий правило своё.
     */
    private fun field(d: Duel, s: Int) {
        for (r in 0..31) for (c in 0..17) free[r * 18 + c] = when (r) { 0, 31 -> c in 6..11; 15, 16 -> c == 3 || c == 14; 14, 17 -> c in 1..16; else -> true }
        fun sx(x: Float) = if (s == 0) x else Duel.W - x
        fun sy(y: Float) = if (s == 0) y else Duel.H - y
        for (i in 0 until d.n) if (d.hp[i] > 0f && d.u(i).building) block(sx(d.x[i]), sy(d.y[i]), if (i < 6) (if (i % 3 == 2) 4 else 3) else size(d.u(i)))
        // Упала башня соперника — за рекой открывается её половина.
        val e = 1 - s; val left = d.hp[e * 3 + s] <= 0f; val right = d.hp[e * 3 + 1 - s] <= 0f
        for (r in 0..31) for (c in 0..17) open0[r * 18 + c] = r >= 17 || r in 11..16 && (if (c <= 8) left else right)
    }
    private fun fits(c: CardDef, s: Int, q: Int, r: Int): Boolean {
        val k = r * 18 + q; if (c.spell) return c.anywhere || open0[k]
        if (c.key == "royal_recruits") return q in 6..11 && free[k] && open0[k] && r != 28 && r != 29 && r !in 24..26
        if (c.kind != CardDef.Kind.BUILDING) return free[k] && (c.anywhere || open0[k])
        val n = size(book.units[c.squads[0].unit]); val a = if (n % 2 == 1) -(n / 2) else if (s == 0) 0 else -1
        for (y in r + a until r + a + n) for (x in q + a until q + a + n) if (y !in 0..31 || x !in 0..17 || !free[y * 18 + x] || !c.anywhere && !open0[y * 18 + x]) return false
        return true
    }
    private fun mask(d: Duel, s: Int, elixir: Float, waits: List<Wait>) {
        open.fill(0); open[0] = 1; if (d.time < START) return
        val free0 = elixir - waits.sumOf { book.cards[it.card].cost }; field(d, s)
        for (i in 0..3) { if (s == 0 && d.shut shr i and 1 == 1) continue; val c = book.cards[d.deck[s][i]]; if (card[c.id] < 0 || c.cost > free0 + 1e-3f || waits.any { it.slot == i }) continue
            val calm = CALM && c.spell && c.dmg > 0f && c.r > 0f && !d.awake[1 - s]
            for (r in 0..31) for (q in 0..17) if (fits(c, s, q, 31 - r) && !(calm && wakes(c.r, q + .5f, 31.5f - r))) open[1 + i * 576 + r * 18 + q] = 1 }
    }

    /** Заденет ли заклинание чужого короля: удар будит его пушку, и дальше она бьёт по нашим войскам до конца боя. */
    private fun wakes(r: Float, x: Float, y: Float): Boolean { val a = max(0f, abs(x - 9f) - 2f); val b = max(0f, abs(y - 3f) - 2f); return a * a + b * b < r * r }

    /** Можно ли сейчас вообще чем-нибудь сходить. */
    fun any(): Boolean { for (i in 1 until ACTS) if (open[i] != 0.toByte()) return true; return false }

    /**
     * Ход модели по описанию, сделанному в [view]; null — ждать. [play] — вероятность вообще сходить: по ней видно, насколько модель уверена.
     */
    var play = 0f; private set
    /** Насколько смело отходить от лучшего хода; у автора 0,25. */
    @JvmField var heat = .25f
    /** [steps] — сколько решений по 0,25 с прошло с прошлого вопроса: модель училась решать четыре раза в секунду, а телефон спрашивает реже. */
    fun decide(s: Int, steps: Float = 1f): Play? {
        last = null; if (!any()) { play = 0f; return null }
        val z = net.run(obs, open); last = z; play = 1f - exp(z[0]).coerceIn(0f, 1f); if (rnd() < (1f - play).toDouble().pow(steps.toDouble())) return null
        return choose(s, z)
    }
    private var last: FloatArray? = null
    /** Насколько модели по душе ход [p] стороны [s], в логарифмах: 0 — лучший её ход, −3 — в двадцать раз реже. Соседние клетки считаем вместе: сдвиг на клетку мало что меняет. */
    fun taste(s: Int, p: Play): Float { val z = last ?: return 0f; val x = if (s == 0) p.x else 18f - p.x; val y = if (s == 0) p.y else 32f - p.y; val c = x.toInt().coerceIn(0, 17); val r = 31 - y.toInt().coerceIn(0, 31); val at = 7 + p.slot * 576
        var top = -99f; for (i in 0 until 576) if (z[at + i] > top) top = z[at + i]; var here = -99f; for (b in -1..1) for (a in -1..1) if (c + a in 0..17 && r + b in 0..31) here = max(here, z[at + (r + b) * 18 + c + a] - (if (a == 0 && b == 0) 0f else .5f)); var card = -99f; for (i in 1..4) if (z[i] > card) card = z[i]; return (z[1 + p.slot] - card + here - top).coerceIn(-9f, 0f) }
    /** Лучшие ходы модели: до [n] клеток на карту. */
    fun ideas(s: Int, n: Int): List<Play> { val z = last ?: return emptyList(); val o = ArrayList<Play>(); for (i in 0..3) { if (z[1 + i] < z[0] - 9f) continue; val at = 7 + i * 576; val l = (0 until 576).filter { open[1 + i * 576 + it] != 0.toByte() }.sortedByDescending { z[at + it] }; for (k in l.take(n)) if (z[at + k] > -7f) o += Play(i, px(s, k % 18), py(s, k / 18)) }; return o }
    /** Куда модель сходила бы, если ждать нельзя. */
    fun forced(s: Int): Play? = last?.let { choose(s, it) }
    /** Лучший ход модели без карт, которые запрещены [ban]; null — ничего похожего на дело она не предлагает. */
    fun other(s: Int, ban: (Int) -> Boolean): Play? { val z = last ?: return null; val top = (0..3).maxOf { z[1 + it] }; return if ((0..3).none { !ban(it) && z[1 + it] > top - 3f }) null else choose(s, z, ban) }
    private fun choose(s: Int, z: FloatArray, ban: (Int) -> Boolean = { false }): Play? {
        val slot = pick(4, heat, { z[1 + it] }) { i -> !ban(i) && (0 until 576).any { open[1 + i * 576 + it] != 0.toByte() } }; if (slot < 0) return null
        val c = pick(576, heat, { z[7 + slot * 576 + it] }) { open[1 + slot * 576 + it] != 0.toByte() }; if (c < 0) return null
        return Play(slot, px(s, c % 18), py(s, c / 18)).also { it.v = play }
    }
    private inline fun pick(n: Int, heat: Float, v: (Int) -> Float, ok: (Int) -> Boolean): Int {
        var m = -1e30f; for (i in 0 until n) if (ok(i) && v(i) > m) m = v(i); if (m <= -1e29f) return -1
        val p = FloatArray(n); var sum = 0f; for (i in 0 until n) if (ok(i)) { p[i] = exp((v(i) - m) / heat); sum += p[i] }
        var r = rnd() * sum; for (i in 0 until n) if (p[i] > 0f) { r -= p[i]; if (r <= 0f) return i }; for (i in n - 1 downTo 0) if (p[i] > 0f) return i; return -1
    }
}
