package com.mergetacticsai

import com.mergetacticsai.map.HexCell
import com.mergetacticsai.map.HexMap
import com.mergetacticsai.map.Rng
import com.mergetacticsai.map.S12
import com.mergetacticsai.strategy.Brain
import com.mergetacticsai.strategy.Hand
import com.mergetacticsai.strategy.ItemBook
import com.mergetacticsai.strategy.Mod
import com.mergetacticsai.strategy.Power
import com.mergetacticsai.strategy.SelfCheck
import com.mergetacticsai.strategy.Turn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrainTest {
    private fun u(id: String) = S12.index.getValue(id)
    private fun hand(elixir: Int, left: Float, cap: Int, vararg units: Pair<String, Int>, bench: List<Pair<String, Int>> = emptyList(), shop: List<String> = listOf("giant", "witch", "princess")) = Hand().apply {
        units.forEach { add(u(it.first), it.second, true) }; bench.forEach { add(u(it.first), it.second, false) }
        this.elixir = elixir; this.left = left; this.cap = cap; round = 3; for (i in 0..2) this.shop[i] = u(shop[i])
    }

    // ---- правила
    @Test fun buyingPairMerges() {
        val h = hand(5, 10f, 3, "knight" to 1, shop = listOf("knight", "witch", "giant")); h.buy(0, Rng(1))
        assertEquals(1, h.n); assertEquals(2, h.star[0]); assertEquals(1, h.merges)
        assertEquals(5 - 2 + 2, h.elixir) // капля за слияние и вторая — за первые пять в раунде
    }
    @Test fun mergeChainsToThreeStars() {
        val h = hand(5, 10f, 4, "knight" to 1, "knight" to 2, shop = listOf("knight", "witch", "giant")); h.buy(0, Rng(1))
        assertEquals(1, h.n); assertEquals(3, h.star[0]); assertEquals(2, h.merges)
    }
    @Test fun battleDoesNotTouchField() {
        val h = hand(5, 10f, 3, "knight" to 1, shop = listOf("knight", "witch", "giant")); h.battle = true
        assertFalse(h.pair(u("knight"))); h.buy(0, Rng(1)); assertEquals(2, h.n)
        h.battle = false; h.settle(); assertEquals(1, h.n); assertEquals(2, h.star[0])
    }
    @Test fun refunds() { assertEquals(3, Hand.refund(u("knight"), 2)); assertEquals(2, Hand.refund(u("spear_goblin"), 1)); assertEquals(5, Hand.refund(u("spear_goblin"), 2)) }
    @Test fun shopHasThreeDifferentCards() { val h = Hand(); val r = Rng(3); repeat(500) { h.roll(r); assertEquals(3, h.shop.toSet().size); assertTrue(h.shop.all { !S12.troops[it].quest }) } }

    // ---- решения
    @Test fun affordableMergeFirst() {
        val m = Brain().decide(hand(4, 12f, 3, "knight" to 1, "archer" to 1, shop = listOf("goblins", "archer", "giant")))
        assertEquals(Turn(Turn.Kind.BUY, 1), m)
    }
    @Test fun strongestGoOutBeforeBattle() {
        val h = hand(0, 3f, 2, "goblins" to 1, "knight" to 1, bench = listOf("mega_knight" to 3))
        val m = Brain().decide(h); assertEquals(Turn.Kind.SWAP, m.kind); assertEquals(2, m.a)
    }
    @Test fun strongTeamIsNotSoldBeforeBattle() {
        val h = hand(0, 2f, 3, "mega_knight" to 3, "musketeer" to 2, "archer" to 2)
        assertEquals(Turn.Kind.WAIT, Brain().decide(h).kind)
    }
    @Test fun dummyIsNeverSold() {
        val h = Hand().apply { add(u("knight"), 1, false, fixed = true); left = 12f; cap = 3; round = 3; shop[0] = u("giant"); shop[1] = u("witch"); shop[2] = u("princess") }
        assertEquals(Turn.Kind.WAIT, Brain().decide(h).kind)
    }
    @Test fun richPlayerDoesNotSellBestTroops() {
        // Раунд 6 записи 20261224_130345: 24 эликсира, скамейка полная — бот продал Золотого рыцаря 3★ за 19 капель и проиграл катку.
        val h = hand(24, 36f, 6, "golden_knight" to 3, "giant" to 2, "mega_knight" to 2, "pekka" to 2, "archer" to 2, "musketeer" to 1,
            bench = listOf("bomber", "dart_goblin", "knight", "firecracker", "goblins").map { it to 1 }, shop = listOf("witch", "valkyrie", "princess")); h.round = 6; h.hp = 1; h.strict = true
        val m = Brain().decide(h); assertEquals(Turn.Kind.SELL, m.kind); assertTrue(h.star[m.a] < 3)
        // С защитами, как на телефоне, 2★ из состава тоже остаются.
        val g = Brain().apply { keepBest = true; iron3 = 1; iron2 = 5; ease = 18f }.decide(h); assertEquals(1, h.star[g.a])
    }
    @Test fun fullBenchBlocksFieldPairInBattle() {
        val h = hand(27, 10f, 1, "golden_knight" to 1, bench = listOf("bomber", "dart_goblin", "boss_bandit", "firecracker", "magic_archer").map { it to 1 }, shop = listOf("dark_prince", "archer", "golden_knight"))
        h.battle = true; h.arrow[2] = true; assertFalse(h.paired(2)); assertFalse(h.canBuy(2))
    }
    @Test fun emptyPlaceIsFilledWhileSpinning() {
        // Крутить не на что, место есть, на скамейке войско: ставим сразу, не дожидаясь конца расстановки.
        val h = hand(0, 9f, 3, "mega_knight" to 3, "musketeer" to 3, bench = listOf("firecracker" to 1)); h.round = 1
        val m = Brain().decide(h); assertEquals(Turn(Turn.Kind.PUT, 2), m); assertEquals(2, Brain().put(h))
        h.field[2] = true; assertEquals(-1, Brain().put(h))
    }
    @Test fun pairWithoutArrowIsNotTrusted() {
        // Бот принял чужое войско за Тёмного принца и семь раз подряд нажимал на карточку: скамейка полная, стрелки нет.
        val h = hand(12, 14f, 1, "mega_knight" to 3, bench = listOf("dark_prince", "knight", "archer", "bomber", "firecracker").map { it to 1 }, shop = listOf("giant", "dark_prince", "witch"))
        assertTrue(h.paired(1)); h.strict = true
        assertFalse(h.paired(1)); assertFalse(h.canBuy(1)); assertTrue(Brain().decide(h).kind != Turn.Kind.BUY)
        h.arrow[1] = true; assertEquals(Turn(Turn.Kind.BUY, 1), Brain().decide(h))
        h.buy(1, Rng(1)); assertFalse(h.strict)
    }
    @Test fun dummyDoesNotReplaceTroop() {
        val h = hand(0, 2f, 2, "bomber" to 1, "musketeer" to 2); h.add(u("knight"), 1, false, fixed = true)
        assertEquals(Turn.Kind.WAIT, Brain().decide(h).kind)
    }
    @Test fun arrowOnCardMeansPair() {
        val h = hand(3, 12f, 3, "archer" to 1, shop = listOf("giant", "bomber", "witch")); h.arrow[1] = true
        assertEquals(Turn(Turn.Kind.BUY, 1), Brain().decide(h)); assertTrue(h.paired(1))
    }
    @Test fun bestTeamPrefersPower() {
        val h = hand(0, 3f, 2, "goblins" to 1, "knight" to 1, bench = listOf("pekka" to 3, "archer" to 1)); val b = Brain(); val m = b.best(h)
        assertTrue(m shr 2 and 1 == 1); assertEquals(2, Integer.bitCount(m))
    }
    @Test fun starsAlwaysAddPower() { for (i in S12.troops.indices) for (z in 1..3) assertTrue(S12.troops[i].id, Power.unit[i * 4 + z] > Power.unit[i * 4 + z - 1]) }

    // ---- поле
    @Test fun boardIsFiveWide() { assertEquals(40, HexMap.all.size); assertEquals(2, HexMap.neighbors(HexCell(7, 0)).count { it.row == 6 } + 1) }
    @Test fun boardIsSymmetric() {
        for (a in HexMap.all) for (b in HexMap.all) assertEquals(HexMap.distance(a, b), HexMap.distance(HexCell(7 - a.row, 4 - a.col), HexCell(7 - b.row, 4 - b.col)))
        for (a in HexMap.all) assertTrue(HexMap.neighbors(a).all { HexMap.distance(a, it) == 1 })
    }

    // ---- самопроверка
    @Test fun loopIsStopped() {
        val c = SelfCheck(); repeat(2) { c.act("переставить", 5, false) }; assertFalse(c.blocked("переставить", 5))
        c.act("переставить", 5, false); assertTrue(c.blocked("переставить", 5)); assertFalse(c.blocked("переставить", 6))
        c.newRound(); assertFalse(c.blocked("переставить", 5)); assertTrue(c.report().any { "Зацикливался" in it })
    }
    @Test fun surpriseFightIsReported() {
        val c = SelfCheck(); c.battle(4, 10, 7, 0.93f, "a", "b"); assertTrue(c.result(6)!!.contains("поражение −4"))
        val r = c.report(); assertTrue(r.any { "ждали 93%, а проиграли" in it }); assertTrue(r.any { "р4 — 7" in it }); assertNull(c.result(6))
    }

    private fun ix(id: String) = com.mergetacticsai.map.S12.index.getValue(id)

    /** «Первый бесплатно»: первой берём самую дорогую карточку, даже без эликсира. */
    @Test fun firstFreeCardIsTheExpensiveOne() {
        val h = Hand().apply { mod = Mod.FIRST_FREE; first = true; cap = 2; round = 2; left = 15f; elixir = 0; add(ix("knight"), 1, true) }
        h.shop[0] = ix("bomber"); h.shop[1] = ix("golden_knight"); h.shop[2] = ix("goblins")
        assertEquals(Turn(Turn.Kind.BUY, 1), Brain().decide(h))
        h.buy(1, com.mergetacticsai.map.Rng(5)); assertEquals(0, h.elixir)
        h.shop[0] = ix("bomber"); h.shop[1] = ix("golden_knight"); h.shop[2] = ix("goblins")
        assertFalse(h.canBuy(0))
    }

    /** Закрытая карточка «Таинственного магазина» стоит 3 и покупается, когда пары нет. */
    @Test fun mysteryCardIsPlayable() {
        val h = Hand().apply { mod = Mod.MYSTERY_SHOP; first = false; cap = 3; round = 3; left = 20f; elixir = 3; add(ix("knight"), 1, true) }
        h.shop[0] = ix("golden_knight"); h.shop[1] = ix("archer_queen"); h.shop[2] = Hand.MYSTERY
        assertEquals(3, h.cost(2)); assertEquals(Turn(Turn.Kind.BUY, 2), Brain().decide(h))
        h.buy(2, com.mergetacticsai.map.Rng(5)); assertEquals(0, h.elixir); assertEquals(2, h.n)
    }

    /** «Умная сделка»: каждая продажа возвращает каплю в следующем раунде. */
    @Test fun smartTradePaysNextRound() {
        val h = Hand().apply { mod = Mod.SMART_TRADE; add(ix("knight"), 1, false); add(ix("bomber"), 1, false) }
        h.sell(1); h.sell(0); assertEquals(2, h.elixir)
        h.startRound(3, 20f); assertEquals(2 + 5 + 2, h.elixir)
    }

    /** Четыре «Танка» с Хлопушкой и Принцессой сильнее сборки из асов тех же звёзд: так играют топ-игроки на видео. */
    @Test fun tankLineUpBeatsAces() {
        val b = Brain()
        fun p(ids: List<String>) = Hand().let { h -> for (i in ids) h.add(ix(i), 2, true); b.power(h, (1 shl h.n) - 1) }
        assertTrue(p(Brain.PRO) > p(listOf("pekka", "mega_knight", "dark_prince", "mini_pekka", "bomber", "firecracker")) + 1f)
    }

    /** Топор — Хлопушке, а не бойцу впереди. */
    @Test fun axeGoesToFirecracker() {
        val axe = ItemBook.items.first { it.id == "axe" }
        assertTrue(ItemBook.fit(axe, "firecracker", 2, true) > ItemBook.fit(axe, "mega_knight", 3, true))
    }

    /** Чучело со скамейки не считается бойцом: ставит его сам бот, места оно не занимает. */
    @Test fun dummyIsNeverPutAsFighter() {
        val h = Hand().apply { cap = 3; round = 3; left = 2f; elixir = 0; add(ix("knight"), 1, true); add(ix("knight"), 1, false, true) }
        h.shop.fill(-1)
        assertEquals(Turn.Kind.WAIT, Brain().decide(h).kind)
    }

    /** Запас магазина конечный: чего не осталось, то не выпадает, а проданное возвращается. */
    @Test fun shopPoolIsShared() {
        val r = com.mergetacticsai.map.Rng(3); val pool = IntArray(S12.troops.size) { 0 }; for (i in Hand.POOL.take(4)) pool[i] = 5
        val h = Hand().apply { this.pool = pool; elixir = 50; cap = 6; round = 5; left = 30f }
        repeat(50) { h.roll(r); assertTrue(h.shop.all { pool[it] > 0 }); assertEquals(3, h.shop.toSet().size) }
        val u = h.shop[0]; h.buy(0, r); assertEquals(4, pool[u]); h.sell(0); assertEquals(5, pool[u])
    }

    /** Одиночная карточка: нужнее копия войска, которое уже 2★ на поле, а не случайное дешёвое войско. */
    @Test fun looksForCopiesOfTwoStars() {
        val h = Hand().apply { round = 5; cap = 6; left = 25f; elixir = 12; for (i in listOf("mega_knight", "giant", "pekka", "knight", "bomber", "archer")) add(ix(i), 2, true) }
        h.strict = true; h.shop[0] = ix("goblins"); h.shop[1] = ix("mega_knight"); h.shop[2] = ix("royal_ghost")
        assertEquals(Turn(Turn.Kind.BUY, 1), Brain().decide(h))
    }

    private fun careful() = Brain().apply { fav = Brain.PRO_MASK; favK = Brain.PRO_K; endK = Brain.PRO_END; bossK = 3f; bossBuy = 10f; tankBuy = 5f; keepBest = true; iron3 = 1; iron2 = 5; ease = 18f }

    /** Запись 0.18.0, раунд 5: Принцессу 3★ из состава бот продал за 15 капель, сила упала с 21,3 до 16,2. */
    @Test fun threeStarOfLineUpIsNeverSold() {
        fun pos(e: Int) = Hand().apply { round = 5; cap = 6; left = 25f; elixir = e; hp = 4; strict = true
            for ((i, z) in listOf("pekka" to 3, "pekka" to 1, "mega_knight" to 2, "bomber" to 2, "musketeer" to 1, "princess" to 3)) add(ix(i), z, true)
            add(ix("bandit"), 1, false); add(ix("mega_knight"), 1, false)
            shop[0] = ix("boss_bandit"); shop[1] = ix("bomber"); shop[2] = ix("mini_pekka") }
        for (e in 0..8) { val b = careful(); val h = pos(e)
            for (k in listOf(b.decide(h).let { if (it.kind == Turn.Kind.SELL) it.a else -1 }, b.cash(h), b.ahead(h))) if (k >= 0) assertTrue("продал ${S12.troops[h.id[k]].id} ${h.star[k]}★ при $e", h.star[k] == 1 || h.star[k] == 2 && (e < 2 || !h.field[k])) }
    }

    /** Эликсира вдоволь — берём Босс-бандитку из сборки, а не самую дешёвую карточку. */
    @Test fun richBotBuysBuildCards() {
        val h = Hand().apply { round = 5; cap = 6; left = 25f; elixir = 21; strict = true
            for ((i, z) in listOf("pekka" to 3, "mega_knight" to 2, "bomber" to 2, "musketeer" to 1, "knight" to 2, "giant" to 1)) add(ix(i), z, true)
            shop[0] = ix("boss_bandit"); shop[1] = ix("goblins"); shop[2] = ix("mini_pekka") }
        assertEquals(Turn(Turn.Kind.BUY, 0), careful().decide(h))
    }

    /** Цифра эликсира отстаёт от продажи: «2» и рядом «+3». Второе войско продавать нельзя. */
    @Test fun purseIsAheadOfScreen() {
        val p = com.mergetacticsai.strategy.Purse()
        assertEquals(2, p.see(2, 1000)); p.sold(2, 3, 1000)
        assertEquals(5, p.see(2, 1300)); assertEquals(6, p.see(6, 1400)); assertEquals(2, p.see(2, 2000))
        p.sold(2, 3, 3000); p.reset(); assertEquals(2, p.see(2, 3100))
    }

    /** Запись 0.20.0, раунд 4: бот купил Босс-бандитку за 5 и тут же продал за 4, потому что она стоила дороже остальных одиночек. */
    @Test fun bossBanditStaysInBuild() {
        val h = Hand().apply { round = 4; cap = 5; left = 23f; elixir = 0; strict = true; hp = 4
            for ((i, z) in listOf("boss_bandit" to 1, "valkyrie" to 1, "firecracker" to 3, "bomber" to 2, "dart_goblin" to 1)) add(ix(i), z, true)
            for (i in listOf("pekka", "musketeer", "magic_archer")) add(ix(i), 1, false)
            shop[0] = ix("dart_goblin"); shop[1] = ix("musketeer"); shop[2] = ix("golden_knight"); arrow[0] = true; arrow[1] = true }
        val t = careful().decide(h)
        assertTrue(t.toString(), t.kind != Turn.Kind.SELL || h.id[t.a] != ix("boss_bandit"))
    }

    /** Танк за танком: при равной цене берём того, кого не хватает до четырёх. */
    @Test fun buildCardBeatsStranger() {
        val h = Hand().apply { round = 4; cap = 5; left = 23f; elixir = 9; strict = true
            for (i in listOf("mega_knight", "boss_bandit", "firecracker", "knight")) add(ix(i), 2, true); add(ix("archer"), 1, true)
            shop[0] = ix("giant"); shop[1] = ix("mini_pekka"); shop[2] = ix("witch") }
        assertEquals(Turn(Turn.Kind.BUY, 0), careful().decide(h))
    }

    /** Босс-бандитка по карману — берём её, а не дешёвую карточку: с третьего раунда сборка строится вокруг неё. */
    @Test fun bossBanditIsBoughtWhenAffordable() {
        val h = Hand().apply { round = 4; cap = 5; left = 23f; elixir = 5; strict = true
            for (i in listOf("mega_knight", "pekka", "firecracker", "bomber")) add(ix(i), 2, true); add(ix("archer"), 1, true)
            shop[0] = ix("goblins"); shop[1] = ix("boss_bandit"); shop[2] = ix("bomber") }
        assertEquals(Turn(Turn.Kind.BUY, 1), careful().decide(h))
    }

    /** Одна капля, магазин из дорогих карточек и лишние войска на скамейке: продаём по очереди, а не стоим весь раунд. */
    @Test fun sellsSeveralWhenOneIsNotEnough() {
        val h = Hand().apply { round = 4; cap = 5; left = 26f; elixir = 1; strict = true
            for ((i, z) in listOf("pekka" to 1, "boss_bandit" to 2, "boss_bandit" to 1, "knight" to 1, "dark_prince" to 1)) add(ix(i), z, true)
            add(ix("musketeer"), 3, false); add(ix("bomber"), 1, false); add(ix("archer"), 1, false)
            shop[0] = ix("giant"); shop[1] = ix("bandit"); shop[2] = ix("golden_knight") }
        val t = careful().decide(h)
        assertTrue(t.toString(), t.kind == Turn.Kind.SELL && h.star[t.a] == 1 && h.id[t.a] != ix("boss_bandit"))
    }
}
