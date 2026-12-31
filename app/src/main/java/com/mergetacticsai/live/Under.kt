package com.mergetacticsai.live

/**
 * Какая карта вышла под часиками. Обычное зрение называет каждое войско отдельно и по одному кадру, а стайки (Скелеты, Летучие мыши, Стражники) ещё и путает.
 * Здесь картинка всегда одна и та же: середина — часики, вокруг — всё, что карта поставила, и первые две секунды она меняется одинаково у любого игрока.
 * Поэтому отдельная сеть (assets/live/drop.onnx) сразу отвечает, какая это карта, а ответы нескольких кадров складываются.
 * Обучена для этого приложения (tools/drop) на розыгрышах, где карту видно по руке игрока, и на размеченных вручную картах соперников.
 */
object Under {
    const val S = 112
    /** Клетка шириной столько точек была при обучении; сколько точек вокруг часиков в вырезке: по бокам, сверху и снизу. */ private const val TILE = 29.268f; private const val SIDE = 83.125f; private const val UP = 113.125f; private const val DOWN = 53.125f
    /** Когда смотреть: раньше войска ещё нет, позже оно уже ушло. Секунды от розыгрыша. */ @JvmField var FROM = .45f; @JvmField var TILL = 2.3f
    /** Ответ «это не карта»: бомба, которая осталась от Гигантского скелета, тоже тикает. */ const val NONE = "none"

    fun cut(f: Frame, g: Geo, at: List<Brain.Put>): ByteArray { val one = S * S * 3; val b = ByteArray(one * at.size); val z = g.tw / TILE
        for ((i, p) in at.withIndex()) { val x = g.sx(p.x); val y = g.sy(p.y); f.grab(x - SIDE * z, y - UP * z, x + SIDE * z, y + DOWN * z, S, S, b, one * i) }; return b }
}
