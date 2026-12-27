package com.mergetacticsai

import com.mergetacticsai.map.Battle
import com.mergetacticsai.map.Rng
import com.mergetacticsai.map.Rules
import com.mergetacticsai.map.S12
import com.mergetacticsai.map.Team
import com.mergetacticsai.strategy.Brain
import com.mergetacticsai.strategy.ItemBook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Герцогиня кинжалов: кому кинжал, как бот узнаёт его в запасе и что он меняет в бою. */
class DuchessTest {
    private fun look(id: String) = ItemBook.items.first { it.id == id }.look.let { l -> IntArray(64) { l.substring(it * 6, it * 6 + 6).toInt(16) } }

    @Test fun shooterFirst() {
        assertEquals(1, ItemBook.daggerTo(listOf("knight" to 2, "firecracker" to 1, "spear_goblin" to 1), -1))
        assertEquals(-1, ItemBook.daggerTo(emptyList(), -1))
    }

    @Test fun valkyrieTakesItFromTwoStars() {
        assertEquals(1, ItemBook.daggerTo(listOf("firecracker" to 3, "valkyrie" to 2, "giant" to 3), 0))
        assertEquals(0, ItemBook.daggerTo(listOf("firecracker" to 2, "valkyrie" to 1), 0))
    }

    @Test fun valkyrieKeepsIt() = assertEquals(0, ItemBook.daggerTo(listOf("valkyrie" to 2, "firecracker" to 4, "princess" to 3), 0))

    @Test fun noSwapWithoutClearGain() = assertEquals(0, ItemBook.daggerTo(listOf("firecracker" to 2, "archer" to 2), 0))

    @Test fun daggerIsSeenOnlyWhenPossible() {
        assertEquals("dagger", ItemBook.match(look("dagger"), true)?.id)
        assertTrue(ItemBook.match(look("dagger"))?.id != "dagger")
        for (id in listOf("axe", "lance", "hook")) { assertEquals(id, ItemBook.match(look(id), true)?.id); assertEquals(id, ItemBook.match(look(id))?.id) }
        assertNull(ItemBook.match(IntArray(64) { 0xffffff }, true))
    }

    @Test fun valkyrieIsInTheBuildOnlyForDuchess() {
        val v = 1L shl S12.index.getValue("valkyrie")
        assertEquals(0L, Brain.PRO_MASK and v)
        assertEquals(Brain.PRO_MASK or v, Brain.DUCHESS_MASK)
    }

    @Test fun daggerHelpsInTheSimulator() {
        val b = Battle(3); val r = Rng(4); fun x(s: String) = S12.index.getValue(s)
        fun wins(gear: Int): Float { var w = 0f
            repeat(3000) { val a = Team(intArrayOf(x("firecracker"), x("knight")), intArrayOf(2, 2), intArrayOf(17, 2)); a.gear = intArrayOf(gear, 0)
                w += b.fight(a, Team(intArrayOf(x("musketeer"), x("knight")), intArrayOf(2, 2), intArrayOf(17, 2)), Rules().random(r)) }
            return w / 3000 }
        assertTrue(wins(Rules.DAGGER) > wins(0) + .05f)
    }
}
