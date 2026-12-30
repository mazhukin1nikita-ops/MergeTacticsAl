package com.mergetacticsai.live

import java.util.Locale

/** Картинка: по три байта на точку. */
class Pic(@JvmField val w: Int, @JvmField val h: Int, @JvmField val rgb: ByteArray)
/** Мини-карта: картинка карты, а если её не загружали — снимок войска с поля или значок. */
class Mini(@JvmField val key: String, @JvmField val icon: String, @JvmField val cost: Int, @JvmField val pic: Pic? = null)
/** Что показывает полоска: эликсир соперника, четыре карты у него в руке (1–4) и четыре в очереди (5–8). null — карта ещё неизвестна. */
class Board(@JvmField val foe: Float, /** Была догадка: число приблизительное. */ @JvmField val rough: Boolean, @JvmField val hand: List<Mini?>, @JvmField val queue: List<Mini?>,
    /** Свой эликсир по тому же счёту и сколько его на шкале игры: сходятся — счёту можно верить. */ @JvmField val mine: Float, @JvmField val real: Int)

/** Чем рисовать: на телефоне это Canvas, в проверке — обычная картинка. Все размеры в тысяча восьмидесятых ширины экрана. */
interface Pen {
    fun box(x: Float, y: Float, w: Float, h: Float, color: Int, round: Float = 0f)
    fun drop(x: Float, y: Float, w: Float, h: Float, color: Int)
    /** [x] — середина строки, [y] — её низ. */ fun text(s: String, x: Float, y: Float, size: Float, color: Int, edge: Int = 0)
    fun pic(p: Pic, x: Float, y: Float, w: Float, h: Float, dim: Boolean)
}

/**
 * Полоска соперника поверх игры, как в повторе: капля с числом, шкала, рука и очередь. Лежит там, где боту смотреть не нужно: левее часов, выше поля и
 * мимо числа над чужим королём, а у середины верха оставлено место под камеру.
 */
object Panel {
    const val HIGH = 240f
    private const val WOOD = 0xF05A1B22.toInt(); private const val DARK = 0xFF2A0D14.toInt(); private const val PINK = 0xFFD03CE6.toInt(); private const val DEEP = 0xFF9A1FB5.toInt(); private const val WHITE = -1; private const val BLACK = 0xFF000000.toInt(); private const val GOLD = 0xFFFFD34E.toInt(); private const val SLATE = 0xFF3B4658.toInt(); private const val GREY = 0xFF8C93A0.toInt()
    fun say(v: Float) = String.format(Locale.US, "%.1f", (v * 10).toInt() / 10f).replace('.', ',')

    fun draw(p: Pen, b: Board) {
        p.box(4f, 4f, 494f, 88f, WOOD, 14f); p.box(4f, 80f, 412f, 158f, WOOD, 14f); p.box(590f, 4f, 288f, 92f, WOOD, 14f)
        // Шкала: десять делений, как в игре.
        val x0 = 98f; val one = 39f; p.box(x0 - 4, 16f, one * 10 + 8, 40f, BLACK, 8f); p.box(x0, 20f, one * 10, 32f, DARK, 5f); if (b.foe > .05f) p.box(x0, 20f, one * b.foe, 32f, PINK, 5f); for (i in 1..9) p.box(x0 + one * i - 1f, 20f, 2f, 32f, 0x66000000)
        p.drop(8f, 4f, 84f, 82f, DEEP); p.text(if (b.rough) "≈${b.foe.toInt()}" else if (b.foe >= 9.95f) "10" else say(b.foe), 50f, 70f, 40f, if (b.rough) GOLD else WHITE, BLACK)
        p.text("мой: счёт ${say(b.mine)}  игра ${if (b.real < 0) "?" else b.real}", 296f, 80f, 22f, if (b.real < 0 || kotlin.math.abs(b.mine - b.real - .5f) <= 1f) WHITE else GOLD, BLACK)
        for (i in 0..3) card(p, b.hand.getOrNull(i), 10f + i * 100f, 92f, 96f, 140f, b.foe, i + 1)
        for (i in 0..3) card(p, b.queue.getOrNull(i), 596f + i * 70f, 10f, 66f, 80f, 99f, i + 5)
    }
    private fun card(p: Pen, m: Mini?, x: Float, y: Float, w: Float, h: Float, have: Float, turn: Int) {
        p.box(x, y, w, h, if (turn == 5) GOLD else BLACK, 10f); p.box(x + 3, y + 3, w - 6, h - 6, SLATE, 8f); val big = h > 100
        if (m == null) p.text("?", x + w / 2, y + h * .66f, if (big) 64f else 40f, GREY)
        else { val poor = have < m.cost; if (m.pic != null) p.pic(m.pic, x + 3, y + 3, w - 6, h - 6, poor) else p.text(m.icon, x + w / 2, y + h * .58f, if (big) 60f else 40f, WHITE); if (poor) p.box(x + 3, y + 3, w - 6, h - 6, 0x77303540, 8f)
            val s = if (big) 46f else 32f; p.drop(x + w / 2 - s / 2, y + h - s - 1, s, s, if (poor) 0xFF6B5570.toInt() else DEEP); p.text("${m.cost}", x + w / 2, y + h - s * .2f, s * .62f, WHITE, BLACK) }
        val n = if (big) 30f else 22f; p.box(x + 2, y + 2, n, n + 2, BLACK, 6f); p.text("$turn", x + 2 + n / 2, y + n * .9f, n * .9f, if (turn == 5) GOLD else WHITE)
    }
}
