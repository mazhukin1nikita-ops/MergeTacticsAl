package com.mergetacticsai

import com.mergetacticsai.strategy.FightUnit
import com.mergetacticsai.strategy.Regrets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Разбор ошибок после катки. */
class RegretsTest {
    private val foe = listOf(FightUnit("boss_bandit", 2, 1), FightUnit("knight", 1, 2))

    /** Продал 2★ и проиграл с двумя 1★: это решение и должно оказаться самым дорогим. */
    @Test fun soldTwoStarIsNamed() {
        val r = Regrets(); r.sold("boss_bandit", 2, "17:19:20"); r.sold("archer", 1, "17:19:21")
        r.fight(1, listOf(FightUnit("knight", 1, 0), FightUnit("goblins", 1, 4)), emptyList(), foe, 2, "17:19:33"); r.result(3)
        val c = r.top(); assertTrue(c.isNotEmpty()); assertEquals(1, c[0].round); assertTrue(c[0].did, "boss_bandit" in c[0].did && "2★" in c[0].did)
        assertTrue(c[0].could > c[0].was && c[0].cost > .3f)
        val t = c[0].text { if (it == "boss_bandit") "Босс-бандит" else it }; assertTrue(t, "продал «Босс-бандит» 2★" in t && "здоровья" in t)
    }

    /** Выигранный бой ничего не стоил; соперник, которого не разглядели, не разбирается. */
    @Test fun wonOrBlindFightsAreSkipped() {
        val r = Regrets(); r.sold("mega_knight", 3, "1"); r.fight(1, listOf(FightUnit("knight", 1, 0)), emptyList(), foe, 2, "1"); r.result(0)
        r.sold("mega_knight", 3, "2"); r.fight(2, listOf(FightUnit("knight", 1, 0)), emptyList(), foe + FightUnit("?", 2, 7), 3, "2"); r.result(4)
        assertEquals(0, r.top().size)
    }

    /** Пустое место на поле при нужде — тоже ошибка: на записи 0.24.0 в шестом раунде вышли пятеро из шести. */
    @Test fun emptySlotIsNamed() {
        val r = Regrets(); r.fight(2, listOf(FightUnit("knight", 1, 0), FightUnit("archer", 1, 15)), listOf(FightUnit("mega_knight", 2, 0)), foe, 3, "17:20:00"); r.result(5)
        assertTrue(r.top().any { "mega_knight" in it.did && "пустое место" in it.better })
    }
}
