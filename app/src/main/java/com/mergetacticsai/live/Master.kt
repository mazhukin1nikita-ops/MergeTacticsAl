package com.mergetacticsai.live

import com.mergetacticsai.duel.Ai
import com.mergetacticsai.duel.Weights
import kotlin.math.min

/**
 * «Мастер», настроенный на одной колоде. Ходы ему подсказывает модель, а он просчитывает каждый вперёд, сравнивает со своими и решает.
 * Подсказывает GolemSmash (ключ by=smash) или своя модель, выученная на ходах топов (by=top): на одинаковых раскладах с первой побед больше.
 * Файл (assets/live/master_hog.txt): в первой строке настройки просчёта, дальше сеть оценки, как в duel/net.txt.
 * Настройки подобраны у точного судьи (tools/hog): зрение и задержка как на телефоне, соперник — «Мастер» с колодами из боёв высших лиг.
 */
class Master(text: String) {
    private val keys = text.lineSequence().first().trim().split(';').filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
    /** Сеть оценки; null — заводская. */ val net: String? = text.substringAfter('\n', "").trim().ifEmpty { null }
    /** Чьи подсказки: файлы модели и имён в assets/live. */ val smash = keys["by"] == "smash"
    val model get() = if (smash) "smash.onnx" else "top.onnx"; val names get() = if (smash) "smash_names.txt" else "top_names.txt"
    private fun f(k: String, d: Float) = keys[k]?.toFloatOrNull() ?: d
    val weights = Weights.DEFAULT.clone().also { w -> for (i in w.indices) w[i] = f("w$i", w[i]) }
    val lv = Ai.Level(f("h", 5.5f), f("r", 12f).toInt(), f("top", 4f).toInt(), 0f, f("e", .4f))
    fun tune(b: Brain) { weights.copyInto(b.ai.weights.w, 0, 0, min(weights.size, b.ai.weights.w.size)); b.ai.pro = f("pro", 3f).toInt(); b.ai.blend = f("m", 0f); b.calm = f("cm", 1f) > 0f; b.trust = f("tr", 0f); b.lean = f("ln", 0f); b.hints = f("hi", 4f).toInt(); b.brim = f("fu", 0f); b.press = f("pr", 0f); b.shy = f("lo", 3f); b.outs = f("cy", 0f); b.keep = f("kp", 0f); b.place = f("pc", 0f); b.chain = f("ch", 0f).toInt(); b.sides = f("sd", 0f).toInt(); b.edges = f("ed", 0f) > 0f; b.SKILL = f("sk", 1f) > 0f; b.ai.early = f("ea", 1f) > 0f }
}
