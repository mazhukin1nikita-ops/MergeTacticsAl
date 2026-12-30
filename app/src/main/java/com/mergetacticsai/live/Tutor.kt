package com.mergetacticsai.live

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Узнаёт бой с тренером игры: под именем соперника написано «Королевские тренеры», а само имя розовое. Полоску с эликсиром и картами соперника
 * бот показывает только в таком бою: человек по ту сторону экрана на неё не соглашался.
 */
class Tutor(mask: String) {
    private val bits = mask.lines().filter { it.length == W / 4 }.take(H).flatMap { l -> l.flatMap { c -> val v = c.digitToInt(16); listOf(v shr 3 and 1, v shr 2 and 1, v shr 1 and 1, v and 1) } }.map { it.toFloat() }.toFloatArray()
    init { if (bits.size == W * H) { val m = bits.average().toFloat(); var q = 0f; for (i in bits.indices) { bits[i] -= m; q += bits[i] * bits[i] }; q = 1f / sqrt(q); for (i in bits.indices) bits[i] *= q } }

    /** Насколько строка под именем похожа на «Королевские тренеры»: у тренера 0,7, у людей до 0,1. */
    fun like(f: Frame): Float { if (bits.size != W * H) return 0f; val k = f.w / 540f; val w = W + 2 * R + 2; val h = H + 2 * R + 2; val sum = FloatArray((w + 1) * (h + 1)); val lum = FloatArray(w * h)
        for (y in 0 until h) { var row = 0f; for (x in 0 until w) { val p = at(f, (X - R - 1 + x + .5f) * k, (Y - R - 1 + y + .5f) * k); val v = .299f * (p shr 16 and 255) + .587f * (p shr 8 and 255) + .114f * (p and 255); lum[y * w + x] = v; row += v; sum[(y + 1) * (w + 1) + x + 1] = sum[y * (w + 1) + x + 1] + row } }
        fun box(x0: Int, y0: Int, x1: Int, y1: Int) = (sum[y1 * (w + 1) + x1] - sum[y0 * (w + 1) + x1] - sum[y1 * (w + 1) + x0] + sum[y0 * (w + 1) + x0]) / ((x1 - x0) * (y1 - y0))
        var best = 0f; for (dy in 0..2) for (dx in 0..2) { var a = 0f; var q = 0f; var s = 0f
            for (y in 0 until H) for (x in 0 until W) { val u = x + R + dx; val v = y + R + dy; val z = lum[v * w + u] - box(max(0, u - R), max(0, v - R), min(w, u + R + 1), min(h, v + R + 1)); a += z; q += z * z; s += z * bits[y * W + x] }
            val n = W * H; best = max(best, s / sqrt(max(1f, q - a * a / n))) }
        return best }
    /** Сколько розового там, где имя соперника. */
    fun pink(f: Frame): Float { val k = f.w / 540f; var n = 0; var c = 0; for (y in 60 until 80 step 2) for (x in 50 until 210 step 2) { val p = at(f, x * k, y * k); val r = p shr 16 and 255; val g = p shr 8 and 255; val b = p and 255; n++; if (r > 200 && g < 90 && b in 91..209) c++ }; return c / n.toFloat() }
    fun sees(f: Frame) = pink(f) > .08f && like(f) > .45f
    private fun at(f: Frame, x: Float, y: Float) = f.px[y.toInt().coerceIn(0, f.h - 1) * f.w + x.toInt().coerceIn(0, f.w - 1)]

    private companion object { const val X = 48; const val Y = 83; const val W = 160; const val H = 16; const val R = 8 }
}
