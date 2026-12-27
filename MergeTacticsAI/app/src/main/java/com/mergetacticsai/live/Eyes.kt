package com.mergetacticsai.live

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** Кадр экрана: пиксели ARGB. */
class Frame(@JvmField val w: Int, @JvmField val h: Int, @JvmField val px: IntArray) {
    /** Прямоугольник экрана, приведённый к размеру [ow] × [oh], в байтах RGB. За краем кадра повторяется крайний пиксель. */
    fun grab(x0: Float, y0: Float, x1: Float, y1: Float, ow: Int, oh: Int, out: ByteArray = ByteArray(ow * oh * 3), at: Int = 0, stride: Int = ow): ByteArray {
        val sx = (x1 - x0) / ow; val sy = (y1 - y0) / oh; val nx = ceil(sx - .15f).toInt().coerceIn(1, 4); val ny = ceil(sy - .15f).toInt().coerceIn(1, 4); val q = 1f / (nx * ny)
        for (j in 0 until oh) for (i in 0 until ow) {
            var r = 0f; var g = 0f; var b = 0f
            for (v in 0 until ny) { val fy = (y0 + (j + (v + .5f) / ny) * sy - .5f).coerceIn(0f, h - 1f); val yi = min(fy.toInt(), h - 2).coerceAtLeast(0); val ty = fy - yi
                for (u in 0 until nx) { val fx = (x0 + (i + (u + .5f) / nx) * sx - .5f).coerceIn(0f, w - 1f); val xi = min(fx.toInt(), w - 2).coerceAtLeast(0); val tx = fx - xi
                    val o = yi * w + xi; val a = px[o]; val c = px[o + 1]; val d = px[o + w]; val e = px[o + w + 1]
                    val wa = (1 - tx) * (1 - ty); val wc = tx * (1 - ty); val wd = (1 - tx) * ty; val we = tx * ty
                    r += (a shr 16 and 255) * wa + (c shr 16 and 255) * wc + (d shr 16 and 255) * wd + (e shr 16 and 255) * we
                    g += (a shr 8 and 255) * wa + (c shr 8 and 255) * wc + (d shr 8 and 255) * wd + (e shr 8 and 255) * we
                    b += (a and 255) * wa + (c and 255) * wc + (d and 255) * wd + (e and 255) * we
                } }
            val o = at + (j * stride + i) * 3; out[o] = (r * q + .5f).toInt().toByte(); out[o + 1] = (g * q + .5f).toInt().toByte(); out[o + 2] = (b * q + .5f).toInt().toByte()
        }
        return out
    }
}

/** Что сеть войск увидела на поле. Клетки идут строками сверху вниз. */
class Seen(/** [2 × 576]: есть ли войско — своё, чужое. */ @JvmField val here: FloatArray, /** [220 × 576]: исходная сеть, канал 2i — своё i-е войско, 2i+1 — чужое. */ @JvmField val prob: FloatArray, /** [110 × 576]: поправка к имени. */ @JvmField val fix: FloatArray)

/** Нейросети. На телефоне их считает ONNX Runtime, в проверках на компьютере — он же через мост. */
interface Nets {
    fun units(view: ByteArray): Seen
    /** [n] картинок 56 × 72 → вектор каждой. */
    fun cards(n: Int, img: ByteArray): Array<FloatArray>
    /** [n] картинок для чтения цифр → вероятности по столбцам. */
    fun digits(kind: Digits, n: Int, img: ByteArray): Array<FloatArray>
}

enum class Digits(val w: Int, val h: Int, val chars: String) { ELIXIR(32, 32, "0123456789"), CLOCK(64, 40, "0123456789:+"), TOWER(80, 32, "0123456789") }

