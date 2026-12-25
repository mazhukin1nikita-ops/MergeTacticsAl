package com.mergetacticsai

import com.mergetacticsai.data.Catalog
import com.mergetacticsai.map.Battle
import com.mergetacticsai.map.Rng
import com.mergetacticsai.map.Rules
import com.mergetacticsai.map.S12
import com.mergetacticsai.map.Team
import com.mergetacticsai.strategy.Brain
import com.mergetacticsai.strategy.FightCheck
import com.mergetacticsai.strategy.Hand
import com.mergetacticsai.strategy.Mod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Правила двадцати модификаторов из «Коллекции» игры. */
class ModsTest {
    private fun u(id: String) = S12.index.getValue(id)

    @Test fun everyModifierIsInTheCatalogUnderItsGameName() {
        val names = Catalog.parse(File("src/main/assets/modifiers.json").readText()).map { it.name }.toSet()
        val mods = Mod.entries.filter { it != Mod.NONE }
        assertEquals(20, mods.size)
        for (m in mods) assertTrue(m.title, m.title in names)
    }

    @Test fun firstThreeTwoStarSalesPayExtra() {
        val h = Hand(); h.mod = Mod.TRADE_TRAINING; h.round = 3
        repeat(5) { h.add(u("knight"), 2, false) }; h.add(u("archer"), 1, false)
        val base = Hand.refund(u("knight"), 2)
        assertEquals(0, h.tip(5))
        for (extra in listOf(2, 3, 4, 0)) { val i = (0 until h.n).first { h.star[it] == 2 }; val e = h.elixir; assertEquals(extra, h.tip(i)); h.sell(i); assertEquals(base + extra, h.elixir - e) }
        h.mod = Mod.NONE; h.trades = 0; assertEquals(0, h.tip(0))
    }

    @Test fun traitLevelPaysOnce() {
        val h = Hand(); h.mod = Mod.TRAIT_TRAINING; h.elixir = 0
        h.reach(1); assertEquals(1, h.elixir); h.reach(1); assertEquals(1, h.elixir); h.reach(3); assertEquals(14, h.elixir)
    }

    /** Прыжок в тыл меняет бой, а выбранный симулятором боец на пружине не хуже пустой клетки. */
    @Test fun standPicksUsefulTroop() {
        val own = Team(intArrayOf(u("giant"), u("pekka"), u("musketeer"), u("princess")), intArrayOf(2, 2, 2, 2), intArrayOf(1, 3, 16, 18))
        val foe = Team(intArrayOf(u("mega_knight"), u("knight"), u("firecracker"), u("princess")), intArrayOf(2, 2, 2, 2), intArrayOf(1, 3, 16, 18))
        fun win(t: Team): Float { val b = Battle(5); val r = Rng(9); var x = 0f; repeat(600) { x += b.fight(t, foe, Rules().random(r)) }; return x / 600 }
        val i = FightCheck().stand(own, foe, 7, 1)
        if (i != null) { val t = own.copy(); t.cell[i] = 7; t.tiled = i; t.tile = 1; assertTrue(win(t) >= win(own) - .03f) }
        val t = own.copy(); t.tiled = 1; t.tile = 1; assertNotEquals(win(own), win(t), .001f)
    }
}
