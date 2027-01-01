package com.mergetacticsai.live

import kotlin.math.abs

/** Выбор самого быстрого запуска сети: сами замеры делает [OrtNets.tune]. */
object Speed {
    /** Что пробуем: обычный процессор на 4, 6 и всех ядрах, потом XNNPACK («x»). */
    fun variants(cores: Int): List<String> = (listOf(4, 2, 6, 8).filter { it == 4 || it <= cores }.map { "$it" } + "4x")
    /** Обычное время без разгона: первый прогон выбрасываем, из остальных берём середину. */
    fun typical(ms: FloatArray): Float { val s = ms.drop(1).sorted(); return if (s.isEmpty()) Float.MAX_VALUE else s[s.size / 2] }
    /** Время без помех: пока телефон занят другим, прогоны бывают длиннее в десять раз, но короче своего сеть не считает никогда. */
    fun fastest(ms: FloatArray): Float = ms.drop(1).minOrNull() ?: Float.MAX_VALUE
    /** Одинаковы ли ответы двух вариантов. */
    fun same(a: FloatArray, b: FloatArray) = a.size == b.size && a.indices.all { abs(a[it] - b[it]) < .02f }
    /** Первый вариант — привычный: меняем его, только если другой быстрее хотя бы на 7 %. */
    fun best(all: List<Pair<String, Float>>): String? { val a = all.firstOrNull() ?: return null; val b = all.minByOrNull { it.second }!!; return if (b.second < a.second * .93f) b.first else a.first }
}
