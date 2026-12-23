package com.mergetacticsai

import com.mergetacticsai.data.TroopDb
import com.mergetacticsai.map.HexMap
import com.mergetacticsai.strategy.MetaAdvisor
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class MetaAdvisorTest {
    private val teams = MetaAdvisor.parse(File("src/main/assets/meta_s12.json").readText())
    private val refs = org.json.JSONObject(File("src/main/assets/card_refs.json").readText()).keys().asSequence().map { it.substringBefore('#') }.toSet()

    @Test fun teamsAreValid() {
        val pool = TroopDb.defaultEnabled(TroopDb.parse(File("src/main/assets/troops.json").readText()))
        assertTrue(teams.size >= 5)
        for (t in teams) {
            assertEquals(6, t.troops.size); assertEquals(6, t.layout.size)
            assertTrue(pool.containsAll(t.troops)); assertTrue(t.layout.keys.all { HexMap.isOwn(it) })
        }
    }
    @Test fun neverPicksTeamBotCannotSee() {
        val t = MetaAdvisor.pick(teams, emptyMap(), null) { it in refs }
        assertNotNull(t); assertTrue(refs.containsAll(t!!.troops))
    }
    @Test fun followsWhatIsAlreadyBought() {
        for (want in teams) {
            val got = MetaAdvisor.pick(teams, want.troops.associateWith { 4 }, null) { true }!!
            assertEquals(want.troops, got.troops)
        }
    }
    @Test fun smallChangeDoesNotSwitchTeam() {
        val cur = MetaAdvisor.pick(teams, emptyMap(), null) { true }!!
        val other = teams.first { it.troops != cur.troops }
        assertSame(cur, MetaAdvisor.pick(teams, mapOf((other.troops - cur.troops).first() to 1), cur) { true })
    }
}
