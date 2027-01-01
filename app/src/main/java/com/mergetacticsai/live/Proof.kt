package com.mergetacticsai.live

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Значок уровня над войском: угол квадратика 9 × 9 на виде поля. [side] 1 — красный, чужой; 0 — синий, свой. */
class Badge(@JvmField val side: Int, @JvmField val x: Int, @JvmField val y: Int, @JvmField val q: Int) {
    /** Доля здоровья по полосе справа от значка; −1 — полосы нет. */ @JvmField var hp = -1f
}

/**
 * Проверяет, что отметка сети — настоящее войско, а не рисунок арены. Сеть училась на обычных аренах и на праздничных принимает
 * подарки, облик башен и обломки за войска, а своих иногда за чужих. Две приметы от арены не зависят:
 * 1. Над каждым чужим войском всегда висит красный значок с уровнем. Над своим он синий и появляется после первого урона.
 * 2. Там, где стоит войско, картинка отличается от пустой арены. Как выглядит пустая арена, запоминаем по ходу боя.
 */
class Proof {
    companion object {
        const val W = Geo.VW; const val H = Geo.VH; const val N = 9
        /** Уменьшенный вчетверо вид поля, по нему сравниваем с пустой ареной. */
        const val SW = W / 4; const val SH = H / 4
        private const val DIFF = 30
        /** Столько секунд место должно не меняться, чтобы стать частью арены. Под значком дольше: столько не живёт ни одна постройка боя. */
        const val HOLD = 20f; const val LONG = 100f; private const val RUIN = 3f
        /** На сколько точек ноги мелкого войска ниже верха его значка. */ private const val LOW = 21.4f
        private const val SX = 15; private const val SY = 14; private const val ALIKE = .57f
        fun px(tx: Float) = Geo.GX + tx * Geo.GW
        fun py(ty: Float) = Geo.GY - Geo.VTOP + ty * Geo.GH
    }
    private val cur = IntArray(SW * SH * 3); private val back = FloatArray(SW * SH * 3); private val cand = IntArray(SW * SH * 3); private val since = FloatArray(SW * SH)
    /** Известно ли, как здесь выглядит пустая арена. */
    private val known = BooleanArray(SW * SH); private var ready = false
    private val busy = BooleanArray(SW * SH)
    /** Какая доля поля отличается от пустой арены: когда игра красит полполя красным, верить сравнению нельзя. */
    var shade = 0f; private set
    var badges: List<Badge> = emptyList(); private set
    /** Сколько отметок убрано как рисунок арены. */
    var dropped = 0; private set
    fun reset() { ready = false; dropped = 0; badges = emptyList(); yard = null }
    /** Красные значки без полосы, над которыми сеть никого не нашла: где под ними ноги, в клетках. */ val spare = ArrayList<FloatArray>()
    /** Значки обеих сторон, под которыми сеть никого не нашла, по всему полю: где ноги, здоровье, чей. */ val lone = ArrayList<FloatArray>()
    /** Все красные значки, которым не досталось войска, и с полосой здоровья тоже: где ноги, в клетках, и сколько здоровья (1 — целое). */ val orphans = ArrayList<FloatArray>()
    /** Середина фиолетового круга на нашей половине, в клетках: соперник бросил Кладбище. null — круга нет. */
    var yard: FloatArray? = null; private set
    private val tinted = BooleanArray(SW * SH)
    /** Круг Кладбища закрашивает землю фиолетовым: синего и красного прибавилось, зелёного убавилось. Радиус у него всегда один, а вокруг земля прежняя. */
    private fun circle(): FloatArray? {
        var n = 0; for (i in 0 until SW * SH) { val q = i * 3; val r = cur[q] - back[q]; val g = cur[q + 1] - back[q + 1]; val b = cur[q + 2] - back[q + 2]; val t = known[i] && b - g > 22f && r - g > 4f; tinted[i] = t; if (t) n++ }
        if (n < SW * SH * .022f || shade > .3f) return null
        val one = Geo.GW / 4; val high = Geo.GH / 4; var best = 0f; var at: FloatArray? = null
        fun try1(cx: Float, cy: Float) { val x = px(cx) / 4; val y = py(cy) / 4; var a = 0; var s = 0; var e = 0; var o = 0; var w = 0; var z0 = 0; var q = 0; var q0 = 0
            for (v in max(0, (y - 5.6f * high).toInt())..min(SH - 1, (y + 5.6f * high).toInt())) for (u in max(0, (x - 5.6f * one).toInt())..min(SW - 1, (x + 5.6f * one).toInt())) {
                val dx = (u + .5f - x) / one; val dy = (v + .5f - y) / high; val d = dx * dx + dy * dy; val i = v * SW + u
                if (d < 8.4f) { q0++; if (tinted[i]) q++ } else if (d in 11f..15.2f) { z0++; if (tinted[i]) w++ }
                if (d < 12.25f) { a++; if (tinted[i]) s++ } else if (d in 21.2f..31.4f) { e++; if (tinted[i]) o++ } }
            val z = if (a < 60) 0f else s / a.toFloat(); if (z > best && (e == 0 || o < e * .14f)) { best = z; at = floatArrayOf(cx, cy, z, if (e == 0) 0f else o / e.toFloat(), w / max(1f, z0.toFloat()), q / max(1f, q0.toFloat())) } }
        // Сначала крупным шагом, потом вокруг лучшего места.
        for (cy in 18..30) for (cx in 1..17) try1(cx.toFloat(), cy.toFloat()); val a = at ?: return null; for (dy in -1..1) for (dx in -1..1) if (dx != 0 || dy != 0) try1(a[0] + dx * .5f, a[1] + dy * .5f)
        return if (best > .32f) at else null
    }

