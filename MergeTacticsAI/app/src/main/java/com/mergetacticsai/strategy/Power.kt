package com.mergetacticsai.strategy

import com.mergetacticsai.map.S12

/**
 * Сила состава одним числом. Разность сил двух составов — логит шанса на победу.
 * Веса подобраны логистической регрессией по 1 000 000 боёв случайных составов в симуляторе (tools/sim/PowerFit.kt):
 * на отложенных боях победитель угадан в 89 % случаев. Настоящие бои с записей модель видела только при проверке.
 */
object Power {
    private const val UNITS = """
knight 0.367 1.058 1.855 2.817
archer 0.730 1.588 2.690 4.781
goblins 0.541 1.206 1.962 2.873
spear_goblin 0.476 1.049 1.760 2.627
bomber 1.007 1.895 2.900 4.206
barbarian 0.600 1.300 2.200 3.400
firecracker 0.793 1.569 2.493 4.215
dart_goblin 0.800 1.736 2.913 4.566
magic_archer 0.808 1.693 2.910 4.677
royal_ghost 0.366 1.217 2.784 6.644
musketeer 0.922 1.844 3.049 5.120
valkyrie 0.880 1.696 2.738 5.119
pekka 1.565 3.071 5.245 9.898
dark_prince 1.181 2.047 3.187 4.621
executioner 0.900 1.800 3.000 4.600
giant_skeleton 0.900 1.700 2.800 4.400
goblin_demolisher 0.700 1.400 2.400 3.800
mini_pekka 0.372 1.242 2.446 4.217
mega_knight 1.483 3.355 6.445 12.041
giant 1.333 2.477 4.018 6.207
witch 0.783 1.593 2.734 4.412
princess 0.868 2.018 3.605 5.910
bandit 0.478 1.433 2.824 5.333
goblin_machine 0.920 1.976 3.333 5.505
royal_giant 1.400 2.700 4.500 7.000
skeleton_king 1.028 2.162 3.733 6.301
golden_knight 1.120 2.854 5.246 9.013
archer_queen 0.753 1.864 3.436 6.344
boss_bandit 0.901 2.247 4.253 7.195
"""
    private const val TRAITS = """
NOBLE 0.807 3.175 4.445
CLAN 0.715 2.071 2.899
FOREST 0.682 1.833 2.566
UNDEAD 0.057 0.556 0.778
GOBLIN 0.045 0.045 0.045
ACE 0.568 1.246 1.744
WARRIOR 0.128 0.509 0.713
TANK 1.492 4.638 6.493
RANGER 1.077 2.626 3.676
ASSASSIN 0.629 1.527 2.138
SUPERSTAR 0.595 1.342 1.879
BLASTER 1.267 2.993 4.190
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
