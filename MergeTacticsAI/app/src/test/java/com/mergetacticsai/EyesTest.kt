package com.mergetacticsai

import com.mergetacticsai.strategy.Brain
import com.mergetacticsai.strategy.FightUnit
import com.mergetacticsai.strategy.FoeBook
import com.mergetacticsai.strategy.Hand
import com.mergetacticsai.strategy.Turn
import com.mergetacticsai.map.S12
import com.mergetacticsai.vision.UnitEyes
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EyesTest {
    private val eyes by lazy { UnitEyes.parse(File("src/main/assets/unit_eyes.json").readText()) }
    private fun u(id: String) = S12.index.getValue(id)

    /** По две картинки каждого войска с записей каток. */
    @Test fun knowsTroopsFromRecordings() {
        val a = JSONArray(javaClass.getResourceAsStream("/frames/eyes.json")!!.bufferedReader().readText()); var ok = 0
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i); val f = o.getJSONArray("f")
            if (eyes.guess(FloatArray(f.length()) { f.getInt(it) / 255f }).id == o.getString("id")) ok++
        }
        assertTrue("узнал $ok из ${a.length()}", ok >= a.length() - 1)
    }
    @Test fun namesExistInCatalog() {
        for (id in S12.troops.map { it.id }.filter { eyes.knows(it) }) assertTrue(id in S12.index)
        assertTrue(eyes.knows("pekka")); assertTrue(eyes.knows("skeleton_king")); assertTrue(!eyes.knows("executioner"))
    }
    /** Имя, прочитанное глазами, важнее памяти о прошлой встрече. */
    @Test fun seenNameBeatsMemory() {
        val m = FoeBook.match(listOf(FightUnit("giant", 1, 3), FightUnit("archer", 1, 4)), listOf(FightUnit("pekka", 2, 3), FightUnit("?", 2, 9)))
        assertEquals("pekka", m[0].id); assertTrue(m[1].id != "?")
    }
    private fun hand(elixir: Int, left: Float, cap: Int) = Hand().apply { this.elixir = elixir; this.left = left; this.cap = cap; round = 4; shop[0] = u("giant"); shop[1] = u("witch"); shop[2] = u("knight") }

    @Test fun weakestBenchUnitGivesPlaceToReward() {
        val h = hand(0, 12f, 1); h.add(u("mega_knight"), 3, true); h.add(u("pekka"), 2, false); h.add(u("goblins"), 1, false); h.add(u("knight"), 1, false, fixed = true)
        assertEquals(2, Brain().spare(h))
    }
    @Test fun emptyPlaceIsBoughtForInTheEnd() {
        val h = hand(2, 2f, 2); h.add(u("mega_knight"), 2, true)
        assertEquals(Turn(Turn.Kind.BUY, 2), Brain().decide(h))
    }
    @Test fun threeStarsAreKeptBeforeBattle() {
        val h = hand(0, 6f, 1); h.round = 2; h.add(u("musketeer"), 3, true)
        assertTrue(Brain().decide(h).kind != Turn.Kind.SELL)
    }

    /** Войска соперника стоят к нам лицом: для них своя сеть. */
    @Test fun knowsFoes() {
        val e = UnitEyes.parse(File("src/main/assets/foe_eyes.json").readText())
        val a = JSONArray(javaClass.getResourceAsStream("/frames/foe_eyes.json")!!.bufferedReader().readText()); var ok = 0
        for (i in 0 until a.length()) { val f = a.getJSONObject(i).getJSONArray("f"); if (e.guess(FloatArray(f.length()) { f.getInt(it) / 255f }).id == a.getJSONObject(i).getString("id")) ok++ }
        assertEquals(a.length(), ok)
    }

    /** Чучело соперника — не боец. */
    @Test fun dummyIsNotAFighter() = assertEquals(1, FoeBook.known(listOf(FightUnit("dummy", 1, 2), FightUnit("giant", 2, 3))).size)
}
