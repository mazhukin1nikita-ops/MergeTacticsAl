package com.mergetacticsai

import com.mergetacticsai.duel.*
import com.mergetacticsai.live.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Проигранный бой 01.01, 09:45: вместо четырёх кабанов бот видел двух, а бомбу Гигантского скелета засчитал Колдуном. */
class PackTest {
    private fun asset(n: String) = listOf("src/main/assets/$n", "app/src/main/assets/$n").map { File(it) }.first { it.exists() }
    private val book = CardBook(asset("duel/cards.txt").readText() + "\n" + asset("live/cards_extra.txt").readText()); private fun id(k: String) = book.cardIx.getValue(k)
    private val hog = "hog musketeer ice_golem ice_spirit skeletons knight fireball log".split(' ').map { id(it) }.toIntArray()
    private val kinds = IntArray(book.cards.size + 1) { if (it < book.cards.size) it else Brain.BOMB }
    private fun spot(x: Float, y: Float, unit: String, hp: Float = 1f, side: Int = 1) = Spot(side, x, y, .85f, FloatArray(Names.N) { -6f }.also { it[Names.UNITS.indexOf(unit)] = 1.5f }, 1, false, hp)
    private fun bad(x: Float, y: Float, hp: Float = 1f) = floatArrayOf(x, y, hp)
    private val pack = Pack(book); private fun hogs(l: List<Spot>) = l.count { s -> s.name.indices.maxByOrNull { s.name[it] } == Names.UNITS.indexOf("royal_hog") }

    @Test fun `двух кабанов видно, у двух - только значки`() { val l = pack.fill(listOf(spot(2.6f, 22.5f, "royal_hog"), spot(4.3f, 22.5f, "royal_hog")), listOf(bad(2.5f, 23.8f), bad(4.9f, 23.8f, .71f)), 2.2f); assertEquals(4, hogs(l)); assertEquals(.71f, l.last().hp, .01f) }
    @Test fun `больше четырёх кабанов не бывает`() = assertEquals(4, hogs(pack.fill(listOf(spot(3f, 22f, "royal_hog")), (1..6).map { bad(2f + it * .5f, 23f) }, 2.2f)))
    @Test fun `далёкий значок - не их товарищ`() = assertEquals(1, hogs(pack.fill(listOf(spot(3f, 22f, "royal_hog")), listOf(bad(14f, 20f)), 2.2f)))
    @Test fun `рядом с одиночкой никого не добавляем`() { val l = listOf(spot(3f, 22f, "knight"), spot(9f, 12f, "giant")); assertSame(l, pack.fill(l, listOf(bad(3.5f, 23f), bad(9.5f, 12.6f)), 2.2f)) }
    @Test fun `свой отряд не трогаем`() { val l = listOf(spot(3f, 22f, "archer", 1f, 0)); assertSame(l, pack.fill(l, listOf(bad(3.5f, 23f)), 2.2f)) }

    /** [len] — сколько секунд ползёт стрелка часиков над местом, где на 10-й секунде был Гигантский скелет; сеть под часиками зовёт эту карту Колдуном. */
    private fun fight(len: Float, unit: String = "giant_skeleton", card: String = "giant_skeleton"): Brain { val b = Brain(book, asset("duel/net.txt").readText(), hog, null, Ai.Level(5.5f, 0, 4, 0f, .4f), 3, null); var t = 0f
        while (t < 13.4f) { val dials = ArrayList<Dial>(); if (t in 3f..4.2f) dials += Dial(1, 5.5f, 17f + Brain.PUT_Y, minOf(1f, t - 3f)); if (t >= 10f && t < 10f + len) dials += Dial(1, 5.6f, 20.5f + Brain.PUT_Y, (t - 10f) / len)
            val s = if (t > 3.1f) listOf(spot(5.5f, 17f + minOf(3.5f, (t - 3f) * .5f), unit, if (t > 8f) .2f else 1f)) else emptyList()
            b.see(Reading(s, 20f + t, 5, intArrayOf(4858, 4858, -1, 4858, 4858, -1), BooleanArray(6) { true }, IntArray(4) { b.mine[it] }, b.mine[4], dials = dials), t)
            for (p in b.asks()) b.vote(p, FloatArray(book.cards.size + 1) { -8f }.also { it[if (p.at < 8f) id(card) else id("wizard")] = -.5f }, kinds); t += .2f }
        return b }
    private fun cards(b: Brain) = b.puts.filter { it.real }.map { if (it.card < 0) "?" else book.cards[it.card].key }
    @Test fun `бомба погибшего скелета - не карта`() { val b = fight(3f); assertEquals(b.log.toString(), listOf("giant_skeleton"), cards(b)); assertEquals(1, b.bombs); assertFalse(id("wizard") in b.memory.seen) }
    @Test fun `Колдуна рядом со скелетом засчитываем`() { val b = fight(1f); assertEquals(b.log.toString(), listOf("giant_skeleton", "wizard"), cards(b)); assertEquals(0, b.bombs) }
    @Test fun `у Рыцаря бомбы нет`() = assertEquals(0, fight(3f, "knight", "knight").bombs)
}
