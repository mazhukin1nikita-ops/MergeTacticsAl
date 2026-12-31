package com.mergetacticsai.live

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** Кадр экрана: пиксели ARGB. */
class Frame(@JvmField val w: Int, @JvmField val h: Int, @JvmField val px: IntArray) {
    /**
     * Прямоугольник экрана, приведённый к размеру [ow] × [oh], в байтах RGB. За краем кадра повторяется крайний пиксель.
     * Уменьшает усреднением по площади, сначала по строке, потом по столбцу: на телефоне это в несколько раз быстрее, чем по точкам.
     */
    fun grab(x0: Float, y0: Float, x1: Float, y1: Float, ow: Int, oh: Int, out: ByteArray = ByteArray(ow * oh * 3), at: Int = 0, stride: Int = ow): ByteArray {
        val a = axis(x0, (x1 - x0) / ow, ow, w); val b = axis(y0, (y1 - y0) / oh, oh, h); val tx = a.size / ow; val ty = b.size / oh
        val row = Array(8) { IntArray(ow * 3) }; val has = IntArray(8) { -1 }; val sum = IntArray(ow * 3)
        for (j in 0 until oh) { sum.fill(0)
            for (v in 0 until ty step 2) { val wy = b[j * ty + v + 1]; if (wy == 0) continue; val y = b[j * ty + v]; val r = row[y and 7]
                if (has[y and 7] != y) { has[y and 7] = y; val base = y * w
                    for (i in 0 until ow) { var q = 0; var g = 0; var c = 0; var k = i * tx; val e = k + tx; while (k < e) { val wx = a[k + 1]; if (wx != 0) { val p = px[base + a[k]]; q += (p shr 16 and 255) * wx; g += (p shr 8 and 255) * wx; c += (p and 255) * wx }; k += 2 }; val o = i * 3; r[o] = q; r[o + 1] = g; r[o + 2] = c } }
                for (i in sum.indices) sum[i] += (r[i] shr 4) * wy }
            var o = at + j * stride * 3; for (i in sum.indices) out[o++] = ((sum[i] + 32768) shr 16).coerceAtMost(255).toByte() }
        return out
    }
    /** Для каждой выходной точки — какие пиксели и с каким весом (сумма 1024). */
    private fun axis(p0: Float, s: Float, n: Int, max: Int): IntArray {
        val small = s < 1.2f; val c = if (small) 2 else ceil(s).toInt() + 1; val r = IntArray(n * c * 2)
        for (i in 0 until n) { var left = 1024; val o = i * c * 2
            if (small) { val f = p0 + (i + .5f) * s - .5f; val q = kotlin.math.floor(f).toInt(); val t = ((f - q) * 1024).toInt(); r[o] = q.coerceIn(0, max - 1); r[o + 1] = 1024 - t; r[o + 2] = (q + 1).coerceIn(0, max - 1); r[o + 3] = t; continue }
            val a = p0 + i * s; val b = a + s; val q = kotlin.math.floor(a).toInt()
            for (k in 0 until c) { val z = q + k; val v = ((min(b, z + 1f) - max(a, z.toFloat())) / s).coerceAtLeast(0f); val m = min(left, Math.round(v * 1024)); r[o + k * 2] = z.coerceIn(0, max - 1); r[o + k * 2 + 1] = m; left -= m }
            r[o + 1] += left }
        return r
    }
}

/** Что сеть войск увидела на поле. Клетки идут строками сверху вниз. */
class Seen(/** [2 × 576]: есть ли войско — своё, чужое. */ @JvmField val here: FloatArray, /** [220 × 576]: исходная сеть, канал 2i — своё i-е войско, 2i+1 — чужое. */ @JvmField val prob: FloatArray, /** [110 × 576]: поправка к имени. */ @JvmField val fix: FloatArray) { /** Где летит бочка, см. [Barrels]. */ @JvmField var fly: FloatArray? = null }