    /** [spots] — отметки сети, [time] — время боя, [now] — часы телефона, [towers] — какие башни стоят. Возвращает отметки с пометкой, что над ними нашлось. */
    fun check(view: ByteArray, spots: List<Spot>, time: Float, now: Float, towers: BooleanArray): List<Spot> {
        shrink(view); val first = !ready; if (first) start(time, now)
        var n = 0; for (i in 0 until SW * SH) if (far(i)) n++; shade = n / (SW * SH).toFloat()
        yard = if (first) null else circle(); val seen = find(view)
        // Соперник мог поставить постройку раньше, чем бот увидел поле: под значками первого кадра арену пока не знаем.
        if (first) for (b in seen) for (y in max(0, (b.y - 6) / 4)..min(SH - 1, (b.y + 62) / 4)) for (x in max(0, (b.x - 20) / 4)..min(SW - 1, (b.x + 30) / 4)) known[y * SW + x] = false
        badges = seen.filter { live(it) }; for (b in badges) b.hp = bar(view, b)
        // Один значок иногда находится дважды, со сдвигом в несколько точек: полосу верно читает только левый.
        for (b in badges) badges.firstOrNull { it.side == b.side && b.x - it.x in 4..9 && abs(it.y - b.y) <= 3 }?.let { b.hp = it.hp }
        val mark = IntArray(spots.size) { -1 }; pair(spots, mark, towers); spare.clear(); for ((k, b) in badges.withIndex()) if (b.side == 1 && b.hp < 0f && k !in whose && badges.none { it !== b && it.hp >= 0f && abs(it.x - b.x) <= 9 && abs(it.y - b.y) <= 3 }) { val x = (b.x + 4.5f - Geo.GX) / Geo.GW; val y = (b.y + LOW + Geo.VTOP - Geo.GY) / Geo.GH; if (y in 6.5f..31f && x in 0f..18f) spare += floatArrayOf(x, y) }
        // Раненый стоит правее своего значка: слева от полосы.
        orphans.clear(); for ((k, b) in badges.withIndex()) if (b.side == 1 && k !in whose && badges.withIndex().none { (j, o) -> o !== b && abs(o.x - b.x) <= 9 && abs(o.y - b.y) <= 3 && (o.side != 1 || j in whose || o.x < b.x) }) { val x = (b.x + 4.5f - Geo.GX) / Geo.GW + (if (b.hp >= 0f) .95f else 0f); val y = (b.y + LOW + Geo.VTOP - Geo.GY) / Geo.GH; if (y in 6.5f..31f && x in 0f..18f) orphans += floatArrayOf(x, y, if (b.hp >= 0f) b.hp else 1f) }
        val out = ArrayList<Spot>(spots.size); val kept = HashSet<Int>()
        for ((i, s) in spots.withIndex()) { val m = mark[i]
            if (outside(s) || core(s, towers) || m < 0 && (still(s) || throne(s) || inside(s, towers) || rubble(s, towers)) || s.side == 1 && s.p < .85f && home(s, towers)) { dropped++; continue }
            if (m >= 0) kept += whose[i]; val hp = if (m < 0) -1f else badges[whose[i]].hp.let { if (it >= 0f) it else if (m == 1) 1f else -1f }
            out += Spot(s.side, s.x, s.y, s.p, s.name, if (m < 0) 0 else if (m == s.side) 1 else -1, m < 0 && blind(s), hp) }
        lone.clear(); for ((k, b) in badges.withIndex()) if (k !in kept && badges.withIndex().none { (j, o) -> o !== b && abs(o.x - b.x) <= 9 && abs(o.y - b.y) <= 3 && (o.side != b.side || j in kept || o.x < b.x) }) { val x = (b.x + 4.5f - Geo.GX) / Geo.GW + (if (b.hp >= 0f) .95f else 0f); val y = (b.y + LOW + Geo.VTOP - Geo.GY) / Geo.GH
            if (y in 1f..31f && x in .3f..17.7f) lone += floatArrayOf(x, y, if (b.hp >= 0f) b.hp else 1f, b.side.toFloat()) }
        learn(out, now, towers); return out
    }

