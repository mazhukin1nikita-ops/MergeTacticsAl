package com.mergetacticsai.strategy

import com.mergetacticsai.map.S12

/**
 * Сила состава одним числом. Разность сил двух составов — логит шанса на победу.
 * Веса подобраны логистической регрессией по 1 000 000 боёв случайных составов в симуляторе (tools/sim/PowerFit.kt):
 * на отложенных боях победитель угадан в 86 % случаев (исход боя с 0.27.0 считаем случайнее: так ближе к записям). Настоящие бои с записей модель видела только при проверке.
 */
object Power {
    private const val UNITS = """
knight 0.537 1.222 1.961 3.009
archer 0.847 1.723 2.791 4.772
goblins 0.465 1.158 1.894 2.802
spear_goblin 0.509 1.097 1.788 2.656
bomber 1.076 1.987 2.915 4.200
barbarian 0.600 1.300 2.200 3.400
firecracker 0.863 1.637 2.519 4.205
dart_goblin 0.888 1.848 3.019 4.635
magic_archer 0.868 1.848 3.023 4.608
royal_ghost 0.320 1.172 2.612 5.763
musketeer 1.179 2.109 3.312 5.658
valkyrie 0.873 1.682 2.653 4.844
pekka 1.055 2.187 3.869 7.242
dark_prince 1.112 1.959 2.988 4.370
executioner 0.900 1.800 3.000 4.600
giant_skeleton 0.900 1.700 2.800 4.400
goblin_demolisher 0.700 1.400 2.400 3.800
mini_pekka 0.382 1.192 2.361 4.057
mega_knight 1.496 3.212 5.992 10.820
giant 1.623 2.932 4.511 6.761
witch 0.861 1.743 2.926 4.481
princess 0.954 2.170 3.694 5.884
bandit 0.470 1.358 2.678 4.906
goblin_machine 0.863 1.902 3.175 5.058
royal_giant 1.400 2.700 4.500 7.000
skeleton_king 0.993 2.092 3.539 5.884
golden_knight 1.046 2.702 4.745 8.026
archer_queen 0.806 1.957 3.523 6.331
boss_bandit 1.007 2.367 4.333 7.158
"""
    private const val TRAITS = """
NOBLE 0.826 3.106 4.349
CLAN 0.681 2.032 2.844
FOREST 0.733 1.732 2.425
UNDEAD 0.077 0.537 0.752
GOBLIN 0.012 0.015 0.021
ACE 0.554 1.185 1.659
WARRIOR 0.099 0.312 0.437
TANK 1.526 4.296 6.015
RANGER 1.040 2.419 3.387
ASSASSIN 0.622 1.409 1.973
SUPERSTAR 0.504 1.118 1.565
BLASTER 1.240 2.792 3.909
"""
    private fun table(s: String) = s.trim().lines().associate { l -> l.split(' ').let { p -> p[0] to FloatArray(p.size - 1) { p[it + 1].toFloat() } } }

    /** Вес войска: [номер в S12.troops * 4 + звёзды - 1]. */
    val unit: FloatArray = table(UNITS).let { t -> FloatArray(S12.troops.size * 4) { t.getValue(S12.troops[it / 4].id)[it % 4] } }
    /** Прибавка за уровень свойства: [свойство * 4 + уровень], уровень 0 — ничего. */
    val trait: FloatArray = table(TRAITS).let { t -> FloatArray(48) { if (it % 4 == 0) 0f else t.getValue(S12.T.values()[it / 4].name)[it % 4 - 1] } }
    private val a = IntArray(S12.troops.size) { S12.troops[it].a.ordinal }
    private val b = IntArray(S12.troops.size) { S12.troops[it].b.ordinal }

    /**
     * Сила [n] войск: номера [id] и звёзды [star], учитываются только отмеченные в [mask].
     * [gift] — свойства чучела (биты), [emblem] — свойство от метки у каждого войска (−1 — нет): они добавляют к счётчику свойства единицу.
     */
    fun of(id: IntArray, star: IntArray, n: Int, mask: Int, cnt: IntArray, fav: Long = 0L, favK: Float = 1.5f, gift: Int = 0, emblem: IntArray? = null): Float {
        cnt.fill(0); var s = 0f; var seen = 0L
        for (i in 0 until n) if (mask shr i and 1 == 1) {
            val bit = 1L shl id[i]
            s += unit[id[i] * 4 + star[i] - 1] * (if (fav and bit != 0L) favK else 1f)
            if (seen and bit == 0L) { seen = seen or bit; cnt[a[id[i]]]++; cnt[b[id[i]]]++ }
        }
        if (emblem != null) for (i in 0 until n) if (mask shr i and 1 == 1 && emblem[i] >= 0 && a[id[i]] != emblem[i] && b[id[i]] != emblem[i]) cnt[emblem[i]]++
        if (gift != 0) for (t in 0 until 12) if (gift shr t and 1 == 1) cnt[t]++
        for (t in 0 until 12) { val q = cnt[t] / 2; if (q > 0) s += trait[t * 4 + if (q > 3) 3 else q] }
        return s
    }
}