/** Где на экране что лежит. Поле и нижняя панель на высоких телефонах растянуты по-разному, поэтому у них свои масштабы. */
data class Geo(
    val w: Int, val h: Int,
    /** Ширина и высота клетки, левый верхний угол поля. */ val tw: Float, val th: Float, val ax: Float, val ay: Float,
    /** На сколько пикселей панель с картами выше, чем на экране 9:16, и на сколько ниже часы. */ val hud: Float, val clock: Float,
) {
    companion object {
        /** Размеры кадра, на котором учились сети: 368 × 652, поле от [GX],[GY], клетка [GW] × [GH]. */
        const val BW = 368f; const val BH = 652f; const val GX = 33.5f; const val GY = 79.4f; const val GW = 16.644f; const val GH = 13.359f
        const val VW = 368; const val VH = 489; const val VTOP = 33f
        const val RATIO = GH / GW
        /** Первое приближение: на 9:16 поле занимает 81 % ширины, на 20:9 — 94 %. */
        fun guess(w: Int, h: Int): Geo {
            val r = h.toFloat() / w; val t = ((r - 1.772f) / (2.16f - 1.772f)).coerceIn(0f, 1f)
            val tw = w * (.04523f + (.05221f - .04523f) * t); return of(w, h, tw, h * (.12178f + (.1205f - .12178f) * t), 0f, 0f)
        }
        fun of(w: Int, h: Int, tw: Float, ay: Float, hud: Float, clock: Float) = Geo(w, h, tw, tw * RATIO, w * .5f - 9f * tw, ay, hud, clock)
    }
    val k get() = w / BW
    fun sx(tx: Float) = ax + tx * tw
    fun sy(ty: Float) = ay + ty * th
    /** Вид поля для сети войск. */
    fun view(f: Frame, out: ByteArray = ByteArray(VW * VH * 3)): ByteArray { val x0 = sx(-GX / GW); val y0 = sy((VTOP - GY) / GH); return f.grab(x0, y0, x0 + VW / GW * tw, y0 + VH / GH * th, VW, VH, out) }
    /** Прямоугольник, заданный в координатах 368 × 652: на поле, на панели, у часов. */
    fun field(l: Int, t: Int, r: Int, b: Int) = floatArrayOf(sx((l - GX) / GW), sy((t - GY) / GH), sx((r - GX) / GW), sy((b - GY) / GH))
    fun panel(l: Int, t: Int, r: Int, b: Int) = floatArrayOf(l * k, h - (BH - t) * k - hud, r * k, h - (BH - b) * k - hud)
    fun top(l: Int, t: Int, r: Int, b: Int) = floatArrayOf(l * k, t * k + clock, r * k, b * k + clock)
    /** Центр карты в руке. */
    fun slot(i: Int): FloatArray { val b = panel(Hud.CARD_X + i * 66, Hud.CARD_Y, Hud.CARD_X + i * 66 + 61, Hud.CARD_Y + 76); return floatArrayOf((b[0] + b[2]) / 2, (b[1] + b[3]) / 2) }
    fun scaled(s: Float) = Geo((w * s).toInt(), (h * s).toInt(), tw * s, th * s, ax * s, ay * s, hud * s, clock * s)
}

/** Чтение цифр: сеть даёт по столбцам вероятность каждого знака, повторы сливаются, пустые выбрасываются. */
object Ctc {
    fun read(p: FloatArray, chars: String): Pair<String, Float> {
        val m = chars.length + 1; val n = p.size / m; val s = StringBuilder(); var prev = 0; var conf = 1f; var run = 0f
        for (i in 0 until n) { var c = 0; for (j in 1 until m) if (p[i * m + j] > p[i * m + c]) c = j; val v = p[i * m + c]
            if (c != prev) { if (prev != 0) conf = min(conf, run); run = 0f; if (c != 0) s.append(chars[c - 1]) }
            if (c != 0) run = max(run, v); prev = c }
        if (prev != 0) conf = min(conf, run); return s.toString() to conf
    }
}

