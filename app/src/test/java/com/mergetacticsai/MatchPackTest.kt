package com.mergetacticsai

import com.mergetacticsai.record.FramePick
import com.mergetacticsai.record.MatchSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Кнопка «Собрать пачку»: сводка по хронологии и выбор кадров. */
class MatchPackTest {
    private val tl = """
[17:19:18.900] f_000006_17-19-18-886.jpg | Модификатор «Первый выбор» — первая покупка раунда сразу 2★
[17:19:19.088] f_000006_17-19-18-886.jpg | ВИЖУ р1 здоровье=10 соперник=? слияний=0 круг эликсир=5 время=0,73
[17:19:19.751] f_000008_17-19-19-588.jpg | Куплено: «П.Е.К.К.А.», цена 3 эликсира
[17:19:20.008] f_000008_17-19-19-588.jpg | ПРОДАНО 2★ П.Е.К.К.А.
[17:19:30.000] f_000010_17-19-29-900.jpg | В бой: Рыцарь 1★, Маг-лучник 1★
[17:19:52.000] f_000040_17-19-51-900.jpg | ИТОГ БОЯ р1: поражение −3, прогноз 0% | свои: knight1.00 | соперник: boss_bandit2.12
[17:19:53.000] f_000041_17-19-52-900.jpg | ВИЖУ р2 здоровье=7 соперник=1 слияний=1 круг эликсир=6 время=0,86
[17:19:53.971] f_000049_17-19-53-705.jpg | Куплено: «Рыцарь», цена 2 эликсира
[17:19:54.971] f_000049_17-19-53-705.jpg | Куплено: «Рыцарь», цена 2 эликсира
[17:20:04.000] f_000050_17-20-03-705.jpg | БОЙ р2 слияний=14 эликсир=1 | магазин: archer2+
[17:20:05.000] f_000050_17-20-03-705.jpg | ПРОДАНО 3★ Лучница
[17:20:40.000] f_000051_17-20-39-705.jpg | ИТОГ БОЯ р2: победа, прогноз 60% | свои: knight1.00 | соперник: knight1.12
[17:21:00.000] f_000052_17-20-59-705.jpg | МЕСТО 2
[17:21:00.100] f_000052_17-20-59-705.jpg | ДОРОГО 1) р1 17:19:20: продал «П.Е.К.К.А.» 2★
""".trim()

    @Test fun summaryFromTimeline() {
        val s = MatchSummary.parse("match_1", tl, "Версия: 0.27.0\nЭкран: 1080x2400")
        assertEquals("0.27.0", s.version); assertEquals("Первый выбор", s.mode); assertEquals(2, s.place)
        assertEquals(1, s.wins); assertEquals(2, s.fights); assertEquals(mapOf(1 to 0, 2 to 14), s.merges); assertEquals(mapOf(1 to 1, 2 to 2), s.buys)
        assertEquals(1, s.sold2); assertEquals(1, s.sold3); assertEquals(listOf("р1 в 17:19:52 (−3)"), s.losses); assertEquals(1, s.costly.size)
        assertTrue(MatchSummary.all(listOf(s, s)).startsWith("Каток: 2, среднее место 2.00, первых 0 из 2"))
    }

    /** В записях до 0.27.0 места и звёзд проданных нет: прочерк, а не ноль. */
    @Test fun oldRecordHasDashes() {
        val t = MatchSummary.parse("old", tl.lines().filter { "ПРОДАНО" !in it && "МЕСТО" !in it }.joinToString("\n"), "").text()
        assertTrue(t, "место —" in t && "продано 2★: —, 3★ и выше: —" in t)
    }

    /** 0.27.0 путала первое место с третьим: её «3» в сводку не идёт, а «3» новой версии идёт. */
    @Test fun falseThirdPlaceIsDropped() {
        val t = tl.replace("МЕСТО 2", "МЕСТО 3")
        assertEquals(0, MatchSummary.parse("a", t, "Версия: 0.27.0").place); assertEquals(3, MatchSummary.parse("a", t, "Версия: 0.28.0").place)
    }

    /** Меню и сундук похожи на поле: запись без единого боя и ходов — не катка (пачка 225831: три таких). */
    @Test fun menuIsNotAMatch() {
        assertTrue(MatchSummary.real(tl))
        assertTrue(!MatchSummary.real("[22:57:46.987] f_000011_22-57-45-681.jpg | МЕСТО 1\n[22:58:00.029] f_000001_22-57-59-869.jpg | ВИЖУ р1 здоровье=0 соперник=? слияний=0 эликсир=?"))
    }

    /** Кадры начала боя попадают в пачку первыми, порядок сохраняется, размер не больше заданного. */
    @Test fun framesAroundTheFightGoFirst() {
        val f = (0 until 60).map { "f_%06d_17-19-%02d-000.jpg".format(it + 1, it) to 50_000L }
        val c = FramePick.choose(f, tl, 600_000L)
        assertEquals(12, c.size); assertEquals(c.sorted(), c)
        assertTrue(c.any { "17-19-30" in it } && c.any { "17-19-31" in it } && c.last() == f.last().first)
        assertEquals(f.size, FramePick.choose(f, tl, 10_000_000L).size)
    }
}
