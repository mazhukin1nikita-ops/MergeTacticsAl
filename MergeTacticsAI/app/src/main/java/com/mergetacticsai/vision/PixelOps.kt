package com.mergetacticsai.vision

import android.graphics.Bitmap
import android.graphics.Color
import com.mergetacticsai.ai.Point
import kotlin.math.abs

/** Локальное распознавание по цвету. Пороги подобраны по скриншотам 1080x2400 и работают в долях экрана. */
object PixelOps {
    private class Px(val data: IntArray, val w: Int, val h: Int)

    private fun grab(bmp: Bitmap, l: Float, t: Float, r: Float, b: Float): Px {
        val x = (l * bmp.width).toInt().coerceIn(0, bmp.width - 1)
        val y = (t * bmp.height).toInt().coerceIn(0, bmp.height - 1)
        val w = ((r - l) * bmp.width).toInt().coerceIn(1, bmp.width - x)
        val h = ((b - t) * bmp.height).toInt().coerceIn(1, bmp.height - y)
        val d = IntArray(w * h)
        bmp.getPixels(d, 0, w, x, y, w, h)
        return Px(d, w, h)
    }

    /** Доля «деревянных» пикселей в слоте скамейки: ~1.0 — пусто, меньше 0.9 — там юнит. */
    fun woodFraction(bmp: Bitmap, slot: Int): Float {
        val cx = ScreenRegions.benchX[slot]
        val px = grab(bmp, cx - 0.0519f, 0.7854f, cx + 0.0519f, 0.8188f)
        val hsv = FloatArray(3)
        var n = 0
        for (c in px.data) {
            Color.colorToHSV(c, hsv)
            if (hsv[0] in 10f..40f && hsv[1] in 0.2f..0.7f && hsv[2] > 0.5f) n++
        }
        return n.toFloat() / px.data.size
    }

    /** Значок человечка у счётчика «N/M»: виден только в фазе расстановки (доля ≈0.4, иначе ≈0). */
    fun deployIconFraction(bmp: Bitmap): Float {
        val px = grab(bmp, 0.398f, 0.3875f, 0.4676f, 0.4271f)
        var n = 0
        for (c in px.data) {
            val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
            val mx = maxOf(r, g, b); val mn = minOf(r, g, b)
            if (mn > 120 && mx - mn < 45) n++
        }
        return n.toFloat() / px.data.size
    }

    /**
     * Голубой шар с «?» — награда за задание (3, 20, 45 слияний). Висит над полем, часто прямо поверх войск или у левого края,
     * поэтому ищем его по цвету, а не вместе с обычными сферами.
     */
    fun findQuestOrb(bmp: Bitmap): Point? {
        val x0 = (0.09f * bmp.width).toInt(); val y0 = (0.38f * bmp.height).toInt()
        val w = (0.85f * bmp.width).toInt(); val h = (0.39f * bmp.height).toInt()
        val px = IntArray(w * h); bmp.getPixels(px, 0, w, x0, y0, w, h)
        val s = (bmp.width / 270).coerceAtLeast(1); val gw = w / s; val gh = h / s
        val m = BooleanArray(gw * gh) { i ->
            val c = px[(i / gw * s) * w + i % gw * s]
            val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
            // Полоски здоровья синее (зелёного заметно меньше), трава — без синего.
            r < 120 && b > 110 && b - r > 90 && g * 100 > b * 78 && g < b + 12
        }
        val st = IntArray(m.size); val k = 270f / (bmp.width / s)
        for (q0 in m.indices) {
            if (!m[q0]) continue
            var sp = 0; st[sp++] = q0; m[q0] = false
            var a = gw; var c = 0; var t = gh; var d = 0; var n = 0
            while (sp > 0) {
                val q = st[--sp]; val x = q % gw; val y = q / gw; n++
                if (x < a) a = x; if (x > c) c = x; if (y < t) t = y; if (y > d) d = y
                if (x > 0 && m[q - 1]) { m[q - 1] = false; st[sp++] = q - 1 }
                if (x < gw - 1 && m[q + 1]) { m[q + 1] = false; st[sp++] = q + 1 }
                if (y > 0 && m[q - gw]) { m[q - gw] = false; st[sp++] = q - gw }
                if (y < gh - 1 && m[q + gw]) { m[q + gw] = false; st[sp++] = q + gw }
            }
            val bw = (c - a + 1) * k; val bh = (d - t + 1) * k
            if (bw in 26f..33f && bh in 24f..32f && n > (c - a + 1) * (d - t + 1) * 0.48f)
                return Point((x0 + (a + c + 1) * s / 2f) / bmp.width, (y0 + (t + d + 1) * s / 2f) / bmp.height)
        }
        return null
    }

