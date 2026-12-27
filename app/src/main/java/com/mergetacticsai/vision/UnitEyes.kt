package com.mergetacticsai.vision

import android.graphics.Bitmap
import org.json.JSONObject
import kotlin.math.exp
import kotlin.math.floor

/**
 * Узнаёт войско по его фигурке — на поле, на скамейке и у соперника, без нажатий. Маленькая нейросеть: картинка 14x16 под полоской
 * здоровья → 48 → имена. Обучена на 12 663 вырезках из восьми записей каток (assets/unit_eyes.json, tools/eyes).
 * На записи, которой сеть не видела: верно 99,6 % кадров, а когда она уверена ([SURE]) — 99,9 %.
 * Короля скелетов, Палача, Королевского гиганта, Варваров и Гигантского скелета на записях почти не было: про них сеть скажет «не знаю».
 */
class UnitEyes(private val names: List<String>, private val w: Int, private val h: Int, private val hidden: Int,
    private val w1: FloatArray, private val b1: FloatArray, private val w2: FloatArray, private val b2: FloatArray) {

    /** [id] — имя войска, [DUMMY] — чучело, null — не разобрать (вспышка, картинка перекрыта, такого войска сеть не знает). */
    class Seen(val id: String?, val sure: Float)

    /** Учили ли сеть этому войску. Незнакомое она может уверенно принять за похожее, поэтому покупке верим больше. */
    fun knows(id: String) = id in names

    /** Войско под полоской с центром ([cx], [cy]) в пикселях эталона 1080x2400. */
    fun look(bmp: Bitmap, cx: Float, cy: Float): Seen = guess(features(bmp, cx, cy))

    /** Вырезка 72x84 (при ширине кадра 540) под полоской, сжатая усреднением по площади. */
    fun features(bmp: Bitmap, cx: Float, cy: Float): FloatArray {
        val kx = bmp.width / 540f; val ky = bmp.height / 1200f
        val x0 = (Math.round(cx / 2f - 10f) - 36) * kx; val y0 = (Math.round(cy / 2f) + 4) * ky
        val cw = 72f * kx / w; val ch = 84f * ky / h
        val l = floor(x0).toInt(); val t = floor(y0).toInt(); val bw = (72f * kx).toInt() + 2; val bh = (84f * ky).toInt() + 2
        val a = l.coerceIn(0, bmp.width - 1); val c = t.coerceIn(0, bmp.height - 1)
        val pw = (l + bw).coerceIn(a + 1, bmp.width) - a; val ph = (t + bh).coerceIn(c + 1, bmp.height) - c
        val px = IntArray(pw * ph); bmp.getPixels(px, 0, pw, a, c, pw, ph)
        val out = FloatArray(w * h * 3)
        for (j in 0 until h) for (i in 0 until w) {
            val xa = x0 + i * cw; val xb = xa + cw; val ya = y0 + j * ch; val yb = ya + ch
            var r = 0f; var g = 0f; var b = 0f
            var y = floor(ya).toInt()
            while (y < yb) {
                val wy = minOf(yb, y + 1f) - maxOf(ya, y.toFloat())
                var x = floor(xa).toInt()
                while (x < xb) {
                    val k = wy * (minOf(xb, x + 1f) - maxOf(xa, x.toFloat())); val u = x - a; val v = y - c
                    if (k > 0f && u in 0 until pw && v in 0 until ph) { val p = px[v * pw + u]; r += k * ((p shr 16) and 255); g += k * ((p shr 8) and 255); b += k * (p and 255) }
                    x++
                }
                y++
            }
            val o = (j * w + i) * 3; val s = cw * ch * 255f
            out[o] = r / s; out[o + 1] = g / s; out[o + 2] = b / s
        }
        return out
    }

    /**
     * Доля малиновых точек в вырезке: волосы и маска Босс-бандитки. У соперника сеть узнавала её лишь в половине случаев, а по цвету — в 94 % из 36 картинок
     * (остальных путает в 3 %, почти всегда это сосед Бандитки).
     */
    fun crimson(bmp: Bitmap, cx: Float, cy: Float): Float {
        val kx = bmp.width / 540f; val ky = bmp.height / 1200f; var c = 0; var n = 0
        val x0 = Math.round(cx / 2f - 10f) - 36; val y0 = Math.round(cy / 2f) + 4
        for (j in 8 until 84 step 2) for (i in 10 until 62 step 2) {
            val x = ((x0 + i) * kx).toInt(); val y = ((y0 + j) * ky).toInt(); if (x !in 0 until bmp.width || y !in 0 until bmp.height) continue
            val p = bmp.getPixel(x, y); val r = (p shr 16) and 255; val g = (p shr 8) and 255; val b = p and 255; n++
            if (r > 140 && r - maxOf(g, b) > 50 && b - g > -8 && b - g < 35 && g > 45) c++
        }
        return if (n == 0) 0f else c / n.toFloat()
    }

    fun guess(f: FloatArray): Seen {
        val z = b1.clone()
        for (i in f.indices) { val v = f[i]; if (v != 0f) { val at = i * hidden; for (k in 0 until hidden) z[k] += v * w1[at + k] } }
        val n = names.size; val y = b2.clone()
        for (k in 0 until hidden) if (z[k] > 0f) for (c in 0 until n) y[c] += z[k] * w2[k * n + c]
        var m = 0; for (c in 1 until n) if (y[c] > y[m]) m = c
        var s = 0f; for (c in 0 until n) s += exp(y[c] - y[m])
        return Seen(names[m].takeIf { it != "junk" }, 1f / s)
    }

    companion object {
        const val DUMMY = "dummy"
        /** Выше этой уверенности сеть почти не ошибается. */
        const val SURE = 0.85f
        const val CRIMSON = 0.03f

        fun parse(json: String): UnitEyes {
            val o = JSONObject(json)
            fun nums(k: String) = o.getJSONArray(k).let { a -> FloatArray(a.length()) { a.getInt(it) / 1000f } }
            val names = o.getJSONArray("names").let { a -> List(a.length()) { a.getString(it) } }
            return UnitEyes(names, o.getInt("w"), o.getInt("h"), o.getInt("hidden"), nums("w1"), nums("b1"), nums("w2"), nums("b2"))
        }
    }
}
