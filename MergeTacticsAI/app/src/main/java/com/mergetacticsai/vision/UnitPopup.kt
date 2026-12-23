package com.mergetacticsai.vision

import android.graphics.Bitmap

/**
 * Окно войска справа вверху: появляется, если нажать на войско — своё или соперника.
 * По нему бот узнаёт соперника и своё незнакомое войско. Места сняты с 49 кадров записей 0.9.1–0.11.0.
 */
object UnitPopup {
    /** [own] — войско наше (синяя полоска), [sellable] — есть кнопка «Продать»: у чучела её нет. [id] = null — картинка не узнана. */
    data class Info(val id: String?, val stars: Int, val own: Boolean, val sellable: Boolean)

    private fun r(c: Int) = (c shr 16) and 255
    private fun g(c: Int) = (c shr 8) and 255
    private fun b(c: Int) = c and 255

    private fun part(bmp: Bitmap, l: Int, t: Int, r: Int, b: Int): IntArray {
        val sx = bmp.width / 540f; val sy = bmp.height / 1200f
        val x = (l * sx).toInt(); val y = (t * sy).toInt()
        val w = ((r - l) * sx).toInt().coerceIn(1, bmp.width - x); val h = ((b - t) * sy).toInt().coerceIn(1, bmp.height - y)
        return IntArray(w * h).also { bmp.getPixels(it, 0, w, x, y, w, h) }
    }

    private inline fun share(d: IntArray, f: (Int) -> Boolean) = d.count(f).toFloat() / d.size

    /** Тёмная сине-серая подложка окна. */
    private fun panel(c: Int) = maxOf(r(c), g(c), b(c)) < 135 && b(c) >= r(c) && b(c) >= g(c) + 8

    fun isOpen(bmp: Bitmap): Boolean {
        if (share(part(bmp, 247, 335, 254, 480), ::panel) < 0.55f || share(part(bmp, 358, 210, 368, 280), ::panel) < 0.8f) return false
        val hp = part(bmp, 260, 301, 268, 307)
        return share(hp) { r(it) > 160 && r(it) - g(it) > 80 && r(it) - b(it) > 80 } > 0.6f || share(hp) { b(it) > 160 && r(it) < 150 } > 0.5f
    }

    fun read(bmp: Bitmap, matcher: CardMatcher?): Info? {
        if (!isOpen(bmp)) return null
        val own = share(part(bmp, 260, 301, 268, 307)) { b(it) > 160 && r(it) < 150 } > 0.5f
        val id = matcher?.best(CardMatcher.describe(bmp.width, bmp.height, { x, y -> bmp.getPixel(x, y) }, 257f / 540, 170f / 1200, 353f / 540, 290f / 1200))
        var red = 0; var silver = 0; var gold = 0; var pink = 0
        for (c in part(bmp, 372, 193, 393, 210)) {
            val r = r(c); val g = g(c); val b = b(c)
            if (r > 175 && g > 140 && r - b > 75 && r > g) gold++
            else if (r > 130 && r - g > 45) red++
            else if (minOf(r, g, b) > 125 && maxOf(r, g, b) - minOf(r, g, b) < 45) { if (r > g + 6) pink++ else silver++ }
        }
        val best = maxOf(red, silver, gold, pink)
        val stars = when (best) { red -> 1; silver -> 2; gold -> 3; else -> 4 }
        // Кнопка стоит под описанием, а описания разной длины: ищем зелёное по всей нижней части окна.
        val green = part(bmp, 330, 420, 455, 700).count { g(it) > 170 && r(it) < 130 && b(it) in 40..170 && g(it) - r(it) > 80 }
        val k = bmp.width / 540f
        return Info(id, stars, own, green > 2200 * k * k)
    }
}