    /**
     * Шары с вопросом: награда, которой не хватило места на скамейке, ждёт на поле, пока её не тронут. Цвет — ступень награды:
     * голубой, оранжевый, фиолетовый. Ищем круг одного цвета диаметром 60 точек (при ширине 540), вокруг которого этого цвета нет, —
     * поэтому стоящие вплотную войска и второй шар не мешают. На восьми записях найдены все, ложных дольше одного кадра нет.
     */
    fun findSpheres(bmp: Bitmap): List<Point> {
        val k = bmp.width / 540f; val x0 = (40 * k).toInt(); val y0 = (440 * k).toInt(); val w = (470 * k).toInt(); val h = (500 * k).toInt().coerceAtMost(bmp.height - y0)
        val px = IntArray(w * h); bmp.getPixels(px, 0, w, x0, y0, w, h)
        val gw = 157; val gh = 166; val st = 3 * k
        val col = ByteArray(gw * gh) { i ->
            val x = ((i % gw) * st).toInt(); val y = ((i / gw) * st).toInt()
            if (x >= w || y >= h) 0 else {
                val c = px[y * w + x]; val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
                (if (r - g > 28 && b - g > 38 && b >= r - 25) 1 else if (r - g > 8 && r - b > 75 && g - b > 25) 2 else if (b - r > 70 && g - r > 55 && b - g < 75) 3 else 0).toByte()
            }
        }
        val out = ArrayList<Point>(); val best = ArrayList<Float>()
        for (cy in 9 until gh - 9) for (cx in 9 until gw - 9) {
            val c = col[cy * gw + cx].toInt()
            // Центр закрывает знак вопроса того же цвета, поэтому пустой центр — точно не шар.
            if (c == 0 || SPHERE_PROBE.any { (dx, dy) -> col[(cy + dy) * gw + cx + dx].toInt() != c }) continue
            var n = 0; var all = 0; var rim = 0; var ring = 0
            for (dy in -12..12) for (dx in -12..12) {
                val d = dx * dx + dy * dy
                if (d <= 81) { all++; if (col[(cy + dy).coerceIn(0, gh - 1) * gw + (cx + dx).coerceIn(0, gw - 1)].toInt() == c) n++ }
                else if (d in 128..161) { ring++; if (cy + dy in 0 until gh && cx + dx in 0 until gw && col[(cy + dy) * gw + cx + dx].toInt() == c) rim++ }
            }
            val q = n.toFloat() / all - 0.6f * rim / ring
            if (n < all * 0.9f || rim > ring * 0.2f) continue
            val x = cx * 3f; val y = cy * 3f
            val near = out.indices.firstOrNull { abs(out[it].x - x) < 34 && abs(out[it].y - y) < 34 }
            if (near == null) { out += Point(x, y); best += q } else if (q > best[near]) { out[near] = Point(x, y); best[near] = q }
        }
        return out.map { Point((it.x + 40f) / 540f, (it.y + 440f) / (bmp.height / k)) }
    }
    private val SPHERE_PROBE = listOf(-7 to 0, 7 to 0, 0 to -7, 0 to 7)

    /**
     * Жёлто-зелёная сфера с эликсиром: падает на поле в начале расстановки и лежит, пока её не тронут, — часто вплотную к войску.
     * Узнаём по светлому ядру и тёмно-зелёному ободку сверху, поэтому соседние войска не мешают.
     */
    fun findElixirOrb(bmp: Bitmap): Point? {
        val x0 = (0.05f * bmp.width).toInt(); val y0 = (0.38f * bmp.height).toInt()
        val w = (0.87f * bmp.width).toInt(); val h = (0.39f * bmp.height).toInt()
        val px = IntArray(w * h); bmp.getPixels(px, 0, w, x0, y0, w, h)
        val s = (bmp.width / 270).coerceAtLeast(1); val gw = w / s; val gh = h / s
        fun at(x: Int, y: Int) = px[(y * s) * w + x * s]
        val m = BooleanArray(gw * gh) { i ->
            val c = at(i % gw, i / gw); val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
            g > 205 && r > 178 && b in 110..215 && g - b > 34 && r - g < 16
        }
        val st = IntArray(m.size); val k = 270f / (bmp.width / s)
        for (q0 in m.indices) {
            if (!m[q0]) continue
            var sp = 0; st[sp++] = q0; m[q0] = false
            var a = gw; var c = 0; var t = gh; var d = 0; var n = 0
            while (sp > 0) {
                val q = st[--sp]; val x = q % gw; val y = q / gw; n++
                if (x < a) a = x; if (x > c) c = x; if (y < t) t = y; if (y > d) d = y
                for (yy in maxOf(0, y - 1)..minOf(gh - 1, y + 1)) for (xx in maxOf(0, x - 1)..minOf(gw - 1, x + 1)) {
                    val i = yy * gw + xx
                    if (m[i]) { m[i] = false; st[sp++] = i }
                }
            }
            val bw = (c - a + 1) * k; val bh = (d - t + 1) * k
            if (bw !in 15f..33f || bh !in 10f..31f || n * k * k < bw * bh * 0.36f || bw < bh * 0.7f) continue
            // Ободок: над ядром трава темнее обычной.
            val cx = (a + c) / 2; val bot = d; var dark = 0; var all = 0
            for (dy in 19..27) for (dx in -4..4) {
                val y = bot - (dy / k).toInt(); val x = cx + (dx / k).toInt()
                if (y !in 0 until gh || x !in 0 until gw) continue
                val p = at(x, y); all++
                if (((p shr 8) and 255) in 90..172 && ((p shr 16) and 255) < ((p shr 8) and 255) - 12) dark++
            }
            if (all == 0 || dark < all * 0.33f) continue
            return Point((x0 + (cx + 0.5f) * s) / bmp.width, (y0 + (bot - 11 / k) * s) / bmp.height)
        }
        return null
    }

