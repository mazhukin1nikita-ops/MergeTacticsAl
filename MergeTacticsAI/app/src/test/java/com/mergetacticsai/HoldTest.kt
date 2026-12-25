package com.mergetacticsai

import com.mergetacticsai.map.S12
import com.mergetacticsai.strategy.Brain
import com.mergetacticsai.strategy.Hand
import com.mergetacticsai.strategy.Mod
import com.mergetacticsai.strategy.Turn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** «Первый выбор»: не прокрутить хороший магазин в бою. «Зеркальная скамейка»: не продать того, кого копируем. */
class HoldTest {
    private fun u(id: String) = S12.index.getValue(id)
    private fun hand(m: Mod, e: Int, vararg shop: String) = Hand().apply { mod = m; round = 3; cap = 4; battle = true; elixir = e; left = 15f; strict = true; first = false; for (i in 0..2) this.shop[i] = u(shop[i]) }
    private fun bot() = Brain().apply { fav = Brain.PRO_MASK; favK = Brain.PRO_K; endK = Brain.PRO_END; firstFav = .6f; keepBest = true; iron3 = 1; iron2 = 5; bossK = 3f; hold = true; edgeKeep = true; edgeFav = 2f }

    @Test fun bossBanditStaysInTheShop() {
        val b = bot(); val h = hand(Mod.FIRST_CHOICE, 3, "archer", "boss_bandit", "bomber")
        assertTrue(b.holdFirst(h)); assertEquals(Turn.Kind.WAIT, b.decide(h).kind)
        // Дешёвый магазин с тем же кошельком крутим дальше.
        assertFalse(b.holdFirst(hand(Mod.FIRST_CHOICE, 6, "archer", "bomber", "goblins")))
        // Другое дорогое войско держим, только когда капель почти нет.
        assertTrue(b.holdFirst(hand(Mod.FIRST_CHOICE, 1, "archer", "golden_knight", "bomber")))
        assertFalse(b.holdFirst(hand(Mod.FIRST_CHOICE, 6, "archer", "golden_knight", "bomber")))
        // В других режимах магазин не держим.
        assertFalse(b.holdFirst(hand(Mod.NONE, 3, "archer", "boss_bandit", "bomber")))
    }

    @Test fun mirroredTroopIsNotSold() {
        val b = bot(); val h = hand(Mod.ECHO_BENCH, 0, "archer", "musketeer", "bomber")
        for (x in listOf("knight", "archer", "firecracker", "goblins")) h.add(u(x), 1, true)
        h.add(u("boss_bandit"), 1, false); h.add(u("witch"), 1, false)
        assertEquals(4, b.edge(h))
        repeat(3) { val m = b.decide(h); if (m.kind == Turn.Kind.SELL) { assertTrue(h.id[m.a] != u("boss_bandit")); h.sell(m.a) } }
        assertTrue((0 until h.n).any { h.id[it] == u("boss_bandit") })
    }

    /** Копия, которая сразу даёт звезду, дороже: Гигант 1★ при Гиганте 2★ на поле против Гиганта, которому до звезды ещё три копии (запись 221938, раунд 4). */
    @Test fun copyThatCompletesAStarIsWorthMore() {
        val b = bot().apply { edgeFav = 6f; edgeGain = 20f }
        fun worth(z: Int) = hand(Mod.ECHO_BENCH, 0, "archer", "musketeer", "bomber").let { h -> h.add(u("giant"), z, true); h.add(u("giant"), 1, false); b.edgeWorth(h, 1) }
        assertTrue(worth(2) > worth(3) + 5f)
        // Босс-бандитка важнее дешёвого войска в любом случае.
        val h = hand(Mod.ECHO_BENCH, 0, "archer", "musketeer", "bomber"); h.add(u("archer"), 2, true); h.add(u("archer"), 1, false); h.add(u("boss_bandit"), 1, false)
        assertEquals(2, b.edge(h))
    }

    /** В бою копию даст тот, кто уже стоит в крайнем слоте: продавать нельзя его, даже если рядом такой же ценный. */
    @Test fun troopInTheEdgeSlotIsKeptInBattle() {
        val b = bot().apply { edgeFav = 6f; edgeGain = 20f }; val h = hand(Mod.ECHO_BENCH, 0, "archer", "musketeer", "bomber")
        for (x in listOf("firecracker", "goblins", "witch", "giant", "mega_knight")) h.add(u(x), 1, false)
        b.edgeAt = 4
        repeat(4) { val m = b.decide(h); if (m.kind == Turn.Kind.SELL) { assertTrue(h.id[m.a] != u("mega_knight")); h.sell(m.a); b.edgeAt = (0 until h.n).first { h.id[it] == u("mega_knight") } } }
        assertTrue((0 until h.n).any { h.id[it] == u("mega_knight") })
    }

    /** Топор в запасе: Хлопушка со скамейки входит в состав вместо равного ей по силе бойца и на эликсир не продаётся. */
    @Test fun axeKeepsTheFirecracker() {
        val b = bot(); val h = Hand().apply { round = 3; cap = 3; elixir = 0; left = 6f; strict = true; for (i in 0..2) shop[i] = u("witch") }
        for (x in listOf("knight", "archer", "musketeer")) h.add(u(x), 1, true); h.add(u("firecracker"), 1, false)
        b.carry = u("firecracker")
        assertTrue(b.best(h) shr 3 and 1 == 1)
    }
}
