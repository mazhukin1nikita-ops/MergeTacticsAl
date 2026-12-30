package com.mergetacticsai

import com.mergetacticsai.duel.*
import com.mergetacticsai.live.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Счёт эликсира и круга карт соперника, полоска поверх игры и узнавание тренера (бой 30.12, 21:21). */
class CountTest {
    private fun asset(n: String) = listOf("src/main/assets/$n", "app/src/main/assets/$n").map { File(it) }.first { it.exists() }
    private val book = CardBook(asset("duel/cards.txt").readText() + "\n" + asset("live/cards_extra.txt").readText())
    private fun id(k: String) = book.cardIx.getValue(k)
    private fun frame(n: String): Frame { val i = Class.forName("javax.imageio.ImageIO").getMethod("read", java.io.InputStream::class.java).invoke(null, javaClass.getResourceAsStream("/frames/live_$n.jpg")); val c = i.javaClass
        val w = c.getMethod("getWidth").invoke(i) as Int; val h = c.getMethod("getHeight").invoke(i) as Int; val p = IntArray(w * h); c.getMethod("getRGB", Int::class.java, Int::class.java, Int::class.java, Int::class.java, IntArray::class.java, Int::class.java, Int::class.java).invoke(i, 0, 0, w, h, p, 0, w); return Frame(w, h, p) }
    private fun plays(vararg l: Pair<String, Float>) = l.map { Shown(id(it.first), it.second, 9f, 5f) }

    @Test fun `эликсир прибывает по правилам игры`() { val c = Count(book)
        assertEquals(6f, c.run(emptyList(), 0f), .01f); assertEquals(8f, c.run(emptyList(), 5.6f), .01f); assertEquals("больше десяти не бывает", 10f, c.run(emptyList(), 60f), .01f)
        assertEquals(6f + 10f / 2.8f - 4f, c.run(plays("knight" to 4f, "ice_spirit" to 5f), 10f), .01f)
        // С третьей минуты вдвое быстрее, в последнюю минуту добавочного времени втрое.
        assertEquals(1f / 1.4f, Count.gain(131f) - Count.gain(130f), .001f); assertEquals(1f / .933f, Count.gain(251f) - Count.gain(250f), .001f)
        assertEquals("полная шкала лишнее теряет", 10f - 4f + 2f / 2.8f, c.run(plays("hog" to 60f), 62f), .01f) }

    @Test fun `круг карт - последние четыре в очереди, следующая первая`() { val c = Count(book); c.run(plays("suspicious_bush" to 5f, "goblin_demolisher" to 12f, "skeleton_barrel" to 20f, "skeleton_king" to 34f, "skeleton_army" to 41f), 45f)
        assertEquals(listOf("goblin_demolisher", "skeleton_barrel", "skeleton_king", "skeleton_army"), c.queue.map { book.cards[it].key }); assertEquals(id("suspicious_bush"), c.hand[0]); assertEquals(-1, c.hand[1]); assertFalse(c.rough) }

    // Бочка вернулась через три карты: между ними было заклинание, которого бот не увидел.
    @Test fun `карта вернулась раньше срока - значит, одну бот пропустил`() { val c = Count(book); val l = plays("skeleton_barrel" to 20f, "skeleton_king" to 34f, "skeleton_army" to 41f, "zappies" to 50f, "skeleton_barrel" to 61f)
        c.run(l, 62f); assertEquals(6, c.plays.size); assertEquals(1, c.plays.count { it.card < 0 }); assertTrue(c.rough); assertTrue("пропущенная стоит между ними", c.plays.indexOfFirst { it.card < 0 } in 1..4)
        c.run(l, 100f); assertFalse("шкала наполнилась — счёт снова точный", c.rough) }
    @Test fun `одна пропущенная карта объясняет два случая`() { val c = Count(book)
        c.run(plays("suspicious_bush" to 5f, "goblin_demolisher" to 14f, "skeleton_barrel" to 20f, "skeleton_king" to 34f, "skeleton_army" to 41f, "zappies" to 50f, "skeleton_barrel" to 61f, "suspicious_bush" to 74f, "skeleton_army" to 79f, "zappies" to 88f), 89f)
        assertEquals(1, c.plays.count { it.card < 0 }); val i = c.plays.indexOfFirst { it.card < 0 }; assertEquals("после Армии и до второй Бочки", listOf("skeleton_army", "skeleton_barrel"), listOf(c.plays.subList(0, i).last { it.card >= 0 && book.cards[it.card].key != "zappies" }, c.plays.drop(i).first { it.card >= 0 && book.cards[it.card].key != "zappies" }).map { book.cards[it.card].key })
        for (k in c.plays.indices) { val q = c.plays[k]; if (q.card < 0) continue; val o = (0 until k).lastOrNull { c.plays[it].card == q.card } ?: continue; assertTrue("между одинаковыми картами четыре других", k - o > 4) } }
    @Test fun `то же войско, найденное заново, второй раз не платится`() { val c = Count(book); c.run(plays("knight" to 20f, "hog" to 24f, "knight" to 27f), 28f); assertEquals(2, c.plays.size) }