/** Нейросети. На телефоне их считает ONNX Runtime, в проверках на компьютере — он же через мост. */
interface Nets {
    fun units(view: ByteArray): Seen
    /** Лёгкая сеть: только где стоят войска и чьи они, [2 × 576]. Имена потом даёт [names]. null — такой сети нет, тогда работает [units]. */
    fun find(view: ByteArray): FloatArray? = null
    /** Маленькая сеть: где на виде поля летит Бочка с гоблинами. null — такой сети нет. */
    fun fly(view: ByteArray): FloatArray? = null
    /** [n] вырезок 112 × 112 вокруг часиков → логарифмы вероятности карт, см. [Under]. null — такой сети нет. */
    fun drop(n: Int, img: ByteArray): Array<FloatArray>? = null
    /** [n] картинок 56 × 72 → вектор каждой. */
    fun cards(n: Int, img: ByteArray): Array<FloatArray>
    /** [n] картинок для чтения цифр → вероятности по столбцам. */
    fun digits(kind: Digits, n: Int, img: ByteArray): Array<FloatArray>
    /** [n] вырезок 72 × 72 вокруг войск → логарифмы вероятности имён [Zoom.NAMES] и последним «не войско»; null — такой сети нет. */
    fun names(n: Int, img: ByteArray): Array<FloatArray>? = null
}

enum class Digits(val w: Int, val h: Int, val chars: String) { ELIXIR(32, 32, "0123456789"), CLOCK(64, 40, "0123456789:+"), TOWER(80, 32, "0123456789") }

