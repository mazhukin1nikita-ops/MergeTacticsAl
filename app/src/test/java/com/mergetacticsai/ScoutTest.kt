package com.mergetacticsai

import com.mergetacticsai.strategy.FightCheck
import com.mergetacticsai.strategy.FightUnit
import com.mergetacticsai.strategy.FoeBook
import com.mergetacticsai.strategy.Formation
import com.mergetacticsai.strategy.HexGrid
import com.mergetacticsai.strategy.ItemBook
import com.mergetacticsai.strategy.SpinAction
import com.mergetacticsai.strategy.SpinCard
import com.mergetacticsai.strategy.SpinPlanner
import com.mergetacticsai.strategy.SpinUnit
import com.mergetacticsai.vision.BarScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoutTest {
    @Test fun rangedGoesToBottomCorner() {
        val m = Formation.next(mapOf(8 to (3 to 10)), emptySet(), emptySet())!!
        assertEquals(8, m.from); assertEquals(HexGrid.LAST_ROW, HexGrid.cells[m.to].row); assertEquals(0, HexGrid.cells[m.to].col)
    }

    @Test fun meleeGoesToFront() {
        val m = Formation.next(mapOf(20 to (1 to 10)), emptySet(), emptySet())!!
        assertEquals(HexGrid.FIRST_ROW, HexGrid.cells[m.to].row)
    }

    @Test fun formationEnds() {
        val units = HashMap(mapOf(8 to (3 to 10), 9 to (1 to 5), 13 to (4 to 7), 14 to (1 to 9), 2 to (1 to 2), 3 to (2 to 1)))
        val done = HashSet<Int>(); var n = 0
        while (true) {
            val m = Formation.next(units, emptySet(), done) ?: break
            units[m.to] = units.remove(m.from)!!; done += m.to; n++
            assertTrue(n <= 6)
        }
        assertTrue(units.filter { it.value.first > 1 }.keys.all { HexGrid.cells[it].row == HexGrid.LAST_ROW })
    }

    @Test fun blockedCellIsSkipped() {
        assertEquals(19, Formation.next(mapOf(8 to (3 to 10)), setOf(15), emptySet())!!.to)
    }

    @Test fun foeNamesComeFromLastMeeting() {
        val old = listOf(FightUnit("giant", 2, 3), FightUnit("archer", 1, 15))
        val m = FoeBook.match(old, listOf(FightUnit("?", 3, 3), FightUnit("?", 2, 19), FightUnit("?", 1, 7)))
        assertEquals(listOf("giant", "archer", "?"), m.map { it.id }); assertEquals(listOf(3, 2, 1), m.map { it.stars })
    }
    @Test fun unknownFoeStillCounts() {
        val b = FoeBook(); b.put(0, 3, listOf(FightUnit("?", 2, 1), FightUnit("giant", 2, 3)))
        val e = b.expected(0, 3)!!
        assertEquals(2, e.size); assertEquals(2, FoeBook.team(e).size)
    }
    @Test fun foeGrowsBetweenMeetings() {
        val b = FoeBook(); b.put(0, 2, listOf(FightUnit("knight", 1, 3), FightUnit("archer", 2, 20)))
        assertEquals(2, b.expected(0, 2)!!.size)
        val later = b.expected(0, 4)!!
        assertTrue(later.size > 2 && later.sumOf { it.stars } > 4)
        assertNull(b.expected(1, 4)); assertNull(b.expected(null, 4))
    }

    @Test fun strongTeamWins() {
        val strong = FoeBook.team(listOf(FightUnit("mega_knight", 3, 2), FightUnit("musketeer", 3, 15)))
        val weak = FoeBook.team(listOf(FightUnit("goblins", 1, 2), FightUnit("archer", 1, 15)))
        val f = FightCheck()
        assertTrue(f.chance(strong, weak) > 0.9f); assertTrue(f.chance(weak, strong) < 0.1f)
        assertEquals(0f, f.chance(FoeBook.team(emptyList()), weak), 0f)
    }

    @Test fun arrangeKeepsCellsUniqueAndMovesFew() {
        val own = FoeBook.team(listOf(FightUnit("giant", 2, 17), FightUnit("musketeer", 2, 1), FightUnit("archer", 2, 2)))
        val foe = FoeBook.team(listOf(FightUnit("giant", 2, 2), FightUnit("musketeer", 2, 19), FightUnit("archer", 2, 18)))
        FightCheck().arrange(own, foe, 200)?.let { c ->
            assertEquals(3, c.toSet().size); assertTrue(c.all { it in 0..19 }); assertTrue(c.indices.count { c[it] != own.cell[it] } <= 3)
        }
    }

    @Test fun itemsKnownAndFit() {
        val hook = ItemBook.items.first { it.id == "hook" }
        assertEquals(64 * 6, hook.look.length)
        val rgb = IntArray(64) { hook.look.substring(it * 6, it * 6 + 6).toInt(16) }
        assertEquals("hook", ItemBook.match(rgb)?.id)
        assertNull(ItemBook.match(IntArray(64) { 0x00FF00 }))
        assertTrue(ItemBook.fit(hook, "giant", 1, false) > ItemBook.fit(hook, "archer", 2, false))
    }

    @Test fun goblinYieldsToMerge() {
        val cards = listOf(SpinCard(0, "musketeer", 3, false, true, false), SpinCard(1, "boss_bandit", 5, false, false, true), SpinCard(2, "dark_prince", 3, false, false, false))
        val field = listOf(SpinUnit(1, "dart_goblin", 3, 1, false, keep = true, loose = true), SpinUnit(2, "musketeer", 3, 1, false, pair = true))
        assertEquals(1, (SpinPlanner.cycle(cards, List(5) { null }, field, 1, false) as SpinAction.SellField).cell)
        // Чучело (keep без loose) не продаём.
        assertNull(SpinPlanner.cycle(cards, List(5) { null }, listOf(field[0].copy(loose = false), field[1]), 1, false))
    }

    @Test fun foeBarFound() {
        val w = 540; val h = 1200; val px = IntArray(w * h) { 0xFF7AA050.toInt() }
        // Клетка (1,2): полоска висит на 138 выше центра.
        val (x0, y0) = com.mergetacticsai.map.HexMap.centerPx(com.mergetacticsai.map.HexCell(1, 2)); val cx = x0.toInt() / 2; val cy = (y0.toInt() - 138) / 2
        for (y in cy - 5..cy + 5) for (x in cx - 25..cx + 25) px[y * w + x] = 0xFFE01830.toInt()
        val b = BarScanner.foes(px, w, h).single()
        assertNotNull(b.cell); assertEquals(1, b.cell!!.row); assertEquals(2, b.cell!!.col)
    }
}
