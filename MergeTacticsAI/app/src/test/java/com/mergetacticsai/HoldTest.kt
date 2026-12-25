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
}
