package com.mergetacticsai.vision

import android.graphics.Bitmap
import kotlin.math.abs

/**
 * Четыре игрока в верхней строке экрана. Соперник этого раунда подсвечен красным, мы — голубым.
 * Порядок в строке меняется вместе со здоровьем, поэтому игрока узнаём по картинке имени, а не по месту.
 */
object Rivals {
    private const val NW = 28
    private const val NH = 7

    private fun r(c: Int) = (c shr 16) and 255
    private fun g(c: Int) = (c shr 8) and 255
    private fun b(c: Int) = c and 255

    private fun column(bmp: Bitmap, i: Int, t: Float, bt: Float): Triple<IntArray, Int, Int> {
        val w = bmp.width / 4; val y = (t * bmp.height).toInt(); val h = ((bt - t) * bmp.height).toInt()
        val d = IntArray(w * h); bmp.getPixels(d, 0, w, i * w, y, w, h)
        return Triple(d, w, h)
    }

    /** Место соперника в верхней строке 0..3 или null: красное свечение за правителем. */
    fun foe(bmp: Bitmap): Int? {
        val s = (0..3).map { i -> column(bmp, i, 0.004f, 0.05f).first.let { d -> d.count { r(it) > 120 && r(it) - g(it) > 85 && r(it) - b(it) > 25 }.toFloat() / d.size } }
        val m = s.indices.maxByOrNull { s[it] }!!
        return m.takeIf { s[it] > 0.3f && s.indices.all { j -> j == m || s[j] < s[m] * 0.6f } }
    }

    /** Отпечаток имени игрока [i]: красные буквы, вырезанные по краям и сжатые до 28x7. null — имя закрыто окном войска. */
    fun name(bmp: Bitmap, i: Int): FloatArray? {
        val (d, w, h) = column(bmp, i, 0.1235f, 0.1365f)
        val on = BooleanArray(d.size) { r(d[it]) > 170 && r(d[it]) - g(d[it]) > 95 }
        if (on.count { it } < d.size * 0.015f) return null
        val xs = (0 until w).filter { x -> (0 until h).any { on[it * w + x] } }; val ys = (0 until h).filter { y -> (0 until w).any { on[y * w + it] } }
        val a = xs.first(); val gw = xs.last() - a + 1; val t = ys.first(); val gh = ys.last() - t + 1
        if (gh < h / 3) return null
        val out = FloatArray(NW * NH + 1)
        for (j in 0 until NH) for (k in 0 until NW) {
            val x0 = a + k * gw / NW; val x1 = maxOf(x0 + 1, a + (k + 1) * gw / NW); val y0 = t + j * gh / NH; val y1 = maxOf(y0 + 1, t + (j + 1) * gh / NH)
            var n = 0; for (y in y0 until minOf(y1, h)) for (x in x0 until minOf(x1, w)) if (on[y * w + x]) n++
            out[j * NW + k] = n.toFloat() / ((x1 - x0) * (y1 - y0))
        }
        out[NW * NH] = gw.toFloat() / w
        return out
    }

    /** Насколько разные два имени: до [SAME] — один и тот же игрок. */
    fun distance(a: FloatArray, b: FloatArray): Float {
        var s = 0f; for (i in 0 until NW * NH) s += abs(a[i] - b[i])
        return s / (NW * NH) + abs(a[NW * NH] - b[NW * NH])
    }
    const val SAME = 0.2f
    /** Высота портрета в верхней строке: нажатие открывает поле этого игрока. */
    const val PORTRAIT_Y = 0.055f
}
