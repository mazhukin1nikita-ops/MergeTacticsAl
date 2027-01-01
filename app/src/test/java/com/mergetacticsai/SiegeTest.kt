package com.mergetacticsai

import com.mergetacticsai.duel.*
import com.mergetacticsai.live.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Проигранный бой 31.12, 19:59: Арбалет четыре раза назван Пушкой, а поражение записано победой. */
class SiegeTest {
    private fun asset(n: String) = listOf("src/main/assets/$n", "app/src/main/assets/$n").map { File(it) }.first { it.exists() }
    private val book = CardBook(asset("duel/cards.txt").readText() + "\n" + asset("live/cards_extra.txt").readText()); private fun id(k: String) = book.cardIx.getValue(k)
    private val hog = "hog musketeer ice_golem ice_spirit skeletons knight fireball log".split(' ').map { id(it) }.toIntArray()
    private val kinds = IntArray(book.cards.size + 1) { if (it < book.cards.size) it else Brain.BOMB }
    private fun brain() = Brain(book, asset("duel/net.txt").readText(), hog, null, Ai.Level(5.5f, 0, 4, 0f, .4f), 3, null)
    private fun spot(x: Float, y: Float, unit: String) = Spot(1, x, y, .85f, FloatArray(Names.N) { -6f }.also { it[Names.UNITS.indexOf(unit)] = 1.5f }, 1, false, 1f)
    /**
     * Постройка соперника встаёт на 3-й секунде в ([x], [y]), сеть зовёт её Пушкой. С 7-й секунды наша левая башня теряет [rate] здоровья в секунду.
     * [near] — кто ещё стоит на поле. Второй раз такая же постройка встаёт на 24-й секунде, а между ними соперник
     * успевает сыграть четыре другие карты: иначе по кругу она в руку не вернулась бы.
     */
    private val between = listOf(13f to "knight", 15f to "archers", 17f to "skeletons", 19f to "electro_spirit")
    private fun fight(till: Float, x: Float = 3.6f, y: Float = 13f, rate: Float = 230f, near: List<Spot> = emptyList()): Brain { val b = brain(); var t = 0f
        while (t < till) { val dials = ArrayList<Dial>(); val s = ArrayList<Spot>(); for (at in floatArrayOf(3f, 24f)) { if (t in at..(at + 1.2f)) dials += Dial(1, x, y + Brain.PUT_Y, minOf(1f, t - at)); if (t in (at + .1f)..(at + 18f)) s += spot(x, y + .3f, "cannon") }; if (t > 5f) s += near; for ((at, _) in between) if (t in at..(at + 1.2f)) dials += Dial(1, 14.5f, 4f + Brain.PUT_Y, minOf(1f, t - at))
            val left = (4858 - maxOf(0f, minOf(t, 20f) - 7f) * rate).toInt(); val hp = intArrayOf(left, 4858, -1, 4858, 4858, -1)
            b.see(Reading(s, 20f + t, 5, hp, BooleanArray(6) { true }, IntArray(4) { b.mine[it] }, b.mine[4], dials = dials), t)
            for (p in b.asks()) b.vote(p, FloatArray(book.cards.size + 1) { -8f }.also { v -> if (p.x < 10f || x > 10f) { v[id("cannon")] = -.6f; v[id("xbow")] = -3.5f } else v[id(between.minByOrNull { kotlin.math.abs(it.first - p.at) }!!.second)] = -.2f }, kinds); t += .25f }; return b }
    private fun cards(b: Brain) = b.puts.filter { it.real }.map { if (it.card < 0) "?" else book.cards[it.card].key }

    @Test fun `пока башня цела, Пушка остаётся Пушкой`() = assertEquals(listOf("cannon"), cards(fight(6.5f)))
    @Test fun `Пушка, которая бьёт башню из-за реки, - это Арбалет`() { val b = fight(12f); assertEquals(b.log.toString(), listOf("xbow"), cards(b)); assertTrue(id("xbow") in b.memory.seen); assertFalse(id("cannon") in b.memory.seen)
        val d = b.world(hog.copyOf(4), hog[4]); assertEquals(1, (6 until d.n).count { d.side[it] == 1 && d.u(it).name == "Xbow" }) }
    @Test fun `второй раз под именем Пушки его уже узнают сразу`() { val b = fight(27.5f); assertEquals(b.log.toString(), listOf("xbow", "xbow"), cards(b).filter { it == "xbow" || it == "cannon" }) }
    @Test fun `у башни стоит враг - виноват он`() = assertEquals(listOf("cannon"), cards(fight(12f, near = listOf(spot(4f, 23.5f, "knight")))))
    @Test fun `медленный урон, как от яда, Пушку не переименует`() = assertEquals(listOf("cannon"), cards(fight(12.8f, rate = 60f)))
    @Test fun `Пушка слишком далеко даже для Арбалета`() = assertEquals(listOf("cannon"), cards(fight(12f, x = 14.5f, y = 6f)))

    // 174-я секунда: у нашего короля 92 здоровья из 7728, у чужого 5993. После конца чужого короля закрыла надпись, а наш ещё виден.
    @Test fun `почти убитый король проигрывает, а не крепкий`() { val b = brain(); var t = 0f; while (t < 6f) { b.see(Reading(emptyList(), 165f + t, 5, intArrayOf(-1, -1, 92, 1907, -1, 5993), BooleanArray(6) { it == 2 || it == 3 || it == 5 }, IntArray(4) { b.mine[it] }, b.mine[4],
            fill = floatArrayOf(-1f, -1f, .012f, .39f, -1f, .775f)), t); t += .25f }
        for (i in 0..3) b.ending(intArrayOf(-1, -1, 92, 1907, -1, -1), BooleanArray(6) { it == 2 || it == 3 }); val (my, his) = b.crowns(); assertTrue("$my:$his", his == 3 && my < 3) }
}
