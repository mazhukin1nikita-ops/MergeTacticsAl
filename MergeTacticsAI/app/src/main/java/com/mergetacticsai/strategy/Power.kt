package com.mergetacticsai.strategy

import com.mergetacticsai.map.S12

/**
 * Сила состава одним числом. Разность сил двух составов — логит шанса на победу.
 * Веса подобраны логистической регрессией по 1 000 000 боёв случайных составов в симуляторе (tools/sim/PowerFit.kt):
 * на отложенных боях победитель угадан в 86 % случаев (исход боя с 0.27.0 считаем случайнее: так ближе к записям). Настоящие бои с записей модель видела только при проверке.
 */
object Power {
    private const val UNITS = """
knight 0.404 1.012 1.711 2.517
archer 0.844 1.739 2.742 4.728
goblins 0.446 1.182 1.830 2.737
spear_goblin 0.500 1.079 1.814 2.619
bomber 1.128 1.969 2.924 4.200
barbarian 0.600 1.300 2.200 3.400
firecracker 0.842 1.654 2.487 4.201
dart_goblin 0.866 1.804 2.978 4.546
magic_archer 0.842 1.846 2.943 4.603
royal_ghost 0.339 1.201 2.541 5.779
musketeer 0.990 1.876 3.049 4.990
valkyrie 0.836 1.563 2.602 4.744
pekka 1.056 2.173 3.798 7.206
dark_prince 1.030 1.881 2.892 4.250
executioner 0.900 1.800 3.000 4.600
giant_skeleton 0.900 1.700 2.800 4.400
goblin_demolisher 0.700 1.400 2.400 3.800
mini_pekka 0.412 1.208 2.337 3.966
mega_knight 1.442 3.184 5.985 10.810
giant 1.282 2.362 3.898 5.773
witch 0.849 1.712 2.793 4.317
princess 0.937 2.171 3.639 5.774
bandit 0.465 1.314 2.689 4.768
goblin_machine 0.862 1.815 3.176 4.953
royal_giant 1.400 2.700 4.500 7.000
skeleton_king 0.983 1.995 3.459 5.676
golden_knight 1.032 2.619 4.728 7.914
archer_queen 0.767 1.864 3.501 6.210
boss_bandit 0.838 2.126 3.842 6.435
"""
    private const val TRAITS = """
NOBLE 0.773 2.932 4.105
CLAN 0.647 1.953 2.734
FOREST 0.692 1.766 2.472
UNDEAD 0.078 0.484 0.678
GOBLIN 0.040 0.011 0.015
ACE 0.500 1.117 1.564
WARRIOR 0.077 0.265 0.371
TANK 1.419 4.189 5.865
RANGER 1.076 2.359 3.303
ASSASSIN 0.546 1.276 1.786
SUPERSTAR 0.507 1.055 1.477
BLASTER 1.227 2.789 3.905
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
