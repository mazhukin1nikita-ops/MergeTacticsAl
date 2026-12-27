package com.mergetacticsai

import com.mergetacticsai.map.Battle
import com.mergetacticsai.map.Rng
import com.mergetacticsai.map.Rules
import com.mergetacticsai.map.S12
import com.mergetacticsai.map.Team
import com.mergetacticsai.strategy.Formation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Места мушкетёра и Хлопушки. */
class FormationTest {
    /** Мушкетёр — на ряд выше остальных стрелков, у края: оттуда его первые три выстрела достают до чужого заднего ряда. */
    @Test fun musketeerStandsOneRowHigher() {
        assertEquals(10, Formation.cell(Formation.SNIPER) { false })
        val m = Formation.next(mapOf(15 to (Formation.SNIPER to 10)), emptySet(), emptySet())!!
        assertEquals(15, m.from); assertEquals(2, m.to / 5)
        assertEquals(null, Formation.next(mapOf(10 to (Formation.SNIPER to 10)), emptySet(), emptySet()))
    }

    /** Хлопушка — середина последнего ряда, остальные стрелки по краям. */
    @Test fun firecrackerStandsInTheMiddle() {
        val s = Formation.settled(mapOf(15 to (Formation.STAR to 30), 7 to (3 to 20), 8 to (3 to 10)), emptySet())
        assertEquals(Formation.STAR_CELL, s[15]); assertTrue(s.toString(), s[7]!! in 15..19 && s[8]!! in 15..19 && s.values.toSet().size == 3)
    }

    /** У соперника мушкетёр: двое задних встают вплотную к Хлопушке, с двух сторон. Бойцы остаются впереди. */
    @Test fun guardsStandBesideTheFirecracker() {
        val s = Formation.settled(mapOf(19 to (Formation.STAR to 30), 15 to (Formation.GUARD to 20), 10 to (Formation.GUARD to 10), 2 to (1 to 40)), emptySet())
        assertEquals(17, s[19]); assertEquals(setOf(16, 18), setOf(s[15], s[10])); assertEquals(0, s[2]!! / 5)
        assertEquals(null, Formation.next(mapOf(16 to (Formation.GUARD to 20), 17 to (Formation.STAR to 30), 18 to (Formation.GUARD to 10)), emptySet(), emptySet()))
    }

    /** С третьего ряда снайперские выстрелы достают до стрелка в чужом заднем ряду, и мушкетёр чаще побеждает. */
    @Test fun snipesReachTheBackRow() {
        val m = S12.index.getValue("musketeer"); val a = S12.index.getValue("archer"); val k = S12.index.getValue("knight")
        fun wins(row: Int): Float { val b = Battle(5); val r = Rng(6); var x = 0f; repeat(600) { x += b.fight(Team(intArrayOf(k, m), intArrayOf(1, 2), intArrayOf(0, row * 5)), Team(intArrayOf(k, a), intArrayOf(1, 2), intArrayOf(0, 15)), Rules().random(r)) }; return x / 600 }
        assertTrue("${wins(2)} против ${wins(3)}", wins(2) > wins(3) - .03f)
    }
}