/** Нижняя панель, часы и здоровье башен. */
class Hud(private val nets: Nets, private val names: List<String>, private val vecs: Array<FloatArray>) {
    companion object {
        const val CARD_X = 87; const val CARD_Y = 546; const val SURE = .8f
        /** Башни в порядке симулятора: свои левая, правая, король, потом чужие. */
        val TOWERS = arrayOf(intArrayOf(65, 400, 130, 430), intArrayOf(245, 400, 310, 430), intArrayOf(147, 488, 221, 515), intArrayOf(65, 104, 130, 132), intArrayOf(245, 104, 310, 132), intArrayOf(147, 37, 221, 64))
        private val TIME = Regex("(\\+?)(\\d):([0-5]\\d)")
        /** Время боя в секундах от начала по надписи на часах; −1 — не разобрали. */
        fun clock(s: String): Float { val m = TIME.matchEntire(s) ?: return -1f; val t = m.groupValues[2].toInt() * 60 + m.groupValues[3].toInt(); return if (m.groupValues[1] == "+") (if (t > 120) -1f else 300f - t) else if (t > 180) -1f else 180f - t }
        private fun mean(b: ByteArray, at: Int, n: Int): Float { var s = 0f; for (i in 0 until n) { val r = b[at + i * 3].toInt() and 255; val g = b[at + i * 3 + 1].toInt() and 255; val c = b[at + i * 3 + 2].toInt() and 255; val m = (r + g + c) / 3f; s += Math.sqrt(((r - m) * (r - m) + (g - m) * (g - m) + (c - m) * (c - m)) / 3.0).toFloat() }; return s / n }
    }
    private fun crops(kind: Digits, f: Frame, boxes: List<FloatArray>, sizes: List<IntArray>): Array<FloatArray> {
        val one = kind.w * kind.h * 3; val b = ByteArray(one * boxes.size)
        for ((i, r) in boxes.withIndex()) f.grab(r[0], r[1], r[2], r[3], sizes[i][0], sizes[i][1], b, one * i, kind.w)
        return nets.digits(kind, boxes.size, b)
    }
    fun clockText(f: Frame, g: Geo): Pair<String, Float> = Ctc.read(crops(Digits.CLOCK, f, listOf(g.top(304, 31, 368, 68)), listOf(intArrayOf(64, 37)))[0], Digits.CLOCK.chars)
    fun clocks(f: Frame, gs: List<Geo>): List<Pair<String, Float>> = crops(Digits.CLOCK, f, gs.map { it.top(304, 31, 368, 68) }, gs.map { intArrayOf(64, 37) }).map { Ctc.read(it, Digits.CLOCK.chars) }

    /** Эликсир: цифра у капли, а если она мигнула — длина розовой полосы. −1 — полосы нет. */
    fun elixir(f: Frame, g: Geo): Int {
        val (s, c) = Ctc.read(crops(Digits.ELIXIR, f, listOf(g.panel(100, 618, 132, 646)), listOf(intArrayOf(32, 28)))[0], Digits.ELIXIR.chars)
        if (c >= SURE && s.isNotEmpty() && s.length <= 2 && s.toInt() <= 10) return s.toInt()
        val r = g.panel(100, 630, 360, 641); val b = f.grab(r[0], r[1], r[2], r[3], 260, 11); val pink = BooleanArray(260) { x -> var n = 0
            for (y in 0 until 11) { val o = (y * 260 + x) * 3; val q = b[o].toInt() and 255; val w = b[o + 1].toInt() and 255; val e = b[o + 2].toInt() and 255; if ((q > 140 && e > 150 && w < 150 && q - w > 50) || (q > 220 && e > 220 && w in 161..241)) n++ }; n > 5 }
        if (pink.none { it }) return -1
        if (!pink[25]) return 0
        var end = 25; for (x in 26 until 260) { if (x - end > 4) break; if (pink[x]) end = x }
        return ((end + 1 - 4) / 24.3f + .1f).toInt().coerceIn(0, 10)
    }

    /** Здоровье шести башен; −1 — число не видно. Второе — видна ли полоса здоровья. */
    fun towers(f: Frame, g: Geo): Pair<IntArray, BooleanArray> {
        val bx = TOWERS.map { g.field(it[0], it[1], it[2], it[3]) }; val sz = TOWERS.map { intArrayOf(it[2] - it[0], it[3] - it[1]) }
        val hp = crops(Digits.TOWER, f, bx, sz).map { val (s, c) = Ctc.read(it, Digits.TOWER.chars); if (c >= SURE && s.length in 1..5) s.toInt() else -1 }.toIntArray()
        val bar = BooleanArray(6) { i -> val w = sz[i][0]; val h = sz[i][1]; val b = f.grab(bx[i][0], bx[i][1], bx[i][2], bx[i][3], w, h); var n = 0
            for (q in 0 until w * h) { val r = b[q * 3].toInt() and 255; val e = b[q * 3 + 1].toInt() and 255; val c = b[q * 3 + 2].toInt() and 255; if (if (i >= 3) r > 170 && e < 110 && c in 61..169 && r - c > 60 else c > 190 && r < 130 && e > 110 && c - r > 90) n++ }; n >= .03f * w * h }
        return hp to bar
    }

