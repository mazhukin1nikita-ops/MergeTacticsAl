package com.mergetacticsai.live

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Часики над только что выставленной картой. [side] 1 — красные, соперника; 0 — синие, свои. [x], [y] — клетка, [done] — сколько уже прошло, 0..1. */
class Dial(@JvmField val side: Int, @JvmField val x: Float, @JvmField val y: Float, @JvmField val done: Float)

/**
 * Каждую карту, даже заклинание, игра кладёт на поле не сразу: около секунды над этим местом тикают часики. Они всегда одного размера, рисуются поверх войск
 * и ни от арены, ни от облика карты не зависят. По ним видно, что соперник сыграл карту, где и когда, — ещё до того, как бот узнал войско, и даже если войска нет.
 */
object Dials {
    /** Радиусы на экране шириной 540: золотое кольцо и циферблат. */ private const val RING = 13.7f; private const val FACE = 10.6f; private const val EDGE = 16.6f; private const val W = 540f
    /** Сколько точек кольца должны быть золотыми. */ @JvmField var GOLD = .7f
    private var width = 0; private var ringX = IntArray(0); private var ringY = IntArray(0); private var faceX = IntArray(0); private var faceY = IntArray(0); private var edgeX = IntArray(0); private var edgeY = IntArray(0)

    /** Во сколько раз часики крупнее клетки поля, чем на телефоне: на планшете 1,17. */ @JvmField var SIZE = 1f
    private fun fit(w: Int) { if (w == width) return; val k = w / W * SIZE; val rx = ArrayList<Int>(); val ry = ArrayList<Int>()
        // Сверху у часиков ушко: там кольца нет. Первыми идут точки, которые лежат крест-накрест: пустое поле они отсеивают сразу.
        fun ring(r: Float, n: Int): List<Pair<Int, Int>> { val l = ArrayList<Pair<Int, Int>>(); for (i in 0 until n) { val a = i * 2 * PI / n; if (sin(a) < -.86) continue; l += (r * k * cos(a)).roundToInt() to (r * k * sin(a)).roundToInt() }; return l }
        for ((x, y) in ring(RING, 32).let { l -> l.indices.sortedBy { (it * 11) % l.size }.map { l[it] } }) { rx += x; ry += y }
        ringX = rx.toIntArray(); ringY = ry.toIntArray(); val e = ring(EDGE, 28); edgeX = IntArray(e.size) { e[it].first }; edgeY = IntArray(e.size) { e[it].second }
        val fx = ArrayList<Int>(); val fy = ArrayList<Int>(); val n = (FACE / 2f).toInt(); for (j in -n..n) for (i in -n..n) if (i * i + j * j <= n * n) { fx += (i * 2 * k).roundToInt(); fy += (j * 2 * k).roundToInt() }
        faceX = fx.toIntArray(); faceY = fy.toIntArray(); width = w }

    private fun gold(p: Int): Boolean { val r = p shr 16 and 255; val g = p shr 8 and 255; val b = p and 255; return r > 145 && g > 90 && g - b > 42 && r - g in 3..106 }

    @Synchronized fun look(f: Frame, g: Geo): List<Dial> { fit(f.w); val k = f.w / W * SIZE; val m = (EDGE * k).toInt() + 2; val px = f.px; val w = f.w; val out = ArrayList<Dial>(2)
        val x0 = m; val x1 = w - m; val y0 = g.sy(-1f).toInt().coerceAtLeast(m); val y1 = g.sy(33f).toInt().coerceAtMost(f.h - m); val n = ringX.size; val need = (n * GOLD).toInt()
        fun score(x: Int, y: Int): Int { var bad = 0; var i = 0; val o = y * w + x; while (i < n) { if (!gold(px[o + ringY[i] * w + ringX[i]]) && ++bad > n - need) return 0; i++ }; return n - bad }
        // Стрелка растёт из середины циферблата, поэтому сама середина всегда тёмная: этой проверки хватает, чтобы не искать кольцо почти нигде.
        for (y in y0 until y1) { val row = y * w; for (x in x0 until x1) { val p = px[row + x]; if ((p shr 16 and 255) + (p shr 8 and 255) + (p and 255) > CORE) continue; if (score(x, y) == 0) continue
            var bx = x; var by = y; var b = 0; for (j in -2..2) for (i in -2..2) { val q = if (x + i in x0 until x1 && y + j in y0 until y1) score(x + i, y + j) else 0; if (q > b) { b = q; bx = x + i; by = y + j } }
            val tx = (bx - g.ax) / g.tw; val ty = (by - g.ay) / g.th; if (out.any { abs(it.x - tx) < .8f && abs(it.y - ty) < 1f }) continue
            val d = read(px, w, bx, by) ?: continue; out += Dial(d.first, tx, ty, d.second) } }
        return out }

    /** Циферблат: закрашенная часть, белая часть и стрелка. */
    private fun read(px: IntArray, w: Int, x: Int, y: Int): Pair<Int, Float>? { var red = 0; var blue = 0; var white = 0; var dark = 0; val n = faceX.size; val o = y * w + x
        for (i in 0 until n) { val p = px[o + faceY[i] * w + faceX[i]]; val r = p shr 16 and 255; val g = p shr 8 and 255; val b = p and 255; val hi = maxOf(r, g, b); val lo = minOf(r, g, b)
            if (r > 200 && g < 110 && b < 110 && r - g > 110) red++ else if (b > 180 && b - r > 60 && g > 110) blue++ else if (lo > 150 && hi - lo < 34) white++ else if (hi < 125) dark++ }
        val k = maxOf(red, blue); if (red + blue + white + dark < n * .72f || minOf(red, blue) * 6 > k || dark > n * .4f || k < n * .03f || dark == 0) return null
        // Вокруг кольца тёмная кайма: у золотистых досок арены её нет.
        var e = 0; for (i in edgeX.indices) { val p = px[o + edgeY[i] * w + edgeX[i]]; if ((p shr 16 and 255) + (p shr 8 and 255) + (p and 255) < 330) e++ }; if (e < edgeX.size * EDGED) return null
        return (if (red > blue) 1 else 0) to k / (k + white).toFloat() }
    @JvmField var EDGED = 0f; /** Самая светлая середина часиков: сумма трёх цветов. */ private const val CORE = 215
}
