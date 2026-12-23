package com.mergetacticsai

import com.mergetacticsai.strategy.LineSwap
import com.mergetacticsai.strategy.LineUnit
import com.mergetacticsai.strategy.LineUp
import com.mergetacticsai.strategy.SpinAction
import com.mergetacticsai.strategy.SpinCard
import com.mergetacticsai.strategy.SpinPlanner
import com.mergetacticsai.strategy.SpinUnit
import org.junit.Assert.*
import org.junit.Test

class LineUpTest {
    private fun u(ref: Int, field: Boolean, id: String, score: Int, stars: Int = 1, goblin: Boolean = false) = LineUnit(ref, field, id, stars, score, goblin)

    @Test fun strongerFromBenchReplacesWeakest() {
        val all = listOf(u(1, true, "a", 4), u(2, true, "b", 2), u(0, false, "c", 12, 2))
        assertEquals(LineSwap(0, 2), LineUp.next(all, 2, 0))
    }
    @Test fun nothingToChange() { assertNull(LineUp.next(listOf(u(1, true, "a", 4), u(2, true, "b", 3), u(0, false, "c", 3)), 2, 0)) }
    @Test fun freeCellNeedsNoVictim() { assertEquals(LineSwap(3, null), LineUp.next(listOf(u(1, true, "a", 4), u(3, false, "c", 2)), 2, 0)) }
    /** В первых раундах на поле должны быть два разных гоблина. */
    @Test fun twoGoblinsInEarlyRounds() {
        val all = listOf(u(1, true, "giant", 4), u(2, true, "spear_goblin", 2, goblin = true), u(3, true, "witch", 5), u(0, false, "goblins", 2, goblin = true))
        assertEquals(LineSwap(0, 1), LineUp.next(all, 3, 2))
        assertNull(LineUp.next(all, 3, 0))
    }
    @Test fun threeStarsStay() {
        val all = listOf(u(1, true, "giant", 64, 3), u(2, true, "spear_goblin", 2, goblin = true), u(0, false, "goblins", 2, goblin = true))
        assertNull(LineUp.next(all, 2, 2))
    }
    @Test fun spearGoblinIsBoughtFirst() {
        val e = List<SpinUnit?>(5) { null }
        val shop = listOf(SpinCard(0, "knight", 2, true, false, true), SpinCard(1, "bomber", 2, true, false, false), SpinCard(2, "spear_goblin", 2, true, false, false, prefer = 2))
        assertEquals(2, (SpinPlanner.cycle(shop, e, emptyList(), 5, true) as SpinAction.Buy).index)
    }
    @Test fun keptUnitIsNotSold() {
        val e = List<SpinUnit?>(5) { null }
        val shop = listOf(SpinCard(0, "a", 3, false, false, false), SpinCard(1, "b", 4, false, false, false), SpinCard(2, "c", 5, false, false, false))
        assertNull(SpinPlanner.cycle(shop, e, listOf(SpinUnit(1, "goblins", 2, 2, false, keep = true)), 0, false))
        assertNull(SpinPlanner.quickCash(e, listOf(SpinUnit(1, "goblins", 2, 2, false, keep = true))))
    }
}