    private val ix = HashMap<String, List<Int>>()
    private fun arts(card: String) = ix.getOrPut(card) { val a = Names.art(card); names.indices.filter { names[it] == a || names[it] == a + "_ev1" } }
    /** Сходство каждой из пяти позиций (следующая карта и четыре в руке) с каждой картой [deck]; последний столбец — пустое место. И цветная ли картинка. */
    fun hand(f: Frame, g: Geo, deck: List<String>): Pair<Array<FloatArray>, BooleanArray> {
        val b = ByteArray(5 * 56 * 72 * 3); val one = 56 * 72 * 3; val color = BooleanArray(5)
        for (i in 0 until 5) { val r = if (i == 0) g.panel(27, 610, 55, 645) else g.panel(CARD_X + (i - 1) * 66, CARD_Y, CARD_X + (i - 1) * 66 + 61, CARD_Y + 76); f.grab(r[0], r[1], r[2], r[3], 56, 72, b, one * i)
            val m = f.grab(r[0] + .2f * (r[2] - r[0]), r[1] + .1f * (r[3] - r[1]), r[0] + .8f * (r[2] - r[0]), r[1] + .7f * (r[3] - r[1]), 24, 30); color[i] = mean(m, 0, 720) > 5f }
        val e = nets.cards(5, b); val cols = deck.map { arts(it) } + listOf(names.indices.filter { names[it] == "blank" })
        return Array(5) { i -> FloatArray(cols.size) { c -> cols[c].maxOfOrNull { k -> var s = 0f; val v = vecs[k]; val u = e[i]; for (q in v.indices) s += v[q] * u[q]; s } ?: -1f } } to color
    }
}

/** Рука бота: каждой позиции своя карта, с памятью о прошлом кадре. */
class Hand(private val deck: List<String>) {
    /** Номер карты колоды в каждой из четырёх позиций (−1 — пусто) и следующая. */
    val slot = IntArray(4) { -1 }; var next = -1; val ready = BooleanArray(4); var sure = 0f
    private var last: IntArray? = null
    fun reset() { last = null; slot.fill(-1); next = -1; ready.fill(false) }
    fun update(sim: Array<FloatArray>, color: BooleanArray) {
        val n = deck.size; val c = Array(5) { i -> FloatArray(n + 1) { j -> var v = sim[i][j]; val l = last; if (l != null && i > 0 && j < n && (l[i] == j || l[0] == j)) v += .1f; v } }
        // Перебор с отсечением: 5 позиций, карты не повторяются, пусто — сколько угодно.
        var best = -1e9f; val pick = IntArray(5); val cur = IntArray(5); val used = BooleanArray(n); val top = FloatArray(6); for (i in 4 downTo 0) top[i] = top[i + 1] + (c[i].maxOrNull() ?: 0f)
        fun go(i: Int, s: Float) { if (s + top[i] <= best) return; if (i == 5) { best = s; cur.copyInto(pick); return }
            for (j in (0..n).sortedByDescending { c[i][it] }) { if (j < n && used[j]) continue; if (j < n) used[j] = true; cur[i] = j; go(i + 1, s + c[i][j]); if (j < n) used[j] = false } }
        go(0, 0f)
        next = if (pick[0] == n) -1 else pick[0]; for (i in 0..3) { slot[i] = if (pick[i + 1] == n) -1 else pick[i + 1]; ready[i] = slot[i] >= 0 && color[i + 1] }
        sure = (0..4).minOf { sim[it][pick[it]] }; last = IntArray(5) { if (pick[it] == n) -1 else pick[it] }
    }
}

/** Войско на одном кадре. */
class Spot(@JvmField val side: Int, @JvmField val x: Float, @JvmField val y: Float, @JvmField val p: Float, /** Логит каждого имени. */ @JvmField val name: FloatArray)

