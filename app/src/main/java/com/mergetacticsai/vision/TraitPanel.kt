package com.mergetacticsai.vision

import android.graphics.Bitmap
import com.mergetacticsai.map.S12

/**
 * Свойства нашего поля со столбца значков слева. Серый значок — одно войско со свойством, цветной — свойство работает (два и больше).
 * По нему видно то, чего не скажут сами войска: какие свойства у чучела. Проверено на 63 значках из 9 каток: все узнаны по образцам из других каток.
 */
object TraitPanel {
    private val ICONS: Array<FloatArray> = """
NOBLE 83556666665345565666664555666545565664542aaa443345c43dde72b824dbbddec9d721ddddddddd521bdeeedddd2216bcbbccba1222433333321222ddddddd51221334333323
CLAN 536554334474456653543465666664db254676665cdd735576648edec1662352adedd15722226ded924221cc9a898bd3219dedcdeda3212aeeeeec2122ddda79cd8131883111232a
FOREST 8487876666745888866666667788747c56668887564f94678885749ff6473444b4efff453224aafffc33322292fffb25322555ffff54222a3affffc222253556554232222222224a
UNDEAD 8345655565423556655555545554446533445635beeec823545deededd9222cdeeeedde422dcdeeedbc723c226da327822d312c71197217b7b5b89b23214bd7cd621432147b96212
GOBLIN a3244444454333435544444432443333435443329cdc9534333ceeeeee54337bbcedb9a368d224e7229a26b726db24b7278ed3549dc7237edc8bee945228eeeeeb2266327bcc9422
ACE 44655555555446556376555565654add66455564aec9d664353aedc28d54338edeb22bc232ddeed228d732dedddb8ce7327ddcedcdb332235add6522332229dd522232232333223a
WARRIOR 3243789888664344487598563344afd29867453cfff36776437fffa59376528ffb5d6256422364d66cb554324e76eff84546f83effe3527fa23efe62426b23299422632238322235
TANK 824556566552245565436646455345d935454349addea981427ea926bce1227d488877e1327d7eeed7e1327d7eded6e1227d6deeb7e1326e84b75cc13216db38ea3134112aed6127
RANGER 5685667776656775554775457556ceb3499226deddec9eb222cd849eea42228c22aedc34325e2aeb9eb2322dcea33ee5332aed426ed33225acb8be8233222358bd33323232222338
ASSASSIN 63656877776446668887773566667787647477779745aef4775346cfffc133778fceff7221af852bfe24312bf72fe9143214bf89f334328e6bf8613531cfc2be7163312b31294121
SUPERSTAR 9345544447644455544447664555544436665555543c36666655547f6566556554ffa555337adfffffd5339ffffffb434336fff7b4364446ffb3a356543cf77af364543943337334
BLASTER 8375555565644865555445579676545aab84678639b5329b76829c33423d2336ec9deb6e233deeeeeedc228eeeeeeed532cedceeed6225c843bda42224322284222222233222223a
""".trim().lines().associate { l -> val (k, s) = l.split(' '); k to unit(FloatArray(144) { s[it].digitToInt(16).toFloat() }) }.let { m -> Array(12) { m.getValue(S12.T.values()[it].name) } }

    private fun unit(a: FloatArray): FloatArray {
        val m = a.average().toFloat(); var v = 0f; for (x in a) v += (x - m) * (x - m)
        val d = Math.sqrt((v / a.size).toDouble()).toFloat() + 1e-6f
        return FloatArray(a.size) { (a[it] - m) / d }
    }
    private fun like(a: FloatArray, t: Int): Float { var s = 0f; val b = ICONS[t]; for (i in a.indices) s += a[i] * b[i]; return s / a.size }

    /** Счётчик каждого свойства: 0 — на поле такого нет, 1 — одно войско, 2 — два и больше. Null — столбца не видно. */
    fun read(bmp: Bitmap): IntArray? {
        val kx = bmp.width / 540f; val ky = bmp.height / 1200f; val out = IntArray(12); var seen = 0
        for (slot in 0 until 12) {
            val cx = 35; val cy = Math.round(907 - 45.7f * slot)
            var bt = -1; var bs = 0f
            for (dx in -2..2) for (dy in -2..2) {
                val f = FloatArray(144)
                for (y in 0 until 24) for (x in 0 until 24) {
                    val c = bmp.getPixel(((cx + dx - 12 + x + .5f) * kx).toInt().coerceIn(0, bmp.width - 1), ((cy + dy - 12 + y + .5f) * ky).toInt().coerceIn(0, bmp.height - 1))
                    val v = maxOf((c shr 16) and 255, (c shr 8) and 255, c and 255); f[y / 2 * 12 + x / 2] += ((v - 75) / 80f).coerceIn(0f, 1f)
                }
                val u = unit(f); for (t in 0 until 12) { val s = like(u, t); if (s > bs) { bs = s; bt = t } }
            }
            if (bs < 0.62f) break
            var tint = 0; var lit = 0
            for (y in -10..10) for (x in -10..10) {
                val c = bmp.getPixel(((cx + x + .5f) * kx).toInt(), ((cy + y + .5f) * ky).toInt()); val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
                val m = maxOf(r, g, b); if (m > 125) { lit++; if (m - minOf(r, g, b) > 60) tint++ }
            }
            if (out[bt] != 0) return null
            out[bt] = if (tint > lit * .45f) 2 else 1; seen++
        }
        return if (seen == 0) null else out
    }