    /**
     * Ищет сферу любого цвета: на поле выделяются пятна, не похожие на траву, и берётся то из них,
     * что похоже на круг размером со сферу (юниты, цифры и контуры гексов под этот критерий не подходят).
     */
    fun findOrb(bmp: Bitmap): Point? {
        val bw = bmp.width; val bh = bmp.height
        val x0 = (0.1296f * bw).toInt(); val x1 = (0.8704f * bw).toInt()
        val y0 = (0.3875f * bh).toInt(); val y1 = (0.7625f * bh).toInt()
        val rw = x1 - x0; val rh = y1 - y0
        val s = (bw / 270).coerceAtLeast(1)
        val gw = rw / s; val gh = rh / s
        if (gw < 10 || gh < 10) return null
        val arr = IntArray(rw * rh)
        bmp.getPixels(arr, 0, rw, x0, y0, rw, rh)
        val n = gw * gh
        val gr = IntArray(n); val gg = IntArray(n); val gb = IntArray(n)
        for (y in 0 until gh) for (x in 0 until gw) {
            val c = arr[(y * s) * rw + x * s]
            val i = y * gw + x
            gr[i] = Color.red(c); gg[i] = Color.green(c); gb[i] = Color.blue(c)
        }
        val mr = gr.sortedArray()[n / 2]; val mg = gg.sortedArray()[n / 2]; val mb = gb.sortedArray()[n / 2]
        val fg = BooleanArray(n)
        for (i in 0 until n) {
            val dr = gr[i] - mr; val dg = gg[i] - mg; val db = gb[i] - mb
            fg[i] = dr * dr + dg * dg + db * db > 4900
        }
        val k = 1080f / bw
        val seen = BooleanArray(n)
        val queue = IntArray(n)
        var best = 0f; var bx = 0f; var by = 0f
        for (start in 0 until n) {
            if (!fg[start] || seen[start]) continue
            var head = 0; var tail = 0
            queue[tail++] = start; seen[start] = true
            var minX = gw; var maxX = 0; var minY = gh; var maxY = 0
            while (head < tail) {
                val cur = queue[head++]
                val cx = cur % gw; val cy = cur / gw
                if (cx < minX) minX = cx; if (cx > maxX) maxX = cx
                if (cy < minY) minY = cy; if (cy > maxY) maxY = cy
                if (cx > 0 && fg[cur - 1] && !seen[cur - 1]) { seen[cur - 1] = true; queue[tail++] = cur - 1 }
                if (cx < gw - 1 && fg[cur + 1] && !seen[cur + 1]) { seen[cur + 1] = true; queue[tail++] = cur + 1 }
                if (cy > 0 && fg[cur - gw] && !seen[cur - gw]) { seen[cur - gw] = true; queue[tail++] = cur - gw }
                if (cy < gh - 1 && fg[cur + gw] && !seen[cur + gw]) { seen[cur + gw] = true; queue[tail++] = cur + gw }
            }
            val w = (maxX - minX + 1) * s * k; val h = (maxY - minY + 1) * s * k
            if (w < 80f || w > 170f || h < 80f || h > 170f) continue
            val aspect = w / h
            if (aspect < 0.8f || aspect > 1.25f) continue
            val area = tail * (s * k) * (s * k)
            val circ = area / (Math.PI.toFloat() * w * h / 4f)
            if (circ >= 0.8f && circ > best) {
                best = circ
                bx = (x0 + (minX + maxX) / 2 * s).toFloat() / bw
                by = (y0 + (minY + maxY) / 2 * s).toFloat() / bh
            }
        }
        return if (best > 0f) Point(bx, by) else null
    }

