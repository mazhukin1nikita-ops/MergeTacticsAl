import com.mergetacticsai.map.*
import java.io.File
import java.util.Locale

/** Финальный турнир: поздние составы из нескольких прогонов играют каждый с каждым и с составами игроков. */
object Final {
    private val TEAM = Regex("\"stage\": \"(\\w+)\".*")
    private val UNIT = Regex("\"id\": \"(\\w+)\", \"stars\": (\\d), \"row\": (\\d), \"col\": (\\d)")

    @JvmStatic fun main(a: Array<String>) {
        var before = 0L
        val all = a.drop(1).flatMap { f ->
            val text = File(f).readText(); before += Regex("\"battles\": (\\d+)").find(text)!!.groupValues[1].toLong()
            text.lines().filter { "\"stage\": \"late" in it }.map { l ->
                val u = UNIT.findAll(l).map { it.groupValues }.toList()
                Team(u.map { S12.index.getValue(it[1]) }.toIntArray(), u.map { it[2].toInt() }.toIntArray(),
                    u.map { (it[3].toInt() - 4) * 5 + it[4].toInt() }.toIntArray())
            }
        }.distinctBy { it.key() }
        val s = STAGES[2]
        val humans = HUMAN.map { it.first to tune(it.second, s, all, 31L + it.first.hashCode()) }
        val field = score(all, all, 400, 2024); val vsH = score(all, humans.map { it.second }, 800, 2025)
        val hs = score(humans.map { it.second }, all, 400, 2026)
        val order = all.indices.sortedByDescending { field[it] }
        for (i in order) println("против сильных ${"%.1f".format(field[i] * 100)}%, против составов игроков ${"%.1f".format(vsH[i] * 100)}%  ${label(all[i])}")
        for (i in humans.indices.sortedByDescending { hs[it] }) println("   игроки ${"%.1f".format(hs[i] * 100)}%  ${humans[i].first}: ${label(humans[i].second)}")
        // Боту отдаём только составы, которые держатся хотя бы наравне с остальными сильными.
        val rows = order.filter { field[it] >= 0.5f }.map { i -> all[i].let { t ->
            "  {\"stage\": \"late\", \"field\": ${"%.3f".format(Locale.US, field[i])}, \"human\": ${"%.3f".format(Locale.US, vsH[i])}, \"units\": [" +
                t.unit.indices.joinToString(", ") { k -> "{\"id\": \"${S12.troops[t.unit[k]].id}\", \"stars\": ${t.star[k]}, \"row\": ${4 + t.cell[k] / 5}, \"col\": ${t.cell[k] % 5}}" } + "]}" } }
        val total = before + battles.get()
        File(a[0]).writeText("{\n \"season\": 12,\n \"battles\": $total,\n \"note\": \"Результат симулятора, с настоящей игрой не сверен\",\n \"teams\": [\n" + rows.joinToString(",\n") + "\n ]\n}\n")
        println("Всего боёв с обучением: $total")
        pool.shutdown()
    }
}