    /** За краем поля: в самых верхней и нижней строках ходить можно только у короля. */
    private fun outside(s: Spot) = (s.y < 1f || s.y > 31f) && (s.x < 5.6f || s.x > 12.4f)
    /** Внутри чужой башни стоять некому: облик башни или стрелок на ней. */
    private fun home(s: Spot, towers: BooleanArray) = s.y < 5f && s.x in 6.4f..11.6f || towers[3] && s.y in 2.9f..6.3f && abs(s.x - 3.5f) < 1.5f || towers[4] && s.y in 2.9f..6.3f && abs(s.x - 14.5f) < 1.5f
    /** На месте чужого короля без значка — его пушка, облик башни или сам король: войско там не стоит. */
    private fun throne(s: Spot) = s.y < 4.6f && s.x in 6.4f..11.6f || s.side == 1 && s.y < 5.7f && s.x in 7.4f..10.6f
    /** Внутри нашей целой башни без значка — стрелок на ней или её облик. Бот принимал его за своего Мушкетёра и думал, что башню уже защищают. */
    private fun inside(s: Spot, towers: BooleanArray) = (0..1).any { towers[it] && s.y in 24.1f..27.2f && abs(s.x - (if (it == 0) 3.5f else 14.5f)) < 1.45f } || towers[2] && s.y in 27.5f..29.4f && abs(s.x - 9f) < 1.6f
    /** Своё войско внутри нашей целой башни стоять не может ни со значком, ни без: значком бывает и число над самой башней. */
    private fun core(s: Spot, towers: BooleanArray) = s.side == 0 && (0..1).any { towers[it] && s.y in 24.4f..26.9f && abs(s.x - (if (it == 0) 3.5f else 14.5f)) < 1.25f }
    /** Своё войско без значка на месте упавшей чужой башни — её обломки: полминуты, пока арена не выучена, бот видел там своего Ледяного голема. */
    private fun rubble(s: Spot, towers: BooleanArray) = s.side == 0 && (3..4).any { !towers[it] && abs(s.x - (if (it == 3) 3.5f else 14.5f)) < 1.3f && s.y in 5f..8.2f }
    private fun shrink(v: ByteArray) { for (y in 0 until SH) for (x in 0 until SW) { var r = 0; var g = 0; var b = 0
        for (j in 0 until 4) { var o = ((y * 4 + j) * W + x * 4) * 3; for (k in 0 until 4) { r += v[o].toInt() and 255; g += v[o + 1].toInt() and 255; b += v[o + 2].toInt() and 255; o += 3 } }
        val q = (y * SW + x) * 3; cur[q] = r shr 4; cur[q + 1] = g shr 4; cur[q + 2] = b shr 4 } }
    private fun far(i: Int): Boolean { val q = i * 3; return abs(cur[q] - back[q]) > DIFF || abs(cur[q + 1] - back[q + 1]) > DIFF || abs(cur[q + 2] - back[q + 2]) > DIFF }
    private fun same(i: Int): Boolean { val q = i * 3; return abs(cur[q] - cand[q]) <= DIFF && abs(cur[q + 1] - cand[q + 1]) <= DIFF && abs(cur[q + 2] - cand[q + 2]) <= DIFF }
    private fun start(time: Float, now: Float) { ready = true; for (i in cur.indices) { back[i] = cur[i].toFloat(); cand[i] = cur[i] }; since.fill(now)
        // В первые секунды боя войск ещё нет: такой арене верим сразу. Если бот включился позже, сначала проверяем её временем.
        known.fill(time < 7f) }

