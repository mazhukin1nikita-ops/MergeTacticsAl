package com.mergetacticsai

import com.mergetacticsai.strategy.SpinAction
import com.mergetacticsai.strategy.SpinCard
import com.mergetacticsai.strategy.SpinPlanner
import com.mergetacticsai.strategy.SpinUnit
import org.junit.Assert.*
import org.junit.Test

class SpinPlannerTest {
    private fun card(i: Int, id: String, cost: Int, on: Boolean = true, arrow: Boolean = false, build: Boolean = false) = SpinCard(i, id, cost, on, arrow, build)
    private fun unit(s: Int, id: String, cost: Int, stars: Int = 1, build: Boolean = false, pair: Boolean = false) = SpinUnit(s, id, cost, stars, build, pair)
    private val empty = List<SpinUnit?>(5) { null }

    @Test fun mergeComesFirst() {
        val a = SpinPlanner.decide(listOf(card(0, "a", 2), card(1, "b", 5, build = true), card(2, "c", 4, arrow = true)), empty, emptyMap(), 9)
        assertEquals(2, (a as SpinAction.Buy).index)
    }
    @Test fun buildBeforeRoll() {
        val a = SpinPlanner.decide(listOf(card(0, "a", 2), card(1, "b", 5, build = true), card(2, "c", 4)), empty, emptyMap(), 9)
        assertEquals(1, (a as SpinAction.Buy).index)
    }
    @Test fun rollsWithCheapestCard() {
        val a = SpinPlanner.decide(listOf(card(0, "a", 4), card(1, "b", 2), card(2, "c", 3)), empty, emptyMap(), 9)
        assertEquals(1, (a as SpinAction.Buy).index)
    }
    @Test fun fullBenchSellsTwoStarOutsideBuildFirst() {
        val bench = listOf(unit(0, "a", 5), unit(1, "b", 2, stars = 2), unit(2, "c", 3), unit(3, "d", 4, stars = 2, build = true), unit(4, "e", 2))
        assertEquals(1, (SpinPlanner.decide(listOf(card(0, "x", 2), card(1, "y", 3), card(2, "z", 3)), bench, emptyMap(), 9) as SpinAction.Sell).slot)
    }
    @Test fun neverSellsTheHalfOfAPair() {
        val bench = listOf(unit(0, "a", 4, pair = true), unit(1, "b", 3), null, null, null)
        val a = SpinPlanner.decide(listOf(card(0, "a", 4, on = false, arrow = true), card(1, "y", 5, on = false), card(2, "z", 5, on = false)), bench, emptyMap(), 2)
        assertEquals(1, (a as SpinAction.Sell).slot)
    }
    @Test fun waitsOnlyWhenNothingHelps() {
        val a = SpinPlanner.decide(listOf(card(0, "a", 4, on = false), card(1, "y", 5, on = false), card(2, "z", 5, on = false)), empty, emptyMap(), 1)
        assertTrue(a is SpinAction.Wait)
    }
    /** Скриншот: эликсир 2, скамейка пуста, на поле Гоблин 2★, в магазине Босс-бандит за 5 со стрелкой. Бот стоял. */
    @Test fun sellsGoblinFromFieldForAMerge() {
        val shop = listOf(card(0, "boss_bandit", 5, on = false, arrow = true), card(1, "giant", 4, on = false), card(2, "magic_archer", 3, on = false))
        val field = listOf(unit(2, "royal_ghost", 3), unit(3, "goblins", 2, stars = 2), unit(4, "boss_bandit", 5, pair = true))
        for (late in listOf(false, true))
            assertEquals(3, (SpinPlanner.decide(shop, empty, emptyMap(), 2, field, late) as SpinAction.SellField).cell)
    }
    @Test fun neverTradesStrongUnitForACheapCard() {
        val shop = listOf(card(0, "bomber", 2, on = false, build = true), card(1, "giant", 4, on = false), card(2, "y", 3, on = false))
        assertTrue(SpinPlanner.decide(shop, empty, emptyMap(), 1, listOf(unit(4, "boss_bandit", 5, stars = 2))) is SpinAction.Wait)
        assertTrue(SpinPlanner.decide(shop, empty, emptyMap(), 1, listOf(SpinUnit(4, null, 2, 2, false))) is SpinAction.Wait)
    }
    @Test fun neverSellsBuildFromField() {
        val shop = listOf(card(0, "x", 2, on = false), card(1, "giant", 4, on = false), card(2, "y", 3, on = false))
        assertTrue(SpinPlanner.decide(shop, empty, emptyMap(), 1, listOf(unit(3, "goblins", 2, stars = 2, build = true))) is SpinAction.Wait)
    }
    @Test fun idleTwoStarOnFieldPaysForRolls() {
        val shop = listOf(card(0, "x", 2, on = false), card(1, "giant", 4, on = false), card(2, "y", 3, on = false))
        val f = listOf(unit(3, "goblins", 2, stars = 2))
        assertEquals(3, (SpinPlanner.decide(shop, empty, emptyMap(), 1, f) as SpinAction.SellField).cell)
        assertTrue(SpinPlanner.decide(shop, empty, emptyMap(), 1, f, late = true) is SpinAction.Wait)
    }
    /** Скамейка и поле без лишних, а карточка со стрелкой пока не продаётся: раньше здесь был сбой, и бот стоял до конца раунда. */
    @Test fun emptyBenchWithBlockedMergeDoesNotCrash() {
        val shop = listOf(card(0, "a", 2, on = false, arrow = true), card(1, "b", 4, on = false), card(2, "c", 3, on = false))
        assertTrue(SpinPlanner.decide(shop, empty, emptyMap(), 2) is SpinAction.Wait)
        assertTrue(SpinPlanner.decide(shop, empty, emptyMap(), null) is SpinAction.Wait)
        assertEquals(1, (SpinPlanner.decide(shop.map { if (it.index == 1) it.copy(affordable = true) else it }, empty, emptyMap(), 6) as SpinAction.Buy).index)
    }
    /** Запись 0.9.1, раунд 1: эликсир 1, на поле Гигант из сборки и Гоблин-копейщик, в магазине второй копейщик. Бот стоял до боя. */
    @Test fun cycleSellsBuildUnitForAMerge() {
        val shop = listOf(card(0, "spear_goblin", 2, on = false, arrow = true), card(1, "musketeer", 3, on = false), card(2, "bandit", 4, on = false))
        val field = listOf(unit(4, "giant", 4, build = true), unit(20, "spear_goblin", 2, pair = true))
        assertEquals(4, (SpinPlanner.cycle(shop, empty, field, 1, false) as SpinAction.SellField).cell)
    }
    @Test fun cycleCashesTwoStarsBeforeSingles() {
        val shop = listOf(card(0, "a", 3, on = false), card(1, "b", 4, on = false), card(2, "c", 5, on = false))
        val field = listOf(unit(1, "x", 4), unit(2, "pekka", 3, stars = 2, build = true), unit(3, "z", 5, stars = 3))
        assertEquals(2, (SpinPlanner.cycle(shop, empty, field, 0, false) as SpinAction.SellField).cell)
        // Перед боем 2★ на поле бережём, крутим одиночкой.
        assertEquals(1, (SpinPlanner.cycle(shop, empty, field, 0, false, saveField = true) as SpinAction.SellField).cell)
        // 3★ не продаём никогда.
        assertNull(SpinPlanner.cycle(shop, empty, listOf(unit(3, "z", 5, stars = 3)), 0, false))
    }
    @Test fun cycleRollsWhileThereIsMoney() {
        val shop = listOf(card(0, "a", 4), card(1, "b", 2), card(2, "c", 5, on = false))
        assertEquals(1, (SpinPlanner.cycle(shop, empty, emptyList(), 4, true) as SpinAction.Buy).index)
        assertEquals(0, (SpinPlanner.cycle(listOf(card(0, "a", 4, arrow = true)) + shop.drop(1), empty, emptyList(), 4, true) as SpinAction.Buy).index)
    }
    @Test fun refundMatchesTheGame() { assertEquals(2, SpinPlanner.refund(3, 1)); assertEquals(5, SpinPlanner.refund(3, 2)) }
}
