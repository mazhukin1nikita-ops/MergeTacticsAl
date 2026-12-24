package com.mergetacticsai.strategy

import com.mergetacticsai.map.Rng

/**
 * Взгляд вперёд. Перед ходом доигрывает остаток раунда много раз со случайными магазинами — смело, обычно, осторожно и совсем без продаж —
 * и выбирает ту линию, после которой состав и запас в среднем лучше. Магазины у всех линий одни и те же, поэтому сравнение честное.
 * На 5000 парных каток это улучшило среднее место на 0,049 ± 0,020.
 */
class Lookahead(private val base: BrainParams, private val rolls: Int = 8, private val lines: FloatArray = floatArrayOf(1f, 0f, .4f, 2.2f),
    /** Во сколько единиц силы ценим каплю эликсира и слияние, оставшиеся после раунда. */
    private val drop: Float = .15f, private val merge: Float = .1f, private val gain: Float = .15f) {
    private val b = Brain(base); private val h = Hand()

    /** Лучший множитель цены капли для [now]. [seed] одинаков для всех линий. */
    fun choose(now: Hand, fav: Long, seed: Long, speed: Float = 1f): Float {
        b.fav = fav
        var best = 1f; var bv = -1e9f
        for (x in lines) {
            b.bold = x; var sum = 0f
            for (q in 0 until rolls) { h.set(now); sum += finish(Rng(seed * 31 + q), speed) }
            val v = sum / rolls + (if (x == 1f) gain else 0f)
            if (v > bv) { bv = v; best = x }
        }
        return best
    }

    private fun finish(r: Rng, speed: Float): Float {
        var g = 0; val m0 = h.merges
        while (h.left > 0f && g++ < 60) {
            val m = b.decide(h)
            when (m.kind) {
                Turn.Kind.BUY -> { if (!h.canBuy(m.a)) break; h.buy(m.a, r); h.left -= .9f * speed }
                Turn.Kind.SELL -> { h.sell(m.a); h.left -= .4f * speed }
                Turn.Kind.PUT -> { h.field[m.a] = true; h.left -= .6f * speed }
                Turn.Kind.SWAP -> { h.field[m.a] = true; h.field[m.b] = false; h.elixir += Hand.refund(h.id[m.b], h.star[m.b]); h.remove(m.b); h.left -= speed }
                else -> if (h.left > base.tail) h.left = base.tail else break
            }
        }
        var on = 0; for (i in 0 until h.n) if (h.field[i]) on = on or (1 shl i)
        return b.power(h, on) + drop * h.elixir + merge * (h.merges - m0)
    }
}