    /** Запоминаем арену: что долго не меняется и не закрыто войском. */
    private fun learn(seen: List<Spot>, now: Float, towers: BooleanArray) {
        if (shade > .22f) { return }
        busy.fill(false); for (s in seen) if (s.mark != 0) area(s) { busy[it] = true }
        val ruin = BooleanArray(SW * SH); for (t in 0 until 6) if (t % 3 != 2 && !towers[t]) { val cx = if (t % 3 == 0) 3.5f else 14.5f; val cy = if (t >= 3) 5f else 27f
            for (y in (py(cy - 3.4f) / 4).toInt()..(py(cy + 3f) / 4).toInt()) for (x in (px(cx - 2.2f) / 4).toInt()..(px(cx + 2.2f) / 4).toInt()) if (x in 0 until SW && y in 0 until SH) ruin[y * SW + x] = true }
        for (i in 0 until SW * SH) { val q = i * 3
            if (same(i)) { if (now - since[i] > (if (ruin[i]) RUIN else if (busy[i]) LONG else HOLD) && (!known[i] || far(i))) { for (k in q..q + 2) back[k] = cur[k].toFloat(); known[i] = true } }
            else { since[i] = now; for (k in q..q + 2) cand[k] = cur[k] }
            if (known[i] && !far(i)) for (k in q..q + 2) back[k] += (cur[k] - back[k]) * .06f }
    }
    private inline fun area(s: Spot, f: (Int) -> Unit) { val x = px(s.x); val y = py(s.y); for (b in max(0, ((y - 34f) / 4).toInt())..min(SH - 1, ((y + 7f) / 4).toInt())) for (a in max(0, ((x - 15f) / 4).toInt())..min(SW - 1, ((x + 15f) / 4).toInt())) f(b * SW + a) }

