import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.lab.*
import java.io.File
import kotlin.concurrent.thread

/**
 * Эволюция без экрана, для GitHub Actions: круги идут, пока не выйдет время. Правила замены главной версии те же, что на телефоне.
 * Аргументы: папка assets, папка версий (сохраняется между запусками), папка итога, минуты, [сбор отбор ворота потомков].
 */
object Cloud { @JvmStatic fun main(z: Array<String>) {
    val a = File(z[0]); val dir = File(z[1]).apply { mkdirs() }; val out = File(z[2]).apply { mkdirs() }; val end = System.currentTimeMillis() + z[3].toLong() * 60_000
    val box = object : Box { override fun load(name: String) = File(dir, name).takeIf { it.exists() }?.readText(); override fun save(name: String, text: String) { File(dir, name).writeText(text) }; override fun drop(name: String) { File(dir, name).delete() } }
    val book = CardBook(File(a, "duel/cards.txt").readText()); val store = Versions(box, File(a, "duel/net.txt").readText()); val n = Runtime.getRuntime().availableProcessors()
    val plan = if (z.size > 7) Plan(z[4].toInt(), z[5].toInt(), z[6].toInt(), z[7].toInt()) else Plan(3000, 60, 500, 6)
    val e = Evolution(book, store, plan, n, { System.currentTimeMillis() }, 400_000); val log = File(dir, "log.md"); var no = box.load("round")?.trim()?.toIntOrNull() ?: 0; val first = store.best; val t0 = System.currentTimeMillis()
    thread(isDaemon = true) { Thread.sleep(maxOf(0, end - System.currentTimeMillis())); e.cancel() }
    thread(isDaemon = true) { while (true) { Thread.sleep(60_000); println("  ${e.stage}: ${e.done} из ${e.total}, всего ${e.played} боёв, %.1f в секунду".format(e.played * 1000.0 / (System.currentTimeMillis() - t0))) } }
    fun f(r: Report?) = r?.let { "%.1f ±%.1f".format(it.score, it.error) } ?: "—"
    println("Ядер: $n. Главная версия: ${first.name}"); var here = 0
    while (System.currentTimeMillis() < end) { val r = e.round(no + 1, 7_000_000_000_000L + (no + 1) * 10_000_000L); if (r.why == "Остановлено") break; no++; here++; box.save("round", "$no")
        val s = "| $no | ${r.why} | ${r.kid?.note ?: ""} | ${f(r.pick)} | ${f(r.gate)} | ${f(r.check)} |"; println(s); log.appendText(s + "\n") }
    val b = store.best; out.listFiles()?.forEach { it.delete() }; if (b.id != 0) File(out, "lab-model-${b.id}.json").writeText(b.json().toString())
    File(out, "report.md").writeText("# Обучение ИИ\n\nБоёв за запуск: ${e.played}, кругов: $here, скорость: %.1f боя в секунду на $n ядрах.\n\n".format(e.played * 1000.0 / (System.currentTimeMillis() - t0)) +
        (if (b.id == 0) "Версии сильнее заводской пока нет.\n" else "Главная версия: **${b.name}**, %.1f ±%.1f из 100 против заводской (${b.bouts} боёв).%s\n".format(b.score, b.error, if (b.id == first.id) " За этот запуск не сменилась." else "")) +
        "\nОчки ниже — из 100 против главной версии того круга.\n\n| Круг | Итог | Что меняли | Отбор | Ворота | Повтор |\n|---|---|---|---|---|---|\n" + (if (log.exists()) log.readLines().takeLast(60).joinToString("\n") else "") + "\n")
    println(File(out, "report.md").readText()) } }
