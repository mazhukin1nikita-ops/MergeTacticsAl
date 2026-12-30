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

/**
 * Имя соперника как картинка. Игрок один раз отмечает: «этот соперник знает про бота и согласен», — и дальше бот узнаёт его по буквам имени на любой арене.
 * Для тех, кого не отметили, полоски нет.
 */
object Header {
    private const val X = 47; private const val Y = 57; private const val W = 180; private const val H = 26; private const val R = 8
    /** С какого сходства это тот же человек: у одного имени от 0,68 даже на чужом фоне, у разных до 0,40. */ const val SAME = .55f
    private fun at(f: Frame, x: Int, y: Int): Int { val k = f.w / 540f; return f.px[((y + .5f) * k).toInt().coerceIn(0, f.h - 1) * f.w + ((x + .5f) * k).toInt().coerceIn(0, f.w - 1)] }
    private fun lum(p: Int) = .299f * (p shr 16 and 255) + .587f * (p shr 8 and 255) + .114f * (p and 255)
    /** Яркость без плавного фона. */
    private fun sharp(f: Frame, dx: Int, dy: Int): FloatArray { val l = FloatArray(W * H) { lum(at(f, X + dx + it % W, Y + dy + it / W)) }
        return FloatArray(W * H) { i -> val x = i % W; val y = i / W; var s = 0f; var n = 0; for (v in max(0, y - R)..min(H - 1, y + R)) for (u in max(0, x - R)..min(W - 1, x + R)) { s += l[v * W + u]; n++ }; l[i] - s / n } }
    private fun unit(z: FloatArray): FloatArray { val m = z.average().toFloat(); var q = 0f; for (i in z.indices) { z[i] -= m; q += z[i] * z[i] }; q = 1f / sqrt(q + 1e-6f); for (i in z.indices) z[i] *= q; return z }
    /** Образец имени: яркие буквы с чёрной обводкой, без фона. null — букв не видно. */
    fun letters(f: Frame): FloatArray? { val ink = BooleanArray(W * H); val dark = BooleanArray(W * H) { lum(at(f, X + it % W, Y + it / W)) < 60f }; var n = 0
        for (y in 0 until H) for (x in 0 until W) { val p = at(f, X + x, Y + y); if (max(p shr 16 and 255, max(p shr 8 and 255, p and 255)) <= 175) continue
            var near = false; for (v in max(0, y - 3)..min(H - 1, y + 3)) for (u in max(0, x - 3)..min(W - 1, x + 3)) if (dark[v * W + u]) near = true
            if (near) { n++; for (v in max(0, y - 2)..min(H - 1, y + 2)) for (u in max(0, x - 2)..min(W - 1, x + 2)) ink[v * W + u] = true } }
        if (n < W * H * .03f) return null; val z = sharp(f, 0, 0); for (i in z.indices) if (!ink[i]) z[i] = 0f; return unit(z) }
    fun like(f: Frame, name: FloatArray): Float { if (name.size != W * H) return 0f; var best = 0f; for (dy in -1..1) for (dx in -1..1) { val z = unit(sharp(f, dx, dy)); var s = 0f; for (i in z.indices) s += z[i] * name[i]; best = max(best, s) }; return best }
    /** Имя и клан картинкой: показать игроку, о ком спрашиваем. */
    fun shot(f: Frame): Pic { val w = 250; val h = 56; val o = ByteArray(w * h * 3); for (y in 0 until h) for (x in 0 until w) { val p = at(f, x, 50 + y); val i = (y * w + x) * 3; o[i] = (p shr 16).toByte(); o[i + 1] = (p shr 8).toByte(); o[i + 2] = p.toByte() }; return Pic(w, h, o) }
}