/** Где на экране что лежит. Поле и нижняя панель на высоких телефонах растянуты по-разному, поэтому у них свои масштабы. */
data class Geo(
    val w: Int, val h: Int,
    /** Ширина и высота клетки, левый верхний угол поля. */ val tw: Float, val th: Float, val ax: Float, val ay: Float,
    /** На сколько пикселей панель с картами выше, чем на экране 9:16, и на сколько ниже часы. */ val hud: Float, val clock: Float,
    /** Сдвиг картинки «Следующая» по ширине. */ val nx: Float = 0f,
) {
    companion object {
        /** Размеры кадра, на котором учились сети: 368 × 652, поле от [GX],[GY], клетка [GW] × [GH]. */
        const val BW = 368f; const val BH = 652f; const val GX = 33.5f; const val GY = 79.4f; const val GW = 16.644f; const val GH = 13.359f
        const val VW = 368; const val VH = 489; const val VTOP = 33f
        const val RATIO = GH / GW
        /** Первое приближение: на 9:16 поле занимает 81 % ширины, на 20:9 — 94 %. */
        fun guess(w: Int, h: Int): Geo {
            val r = h.toFloat() / w; val t = ((r - 1.772f) / (2.16f - 1.772f)).coerceIn(0f, 1f)
            // Для 20:9 числа сняты с боёв на Redmi Note 13: основания башен и река ложатся на сетку на всех пяти аренах, поэтому подгонять поле под каждую арену не нужно.
            val tw = w * (.04523f + (.0542f - .04523f) * t); return of(w, h, tw, h * (.12178f + (.1155f - .12178f) * t), 0f, 1.36f * w / BW * t).copy(nx = -6.8f * w / BW * t)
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
    /** Картинка следующей карты. */
    fun next(): FloatArray { val b = box(27f, 27f, 610f, 608f, 28f, 28f, 35f, 36f); return floatArrayOf(b[0] + nx, b[1], b[2] + nx, b[3]) }
    /** Карта в месте [i] руки. */
    fun card(i: Int) = box(Hud.CARD_X + i * 66f, 81.1f + i * 69.5f, Hud.CARD_Y.toFloat(), 540.2f, 61f, 64.1f, 76f, 80.8f)
    /** Вытянутость экрана: 0 — 9:16, 1 — 20:9. На высоких экранах карты чуть крупнее и стоят шире: числа сняты с боя на Redmi Note 13. */
    private val tall get() = ((h.toFloat() / w - 1.772f) / (2.16f - 1.772f)).coerceIn(0f, 1f)
    private fun box(x0: Float, x1: Float, y0: Float, y1: Float, w0: Float, w1: Float, h0: Float, h1: Float): FloatArray { val t = tall; val x = x0 + (x1 - x0) * t; val y = y0 + (y1 - y0) * t; val a = w0 + (w1 - w0) * t; val b = h0 + (h1 - h0) * t
        return floatArrayOf(x * k, h - (BH - y) * k - hud, (x + a) * k, h - (BH - y - b) * k - hud) }
    /** Центр карты в руке. */
    fun slot(i: Int): FloatArray { val b = card(i); return floatArrayOf((b[0] + b[2]) / 2, (b[1] + b[3]) / 2) }
    fun scaled(s: Float) = Geo((w * s).toInt(), (h * s).toInt(), tw * s, th * s, ax * s, ay * s, hud * s, clock * s, nx * s)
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
        val ALL = intArrayOf(0, 1, 2, 3, 4, 5)
        private val TIME = Regex("(\\+?)(\\d):?([0-5]\\d)")
        /** Время боя в секундах от начала по надписи на часах; −1 — не разобрали. */
        fun clock(s: String): Float { val m = TIME.matchEntire(s) ?: return -1f; val t = m.groupValues[2].toInt() * 60 + m.groupValues[3].toInt(); return if (m.groupValues[1] == "+") (if (t > 120) -1f else 300f - t) else if (t > 180) -1f else 180f - t }
    }
    private fun crops(kind: Digits, f: Frame, boxes: List<FloatArray>, sizes: List<IntArray>): Array<FloatArray> {
        val one = kind.w * kind.h * 3; val b = ByteArray(one * boxes.size)
        for ((i, r) in boxes.withIndex()) f.grab(r[0], r[1], r[2], r[3], sizes[i][0], sizes[i][1], b, one * i, kind.w)
        return nets.digits(kind, boxes.size, b)
    }
    fun clockText(f: Frame, g: Geo): Pair<String, Float> = Ctc.read(crops(Digits.CLOCK, f, listOf(g.top(304, 31, 368, 68)), listOf(intArrayOf(64, 37)))[0], Digits.CLOCK.chars)
    fun clocks(f: Frame, gs: List<Geo>): List<Pair<String, Float>> = crops(Digits.CLOCK, f, gs.map { it.top(304, 31, 368, 68) }, gs.map { intArrayOf(64, 37) }).map { Ctc.read(it, Digits.CLOCK.chars) }

    /** Панель часов красная: идёт дополнительное время. Знак «+» перед цифрами виден не всегда, а цвет — всегда. */
    fun extra(f: Frame, g: Geo): Boolean { val r = g.top(306, 33, 366, 66); val b = f.grab(r[0], r[1], r[2], r[3], 60, 33); var n = 0
        for (q in 0 until 60 * 33) { val a = b[q * 3].toInt() and 255; val e = b[q * 3 + 1].toInt() and 255; val c = b[q * 3 + 2].toInt() and 255; if (a > 165 && e < 150 && a - e > 60 && a - c > 45) n++ }; return n > 60 * 33 * .3f }

    /** Капля под часами: 2 или 3 — эликсир идёт вдвое или втрое быстрее, 1 — капли нет, 0 — не разобрать. */
    fun boost(f: Frame, g: Geo): Int { val r = g.top(320, 80, 354, 112); val w = 68; val h = 64; val b = f.grab(r[0], r[1], r[2], r[3], w, h); val white = BooleanArray(w * h); var p = 0
        for (q in 0 until w * h) { val a = b[q * 3].toInt() and 255; val e = b[q * 3 + 1].toInt() and 255; val c = b[q * 3 + 2].toInt() and 255; if (a > 130 && c > 150 && e < 100 && c - e > 90) p++; white[q] = min(min(a, e), c) > 170 }
        if (p < w * h * .05f) return 1; if (p < w * h * .18f) return 0
        // Низ цифры — последняя строка, где белого много. Внизу у двойки закрашена левая сторона, у тройки — правая.
        var low = -1; for (y in 0 until h) { var n = 0; for (x in 13..57) if (white[y * w + x]) n++; if (n >= 8) low = y }
        if (low < 20) return 0; var left = 0; var right = 0; for (y in low - 12..low - 5) { for (x in 36..41) if (white[y * w + x]) left++; for (x in 51..57) if (white[y * w + x]) right++ }
        return if (left > right + 8) 2 else if (right > left + 8) 3 else 0 }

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

    /** Числа над башнями, в которых сеть не уверена: им верим, только если их подтверждает полоса здоровья. */
    val weak = IntArray(6) { -1 }
    /** Здоровье шести башен; −1 — число не видно. Второе — видна ли полоса здоровья. */
    fun towers(f: Frame, g: Geo, which: IntArray = ALL): Pair<IntArray, BooleanArray> {
        val bx = TOWERS.map { g.field(it[0], it[1], it[2], it[3]) }; val sz = TOWERS.map { intArrayOf(it[2] - it[0], it[3] - it[1]) }; val hp = IntArray(6) { -1 }
        weak.fill(-1); val got = crops(Digits.TOWER, f, which.map { bx[it] }, which.map { sz[it] }).map { Ctc.read(it, Digits.TOWER.chars) }
        for ((q, i) in which.withIndex()) { val (s, c) = got[q]; if (s.length in 1..5) if (c >= SURE) hp[i] = s.toInt() else if (c >= .35f) weak[i] = s.toInt() }
        // Кого в этот раз не смотрели, о том ничего и не утверждаем: полоса «видна».
        val bar = BooleanArray(6) { i -> if (i !in which) return@BooleanArray true; val w = sz[i][0]; val h = sz[i][1]; val b = f.grab(bx[i][0], bx[i][1], bx[i][2], bx[i][3], w, h); var n = 0
            for (q in 0 until w * h) { val r = b[q * 3].toInt() and 255; val e = b[q * 3 + 1].toInt() and 255; val c = b[q * 3 + 2].toInt() and 255; if (if (i >= 3) r > 170 && e < 110 && c in 61..169 && r - c > 60 else c > 190 && r < 130 && e > 110 && c - r > 90) n++ }; n >= .03f * w * h }
        return hp to bar
    }

    /**
     * Полоса здоровья каждой боковой башни: насколько закрашена, 0..1 (−1 — не видно), и стоит ли башня вообще. Полоса — это строка, где
     * слева закрашено, а справа тёмная пустота. Красная дорога, черепица и обломки такой строки не дают, поэтому упавшую башню видно сразу.
     */
    fun bars(f: Frame, g: Geo): Pair<FloatArray, BooleanArray> { val up = BooleanArray(6); val n = 66; val on = IntArray(n + 1); val off = IntArray(n + 1)
        val part = FloatArray(6) { i -> if (i % 3 == 2) return@FloatArray king(f, g, i >= 3).also { up[i] = it >= 0f }
            // Полосы у разных обликов башен висят на разной высоте: у чужих высоких башен ниже, у своих — выше. Своих бот искал слишком низко и на половине арен не видел их вовсе.
            val x = if (i % 3 == 0) 79.3f else 260.7f; val y = if (i >= 3) 123.4f else 419f; var top = 0; var cut = 0; var best = 0f
            for (row in (if (i >= 3) -13..13 else -17..8)) { val py = g.sy((y + row * .5f - Geo.GY) / Geo.GH).toInt().coerceIn(0, f.h - 1)
                for (q in 0 until n) { val p = f.px[py * f.w + g.sx((x + q * .58f - Geo.GX) / Geo.GW).toInt().coerceIn(0, f.w - 1)]; val r = p shr 16 and 255; val v = p shr 8 and 255; val c = p and 255
                    on[q + 1] = on[q] + if (if (i >= 3) r - v > 95 && r > 165 && c - v > 18 else c > 185 && v > 140 && c - r > 50) 1 else 0
                    off[q + 1] = off[q] + if (if (i >= 3) r in 46..140 && v < 75 && c < 130 && r - v > 12 else c < 150 && r < 80 && v < 110 && c - r > 10) 1 else 0 }
                // Тёмная кромка полосы — тоже ровная строка, но закрашенного в ней нет.
                for (q in 0..n) { val z = on[q] + off[n] - off[q]; val a = z + .15f * q; if (a > best) { best = a; top = z; cut = q } } }
            up[i] = top >= n * .6f; if (top < n * .85f) -1f else cut / n.toFloat() }
        return part to up }

    /** Полоса короля: появляется после первого удара, она длиннее, в жёлтой рамке, а пустая часть у неё серая. После удара закрашенная часть на миг белеет. */
    private fun king(f: Frame, g: Geo, foe: Boolean): Float {
        val n = 60; val y = if (foe) 59.2f else 500.5f; val on = IntArray(n + 1); val off = IntArray(n + 1); var top = 0; var cut = 0
        for (row in (if (foe) -4..4 else -12..6)) { val py = g.sy((y + row * .5f - Geo.GY) / Geo.GH).toInt().coerceIn(0, f.h - 1)
            for (q in 0 until n) { val p = f.px[py * f.w + g.sx((165.6f + q * .82f - Geo.GX) / Geo.GW).toInt().coerceIn(0, f.w - 1)]; val r = p shr 16 and 255; val v = p shr 8 and 255; val c = p and 255
                val white = r > 225 && v > 225 && c > 225; val full = if (foe) r > 165 && r - v > 95 && c - v > 18 else c > 185 && v > 135 && c - r > 50
                on[q + 1] = on[q] + if (white || full) 1 else 0; off[q + 1] = off[q] + if (r in 55..150 && abs(r - v) < 34 && r - c in -12..52) 1 else 0 }
            for (q in 0..n) { val z = on[q] + off[n] - off[q]; if (z > top) { top = z; cut = q } } }
        return if (top < n * .9f) -1f else cut / n.toFloat() }

    /** Чьи картинки сеть вообще может назвать: имя карты у нас → номера картинок (обычная и эволюция). Пусто — [Names.BLANK]. */
    private val arts: Map<String, IntArray> = names.indices.groupBy { Names.card(names[it]) }.filterKeys { it != null }.map { it.key!! to it.value.toIntArray() }.toMap()
    val cards: List<String> = arts.keys.toList(); private val rows = cards.map { arts.getValue(it) }.toTypedArray()

    /** Сходство каждой вырезки с каждой из [cards]. */
    fun match(f: Frame, boxes: List<FloatArray>): Array<FloatArray> {
        val one = 56 * 72 * 3; val b = ByteArray(boxes.size * one); for ((i, r) in boxes.withIndex()) f.grab(r[0], r[1], r[2], r[3], 56, 72, b, one * i)
        return nets.cards(boxes.size, b).map { u -> FloatArray(rows.size) { c -> var m = -1f; for (k in rows[c]) { val v = vecs[k]; var s = 0f; for (q in v.indices) s += v[q] * u[q]; if (s > m) m = s }; m } }.toTypedArray()
    }
    /** Насколько уверенно в руке видны карты: по этому подгоняем панель. */
    fun handScore(f: Frame, g: Geo): Float = match(f, (0..3).map { g.card(it) }).map { it.max() }.sortedDescending().take(3).sum()
}

/**
 * Рука бота. Колоду никто не вводит: карты узнаются среди всех карт игры, а колода набирается сама. В начале боя видно пять карт
 * (четыре в руке и следующую), остальные три показываются после первых же ходов.
 */
class Hand(private val hud: Hud) {
    companion object { const val EMPTY = -1; private const val SURE = .72f }
    private val names = hud.cards; private val blank = names.indexOf(Names.BLANK)
    /** Карта в каждом месте (номер в [Hud.cards]) или [EMPTY]. */
    val slot = IntArray(4) { EMPTY }; var next = EMPTY; private set
    /** Узнанные карты колоды и сколько раз каждую видели. */
    private val seen = LinkedHashMap<Int, Int>(); private val doubt = IntArray(5) { -2 }; private val run = IntArray(5); private val dark = IntArray(5); private val times = IntArray(5); private var turn = 0
    /** Колода, которую вписал игрок: выбираем только из неё. Если на экране уверенно видны две чужие карты, вписали не то, и мы её забываем. */
    private var own: Set<Int>? = null; private val alien = HashSet<Int>(); /** Сколько раз подряд на месте карты колоды видели чужую. */ private val guest = HashMap<Int, Int>()
    /** Вписанная колода не совпала с тем, что на экране. */
    var wrong = false; private set
    val deck: List<String> get() = (own?.toList() ?: seen.entries.sortedByDescending { it.value }.take(8).map { it.key }).map { names[it] }
    /** Место, откуда только что сыграли карту: его смотрим каждый кадр. */
    var hot = -1
    fun name(i: Int) = if (slot[i] < 0) null else names[slot[i]]
    val nextName get() = if (next < 0) null else names[next]
    fun reset(deck: List<String>? = null) { slot.fill(EMPTY); next = EMPTY; seen.clear(); alien.clear(); guest.clear(); wrong = false; doubt.fill(-2); run.fill(0); dark.fill(0); times.fill(0); own = deck?.map { names.indexOf(it) }?.toSet()?.takeIf { it.size == 8 && -1 !in it } }

    /** Смотрит на руку. Чтобы не тратить время, уверенно узнанные карты перепроверяет по одной за кадр. */
    fun look(f: Frame, g: Geo) {
        turn++; val who = (0..4).filter { i -> if (i == 4) next < 0 || turn % 3 == 0 else slot[i] < 0 || times[i] < 2 || turn % 4 == i || hot == i }
        val m = hud.match(f, who.map { if (it == 4) g.next() else g.card(it) })
        for ((q, i) in who.withIndex()) put(i, m[q])
    }
    /** [v] — сходство вырезки с каждой картой. */
    fun put(i: Int, v: FloatArray) {
        var o = own; var odd = false; if (o != null && i < 4) { val top = v.indices.maxByOrNull { v[it] }!!; var near = 0f; for (k in o) near = max(near, v[k])
            // Картинка похожа не на карты вписанной колоды, а на другую. Одной такой хватит, если она держится; до решения место считаем неизвестным.
            // Раньше уверенных (0,85) должно было быть две разных, и одна чужая карта жила весь бой под именем своей.
            if (top != blank && top !in o && v[top] >= .66f && v[top] - near >= .12f) { odd = true; if (v[top] >= .85f) alien += top; val n = (guest[top] ?: 0) + 1; guest[top] = n
                if (n < 4 && alien.size < 2) { slot[i] = EMPTY; return }; own = null; o = null; wrong = true; seen.clear(); run.fill(0) } }
        val full = o == null && seen.count { it.value >= 3 } >= 8; fun w(k: Int) = v[k] + (if (k in seen) .08f else 0f) - (if (full && k !in seen && k != blank) .25f else 0f)
        var b = -1; var c = -1f; for (k in v.indices) if ((o == null || k in o || k == blank) && (b < 0 || w(k) > w(b))) b = k
        for (k in v.indices) if (k != b && (o == null || k in o || k == blank) && v[k] > c) c = v[k]
        val gap = v[b] - c; if (doubt[i] == b) run[i]++ else { doubt[i] = b; run[i] = 1 }
        if (b == blank && v[b] >= .7f) { set(i, EMPTY); times[i] = 0; dark[i] = 0; return }
        val sure = b != blank && if (o != null || k(b)) v[b] >= .5f && gap > (if (k(b)) 0f else .1f) else v[b] >= .82f && gap > .1f || v[b] >= SURE && gap > .1f && run[i] >= 2 || v[b] >= .58f && gap > .14f && run[i] >= 4
        if (sure) { dark[i] = 0; keep(i, b); return }
        // Незнакомая картинка держится, а из вписанной колоды не показалась ровно одна карта: значит, это она в новом оформлении.
        dark[i]++; val left = if (i < 4 && !odd) o?.filter { (seen[it] ?: 0) < 2 } else null; if (left != null && left.size == 1 && dark[i] >= 5 && v[blank] < .6f && slot.none { it == left[0] }) set(i, left[0])
    }
    private fun keep(i: Int, b: Int) { if (cur(i) == b) times[i]++ else { set(i, b); times[i] = 1 }; seen.merge(b, 1, Int::plus) }
    private fun k(c: Int) = c in seen
    private fun cur(i: Int) = if (i == 4) next else slot[i]
    private fun set(i: Int, c: Int) { if (i == 4) next = c else slot[i] = c }
}

/** Войско на одном кадре. */
class Spot(@JvmField val side: Int, @JvmField val x: Float, @JvmField val y: Float, @JvmField val p: Float, /** Логит каждого имени. */ @JvmField val name: FloatArray,
    /** Значок уровня над войском: 1 — цвет той же стороны, −1 — другой, 0 — значка не видно. */ @JvmField val mark: Int = 1,
    /** Как здесь выглядит пустая арена, ещё не известно: может быть, это рисунок. */ @JvmField val blind: Boolean = false,
    /** Сколько здоровья осталось, по полосе над войском: от 0 до 1; 1 — полосы нет, войско целое; −1 — не видно. */ @JvmField val hp: Float = -1f,
    /** Насколько вторая сеть не уверена в имени: 1 − вероятность лучшего ответа; −1 — её не спрашивали. */ @JvmField val odd: Float = -1f)

object Look {
    private fun logit(p: Float) = Math.log((p.coerceIn(1e-6f, 1 - 1e-6f) / (1 - p.coerceIn(1e-6f, 1 - 1e-6f))).toDouble()).toFloat()
    /** Вершины карты «здесь войско», не слабее [min]. Башни не путаем с войсками: [towers] — какие ещё стоят. */
    fun spots(s: Seen, min: Float, towers: BooleanArray): List<Spot> {
        val out = ArrayList<Spot>()
        for (side in 0..1) for (y in 0 until 32) for (x in 0 until 18) { val p = s.here[side * 576 + y * 18 + x]; if (p < min) continue
            var top = true; var sx = 0f; var sy = 0f; var sw = 0f
            for (dy in -1..1) for (dx in -1..1) { val a = x + dx; val b = y + dy; if (a !in 0..17 || b !in 0..31) continue; val q = s.here[side * 576 + b * 18 + a]; if (q > p) top = false; sx += q * a; sy += q * b; sw += q }
            if (!top || (s.here[(1 - side) * 576 + y * 18 + x] > p)) continue
            val c = y * 18 + x
            // Вершина карты «здесь войско» и лучшая клетка для имени часто соседние, поэтому имя берём пополам: своя клетка и лучшая вокруг.
            val n = if (s.prob.isEmpty()) FloatArray(Names.N) else FloatArray(Names.N) { k -> val u = if (k < Names.HEADS) k else Names.STAND; val own = max(s.prob[u * 2 * 576 + c], s.prob[(u * 2 + 1) * 576 + c]); var near = own
                for (dy in -1..1) for (dx in -1..1) { val a = x + dx; val b = y + dy; if (a !in 0..17 || b !in 0..31) continue; val o = b * 18 + a; near = max(near, max(s.prob[u * 2 * 576 + o], s.prob[(u * 2 + 1) * 576 + o])) }
                (logit(own) + logit(near)) / 2f + s.fix[u * 576 + c] }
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

    /** Подходит ли готовая разметка: читаются часы, эликсир и числа над башнями. */
    fun fits(f: Frame, g: Geo): Boolean { val (t, c) = hud.clockText(f, g); if (c < .9f || Hud.clock(t) < 0f || hud.elixir(f, g) < 0) return false; score = towers(f, g); return score >= 4f }
    private fun towers(f: Frame, q: Geo): Float { val (hp, bar) = hud.towers(f, q); var s = 0f; for (i in intArrayOf(0, 1, 3, 4)) { if (hp[i] in 100..9999) s += 1f; if (bar[i]) s += .25f }; if (hp[0] > 500 && hp[0] == hp[1]) s += 1f; if (hp[3] > 500 && hp[3] == hp[4]) s += 1f; return s }

    /** Сколько башен читается с такой разметкой. */
    fun rate(f: Frame, g: Geo) = towers(f, g)
    /** null — на кадре нет боя. */
    fun run(f: Frame, base: Geo = Geo.guess(f.w, f.h)): Geo? {
        val k = base.k; val clocks = (-12..45 step 3).map { base.copy(clock = it * k) }; val ct = hud.clocks(f, clocks)
        val good = ct.indices.filter { Hud.clock(ct[it].first) >= 0f && ct[it].second >= .9f }; if (good.isEmpty()) { note = "не вижу часов"; return null }
        // Середина удачных сдвигов.
        var g = base.copy(clock = clocks[good[good.size / 2]].clock); var bh = -1e9f; var at = 0f
        for (d in -3..39 step 3) { val q = g.copy(hud = d * k); if (hud.elixir(f, q) < 0) continue; val s = hud.handScore(f, q) - abs(d) * .003f; if (s > bh) { bh = s; at = d.toFloat() } }
        if (bh < -1e8f) { note = "часы вижу, полосу эликсира — нет"; return null }
        g = g.copy(hud = at * k)
        // Сначала крупно, потом вокруг лучшего.
        val tried = ArrayList<Pair<Geo, Float>>(); fun look(tw: Float, ay: Float) { val q = Geo.of(f.w, f.h, tw, ay, g.hud, g.clock).copy(nx = g.nx); tried += q to towers(f, q) - .5f * abs(q.ay - base.ay) / q.th - .25f * abs(q.tw - base.tw) / base.tw * 9f }
        look(base.tw, base.ay)
        if (tried[0].second < 5f) for (a in 0..4) for (b in 0..10) look(f.w * (.0445f + a * .0022f), f.h * (.088f + b * .006f))
        val c = tried.maxByOrNull { it.second }!!.first; for (a in -1..1) for (b in -2..2) if (a != 0 || b != 0) look(c.tw + a * f.w * .0009f, c.ay + b * f.h * .0025f)
        val m = tried.maxOf { it.second }; score = m; if (m < 1.6f) { note = "не вижу чисел над башнями"; return null }
        val top = tried.filter { it.second >= m - .35f }.map { it.first }; val tw = top.map { it.tw }.average().toFloat(); val ay = top.map { it.ay }.average().toFloat()
        var best = Geo.of(f.w, f.h, tw, ay, g.hud, g.clock).copy(nx = g.nx); if (towers(f, best) < m - 1f) best = c
        note = "масштаб %.4f, верх поля %.4f, панель %+.0f, часы %+.0f, башни %.1f, карты %.2f".format(java.util.Locale.US, best.tw / f.w, best.ay / f.h, best.hud / k, best.clock / k, m, bh / 3)
        return best
    }
}
