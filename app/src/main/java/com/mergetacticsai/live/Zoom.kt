package com.mergetacticsai.live

import kotlin.math.max
import kotlin.math.min

/**
 * Имена войск крупным планом. Большая сеть видит всё поле уменьшенным и на незнакомой арене путает имена, а подарки у реки и облик башен
 * принимает за войска. Эта сеть смотрит на каждую отметку отдельно, вырезкой 72 × 72 из кадра, и кроме 99 войск знает ответ «здесь войска нет».
 * Обучена для этого приложения (tools/names): кадры и вырезки — Clash-Royale-Detection-Dataset (wty-yy), фон — поля из записей боёв.
 */
object Zoom {
    const val S = 72
    /** Сторона вырезки в клетках и на сколько клеток её середина выше отметки. */ const val WIN = 3.561f; const val UP = 1.04f
    /** Новых карт в наборе нет: про них по-прежнему отвечает большая сеть. */
    private val NEW = setOf("bomb", "berserker", "boss_bandit", "goblin_demolisher", "goblin_machine", "goblinstein", "goblinstein_doctor", "rune_giant", "spirit_empress", "spirit_empress_mounted", "suspicious_bush")
    val NAMES = Names.UNITS.filter { it !in NEW }; private val at = NAMES.map { Names.UNITS.indexOf(it) }.toIntArray(); private val fresh = NEW.map { Names.UNITS.indexOf(it) }.toIntArray()
    /** Номер ответа «не войско». */ val NONE = NAMES.size
    /** Сколько весит ответ большой сети рядом с ответом этой; с какой вероятности «не войско» отметку убираем. */ @JvmField var OLD = .25f; @JvmField var DROP = .6f

    fun cut(f: Frame, g: Geo, spots: List<Spot>): ByteArray { val one = S * S * 3; val b = ByteArray(one * spots.size); val h = WIN * g.tw / 2
        for ((i, s) in spots.withIndex()) { val x = g.sx(s.x); val y = g.sy(s.y - UP); f.grab(x - h, y - h, x + h, y + h, S, S, b, one * i) }; return b }

    /** Складывает оба ответа; null — здесь не войско. */
    fun merge(s: Spot, p: FloatArray): Spot? {
        val none = Math.exp(p[NONE].toDouble()).toFloat(); if (none >= DROP) return null
        val n = FloatArray(s.name.size); val low = max(-9f, p[NONE]) - 1f; for (i in fresh) n[i] = s.name[i] * OLD + low; for (i in at.indices) n[at[i]] = s.name[at[i]] * OLD + max(-9f, p[i])
        return Spot(s.side, s.x, s.y, s.p * min(1f, 1.15f - none), n, s.mark, s.blind, s.hp, 1f - Math.exp(p.indices.filter { it != NONE }.maxOf { p[it] }.toDouble()).toFloat())
    }
}
