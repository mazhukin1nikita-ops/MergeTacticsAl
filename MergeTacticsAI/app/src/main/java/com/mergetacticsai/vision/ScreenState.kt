package com.mergetacticsai.vision

import android.graphics.Bitmap
import com.mergetacticsai.map.HexCell
import kotlin.math.abs

/**
 * Состояние экрана в 12-м сезоне: фаза, готовность магазина, звёзды и окно награды.
 * Пороги проверены на записи матчей 12-го сезона (два матча, 625 с), доли экрана те же, что в [ScreenRegions].
 */
object ScreenState {
    private class Px(val d: IntArray, val w: Int, val h: Int)

    private fun grab(b: Bitmap, l: Float, t: Float, r: Float, bt: Float): Px {
        val x = (l * b.width).toInt().coerceIn(0, b.width - 1); val y = (t * b.height).toInt().coerceIn(0, b.height - 1)
        val w = ((r - l) * b.width).toInt().coerceIn(1, b.width - x); val h = ((bt - t) * b.height).toInt().coerceIn(1, b.height - y)
        val d = IntArray(w * h); b.getPixels(d, 0, w, x, y, w, h)
        return Px(d, w, h)
    }

    private fun r(c: Int) = (c shr 16) and 255
    private fun g(c: Int) = (c shr 8) and 255
    private fun b(c: Int) = c and 255

    /**
     * Доля «человечка» у счётчика N/M. Он белый, пока на поле есть место, и полупрозрачный, когда поле заполнено (6/6):
     * прежняя проверка видела только белый и считала, что с полным полем расстановка закончилась.
     */
    fun deployIcon(bmp: Bitmap): Float {
        val p = grab(bmp, 0.398f, 0.3875f, 0.4676f, 0.4271f)
        var n = 0
        for (c in p.d) {
            val mx = maxOf(r(c), g(c), b(c)); val mn = minOf(r(c), g(c), b(c))
            // Светлее и бледнее травы, без красного и синего оттенка.
            if (mx > 130 && (mx - mn) * 100 < 42 * mx && g(c) >= r(c) - 12 && g(c) >= b(c) - 12) n++
        }
        return n.toFloat() / p.d.size
    }

    /** На поле есть место: счётчик N/M ярко-белый (около 0,37 точек), у заполненного поля он серый (0). */
    fun hasRoom(bmp: Bitmap): Boolean {
        val p = grab(bmp, 0.398f, 0.3875f, 0.4676f, 0.4271f)
        return p.d.count { minOf(r(it), g(it), b(it)) > 200 } > p.d.size * 0.15f
    }

    fun isDeploy(bmp: Bitmap): Boolean = deployIcon(bmp) in 0.2f..0.62f

    /** Доля синей ткани по краю места карточки: у готовой карточки её нет, при анимации видно фон магазина. */
    private fun cloth(bmp: Bitmap, i: Int): Float {
        val cx = ScreenRegions.cardX[i]
        val p = grab(bmp, cx - 0.072f, 0.885f, cx + 0.072f, 0.965f)
        val e = (p.w / 11).coerceAtLeast(2); var n = 0; var all = 0
        for (y in 0 until p.h) for (x in 0 until p.w) {
            if (x >= e && x < p.w - e && y >= e && y < p.h - e) continue
            all++
            val c = p.d[y * p.w + x]
            if (b(c) > 150 && b(c) - r(c) > 60 && r(c) in 41..129 && g(c) in 71..149) n++
        }
        return n.toFloat() / all
    }

    /** Все три карточки лежат на месте. Пока они вылетают или спрятаны, распознавать и нажимать нельзя. */
    fun shopReady(bmp: Bitmap): Boolean = (0..2).all { cloth(bmp, it) < 0.15f }

    private class Bar(val x0: Int, val y0: Int, val x1: Int, val y1: Int)