    /** На месте отметки — пустая арена, такая же, как была. */
    private fun still(s: Spot): Boolean { val x = px(s.x); val y = py(s.y)
        // Мелкое войско занимает мало места, поэтому смотрим и на тесное окно, и на широкое.
        val a = part(x - 8f, y - 15f, x + 8f, y + 3f); val b = part(x - 14f, y - 26f, x + 14f, y + 6f); if (a < 0f || b < 0f) return false
        // Своим верим легче: значка над целым войском нет, а мелкое почти сливается с полом.
        if (if (s.side == 1) a < .22f && b < .25f else a < .1f && b < .12f) return true
        return shade > .15f && like(x - 14f, y - 26f, x + 14f, y + 6f) > .88f
    }
    private fun blind(s: Spot) = part(px(s.x) - 8f, py(s.y) - 15f, px(s.x) + 8f, py(s.y) + 3f) < 0f
    /** Доля изменившихся точек; −1 — арену здесь ещё не знаем. */
    private fun part(x0: Float, y0: Float, x1: Float, y1: Float): Float { var n = 0; var c = 0; var u = 0
        for (y in max(0, (y0 / 4).toInt())..min(SH - 1, (y1 / 4).toInt())) for (x in max(0, (x0 / 4).toInt())..min(SW - 1, (x1 / 4).toInt())) { val i = y * SW + x; n++; if (!known[i]) u++; if (far(i)) c++ }
        return if (n == 0 || u * 2 > n) -1f else c / n.toFloat() }
    /** Сходство рисунка с ареной, какой бы краской его ни залили: 1 — тот же. */
    private fun like(x0: Float, y0: Float, x1: Float, y1: Float): Float { var n = 0; var a = 0.0; var b = 0.0; var aa = 0.0; var bb = 0.0; var ab = 0.0
        for (y in max(0, (y0 / 4).toInt())..min(SH - 1, (y1 / 4).toInt())) for (x in max(0, (x0 / 4).toInt())..min(SW - 1, (x1 / 4).toInt())) { val q = (y * SW + x) * 3 + 1; val u = cur[q].toDouble(); val v = back[q].toDouble(); n++; a += u; b += v; aa += u * u; bb += v * v; ab += u * v }
        if (n < 9) return 0f; val va = aa - a * a / n; val vb = bb - b * b / n; if (va < n * 20.0 || vb < n * 20.0) return 0f; return ((ab - a * b / n) / Math.sqrt(va * vb)).toFloat() }

    /** Значок живой, если на пустой арене в этом месте было другое. */
    private fun live(b: Badge): Boolean { if (b.y < 14) return false; val p = part(b.x + 1f, b.y + 1f, b.x + 8f, b.y + 8f); return p < 0f || p >= .34f && !(shade > .15f && like(b.x - 3f, b.y - 3f, b.x + 12f, b.y + 12f) > .9f) }

    /** Какой значок достался отметке. */
    private var whose = IntArray(0)

    /**
     * Полоса здоровья справа от значка: сначала закрашенная часть, потом тёмная. Целому войску игра полосу не рисует.
     * Возвращает закрашенную долю или −1, если полосы нет.
     */
    fun bar(v: ByteArray, b: Badge): Float { for (y in intArrayOf(4, 3, 5)) { val q = strip(v, b, b.y + y); if (q >= 0f) return q }; return -1f }
    private fun strip(v: ByteArray, b: Badge, y0: Int): Float {
        if (y0 + 1 >= H) return -1f; var full = 0; var dark = 0; var odd = 0; var x = b.x + 10
        while (x < W && x < b.x + 54) {
            var r = 0; var g = 0; var c = 0; for (y in y0..y0 + 1) { val o = (y * W + x) * 3; r += v[o].toInt() and 255; g += v[o + 1].toInt() and 255; c += v[o + 2].toInt() and 255 }; r /= 2; g /= 2; c /= 2
            val lit = if (b.side == 1) r > 165 && r - g > 85 && c - g > 5 else c > 175 && c - r > 70 && g > 105 && c >= g
            val dim = if (b.side == 1) r in 58..135 && r - g in 26..82 && c - g in -6..58 && c < r + 8 else c in 62..140 && c - r > 26 && r < 82 && g < 104
            if (lit && dark == 0) { full += 1 + odd; odd = 0 } else if (dim && !lit) { dark += 1 + odd; odd = 0 } else { odd++; if (odd > 2) break }
            x++
        }
        val n = full + dark; return if (n < 13 || n > 46 || dark == 0 && full < 16) -1f else full / n.toFloat()
    }

