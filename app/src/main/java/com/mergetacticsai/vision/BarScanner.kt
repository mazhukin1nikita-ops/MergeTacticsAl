package com.mergetacticsai.vision

import com.mergetacticsai.map.HexCell
import com.mergetacticsai.map.HexMap
import kotlin.math.abs
import kotlin.math.roundToInt

enum class BarSide { OWN }

/** Полоска здоровья вашего юнита, привязанная к клетке. offX — смещение центра полоски от центра клетки по горизонтали (px эталона 1080x2400). */
data class FieldBar(val side: BarSide, val cell: HexCell, val cx: Float, val cy: Float, val w: Float, val h: Float, val fill: Float, val offX: Float)

/**
 * Находит полоски здоровья ваших юнитов на поле по связным областям цвета и привязывает каждую к клетке.
 *
 * Почему не окно фиксированной высоты над клеткой (PixelOps.cellOccupied): центр полоски лежит на 90-150 px выше центра клетки
 * в зависимости от роста юнита. На записи mt_record_20261006 (6 бойцов на поле, 6/6) окно находило 4 клетки: два юнита первого
 * ряда пропускались. Здесь ряд берётся по формуле с запасом ±46 px (BAR_DY — середина диапазона), колонка — по ближайшему центру.
 *
 * Проверено на 300 кадрах той записи (в стабильных кадрах расстановки находит все 6 юнитов, окно — 4) и на одном снимке 1080x2400
 * (3 юнита из 3). Полоски противника и очень крупные юниты вне этих кадров не сверялись.
 * Чистый Kotlin (IntArray ARGB): проверяется JVM-тестами.
 */
object BarScanner {
    const val BAR_DY = 148f

    /**
     * Есть ли справа от полоски цифра уровня. Она есть у каждого войска и никогда — у чучела: на 1100 полосках с трёх записей под «войсками» без цифры
     * всякий раз стояло чучело. На записи 0.21.0 бот принял чучело 2★ за Валькирию и дважды «продал» его, хотя продать чучело нельзя.
     */
    fun level(w: Int, h: Int, cx: Float, cy: Float, px: (Int, Int) -> Int): Boolean {
        val kx = w / HexMap.REF_W; val ky = h / HexMap.REF_H; var n = 0; var all = 0
        for (y in -13..13 step 2) for (x in 24..84 step 2) {
            val c = px(((cx + x) * kx).toInt().coerceIn(0, w - 1), ((cy + y) * ky).toInt().coerceIn(0, h - 1)); all++
            if ((c shr 16) and 255 > 195 && (c shr 8) and 255 > 205 && c and 255 > 215) n++
        }
        return n * 1647f / all > 14f
    }
    private const val MAX_DX = 74f

    /** Цвет полоски вашего юнита (те же пороги, что в PixelOps.cellOccupied). */
    fun isOwn(c: Int): Boolean {
        val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
        return b > 150 && r < 120 && g in 91..209 && b - r > 80
    }

    /** Цвет полоски войска соперника. */
    fun isFoe(c: Int): Boolean {
        val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
        return r > 165 && g < 95 && b < 110 && r - g > 100
    }

    /** Полоска соперника: центр в пикселях эталона 1080x2400 и клетка его половины (ряды 0–3), если войско ещё стоит на ней. */
    class FoeBar(val cx: Float, val cy: Float, val cell: HexCell?, val x0: Float = 0f, val y0: Float = 0f, val y1: Float = 0f)

    /** Полоски соперника на поле. В «Готовься сражаться!» войска стоят на клетках, в бою ходят. */
    fun foes(px: IntArray, w: Int, h: Int): List<FoeBar> {
        val sx = HexMap.REF_W / w; val sy = HexMap.REF_H / h
        val top = (850f / sy).toInt(); val bottom = (1760f / sy).toInt().coerceAtMost(h - 1); val bh = bottom - top + 1
        val l = (95f / sx).toInt(); val r = (985f / sx).toInt()
        val m = BooleanArray(w * bh) { i -> i % w in l..r && isFoe(px[(i / w + top) * w + i % w]) }
        val st = IntArray(m.size); val out = ArrayList<FoeBar>()
        for (s0 in m.indices) {
            if (!m[s0]) continue
            var sp = 0; st[sp++] = s0; m[s0] = false
            var a = w; var c = 0; var t = bh; var d = 0; var n = 0
            while (sp > 0) {
                val q = st[--sp]; val x = q % w; val y = q / w; n++
                if (x < a) a = x; if (x > c) c = x; if (y < t) t = y; if (y > d) d = y
                if (x > 0 && m[q - 1]) { m[q - 1] = false; st[sp++] = q - 1 }
                if (x < w - 1 && m[q + 1]) { m[q + 1] = false; st[sp++] = q + 1 }
                if (y > 0 && m[q - w]) { m[q - w] = false; st[sp++] = q - w }
                if (y < bh - 1 && m[q + w]) { m[q + w] = false; st[sp++] = q + w }
            }
            val bw = (c - a + 1) * sx; val hh = (d - t + 1) * sy
            if (bw < 30f || bw > 140f || hh < 8f || hh > 36f || bw < 1.6f * hh || n * sx * sy < bw * hh * 0.35f) continue
            val cx = (a + c + 1) / 2f * sx; val cy = ((t + d + 1) / 2f + top) * sy
            // У раненого войска красная только левая часть полоски; для клетки берём полную ширину.
            val mid = if (bw < 75f) a * sx + 45f else cx
            out += FoeBar(mid, cy, locate(mid, cy, 0 until HexMap.OWN_FIRST_ROW), a * sx, (t + top) * sy, (d + 1 + top) * sy)
        }
        return out
    }