    /** Цвета значков: оттенок от и до, насыщенность, яркость от и до. Порядок — [S12.T]. */
    private val PAINT = arrayOf(
        floatArrayOf(32f, 46f, .6f, .93f, 1f), floatArrayOf(190f, 212f, .35f, .6f, 1f), floatArrayOf(130f, 158f, .5f, .35f, .85f), floatArrayOf(138f, 163f, .3f, .5f, 1f),
        floatArrayOf(80f, 125f, .5f, .5f, 1f), floatArrayOf(245f, 275f, .25f, .6f, 1f), floatArrayOf(340f, 358f, .45f, .6f, 1f), floatArrayOf(48f, 64f, .4f, .6f, 1f),
        floatArrayOf(155f, 178f, .35f, .6f, 1f), floatArrayOf(359f, 374f, .6f, .7f, 1f), floatArrayOf(190f, 212f, .35f, .6f, 1f), floatArrayOf(15f, 38f, .3f, .35f, .72f))

    /** Какой значок свойства нарисован в прямоугольнике: сначала цвет, потом форма. Null — никакой. */
    fun painted(bmp: Bitmap, fx0: Float, fy0: Float, fx1: Float, fy1: Float): Int? {
        val x0 = (fx0 * bmp.width).toInt(); val y0 = (fy0 * bmp.height).toInt(); val w = (fx1 * bmp.width).toInt() - x0; val h = (fy1 * bmp.height).toInt() - y0
        val hue = FloatArray(w * h); val sat = FloatArray(w * h); val lum = FloatArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val c = bmp.getPixel(x0 + x, y0 + y); val r = ((c shr 16) and 255).toFloat(); val g = ((c shr 8) and 255).toFloat(); val b = (c and 255).toFloat()
            val m = maxOf(r, g, b); val d = m - minOf(r, g, b); val q = y * w + x
            hue[q] = if (d < 1f) 0f else if (m == r) (((g - b) / d + 6f) % 6f) * 60f else if (m == g) ((b - r) / d + 2f) * 60f else ((r - g) / d + 4f) * 60f
            sat[q] = d / (m + 1f); lum[q] = m / 255f
        }
        var best = -1; var bs = 0.2f; val on = BooleanArray(w * h)
        for (t in 0 until 12) {
            val p = PAINT[t]; var n = 0; val cx = IntArray(w); val cy = IntArray(h)
            for (q in on.indices) { on[q] = (hue[q] in p[0]..p[1] || hue[q] + 360f in p[0]..p[1]) && sat[q] >= p[2] && lum[q] in p[3]..p[4]; if (on[q]) { n++; cx[q % w]++; cy[q / w]++ } }
            if (n < w * h * .05f) continue
            fun edge(a: IntArray, k: Float): Int { var s = 0; for (i in a.indices) { s += a[i]; if (s >= n * k) return i }; return a.size - 1 }
            val l = edge(cx, .02f); val r = edge(cx, .98f); val u = edge(cy, .02f); val b = edge(cy, .98f)
            for (k in floatArrayOf(1.2f, 1.35f, 1.5f, 1.65f)) {
                val z = maxOf(r - l, b - u) * k / 2f; val mx = (l + r) / 2f; val my = (u + b) / 2f; val f = FloatArray(144)
                for (i in 0 until 36) for (j in 0 until 36) { val y = (my - z + (i + .5f) * 2 * z / 36).toInt(); val x = (mx - z + (j + .5f) * 2 * z / 36).toInt(); if (y in 0 until h && x in 0 until w && on[y * w + x]) f[i / 3 * 12 + j / 3]++ }
                val s = like(unit(f), t); if (s > bs) { bs = s; best = t }
            }
        }
        return best.takeIf { it >= 0 }
    }
}
