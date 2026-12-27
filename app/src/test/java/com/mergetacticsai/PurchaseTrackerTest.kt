package com.mergetacticsai

import com.mergetacticsai.adapt.PurchaseTracker
import com.mergetacticsai.adapt.Seen
import com.mergetacticsai.adapt.Snapshot
import org.junit.Assert.assertEquals
import org.junit.Test

class PurchaseTrackerTest {
    private fun snap(round: Int, vararg u: Seen) = Snapshot("A", round, 0, u.toList())

    @Test fun benchingAndReturningIsNotARebuy() {
        val h = listOf(snap(1, Seen("archer", 1), Seen("monk", 1)), snap(2, Seen("monk", 1)), snap(3, Seen("archer", 2)))
        val t = PurchaseTracker.track(h, "A")
        assertEquals(listOf("archer" to 1, "monk" to 1, "archer" to 1), t.purchases.map { it.troopId to it.copies })
        assertEquals(listOf("monk"), t.offBoard.map { it.troopId })
    }
}