    /** Синие полоски здоровья в строках кадра. Размеры в пикселях эталона 1080x2400. */
    private fun bars(bmp: Bitmap, refTop: Float, refBottom: Float): List<Bar> {
        val p = grab(bmp, 0f, refTop / 2400f, 1f, refBottom / 2400f)
        val top = (refTop / 2400f * bmp.height).toInt()
        val sx = 1080f / bmp.width; val sy = 2400f / bmp.height
        val m = BooleanArray(p.d.size) { BarScanner.isOwn(p.d[it]) }
        val st = IntArray(m.size); val out = ArrayList<Bar>()
        for (s in m.indices) {
            if (!m[s]) continue
            var sp = 0; st[sp++] = s; m[s] = false
            var a = p.w; var c = -1; var t = p.h; var u = -1
            while (sp > 0) {
                val q = st[--sp]; val x = q % p.w; val y = q / p.w
                if (x < a) a = x; if (x > c) c = x; if (y < t) t = y; if (y > u) u = y
                if (x > 0 && m[q - 1]) { m[q - 1] = false; st[sp++] = q - 1 }
                if (x < p.w - 1 && m[q + 1]) { m[q + 1] = false; st[sp++] = q + 1 }
                if (y > 0 && m[q - p.w]) { m[q - p.w] = false; st[sp++] = q - p.w }
                if (y < p.h - 1 && m[q + p.w]) { m[q + p.w] = false; st[sp++] = q + p.w }
            }
            val w = (c - a + 1) * sx
            // Синий плюмаж или предмет под полоской слипается с ней: оставляем только верх нужной высоты.
            if (w in 80f..104f && (u - t + 1) * sy > 36f) u = t + (22f / sy).toInt()
            val h = (u - t + 1) * sy
            if (w in 55f..140f && h in 8f..36f && w >= 2 * h) out.add(Bar(a, t + top, c + 1, u + 1 + top))
        }
        return out
    }

    /** Звёзды слева от полоски: красная — 1, серебряная — 2, золотая — 3, бело-розовая — 4. 0 — не видно. */
    private fun stars(bmp: Bitmap, x: Int, y0: Int, y1: Int): Int {
        val s = bmp.width / 540f
        val l = (x - 17 * s).toInt(); val t = (y0 - 5 * s).toInt(); val w = (15 * s).toInt(); val h = (y1 - y0 + 6 * s).toInt()
        if (l < 0 || t < 0 || t + h >= bmp.height || w < 2) return 0
        val d = IntArray(w * h); bmp.getPixels(d, 0, w, l, t, w, h)
        var red = 0; var silver = 0; var gold = 0; var pink = 0
        for (c in d) {
            val r = r(c); val g = g(c); val b = b(c)
            if (r > 175 && g > 140 && r - b > 75 && r > g) gold++
            else if (r > 130 && r - g > 45) red++
            else if (minOf(r, g, b) > 115 && maxOf(r, g, b) - minOf(r, g, b) < 45) { if (r > g + 6) pink++ else silver++ }
        }
        val need = d.size / 14
        val best = maxOf(red, silver, gold, pink)
        return when { best < need -> 0; best == gold -> 3; best == red -> 1; best == silver -> 2; else -> 4 }
    }

    /** Ваши войска на поле: клетка → звёзды (0, если звёзды прикрыты). */
    fun field(bmp: Bitmap): Map<HexCell, Int> {
        val sx = 1080f / bmp.width; val sy = 2400f / bmp.height
        return BitmapBars.field(bmp).associate { f ->
            f.cell to stars(bmp, ((f.cx - f.w / 2) / sx).toInt(), ((f.cy - f.h / 2) / sy).toInt(), ((f.cy + f.h / 2) / sy).toInt())
        }
    }

    /** Звёзды войск на скамейке по слотам, 0 — не видно. В расстановке звёзды рисуются у полоски, а не под войском. */
    fun benchStars(bmp: Bitmap): IntArray {
        val out = IntArray(5)
        for (q in bars(bmp, 1735f, 1850f)) {
            val c = (q.x0 + q.x1) / 2f / bmp.width - 0.018f
            val i = (0 until 5).minByOrNull { abs(ScreenRegions.benchX[it] - c) }!!
            if (abs(ScreenRegions.benchX[i] - c) < 0.06f) stars(bmp, q.x0, q.y0, q.y1).let { if (it > 0) out[i] = it }
        }
        return out
    }

    /** В каких слотах скамейки стоит войско: над каждым в расстановке висит синяя полоска здоровья. */
    fun benchBars(bmp: Bitmap): BooleanArray {
        val out = BooleanArray(5)
        for (q in bars(bmp, 1735f, 1850f)) {
            val c = (q.x0 + q.x1) / 2f / bmp.width - 0.018f
            val i = (0 until 5).minByOrNull { abs(ScreenRegions.benchX[it] - c) }!!
            if (abs(ScreenRegions.benchX[i] - c) < 0.06f) out[i] = true
        }
        return out
    }