object Look {
    private fun logit(p: Float) = Math.log((p.coerceIn(1e-6f, 1 - 1e-6f) / (1 - p.coerceIn(1e-6f, 1 - 1e-6f))).toDouble()).toFloat()
    /** Вершины карты «здесь войско», не слабее [min]. Башни не путаем с войсками: [towers] — какие ещё стоят. */
    fun spots(s: Seen, min: Float, towers: BooleanArray): List<Spot> {
        val out = ArrayList<Spot>()
        for (side in 0..1) for (y in 0 until 32) for (x in 0 until 18) { val p = s.here[side * 576 + y * 18 + x]; if (p < min) continue
            var top = true; var sx = 0f; var sy = 0f; var sw = 0f
            for (dy in -1..1) for (dx in -1..1) { val a = x + dx; val b = y + dy; if (a !in 0..17 || b !in 0..31) continue; val q = s.here[side * 576 + b * 18 + a]; if (q > p) top = false; sx += q * a; sy += q * b; sw += q }
            if (!top || (s.here[(1 - side) * 576 + y * 18 + x] > p)) continue
            val c = y * 18 + x; val n = FloatArray(110) { logit(max(s.prob[it * 2 * 576 + c], s.prob[(it * 2 + 1) * 576 + c])) + s.fix[it * 576 + c] }
            // Положение — среднее по соседним клеткам, наполовину: так точнее, чем номер клетки.
            out += Spot(side, x + .5f + (sx / sw - x) * .5f, y + .5f + (sy / sw - y) * .5f, p, n) }
        return out
    }
}

/** Подгонка под экран: перебираем масштаб и сдвиг, пока числа над башнями, часы и карты не прочитаются. */
class Fit(private val hud: Hud) {
    var note = ""; private set
    /** Насколько уверенно подогнали: 5 и больше — прочитаны все четыре боковые башни. */
    var score = 0f; private set
    /** null — на кадре нет боя. */
    fun run(f: Frame, deck: List<String>, base: Geo = Geo.guess(f.w, f.h)): Geo? {
        val k = base.k; val clocks = (-12..60 step 3).map { base.copy(clock = it * k) }; val ct = hud.clocks(f, clocks)
        val good = ct.indices.filter { Hud.clock(ct[it].first) >= 0f && ct[it].second >= .9f }; if (good.isEmpty()) { note = "не вижу часов"; return null }
        // Середина самой длинной полосы удачных сдвигов.
        val clock = clocks[good[good.size / 2]].clock
        var g = base.copy(clock = clock); var bh = -1e9f; var hudAt = 0f
        for (d in -6..45 step 3) { val q = g.copy(hud = d * k); if (hud.elixir(f, q) < 0) continue; val (sim, _) = hud.hand(f, q, deck); val s = (1..4).map { sim[it].max() }.sortedDescending().take(3).sum(); if (s > bh) { bh = s; hudAt = d.toFloat() } }
        if (bh < -1e8f) { note = "часы вижу, полосу эликсира — нет"; return null }
        for (d in listOf(-2f, -1f, 1f, 2f)) { val q = g.copy(hud = (hudAt + d) * k); val (sim, _) = hud.hand(f, q, deck); val s = (1..4).map { sim[it].max() }.sortedDescending().take(3).sum(); if (s > bh + .01f) { bh = s; hudAt += d; break } }
        g = g.copy(hud = hudAt * k)
        fun score(q: Geo): Float { val (hp, bar) = hud.towers(f, q); var s = 0f; for (i in intArrayOf(0, 1, 3, 4)) { if (hp[i] in 100..9999) s += 1f; if (bar[i]) s += .25f }; if (hp[0] > 500 && hp[0] == hp[1]) s += 1f; if (hp[3] > 500 && hp[3] == hp[4]) s += 1f; return s - .5f * abs(q.ay - base.ay) / q.th - .25f * abs(q.tw - base.tw) / base.tw * 9f }
        val tried = ArrayList<Pair<Geo, Float>>()
        for (a in 0..7) { val tw = f.w * (.0445f + a * .0013f); for (b in 0..20) { val ay = f.h * (.085f + b * .0035f); val q = Geo.of(f.w, f.h, tw, ay, g.hud, g.clock); tried += q to score(q) } }
        val m = tried.maxOf { it.second }; score = m; if (m < 1.6f) { note = "не вижу чисел над башнями"; return null }
        // Подходящих положений обычно несколько: берём их середину.
        val top = tried.filter { it.second >= m - .35f }.map { it.first }; val tw = top.map { it.tw }.average().toFloat(); val ay = top.map { it.ay }.average().toFloat()
        var best = Geo.of(f.w, f.h, tw, ay, g.hud, g.clock); if (score(best) < m - 1f) best = top.minByOrNull { abs(it.tw - tw) / f.w * 20 + abs(it.ay - ay) / f.h }!!
        note = "масштаб %.3f, верх поля %.3f, панель %+.0f, часы %+.0f, башни %.1f, карты %.2f".format(java.util.Locale.US, best.tw / f.w, best.ay / f.h, best.hud / k, best.clock / k, m, bh / 3)
        return best
    }
}
