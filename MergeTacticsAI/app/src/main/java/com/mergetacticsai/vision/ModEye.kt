package com.mergetacticsai.vision

import android.graphics.Bitmap
import com.mergetacticsai.strategy.Mod

/**
 * Модификатор катки — белый рисунок в голубом шестиугольнике справа от магазина. Рисунок неподвижен: на всех кадрах одной записи совпадает до точки.
 * Образцы 10x10 сняты с записей игрока, «Таинственный магазин», «Эхо-скамейка» и «Клетка-невидимка» — с видео.
 */
object ModEye {
    private val LOOKS = listOf(
        Mod.PANDORA to "0000000000000079710000029cd30000001cc2000000ac100000331214000180ac174005534444a001445565400000000000",
        Mod.SMART_TRADE to "0000000000013343000009e8fd100009c0ad1000097055ae9009c056a76109e9570454035429688200000167200000000000",
        Mod.MONSTER_DRINK to "0000000000000039600000a3a5951001fd3489300061ae4620002173410000053531000004bd630000015430000000000000",
        Mod.ORB_GALORE to "000000000000016e8000002256c800006d707c00007d77d9000359a8d780064043109005b743589000039962000000000000",
        Mod.FIRST_FREE to "0000000000001614530001a64bdd00055257ce00025386de0000245dee00008acdcd00008dcedd0000144343000000000000",
        Mod.LAST_STAND to "000000000000006500000000bf80000025dbe20000df40c95001e9319e5000da008f40006d42da0000025640000000000000",
        Mod.TRAIT_GIFT to "000000000000000000000000586100001a667b30005a48c7c219ee701a842bca800445000000000000000000000000000000",
        Mod.MYSTERY_SHOP to "00000000000001000000004449cc000184400c100035510c00001c609e00002fb5ed00002e83ed0000033333000000000000",
        Mod.ECHO_BENCH to "000000000000001200000000ac000000014520000007cc90000004cc4100007358280002a444494000555555000000000000",
        Mod.TRAIT_DUMMY to "0000000000005e200000008b611000004bcd500008dcd44420004ec740520037ac92c40000a7a7c200004211100000000000",
        Mod.CURSED_TILE to "0000000000000268510002a4ce68400940ac10a00836cc50a00824b7ec60084566a850017a3273000003a940000000000000",
        Mod.INVISIBILITY_TILE to "00000000000000230000001845720000a16718300092553550009263555000a1670740002a55a40000005610000000000000",
    ).map { (m, s) -> m to FloatArray(100) { s[it].digitToInt(16) / 15f } }

    /** Угол вырезки и её сторона на экране 540x1200. */
    private const val X = 436f; private const val Y = 1060f
    const val SURE = 0.085f

    /** Модификатор и отличие от образца. Null — значка на экране нет; [Mod.NONE] — значок есть, но незнакомый. */
    fun read(bmp: Bitmap): Pair<Mod, Float>? {
        val k = bmp.width / 540f; val ky = bmp.height / 1200f; val pad = 4; val side = 30 + 2 * pad
        val white = FloatArray(side * side); var cyan = 0
        for (y in 0 until side) for (x in 0 until side) {
            val c = bmp.getPixel(((X + x - pad + .5f) * k).toInt().coerceIn(0, bmp.width - 1), ((Y + y - pad + .5f) * ky).toInt().coerceIn(0, bmp.height - 1))
            val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
            white[y * side + x] = ((minOf(r, g, b) - 120) / 110f).coerceIn(0f, 1f)
            if (b > 150 && b > r + 60 && g > 90) cyan++
        }
        if (cyan < side * side * 0.25f) return null
        // Пока магазин не выехал, на месте значка пустой синий фон. На записи 0.22.0 бот успел счесть его «незнакомым модификатором» и ещё 5 секунд не знал об «Умной сделке».
        if (white.sum() < side * side * 0.05f) return null
        val d = FloatArray(100); var best = Mod.NONE; var bs = 9f
        for (dy in 0..2 * pad) for (dx in 0..2 * pad) {
            for (i in 0 until 100) { var s = 0f; for (a in 0 until 3) for (b in 0 until 3) s += white[(dy + i / 10 * 3 + a) * side + dx + i % 10 * 3 + b]; d[i] = s / 9f }
            for ((m, t) in LOOKS) { var s = 0f; for (i in 0 until 100) s += Math.abs(d[i] - t[i]); s /= 100f; if (s < bs) { bs = s; best = m } }
        }
        return (if (bs <= SURE) best else Mod.NONE) to bs
    }

    /** Свободная клетка, которая не похожа на траву: клетка-невидимка светится синим, проклятая — фиолетовым. Null — таких нет или их несколько. */
    fun tile(bmp: Bitmap, busy: (Int) -> Boolean): Int? {
        var hit = -1
        com.mergetacticsai.strategy.HexGrid.cells.forEachIndexed { ix, c ->
            if (busy(ix)) return@forEachIndexed
            var odd = 0; var n = 0
            for (dy in -4..4) for (dx in -5..5) {
                val p = bmp.getPixel(((c.x + dx * .006f) * bmp.width).toInt().coerceIn(0, bmp.width - 1), ((c.y + dy * .0025f) * bmp.height).toInt().coerceIn(0, bmp.height - 1))
                val r = (p shr 16) and 255; val g = (p shr 8) and 255; val b = p and 255
                n++; if (b > g - 5 && b > r - 10) odd++
            }
            if (odd > n * .55f) { if (hit >= 0) return null; hit = ix }
        }
        return hit.takeIf { it >= 0 }
    }
}
