package com.mergetacticsai.live

import com.mergetacticsai.duel.Ai
import com.mergetacticsai.duel.Weights
import kotlin.math.min

/**
 * «Мастер», выученный на одной колоде. Ходы ему подсказывает модель live/top.onnx, обученная на ходах топов, а он просчитывает каждый вперёд и решает.
 * Файл (assets/live/master_hog.txt): в первой строке настройки просчёта, дальше сеть оценки, как в duel/net.txt.
 * Настройки подобраны у точного судьи (tools/hog): зрение и задержка как на телефоне, соперник — «Мастер» с колодами из боёв высших лиг.
 */
class Master(text: String) {
    private val keys = text.lineSequence().first().trim().split(';').filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
    /** Сеть оценки; null — заводская. */ val net: String? = text.substringAfter('\n', "").trim().ifEmpty { null }
    private fun f(k: String, d: Float) = keys[k]?.toFloatOrNull() ?: d
    val weights = Weights.DEFAULT.clone().also { w -> for (i in w.indices) w[i] = f("w$i", w[i]) }
    val lv = Ai.Level(f("h", 5.5f), f("r", 12f).toInt(), f("top", 4f).toInt(), 0f, f("e", .4f))
    fun tune(b: Brain) { weights.copyInto(b.ai.weights.w, 0, 0, min(weights.size, b.ai.weights.w.size)); b.ai.pro = f("pro", 3f).toInt(); b.ai.blend = f("m", 0f); b.calm = true; b.trust = f("tr", 0f); b.lean = f("ln", 0f); b.hints = f("hi", 4f).toInt() }
}