    private fun brain() = Brain(book, null, "hog musketeer ice_golem ice_spirit skeletons knight fireball log".split(' ').map { id(it) }.toIntArray(), null, Ai.Level(5.5f, 2, 1, 0f, .3f), 3, null)
    private fun spot(x: Float, y: Float, unit: String) = Spot(1, x, y, .85f, FloatArray(Names.N) { -6f }.also { it[Names.UNITS.indexOf(unit)] = 3f }, 1, false, 1f)
    private fun see(b: Brain, t: Float, l: List<Spot>) = b.see(Reading(l, 60f + t, 5, IntArray(6) { -1 }, BooleanArray(6) { true }, IntArray(4) { it }, 4), t)
    private fun paid(b: Brain) = b.log.filter { it.startsWith("соперник:") }.map { it.substringAfter(": ").substringBefore(',') }

    @Test fun `скелеты из лопнувшей бочки - не Кладбище`() { val b = brain(); var t = 0f; while (t < 9f) { val l = ArrayList<Spot>(); if (t in 1f..5f) l += spot(4f, 14f + t * 2f, "skeleton_barrel"); if (t > 5f) for (i in 0..5) if (t > 5f + i * .3f) l += spot(2.5f + i * .7f, 23f + i % 2, "skeleton"); see(b, t, l); t += .25f }
        assertEquals(b.log.toString(), listOf("Бочка со скелетами"), paid(b)) }
    @Test fun `девять скелетов сразу - Армия`() { val b = brain(); var t = 0f; while (t < 4f) { see(b, t, if (t < 1f) emptyList() else List(9) { spot(12f + it % 3 * 1.2f, 7f + it / 3 * 1.2f + t * .5f, "skeleton") }); t += .25f }; assertEquals(b.log.toString(), listOf("Армия скелетов"), paid(b)) }
    @Test fun `в толпе скелетов видно каждый значок`() { val v = Geo.guess(540, 1200).view(frame("b18_136")); val n = Proof().apply { teach(asset("live/badge.txt").readText()) }.find(v).count { it.side == 1 && it.y > 120 && it.x > 250 }; assertTrue("$n", n >= 7) }

    @Test fun `тренера от человека бот отличает`() { val c = Tutor(asset("live/coach.txt").readText()); assertTrue(c.sees(frame("b17_222"))); assertTrue(c.sees(frame("b18_136"))); assertFalse(c.sees(frame("b14_88"))) }

    /** Полоска не должна закрывать часы, число и полосу над чужим королём, поле и камеру. */
    @Test fun `полоска не закрывает того, на что смотрит бот`() { class R(val x: Float, val y: Float, val w: Float, val h: Float); val all = ArrayList<R>(); val said = ArrayList<String>()
        val p = object : Pen { override fun box(x: Float, y: Float, w: Float, h: Float, color: Int, round: Float) { all += R(x, y, w, h) }; override fun drop(x: Float, y: Float, w: Float, h: Float, color: Int) { all += R(x, y, w, h) }
            override fun text(s: String, x: Float, y: Float, size: Float, color: Int, edge: Int) { said += s; val w = s.length * size * .62f; all += R(x - w / 2, y - size * .8f, w, size) }; override fun pic(rgb: ByteArray, x: Float, y: Float, w: Float, h: Float, dim: Boolean) { all += R(x, y, w, h) } }
        val m = Mini("skeleton_king", "☠️", 4, ByteArray(Zoom.S * Zoom.S * 3)); Panel.draw(p, Board(7.46f, false, listOf(m, m, null, null), listOf(m, null, m, m), 6.3f, 6)); assertTrue("7,4" in said); assertTrue(said.any { "6,3" in it && "игра 6" in it })
        fun hits(x: Float, y: Float, w: Float, h: Float) = all.any { it.x < x + w && x < it.x + it.w && it.y < y + h && y < it.y + it.h }
        assertFalse("часы", hits(884f, 100f, 196f, 110f)); assertFalse("король", hits(420f, 170f, 240f, 60f)); assertFalse("поле", hits(0f, 250f, 1080f, 900f)); assertFalse("камера", hits(512f, 0f, 56f, 110f)) }
}
