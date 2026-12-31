package com.mergetacticsai.live

import kotlin.math.abs

/**
 * Летящая Бочка с гоблинами. Обычное зрение её не знает: значка и полосы у неё нет, и бот принимал её за своего Рыцаря, а гоблинов замечал, когда они уже били
 * башню. Бочка летит от короля почти три секунды, и всё это время на неё можно ответить. Ищет её отдельная маленькая сеть, а здесь проверяется, что находка
 * лежит на пути от чужого короля к нашей башне, и считается, где бочка над полем и когда упадёт.
 */
object Barrels {
    /** Карта ответа сети: клетки 8 × 8 точек вида поля. */ const val W = 46; const val H = 62; private const val STEP = 8f
    @JvmField var SURE = .5f
    /** Какую долю пути бочка проходит за секунду: измерено на записях. */ const val PACE = .37f
    /** На какой высоте экрана (в клетках) бочка, пролетевшая такую долю пути: она летит по дуге. */ private val AT = floatArrayOf(0f, .15f, .3f, .4f, .5f, .6f, .7f, .8f, .9f, 1f); private val ROW = floatArrayOf(1.2f, 1.5f, 2.2f, 3.4f, 5.7f, 8.2f, 11.2f, 14.6f, 19f, 25f)
    private fun row(k: Float): Float { var i = 1; while (i < AT.size - 1 && k > AT[i]) i++; val q = ((k - AT[i - 1]) / (AT[i] - AT[i - 1])).coerceIn(0f, 1f); return ROW[i - 1] + (ROW[i] - ROW[i - 1]) * q }

    /** Бочка: [side] 0 — летит к левой нашей башне, 1 — к правой; [done] — доля пути. */
    class Fly(@JvmField val side: Int, @JvmField val done: Float, @JvmField val sure: Float, /** Где её рисует игра, в клетках экрана. */ @JvmField val x: Float, @JvmField val y: Float) {
        /** Где она над полем, если считать, что летит с такой скоростью [speed], как в просчёте: там важно, через сколько она упадёт. */
        fun ground(speed: Float): FloatArray { val left = ((1f - done) / PACE * speed / PATH).coerceIn(0f, 1f); val k = 1f - left; return floatArrayOf(9f + (if (side == 0) -1 else 1) * 5.5f * k, 3f + 22.5f * k) } }
    private const val PATH = 23.16f

    /** Разбирает ответ сети: [heat] — уверенность по клеткам, до сигмоиды. */
    fun read(heat: FloatArray?): List<Fly> { if (heat == null || heat.size < W * H) return emptyList(); val out = ArrayList<Fly>(2); val floor = Math.log((SURE / (1f - SURE)).toDouble()).toFloat()
        for (j in 0 until H) for (i in 0 until W) { val v = heat[j * W + i]; if (v < floor) continue; var top = true; var sx = 0f; var sy = 0f; var sw = 0f
            for (b in -2..2) for (a in -2..2) { val x = i + a; val y = j + b; if (x !in 0 until W || y !in 0 until H) continue; val q = heat[y * W + x]; if (q > v || q == v && (b < 0 || b == 0 && a < 0)) top = false; if (abs(a) < 2 && abs(b) < 2) { val p = sig(q); sx += p * (x + .5f); sy += p * (y + .5f); sw += p } }
            if (!top) continue; val tx = (sx / sw * STEP - Geo.GX) / Geo.GW; val ty = (sy / sw * STEP + Geo.VTOP - Geo.GY) / Geo.GH; val k = abs(tx - 9f) / 5.5f
            // У самого короля ещё не видно, в какую сторону она летит. А вне дуги бочек не бывает: это рисунок арены или чужая бочка на земле.
            if (k !in .06f..1.05f || abs(ty - row(k)) > 1.4f + 2.2f * k) continue
            val f = Fly(if (tx < 9f) 0 else 1, k.coerceAtMost(1f), sig(v), tx, ty); val same = out.indexOfFirst { it.side == f.side }; if (same < 0) out += f else if (f.sure > out[same].sure) out[same] = f }
        return out }
    private fun sig(v: Float) = (1.0 / (1.0 + Math.exp(-v.toDouble()))).toFloat()
}
