package com.mergetacticsai

import com.mergetacticsai.map.Battle
import com.mergetacticsai.map.Rng
import com.mergetacticsai.map.Rules
import com.mergetacticsai.map.S12
import com.mergetacticsai.map.Team
import com.mergetacticsai.strategy.Brain
import com.mergetacticsai.strategy.Hand
import com.mergetacticsai.strategy.Mod
import com.mergetacticsai.strategy.Reward
import com.mergetacticsai.strategy.Rewards
import com.mergetacticsai.strategy.Turn
import com.mergetacticsai.vision.BarScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Награды за слияния, метки, чучело со свойствами и режимы, где первая карточка раунда особенная. */
class RewardsTest {
    private fun u(id: String) = S12.index.getValue(id)
    private val tank = S12.T.TANK.ordinal
    private fun w(r: Reward, have: Boolean = false, build: Boolean = false, gain: Float = 0f, round: Int = 4) = Rewards.worth(r, have, build, gain, round)

    /** Метка «Танк» на Мегарыцаре пропадёт: он уже танк. */
    @Test fun emblemGoesToTroopWithoutThatTrait() {
        val ids = listOf("mega_knight", "giant", "pekka", "archer")
        assertEquals(2, Rewards.wearer(tank, ids, listOf(3, 3, 1, 1)))
        assertEquals(0, Rewards.wearer(S12.T.NOBLE.ordinal, ids, listOf(3, 1, 1, 1)))
        assertEquals(-1, Rewards.wearer(tank, listOf("mega_knight", "giant"), listOf(1, 1)))
        assertEquals(-1, Rewards.wearer(tank, listOf(null), listOf(1)))
    }

    /** 14 выборов двух игроков 3000+ с видео. */
    @Test fun agreesWithTopPlayers() {
        fun t(id: String, z: Int) = w(Reward("troop", id, stars = z), true, id in Brain.PRO)
        fun e(x: S12.T) = w(Reward("emblem", trait = x.ordinal, stars = 2), gain = 1f)
        assertTrue(w(Reward("sword")) > w(Reward("elixir3"))); assertTrue(w(Reward("axe")) > w(Reward("elixir3")))
        assertTrue(w(Reward("lock2")) > e(S12.T.BLASTER)); assertTrue(w(Reward("l_axe")) > w(Reward("team"))); assertTrue(w(Reward("dagger")) > w(Reward("team")))
        assertTrue(w(Reward("dummy")) > e(S12.T.RANGER)); assertTrue(w(Reward("dagger")) > w(Reward("lock3"))); assertTrue(w(Reward("income"), round = 2) > w(Reward("troop", "spear_goblin")))
        assertTrue(w(Reward("lance")) >= t("firecracker", 1)); assertTrue(w(Reward("axe")) > t("firecracker", 1)); assertTrue(t("firecracker", 2) > w(Reward("dummy")))
        assertTrue(w(Reward("emblem", trait = tank, stars = 2), gain = 2f) > w(Reward("merge10")))
    }

    @Test fun lateMergeRewardIsWorthLess() { assertTrue(w(Reward("merge10"), round = 8) < w(Reward("lock2"), round = 8)) }

    /** Свойство чучела и метка добавляют к счётчику по единице; метка на войске с тем же свойством — ничего. */
    @Test fun dummyAndEmblemCountForTraits() {
        val h = Hand(); h.cap = 3; h.add(u("giant"), 2, true); h.add(u("pekka"), 2, true); h.add(u("archer"), 2, true)
        val b = Brain(); val s = b.power(h, 7)
        h.gift = 1 shl tank; val g = b.power(h, 7); assertTrue(g > s); h.gift = 0
        h.marked = true; h.emblem[1] = tank; assertEquals(g, b.power(h, 7), 1e-3f)
        h.emblem[1] = -1; h.emblem[0] = tank; assertEquals(s, b.power(h, 7), 1e-3f)
        h.emblem[0] = -1; assertTrue(b.traitGain(h, tank) > 0f); assertEquals(0, h.gift)
    }

    /** То же в самом бою: танковая метка на П.Е.К.К.А. рядом с Гигантом помогает, на Гиганте — нет. */
    @Test fun emblemHelpsInBattle() {
        val ids = intArrayOf(u("giant"), u("pekka"), u("archer")); val st = intArrayOf(2, 2, 2); val cl = intArrayOf(1, 3, 17); val foe = Team(intArrayOf(u("mega_knight"), u("pekka"), u("musketeer")), st, cl)
        fun win(e: IntArray?): Float { val b = Battle(5); val r = Rng(9); var x = 0f; repeat(400) { x += b.fight(Team(ids, st, cl).also { it.emblem = e }, foe, Rules().random(r)) }; return x / 400 }
        val none = win(null); val own = win(intArrayOf(tank, -1, -1)); val good = win(intArrayOf(-1, tank, -1))
        assertTrue("без метки $none, на своём $own, на чужом $good", good > none + .05f && Math.abs(own - none) < .07f)
    }

    private fun shop(m: Mod, vararg c: String) = Hand().apply { mod = m; first = true; elixir = 5; cap = 3; round = 2; left = 15f; strict = true; for (i in 0..2) shop[i] = u(c[i]); add(u("knight"), 1, true) }

    /** Бесплатно берём дорогую, а из одинаково дорогих — свою. */
    @Test fun firstFreeTakesDearestAndPrefersBuild() {
        val b = Brain().apply { fav = Brain.PRO_MASK; favK = Brain.PRO_K; endK = Brain.PRO_END; firstFav = .6f }
        assertEquals(Turn(Turn.Kind.BUY, 1), b.decide(shop(Mod.FIRST_FREE, "archer", "boss_bandit", "bomber")))
        assertEquals(Turn(Turn.Kind.BUY, 2), b.decide(shop(Mod.FIRST_FREE, "archer_queen", "bomber", "boss_bandit")))
        assertEquals(Turn(Turn.Kind.BUY, 0), b.decide(shop(Mod.FIRST_CHOICE, "boss_bandit", "bomber", "archer")))
    }

    /** У войска справа от полоски есть цифра уровня, у чучела — нет. */
    @Test fun dummyHasNoLevelNumber() {
        val white = 0xFFFFFF; val grass = 0x7FA040
        assertTrue(BarScanner.level(1080, 2400, 500f, 1500f) { x, y -> if (x in 545..565 && y in 1492..1508) white else grass })
        assertFalse(BarScanner.level(1080, 2400, 500f, 1500f) { _, _ -> grass })
    }
}