    /** Раздаёт значки отметкам: каждому значку — не больше одного войска. */
    private fun pair(spots: List<Spot>, mark: IntArray, up: BooleanArray) {
        class P(val c: Float, val i: Int, val b: Int); val l = ArrayList<P>()
        for ((i, s) in spots.withIndex()) for ((k, b) in badges.withIndex()) { val dx = (b.x + 4.5f - px(s.x)) / Geo.GW; val dy = (py(s.y) - b.y - 4.5f) / Geo.GH; if (dx < -1.9f || dx > 1f || dy < .2f || dy > 5.4f) continue
            // У целого войска значок ровно над головой, у раненого — слева от полосы здоровья.
            l += P(min(abs(dx), abs(dx + .95f) + .1f) + .3f * abs(dy - 2.4f) + (if (b.side == s.side) 0f else .6f) + (if (s.side == 1 && home(s, up)) 2f else 0f) - s.p * .5f, i, k) }
        l.sortBy { it.c }; val used = BooleanArray(badges.size); whose = IntArray(spots.size) { -1 }; for (p in l) if (!used[p.b] && mark[p.i] < 0) { used[p.b] = true; mark[p.i] = badges[p.b].side; whose[p.i] = p.b }
    }

    private val white = IntArray((W + 1) * (H + 1)); private val tall = IntArray((W + 1) * (H + 1)); private val pure = IntArray((W + 1) * (H + 1)); private val loose = Array(2) { IntArray((W + 1) * (H + 1)) }; private val solid = Array(2) { IntArray((W + 1) * (H + 1)) }; private val run = IntArray(W); private val coin = IntArray((W + 1) * (H + 1)); private val wine = IntArray((W + 1) * (H + 1))
    private fun box(m: IntArray, x: Int, y: Int, w: Int, h: Int): Int { val a = y * (W + 1) + x; val b = a + h * (W + 1); return m[b + w] - m[a + w] - m[b] + m[a] }
    /** Ищет значки: тёмно-красный или синий квадратик с белыми или золотыми цифрами. */
    fun find(v: ByteArray): List<Badge> {
        run.fill(0)
        for (y in 0 until H) { var sw = 0; var st = 0; var sp = 0; var l0 = 0; var l1 = 0; var s0 = 0; var s1 = 0; val up = y * (W + 1); val at = up + W + 1; var o = y * W * 3
            var c0 = 0; var w0 = 0
            for (x in 0 until W) { val r = v[o].toInt() and 255; val g = v[o + 1].toInt() and 255; val b = v[o + 2].toInt() and 255; o += 3
                if (r - b > 95 && g >= 100 && r > 165 && r - g in 11..99) c0++; if (r - g > 45 && r in 86..204 && g < 92 && b < 110) w0++
                val gold = r > 195 && g > 135 && b < 130 && r - g < 85; val mn = min(min(r, g), b); val w = gold || (mn > 128 && max(max(r, g), b) > 188); if (gold || w && mn > 172) sp++
                if (w) { sw++; run[x]++ } else run[x] = 0
                if (run[x] >= 4) st++
                if (!w) { if (r - g > 34 && r - b > 6 && r > 85 && (b + 22 >= g || r - g > 70 && b + 50 >= g)) { l0++; if (r - g > 55 && g < 112 && b * 100 < r * 74 && b + 12 >= g) s0++ } else if (b - r > 34 && b > 95 && b - g > 8 && g + 14 >= r) { l1++; if (b - r > 50 && r < 118 && b - g > 14) s1++ } }
                val q = at + x + 1; val u = up + x + 1; coin[q] = coin[u] + c0; wine[q] = wine[u] + w0; white[q] = white[u] + sw; tall[q] = tall[u] + st; pure[q] = pure[u] + sp; loose[1][q] = loose[1][u] + l0; loose[0][q] = loose[0][u] + l1; solid[1][q] = solid[1][u] + s0; solid[0][q] = solid[0][u] + s1 } }
        val all = ArrayList<Badge>()
        // tall: белый столбик из четырёх точек, кончающийся в этой точке.
        for (y in 0..H - N) for (x in 0..W - N) { val inn = box(white, x + 1, y + 1, 7, 6); if (inn < 9 || inn > 36 || box(tall, x + 1, y + 4, 7, 3) < 1 || box(pure, x + 1, y + 1, 7, 6) < 5) continue
            val w = box(white, x, y, N, N); if (box(white, x, y + 7, N, 2) > 2 || box(white, x, y, N, 1) > 3) continue
            for (k in 0..1) { val l = box(loose[k], x, y, N, N); if (l + w < 66) continue; val s = box(solid[k], x, y, N, N); if (s < 20 || box(loose[k], x + 1, y, 7, 1) < 4 || max(box(solid[k], x + 1, y + 7, 7, 1), box(solid[k], x + 1, y + 8, 7, 1)) < 5) continue
                all += Badge(k, x, y, l + w + s / 2) } }
        all.sortByDescending { it.q }; val out = ArrayList<Badge>(); for (b in all) if (out.none { abs(it.x - b.x) <= 5 && abs(it.y - b.y) <= 5 }) out += b
        if (shapes.isNotEmpty()) match(v, out)
        return out
    }