    /**
     * Занятые слоты скамейки. Слот без дерева ещё не значит войско: модификаторы раунда («Скамейка Пандоры», «Эхо-скамейка»)
     * подсвечивают пустой правый слот синим, а при покупке над скамейкой пролетает золотая вспышка.
     */
    fun benchOccupied(bmp: Bitmap): BooleanArray {
        val bar = benchBars(bmp)
        return BooleanArray(5) { bar[it] && PixelOps.woodFraction(bmp, it) < 0.9f }
    }

    /** Слот подсвечен модификатором: синяя плитка вместо дерева. */
    fun glowSlot(bmp: Bitmap, slot: Int): Boolean {
        val cx = ScreenRegions.benchX[slot]
        val p = grab(bmp, cx - 0.0519f, 0.7854f, cx + 0.0519f, 0.8188f)
        return p.d.count { b(it) > 115 && b(it) > r(it) && b(it) - g(it) > 20 } > p.d.size * 0.4f
    }

    /** Наша скамейка на экране: дерево хотя бы в трёх слотах, подсвеченный слот тоже считается. */
    fun ownBench(bmp: Bitmap, need: Int): Boolean {
        var wood = 0; var glow = 0
        for (i in 0 until 5) if (PixelOps.woodFraction(bmp, i) >= 0.15f) wood++ else if (glowSlot(bmp, i)) glow++
        return wood >= 3 && wood + glow >= need
    }

    /**
     * Видна ли арена. Скамейку соперника в бою закрывает дым, поэтому смотрим и на свою: иначе бой принимался за конец матча,
     * и запись одной катки рвалась на части.
     */
    fun arenaVisible(bmp: Bitmap): Boolean = ownBench(bmp, 3) || (enemyBench(bmp) && grass(bmp))

    /** Зелёное поле. На заставке загрузки есть «скамейка» из тёплых цветов, но нет травы: без этой проверки две катки сливались в одну. */
    private fun grass(bmp: Bitmap): Boolean {
        val p = grab(bmp, 0.2f, 0.40f, 0.8f, 0.75f)
        return p.d.count { g(it) > 90 && g(it) > r(it) + 8 && g(it) > b(it) + 40 } > p.d.size * 0.3f
    }

    private fun enemyBench(bmp: Bitmap): Boolean {
        val p = grab(bmp, 0.287f, 0.31f, 0.843f, 0.343f)
        var n = 0
        for (c in p.d) {
            val mx = maxOf(r(c), g(c), b(c)); val d = mx - minOf(r(c), g(c), b(c))
            if (r(c) > g(c) && g(c) > b(c) && mx > 100 && d * 10 > mx * 2 && d * 100 < mx * 72) n++
        }
        return n > p.d.size / 5
    }

    /** Сколько времени фазы осталось, 0..1: голубая полоса у нижнего края экрана. */
    fun timeLeft(bmp: Bitmap): Float {
        val p = grab(bmp, 0f, 0.990f, 1f, 0.996f)
        val y = p.h / 2
        var last = -1
        for (x in 0 until p.w) { val c = p.d[y * p.w + x]; if (b(c) > 190 && g(c) > 150 && r(c) < 130) last = x }
        return (last + 1f) / p.w
    }

    /** Центры двух наград в окне задания, доли экрана. */
    val rewardY = floatArrayOf(0.435f, 0.575f)
    const val REWARD_X = 0.6f

    /** Открыто ли окно выбора награды: красный крестик справа вверху и две цветные плашки. */
    fun rewardOpen(bmp: Bitmap): Boolean {
        val p = grab(bmp, 0.86f, 0.343f, 0.915f, 0.372f)
        val red = p.d.count { r(it) > 170 && g(it) < 80 && b(it) < 90 }.toFloat() / p.d.size
        val q = grab(bmp, 0.22f, 0.50f, 0.80f, 0.512f)
        val dark = q.d.count { maxOf(r(it), g(it), b(it)) < 110 && b(it) >= g(it) - 5 }.toFloat() / q.d.size
        return red > 0.25f && dark > 0.6f
    }

    /** Награда [i] нарисована карточкой в рамке (войско, +1 к команде), а не предметом: предмет бот надеть не умеет. */
    fun rewardFramed(bmp: Bitmap, i: Int): Boolean {
        val y = if (i == 0) 0.40f else 0.538f
        fun edge(l: Float): Boolean {
            val p = grab(bmp, l, y, l + 0.05f, y + 0.06f)
            return (0 until p.w).any { x -> (0 until p.h).count { k -> maxOf(r(p.d[k * p.w + x]), g(p.d[k * p.w + x]), b(p.d[k * p.w + x])) < 60 } > p.h * 0.8f }
        }
        return edge(0.185f) && edge(0.345f)
    }
}