    /** Клетка занята, если над ней видна синяя полоска здоровья своего юнита (надёжнее, чем сравнение с травой). */
    fun cellOccupied(bmp: Bitmap, cell: com.mergetacticsai.strategy.Cell): Boolean {
        val px = grab(bmp, cell.x - 0.0556f, cell.y - 0.0563f, cell.x + 0.0556f, cell.y - 0.0417f)
        var n = 0
        for (c in px.data) {
            val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
            if (b > 150 && r < 120 && g in 91..209 && b - r > 80) n++
        }
        return n.toFloat() / px.data.size >= 0.1f
    }

    /** Две серебристые звезды под юнитом на скамейке = двухзвёздочный (одна бронзовая звезда = обычный). */
    fun benchTwoStar(bmp: Bitmap, slot: Int): Boolean {
        val cx = ScreenRegions.benchX[slot]
        val px = grab(bmp, cx - 0.0352f, 0.8158f, cx + 0.0352f, 0.8325f)
        val hsv = FloatArray(3)
        var n = 0
        for (c in px.data) {
            Color.colorToHSV(c, hsv)
            if (hsv[1] < 0.3f && hsv[2] > 0.62f && hsv[0] in 140f..230f) n++
        }
        return n.toFloat() / px.data.size >= 0.04f
    }

    /** Зелёная стрелка над карточкой: покупка этого юнита даст объединение с уже имеющимся. */
    fun cardMergeArrow(bmp: Bitmap, index: Int): Boolean {
        val cx = ScreenRegions.cardX[index]
        val px = grab(bmp, cx + 0.0324f, 0.8688f, cx + 0.1157f, 0.9042f)
        var n = 0
        for (c in px.data) {
            val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
            if (g > 170 && r < 150 && b < 120 && g - r > 50) n++
        }
        return n.toFloat() / px.data.size >= 0.06f
    }

    /** Хватает ли эликсира на карточку: недоступные карточки в игре затемняются (яркость нижней полосы ≈0.33 против ≈0.7). */
    fun cardAffordable(bmp: Bitmap, index: Int): Boolean {
        val cx = ScreenRegions.cardX[index]
        val px = grab(bmp, cx - 0.0648f, 0.9542f, cx + 0.0648f, 0.9688f)
        var sum = 0f
        for (c in px.data) sum += maxOf(Color.red(c), Color.green(c), Color.blue(c)) / 255f
        // В 12-м сезоне: тёмные до 0,33, доступные от 0,40 (два значка свойств затемняют низ карточки).
        return sum / px.data.size >= 0.37f
    }

    /** Картинка карточки магазина (для вкладки «Обучение»). */
    fun cardCrop(bmp: Bitmap, index: Int): Bitmap {
        val cx = ScreenRegions.cardX[index]
        val x = ((cx - 0.0648f) * bmp.width).toInt().coerceIn(0, bmp.width - 2)
        val y = (0.8917f * bmp.height).toInt().coerceIn(0, bmp.height - 2)
        val w = (0.1296f * bmp.width).toInt().coerceIn(2, bmp.width - x)
        val h = (0.0625f * bmp.height).toInt().coerceIn(2, bmp.height - y)
        return Bitmap.createBitmap(bmp, x, y, w, h)
    }

    /** 64-битный dHash портрета карточки магазина. Одинаковые карточки дают расстояние 0-2, разные 25+. */
    fun cardSignature(bmp: Bitmap, index: Int): Long {
        val cx = ScreenRegions.cardX[index]
        val x = ((cx - 0.0648f) * bmp.width).toInt().coerceIn(0, bmp.width - 2)
        val y = (0.8917f * bmp.height).toInt().coerceIn(0, bmp.height - 2)
        val w = (0.1296f * bmp.width).toInt().coerceIn(2, bmp.width - x)
        val h = (0.0625f * bmp.height).toInt().coerceIn(2, bmp.height - y)
        val crop = Bitmap.createBitmap(bmp, x, y, w, h)
        val small = Bitmap.createScaledBitmap(crop, 9, 8, true)
        val lum = IntArray(72)
        small.getPixels(lum, 0, 9, 0, 0, 9, 8)
        for (i in lum.indices) {
            val c = lum[i]
            lum[i] = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000
        }
        var sig = 0L
        var bit = 0
        for (row in 0 until 8) for (col in 0 until 8) {
            if (lum[row * 9 + col + 1] > lum[row * 9 + col]) sig = sig or (1L shl bit)
            bit++
        }
        if (crop !== bmp) crop.recycle()
        small.recycle()
        return sig
    }
}