    /** Образцы красного значка 15 × 14 точек: ромб эволюции и квадрат. Пусто — ищем только по правилу квадратика. */
    private var shapes: List<FloatArray> = emptyList()
    fun teach(text: String) { shapes = text.lines().filter { it.length == SX * SY * 3 }.map { l -> unit(FloatArray(l.length) { val c = l[it].code; (c - 80 - (if (c > 92) 1 else 0)).toFloat() }) } }
    private fun unit(p: FloatArray): FloatArray { for (c in 0..2) { var m = 0f; for (i in c until p.size step 3) m += p[i]; m /= SX * SY; for (i in c until p.size step 3) p[i] -= m }; var q = 0f; for (z in p) q += z * z; q = 1f / Math.sqrt(q + 1e-6).toFloat(); for (i in p.indices) p[i] *= q; return p }
    private val piece = FloatArray(SX * SY * 3)
    private fun like(v: ByteArray, x: Int, y: Int): Float { var i = 0; for (b in y - 3..y + 10) for (a in x - 4..x + 10) { val o = (b * W + a) * 3; for (c in 0..2) piece[i++] = (v[o + c].toInt() and 255).toFloat() }; unit(piece)
        var best = 0f; for (t in shapes) { var q = 0f; for (k in t.indices) q += t[k] * piece[k]; best = max(best, q) }; return best }
    /** У эволюции значок — красный ромб с золотым краем: по правилу квадратика он не находился, и чужого Мушкетёра-эволюцию бот считал своим. */
    private fun match(v: ByteArray, out: ArrayList<Badge>) {
        val more = ArrayList<Badge>()
        for (y in 6..H - 11) for (x in 4..W - 12) { val inn = box(white, x, y, 7, 6); if (inn < 10 || inn > 36 || box(tall, x, y + 3, 7, 3) < 1 || box(pure, x, y, 7, 6) < 5 || box(white, x, y + 6, 7, 2) > 3) continue
            if (box(loose[1], x, y + 6, 7, 3) < 6 || box(solid[1], x, y + 6, 7, 3) < 3 || box(loose[1], x, y, 7, 6) + inn < 28 || out.any { abs(it.x + 1 - x) <= 5 && abs(it.y + 1 - y) <= 5 }) continue
            val best = like(v, x, y)
            if (best > ALIKE) more += Badge(1, x - 1, y - 1, (best * 100).toInt()) }
        // Золотые цифры на тёмно-красном: такие значки у улучшенных карт. По правилу белых цифр их не было видно вовсе: в бою 30.12 21:21 красных значков стало 827 вместо 632.
        for (y in 6..H - 11) for (x in 4..W - 12) { if (box(coin, x, y, 7, 6) < 15 || box(wine, x, y + 6, 7, 2) < 9 || box(wine, x, y - 2, 7, 2) < 5 || box(coin, x, y + 6, 7, 2) > 2 || box(coin, x, y - 2, 7, 2) > 3 || out.any { abs(it.x + 1 - x) <= 5 && abs(it.y + 1 - y) <= 5 }) continue
            val best = like(v, x, y); if (best > ALIKE - .01f) more += Badge(1, x - 1, y - 1, (best * 100).toInt()) }
        more.sortByDescending { it.q }; for (b in more) if (out.none { abs(it.x - b.x) <= 5 && abs(it.y - b.y) <= 5 }) out += b
    }
}
