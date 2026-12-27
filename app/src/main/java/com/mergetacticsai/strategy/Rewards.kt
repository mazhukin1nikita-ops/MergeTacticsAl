package com.mergetacticsai.strategy

import com.mergetacticsai.map.S12

/** Награда за слияния: вид, войско, свойство метки (номер в S12.T), ступень (1 — 3 слияния, 2 — 20, 3 — 45). */
data class Reward(val kind: String, val troop: String? = null, val trait: Int = -1, val stars: Int = 1) {
    val title: String get() = when (kind) {
        "troop" -> "войско $stars★"; "emblem" -> "метка «${S12.T.values().getOrNull(trait)?.let { Rewards.TRAIT.getValue(it) } ?: "?"}»"
        else -> Rewards.NAMES[kind] ?: "награда"
    }
}

/**
 * Какую из двух наград взять. Порядок собран из двух источников: симулятор каток (по 1000–2400 выборов на каждую награду) и 14 выборов двух игроков 3000+
 * на видео. Там, где они спорят, решает видео: снаряжение симулятор знает только приблизительно, а игроки берут его всегда, даже вместо «+1 к команде».
 */
object Rewards {
    val NAMES = mapOf("elixir3" to "+3 эликсира", "income" to "капля в начале 5 раундов", "merge10" to "капля за 10 слияний", "team" to "+1 к команде", "dummy" to "Особое чучело",
        "lock1" to "новобранец 1★", "lock2" to "новобранец 2★", "lock3" to "новобранец 3★", "gear" to "снаряжение", "l_gear" to "легендарное снаряжение",
        "axe" to "Топор валькирии", "sword" to "Меч П.Е.К.К.А.", "lance" to "Копьё принца", "hook" to "Крюк рыбака", "shield" to "Щит девы", "blessing" to "Благословение целительницы",
        "l_axe" to "Легендарный топор", "l_shield" to "Легендарный щит", "dagger" to "Кинжал герцогини")
    val TRAIT = mapOf(S12.T.NOBLE to "Благородный", S12.T.CLAN to "Клан", S12.T.FOREST to "Лес", S12.T.UNDEAD to "Нежить", S12.T.GOBLIN to "Гоблин", S12.T.ACE to "Ас", S12.T.WARRIOR to "Воин",
        S12.T.TANK to "Танк", S12.T.RANGER to "Рейнджер", S12.T.ASSASSIN to "Ассасин", S12.T.SUPERSTAR to "Суперзвезда", S12.T.BLASTER to "Бластер")

    /**
     * Ценность награды в условных баллах. [have] — есть ли такое войско на руках, [build] — из сборки ли оно, [gain] — насколько метка усилит наш состав
     * по [Power], [round] — раунд: «капля за слияние» к концу катки не успевает окупиться.
     */
    fun worth(r: Reward, have: Boolean, build: Boolean, gain: Float, round: Int): Float = when (r.kind) {
        "sword" -> 1f; "axe" -> .95f; "elixir3" -> .8f
        "shield", "lance", "hook", "blessing", "gear" -> .7f
        "income" -> if (round <= 4) .5f else .3f
        "lock1" -> .3f
        "merge10" -> if (round <= 6) .9f else .5f
        "lock2" -> .6f; "dummy" -> .58f
        "emblem" -> .4f + .3f * (gain / 3f).coerceIn(0f, 1f) + (when (S12.T.values().getOrNull(r.trait)) { S12.T.TANK -> .35f; S12.T.NOBLE -> .15f; S12.T.RANGER, S12.T.BLASTER -> .05f; else -> 0f })
        "l_axe", "dagger", "l_shield", "l_gear" -> .85f
        "team" -> .65f; "lock3" -> .5f
        "troop" -> when (r.stars) {
            1 -> .4f + (if (have) .15f else 0f) + (if (build) .1f else 0f)
            2 -> .5f + (if (build) .3f else 0f) + (if (have) .05f else 0f)
            else -> .6f + (if (build) .2f else 0f) + (if (have && build) .15f else 0f)
        }
        else -> .45f
    }

    /** Кому отдать метку [trait]: только тому, у кого этого свойства нет, иначе она пропадёт. Из них — сильнейшему. -1 — некому. */
    fun wearer(trait: Int, ids: List<String?>, stars: List<Int>): Int {
        var b = -1; var bs = -1f
        for (i in ids.indices) {
            val t = ids[i]?.let { S12.index[it] }?.let { S12.troops[it] } ?: continue
            if (trait >= 0 && (t.a.ordinal == trait || t.b.ordinal == trait)) continue
            val z = stars[i].coerceIn(1, 4) - 1; val s = t.hp[z] * .5f + t.dmg[z] / t.hit * 6f
            if (s > bs) { bs = s; b = i }
        }
        return b
    }
}
