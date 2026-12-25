package com.mergetacticsai.record

/**
 * Одна катка в цифрах. Всё берётся из timeline.txt записи, поэтому работает и для каток, сыгранных прошлыми версиями бота:
 * чего в старой хронологии нет (место, звёзды проданных), то остаётся прочерком. Чистая логика без Android.
 */
class MatchSummary(
    val name: String, val version: String, val mode: String, /** 1–4 или 0, если не видели. */ val place: Int,
    val wins: Int, val fights: Int, /** Раунд → слияний всего к его концу. */ val merges: Map<Int, Int>, /** Раунд → куплено за раунд. */ val buys: Map<Int, Int>,
    val sold2: Int, val sold3: Int, /** В записи есть строки «ПРОДАНО n★». */ val soldKnown: Boolean, val losses: List<String>, val costly: List<String>,
) {
    fun text(): String = buildString {
        appendLine("$name | версия ${version.ifEmpty { "—" }} | режим ${mode.ifEmpty { "—" }} | место ${if (place > 0) place.toString() else "—"} | побед $wins из $fights")
        appendLine("  слияний к концу раунда: " + (merges.entries.joinToString(", ") { "р${it.key} ${it.value}" }.ifEmpty { "—" }))
        appendLine("  покупок за раунд: " + (buys.entries.joinToString(", ") { "р${it.key} ${it.value}" }.ifEmpty { "—" }))
        appendLine("  продано 2★: ${if (soldKnown) sold2.toString() else "—"}, 3★ и выше: ${if (soldKnown) sold3.toString() else "—"}")
        if (losses.isNotEmpty()) appendLine("  проиграл: " + losses.joinToString("; "))
        costly.forEach { appendLine("  $it") }
    }

    companion object {
        private val ROUND = Regex("""(?:ВИЖУ|БОЙ) р(\d+)\b.*?слияний=(\d+)""")
        private val FIGHT = Regex("""ИТОГ БОЯ р(\d+): (победа|поражение)(?: −(\d+))?""")
        private val MODE = Regex("""Модификатор «([^»]+)»""")
        private val PLACE = Regex("""МЕСТО (\d)""")
        private val SOLD = Regex("""ПРОДАНО (\d)★""")

        /**
         * Была ли это катка. Экран загрузки, сундук и меню похожи на поле, и 0.28.0 записала после десятой катки ещё три пустых: в сводке стало «первых 5 из 10»
         * вместо 3 из 7. Катка — это хотя бы один бой или несколько ходов бота.
         */
        fun real(timeline: String): Boolean = FIGHT.containsMatchIn(timeline) || ROUND.findAll(timeline).take(8).count() >= 8

        fun parse(name: String, timeline: String, settings: String): MatchSummary {
            val merges = sortedMapOf<Int, Int>(); val buys = sortedMapOf<Int, Int>(); var rd = 0; var mode = ""; var place = 0
            var wins = 0; var fights = 0; var s2 = 0; var s3 = 0; var known = false; val losses = ArrayList<String>(); val costly = ArrayList<String>()
            for (l in timeline.lineSequence()) {
                val at = if (l.startsWith("[") && l.length > 9) l.substring(1, 9) else ""
                ROUND.find(l)?.let { q -> rd = q.groupValues[1].toInt(); merges[rd] = maxOf(merges[rd] ?: 0, q.groupValues[2].toInt()) }
                if ("| Куплено: «" in l && rd > 0) buys[rd] = (buys[rd] ?: 0) + 1
                MODE.find(l)?.let { mode = it.groupValues[1] }
                PLACE.find(l)?.let { place = it.groupValues[1].toInt() }
                SOLD.find(l)?.let { known = true; when (it.groupValues[1].toInt()) { 2 -> s2++; 3, 4 -> s3++ } }
                FIGHT.find(l)?.let { q -> fights++; if (q.groupValues[2] == "победа") wins++ else losses += "р${q.groupValues[1]} в $at (−${q.groupValues[3].ifEmpty { "?" }})" }
                if ("ДОРОГО " in l) costly += l.substringAfter("ДОРОГО ").trim()
            }
            val version = settings.lineSequence().firstOrNull { it.startsWith("Версия:") }?.substringAfter(":")?.trim().orEmpty()
            // 0.27.0 читала цифру, пока экран проявлялся, и записывала первое место третьим: такому «3» верить нельзя.
            if (version == "0.27.0" && place == 3) place = 0
            return MatchSummary(name, version, mode, place, wins, fights, merges, buys, s2, s3, known, losses, costly)
        }

        /** Сводка пачки: сначала итог по всем каткам, потом каждая. */
        fun all(list: List<MatchSummary>): String = buildString {
            val p = list.filter { it.place > 0 }
            appendLine("Каток: ${list.size}" + if (p.isEmpty()) "" else ", среднее место %.2f, первых %d из %d".format(java.util.Locale.US, p.map { it.place }.average(), p.count { it.place == 1 }, p.size))
            val f = list.sumOf { it.fights }; if (f > 0) appendLine("Боёв выиграно ${list.sumOf { it.wins }} из $f")
            appendLine(); list.forEach { append(it.text()); appendLine() }
        }
    }
}

/** Какие кадры положить в пачку, чтобы десять каток влезли в одно сообщение. */
object FramePick {
    private fun ms(s: String): Long = runCatching { ((s.substring(0, 2).toLong() * 60 + s.substring(3, 5).toLong()) * 60 + s.substring(6, 8).toLong()) * 1000 + s.substring(9, 12).toLong() }.getOrDefault(-1L)

    /**
     * [frames] — имя и размер по порядку. Важнее всего начало каждого боя (видно оба состава), потом начало раунда и конец катки, остальное — равномерно.
     * Возвращает имена в исходном порядке, суммарно не больше [budget] байт.
     */
    fun choose(frames: List<Pair<String, Long>>, timeline: String, budget: Long): List<String> {
        val at = frames.map { ms(it.first.substringAfter("f_").substringAfter('_')) }
        val fights = ArrayList<Long>(); val rounds = ArrayList<Long>(); var rd = -1
        for (l in timeline.lineSequence()) {
            if (l.length < 14 || l[0] != '[') continue
            val t = ms(l.substring(1, 13)); if (t < 0) continue
            if ("В бой: " in l) fights += t
            Regex("""ВИЖУ р(\d+)""").find(l)?.let { val r = it.groupValues[1].toInt(); if (r != rd) { rd = r; rounds += t } }
        }
        val rank = FloatArray(frames.size) { i ->
            val t = at[i]
            when {
                i >= frames.size - 2 -> 0f
                fights.any { t - it in -1500..1800 } -> 1f
                rounds.any { t - it in -300..1200 } -> 2f
                // Остальное — через один, через три, через семь: прореживается равномерно.
                else -> 3f + Integer.numberOfTrailingZeros((i + 1) or 64).let { 6 - it } * .1f
            }
        }
        var left = budget; val take = BooleanArray(frames.size)
        for (i in frames.indices.sortedWith(compareBy({ rank[it] }, { it }))) if (frames[i].second <= left) { take[i] = true; left -= frames[i].second }
        return frames.indices.filter { take[it] }.map { frames[it].first }
    }
}
