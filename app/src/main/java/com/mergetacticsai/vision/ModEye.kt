package com.mergetacticsai.vision

import android.graphics.Bitmap
import com.mergetacticsai.strategy.Mod

/**
 * Модификатор катки — белый рисунок в голубом шестиугольнике справа от магазина. Рисунок неподвижен: на всех кадрах одной записи совпадает до точки.
 * Образцы 10x10 сняты с записей игрока; тех режимов, что ещё не попадались, — с раздела «Модификаторы» в «Коллекции», уменьшенного до размера значка в катке.
 * Так же уменьшенные значки одиннадцати режимов с записей совпали с настоящими: отличие 0,03–0,06 при пороге 0,085.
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
        Mod.MERGE_TRAINING to "10001200000007999600028dac87700a86a673b10d58d783850d59d89395098b9a93b1029133445000289973000000000000",
        Mod.TRAIT_TRAINING to "1000120000003b99c60002b21309600a487c83b10d035742950d18bd769409475881b102b3011950002abab5000000000000",
        Mod.TRADE_TRAINING to "1000230000003b99c60003c43119600a38a950b10d0575b2950d0bd6d4940a449bc2b102b3122950002ab9b5000000010000",
        Mod.EQUIP_TRAINING to "1000120000003b78c6000293b919600a4bdc20b10abdc300940d4c3a40940a4001759002b3003750002aa9c5000000010000",
        Mod.TILE_TRAINING to "1000340000003b77b70002a69878600a66662a710d809b49650c809c39650957455a710295997750002986a4000000000000",
        Mod.BUILD_TRAINING to "10004520000038989610039eacc7900a3dddd4a20d039960740c06aa8285075dddd4b101795577500017bd93000000000000",
        Mod.FIRST_CHOICE to "10000000000024444400004ddddd00004ddddd00004ddddd00004dd68500004b564a40004c5a6d6000011424200000000000",
        Mod.YOURE_MINE to "1000000000007999910000d989c610009000583000995d583000b302983000db9ad830005777783000056666100000000000",
        Mod.MYSTERY_SHOP to "1000000000001323320000a669ad0001a4600e000046732d00004d70bd00004da6dd00003d96dd0000000000000000000000",
        Mod.ECHO_BENCH to "000000000000008b100000008b100000067771000008ddc0000036cd650000a16a0a3007955557b002555555300000000000",
        Mod.INVISIBILITY_TILE to "0000120000000578610001a6875b4005505710a0054798b0a005427270a00580781390006b56992000018b30000000000000",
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

    /** Стороны шестиугольника клетки: 36 точек вокруг центра, в точках экрана 540x1200. */
    private val RING = run {
        val v = listOf(0f to -32f, 34f to -16f, 34f to 16f, 0f to 32f, -34f to 16f, -34f to -16f)
        (0 until 36).map { i -> val a = v[i / 6]; val b = v[(i / 6 + 1) % 6]; val t = (i % 6 + .5f) / 6f; (a.first + (b.first - a.first) * t) to (a.second + (b.second - a.second) * t) }
    }

    /** Насколько цвет не похож на траву: у неё красный — 0,86 от зелёного, синий — 0,43. */
    private fun strange(c: Int): Float { val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255; return Math.abs(b - .43f * g) + Math.abs(r - .86f * g) }

    /** Доля сторон клетки [ix], которые светятся. */
    fun ring(bmp: Bitmap, ix: Int): Float {
        val c = com.mergetacticsai.strategy.HexGrid.cells[ix]; val kx = bmp.width / 540f; val ky = bmp.height / 1200f; var best = 0
        for (sy in intArrayOf(4, 0, 8, -4)) for (sx in intArrayOf(0, -3, 3)) {
            var n = 0
            for ((dx, dy) in RING) {
                var m = 0f
                for (q in intArrayOf(-3, 0, 3)) { val z = 1f + q / 33f; m = maxOf(m, strange(bmp.getPixel((c.x * bmp.width + (dx * z + sx) * kx).toInt().coerceIn(0, bmp.width - 1), (c.y * bmp.height + (dy * z + sy) * ky).toInt().coerceIn(0, bmp.height - 1)))) }
                if (m > 38f) n++
            }
            if (n > best) best = n
            // Первая же примерка показывает, что светиться здесь нечему.
            if (sy == 4 && sx == 0 && n < 9) return n / 36f
        }
        return best / 36f
    }

    /**
     * Особая клетка: у неё светится контур. На записи 0.18.0 контур проклятой клетки салатовый, а бот до 0.24.0 искал синюю или фиолетовую заливку и
     * не находил её ни в одном раунде. Цвет у других клеток может быть иным, поэтому сравниваем с травой, а не с образцом. Null — такой нет или их
     * несколько: пока войско тащат, подсвечено всё поле.
     */
    fun tile(bmp: Bitmap, busy: (Int) -> Boolean): Int? {
        val n = com.mergetacticsai.strategy.HexGrid.cells.size; val s = FloatArray(n) { ring(bmp, it) }
        val a = (0 until n).maxByOrNull { s[it] }!!; val b = (0 until n).filter { it != a }.maxOf { if (busy(it)) s[it] * .8f else s[it] }
        return a.takeIf { s[a] >= (if (busy(a)) .75f else .7f) && s[a] > b + .2f }
    }
}
