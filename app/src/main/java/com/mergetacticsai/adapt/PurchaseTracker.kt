package com.mergetacticsai.adapt

/** A purchase inferred from board scans. [copies] is a lower bound. */
data class Purchase(val order: Int, val round: Int, val troopId: String, val copies: Int)

/** A unit seen earlier that is now missing from the board: benched or sold. */
data class OffBoard(val troopId: String, val stars: Int, val copies: Int, val lastRound: Int)

data class Tracked(val purchases: List<Purchase>, val offBoard: List<OffBoard>)

object PurchaseTracker {
    fun track(history: List<Snapshot>, label: String): Tracked {
        val peak = HashMap<String, Int>()
        val bestStars = HashMap<String, Int>()
        val lastRound = HashMap<String, Int>()
        val buys = ArrayList<Purchase>()
        var now = emptyMap<String, Int>()
        var unknown = false
        for (s in history.filter { it.label == label }) {
            now = s.known.groupBy { it.troopId }.mapValues { e -> e.value.sumOf { copiesOf(it.stars, 2) } }
            unknown = s.unknownCount > 0
            for (u in s.known) bestStars[u.troopId] = maxOf(bestStars[u.troopId] ?: 1, u.stars)
            for ((id, n) in now) {
                lastRound[id] = s.round
                // Only growth above the previous peak counts, so bench <-> board moves are not rebought.
                val gained = n - (peak[id] ?: 0)
                if (gained > 0) {
                    buys += Purchase(buys.size + 1, s.round, id, gained)
                    peak[id] = n
                }
            }
        }
        // An unidentified unit could be any of the "missing" ones, so claim nothing then.
        val off = if (unknown) emptyList() else peak.mapNotNull { (id, max) ->
            val missing = max - (now[id] ?: 0)
            if (missing > 0) OffBoard(id, bestStars[id] ?: 1, missing, lastRound[id] ?: 0) else null
        }
        return Tracked(buys, off)
    }
}