    /** Строки кадра высотой [h], где могут быть полоски ваших юнитов (эталон y 1200..1740; ниже — полоски скамейки). */
    fun bandRows(h: Int): IntRange {
        val sy = 2400f / h
        return (1200f / sy).toInt()..(1740f / sy).toInt().coerceAtMost(h - 1)
    }

    /**
     * Клетка под полоской. У крупных войск (Гигант, Мегарыцарь) полоска висит до 180 px над клеткой, у мелких — около 100,
     * поэтому по одной высоте ряд не определить: соседние ряды сдвинуты на пол-клетки, и помогает ещё и колонка.
     */
    private fun locate(cx: Float, cy: Float, rows: IntRange = HexMap.OWN_FIRST_ROW until HexMap.ROWS): HexCell? {
        var best: HexCell? = null; var bestCost = Float.MAX_VALUE
        for (row in rows) {
            val dy = HexMap.rowY(row) - cy
            if (dy < 88f || dy > 205f) continue
            val x0 = HexMap.centerPx(HexCell(row, 0)).first
            val col = ((cx - x0) / HexMap.stepX(row)).roundToInt()
            if (col !in 0 until HexMap.COLS) continue
            val off = abs(cx - x0 - HexMap.stepX(row) * col)
            if (off > MAX_DX) continue
            val cost = off / 40f + abs(dy - BAR_DY) / 50f
            if (cost < bestCost) { bestCost = cost; best = HexCell(row, col) }
        }
        return best
    }

    /** [band] — пиксели строк [bandTop].. кадра шириной [w] и высотой [fullH]. */
    fun scanBand(band: IntArray, w: Int, bandH: Int, bandTop: Int, fullH: Int): List<FieldBar> {
        if (w <= 0 || bandH <= 0 || fullH <= 0 || band.size < w * bandH) return emptyList()
        val sx = HexMap.REF_W / w
        val sy = HexMap.REF_H / fullH
        val mask = BooleanArray(w * bandH) { isOwn(band[it]) }
        val seen = BooleanArray(mask.size)
        val stack = IntArray(mask.size)
        val best = HashMap<HexCell, FieldBar>()
        for (start in mask.indices) {
            if (!mask[start] || seen[start]) continue
            var sp = 0
            stack[sp++] = start; seen[start] = true
            var minX = w; var maxX = 0; var minY = bandH; var maxY = 0; var n = 0
            while (sp > 0) {
                val cur = stack[--sp]
                val cx = cur % w; val cy = cur / w
                n++
                if (cx < minX) minX = cx
                if (cx > maxX) maxX = cx
                if (cy < minY) minY = cy
                if (cy > maxY) maxY = cy
                if (cx > 0 && mask[cur - 1] && !seen[cur - 1]) { seen[cur - 1] = true; stack[sp++] = cur - 1 }
                if (cx < w - 1 && mask[cur + 1] && !seen[cur + 1]) { seen[cur + 1] = true; stack[sp++] = cur + 1 }
                if (cy > 0 && mask[cur - w] && !seen[cur - w]) { seen[cur - w] = true; stack[sp++] = cur - w }
                if (cy < bandH - 1 && mask[cur + w] && !seen[cur + w]) { seen[cur + w] = true; stack[sp++] = cur + w }
            }
            val bw = (maxX - minX + 1) * sx
            val bh = (maxY - minY + 1) * sy
            if (bw < 55f || bw > 140f || bh < 8f || bh > 36f || bw < 2f * bh) continue
            val fill = n * sx * sy / (bw * bh)
            if (fill < 0.2f) continue
            val cxRef = (minX + maxX + 1) / 2f * sx
            val cyRef = ((minY + maxY + 1) / 2f + bandTop) * sy
            val cell = locate(cxRef, cyRef) ?: continue
            val off = cxRef - HexMap.centerPx(cell).first
            val bar = FieldBar(BarSide.OWN, cell, cxRef, cyRef, bw, bh, fill, off)
            val prev = best[cell]
            if (prev == null || abs(bar.offX) < abs(prev.offX)) best[cell] = bar
        }
        return best.values.sortedWith(compareBy({ it.cell.row }, { it.cell.col }))
    }

    /** Весь кадр целиком (для тестов): вырезает полосу и сканирует. */
    fun scan(px: IntArray, w: Int, h: Int): List<FieldBar> {
        val rows = bandRows(h)
        val bh = rows.last - rows.first + 1
        if (w <= 0 || bh <= 0 || px.size < w * h) return emptyList()
        return scanBand(px.copyOfRange(rows.first * w, (rows.last + 1) * w), w, bh, rows.first, h)
    }
}
