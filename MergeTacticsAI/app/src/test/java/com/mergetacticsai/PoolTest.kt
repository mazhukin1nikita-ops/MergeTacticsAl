package com.mergetacticsai

import com.mergetacticsai.map.Rng
import com.mergetacticsai.map.S12
import com.mergetacticsai.strategy.Brain
import com.mergetacticsai.strategy.FightUnit
import com.mergetacticsai.strategy.FoeBook
import com.mergetacticsai.strategy.Hand
import com.mergetacticsai.strategy.Turn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Общий запас магазина: 8 копий за 2 капли, 6 за 3, по 4 за 4 и 5. */
class PoolTest {
    private fun u(id: String) = S12.index.getValue(id)
    private fun hand(rd: Int, e: Int) = Hand().apply { round = rd; elixir = e; cap = minOf(rd + 1, 6); left = 20f; strict = true; for (i in 0..2) shop[i] = -1 }
    private fun bot() = Brain().apply { fav = Brain.PRO_MASK; favK = Brain.PRO_K; endK = Brain.PRO_END; keepBest = true; iron3 = 1; iron2 = 5; ease = 18f; bossK = 3f; bossBuy = 10f; tankBuy = 5f; bossFrom = 5; ironTank = 5 }

    @Test fun copiesByCost() { assertEquals(listOf(8, 6, 6, 4, 4), listOf("archer", "musketeer", "pekka", "giant", "archer_queen").map { Hand.copies(u(it)) }) }

    /** Кончились копии — войска в магазине нет, остальные выпадают одинаково часто. */
    @Test fun emptyTroopLeavesTheShop() {
        val h = Hand(); val p = IntArray(S12.troops.size) { Hand.copies(it) }; p[u("giant")] = 0; p[u("archer_queen")] = 1; h.pool = p
        val r = Rng(3); val c = IntArray(S12.troops.size); repeat(20000) { h.roll(r); for (x in h.shop) c[x]++ }
        assertEquals(0, c[u("giant")]); assertEquals(1f, c[u("archer_queen")] / c[u("archer")].toFloat(), .1f)
    }

    /** Две последние копии Гиганта у соперника: наш Гигант 2★ до 3★ уже не дорастёт, и копия нам ни к чему. */
    @Test fun rivalCopiesBlockThreeStars() {
        val book = FoeBook(); book.put(1, 3, listOf(FightUnit("giant", 2, 1), FightUnit("archer", 1, 16)))
        assertEquals(2, book.copies(4)[u("giant")]); assertEquals(1, book.copies(4)[u("archer")]); assertEquals(0, book.copies(9)[u("giant")])
        fun pick(o: IntArray?): Turn { val h = hand(4, 5); h.others = o; h.add(u("giant"), 2, true); h.add(u("archer"), 2, true); h.shop[0] = u("giant"); h.shop[1] = u("archer"); return bot().decide(h) }
        assertEquals(1, pick(book.copies(4)).a)
    }

    /** Два разных гоблина в первом раунде выходят на поле вместе: за бой они приносят капли. */
    @Test fun twoGoblinsGoToTheField() {
        val h = hand(1, 0); h.left = 2f; h.add(u("valkyrie"), 1, true); h.add(u("goblins"), 1, true); h.add(u("spear_goblin"), 1, false)
        val m = bot().decide(h); assertEquals(Turn.Kind.SWAP, m.kind); assertEquals(2, m.a); assertEquals(0, m.b)
        assertEquals(6, bot().best(h)); h.field[2] = true; h.field[0] = false; assertEquals(2, h.goblins())
    }

    /** Пара гоблинов в начале боя кидает на скамейку бесплатного: за 2–3 капли, а с четырьмя — за 3–4. Одному гоблину не положено. */
    @Test fun goblinPairBringsFreeGoblin() {
        for (seed in 1L..40L) {
            val h = hand(1, 0); h.add(u("goblins"), 1, true); h.goblinOrb(Rng(seed)); assertEquals(1, h.n)
            h.add(u("dart_goblin"), 1, true); h.battle = true; h.goblinOrb(Rng(seed)); assertEquals(3, h.n); assertTrue(!h.field[2]); assertTrue(Hand.isGoblin(h.id[2]) && Hand.COST[h.id[2]] <= 3)
        }
        val f = hand(5, 0); for (g in listOf("goblins", "spear_goblin", "dart_goblin", "goblin_machine")) f.add(u(g), 1, true)
        f.battle = true; f.goblinOrb(Rng(1)); assertTrue(Hand.COST[f.id[4]] >= 3)
    }

    /** К первому гоблину в первом раунде берём второго, другого. */
    @Test fun secondGoblinIsPreferredEarly() {
        val h = hand(1, 5); h.add(u("goblins"), 1, true); h.add(u("archer"), 1, true); h.shop[0] = u("firecracker"); h.shop[1] = u("knight"); h.shop[2] = u("spear_goblin")
        val m = bot().decide(h); assertEquals(Turn.Kind.BUY, m.kind); assertEquals(2, m.a)
    }

    /** Во втором раунде за одну и ту же каплю бот не разбирает скамейку одиночек, пока до боя далеко. */
    @Test fun poorAndRichMatchesUseDifferentNumbers() {
        val b = bot(); b.decide(hand(3, 5)); assertTrue(b.p === b.poor); b.decide(hand(4, 11)); assertTrue(b.p === b.rich)
    }
}
