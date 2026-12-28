import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.lab.*
import com.mergetacticsai.live.OrtSmash
import java.io.File
import kotlin.concurrent.thread

/**
 * Эволюция без экрана, для GitHub Actions: круги идут, пока не выйдет время. Правила замены главной версии те же, что на телефоне.
 * Если рядом собран судья (переменные JUDGE — программа, TABLES — папка таблиц), версии меряются у него: он повторяет настоящую игру точно, а наш
 * симулятор только собирает бои для учёбы. В конце главная версия играет у судьи с GolemSmash — видно, насколько она сильна на самом деле.
 * Аргументы: папка assets, папка версий (сохраняется между запусками), папка итога, минуты, [сбор отбор ворота потомков].
 */
object Cloud { @JvmStatic fun main(z: Array<String>) {
    val a = File(z[0]); val dir = File(z[1]).apply { mkdirs() }; val out = File(z[2]).apply { mkdirs() }; val end = System.currentTimeMillis() + z[3].toLong() * 60_000
    val box = object : Box { override fun load(name: String) = File(dir, name).takeIf { it.exists() }?.readText(); override fun save(name: String, text: String) { File(dir, name).writeText(text) }; override fun drop(name: String) { File(dir, name).delete() } }
    val book = CardBook(File(a, "duel/cards.txt").readText()); val store = Versions(box, File(a, "duel/net.txt").readText()); val n = Runtime.getRuntime().availableProcessors()
    val plan = if (z.size > 7) Plan(z[4].toInt(), z[5].toInt(), z[6].toInt(), z[7].toInt()) else Plan(3000, 60, 500, 6)
    val exe = System.getenv("JUDGE")?.takeIf { File(it).canExecute() }; val tables = System.getenv("TABLES")?.takeIf { File(it).isDirectory }; val smash = File(a, "live/smash.onnx"); val words = File(a, "live/smash_names.txt")
    // Проверяем судью одним запуском: не поднялся — учим по-старому и честно пишем об этом.
    val onnx = if (exe != null && tables != null && smash.exists()) runCatching { val b = smash.readBytes(); JudgeRing(book, exe, tables, words.readText(), b).close(); b }.getOrElse { println("Судья не запустился: ${it.message}"); null } else null
    val ring: (() -> Ring)? = onnx?.let { b -> { JudgeRing(book, exe!!, tables!!, words.readText(), b) } }; println(if (ring != null) "Версии меряет судья crsim" else "Судьи нет, версии меряет наш симулятор")
    val e = Evolution(book, store, plan, n, { System.currentTimeMillis() }, 400_000, ring); val log = File(dir, "log.md"); var no = box.load("round")?.trim()?.toIntOrNull() ?: 0; val first = store.best; val t0 = System.currentTimeMillis()
    thread(isDaemon = true) { Thread.sleep(maxOf(0, end - System.currentTimeMillis())); e.cancel() }
    thread(isDaemon = true) { while (true) { Thread.sleep(60_000); println("  ${e.stage}: ${e.done} из ${e.total}, всего ${e.played} боёв, %.1f в секунду".format(e.played * 1000.0 / (System.currentTimeMillis() - t0))) } }
    fun f(r: Report?) = r?.let { "%.1f ±%.1f".format(it.score, it.error) } ?: "—"
    println("Ядер: $n. Главная версия: ${first.name}"); var here = 0
    while (System.currentTimeMillis() < end) { val r = e.round(no + 1, 7_000_000_000_000L + (no + 1) * 10_000_000L); if (r.why == "Остановлено") break; no++; here++; box.save("round", "$no")
        val s = "| $no | ${r.why} | ${r.kid?.note ?: ""} | ${f(r.pick)} | ${f(r.gate)} | ${f(r.check)} |"; println(s); log.appendText(s + "\n") }
    val b = store.best; out.listFiles()?.forEach { it.delete() }; if (b.id != 0) File(out, "lab-model-${b.id}.json").writeText(b.json().toString())
    val exam = if (onnx == null) "" else runCatching { "\nПротив GolemSmash у судьи: **" + exam(book, e.fighter(b), exe!!, tables!!, words.readText(), onnx, n, System.getenv("EXAM")?.toIntOrNull() ?: 100) + "**.\n" }.getOrElse { "\nЭкзамен против GolemSmash не состоялся: ${it.message}\n" }
    File(out, "report.md").writeText("# Обучение ИИ\n\nБоёв за запуск: ${e.played}, кругов: $here, скорость: %.1f боя в секунду на $n ядрах. ${if (ring != null) "Версии мерил судья crsim — точный повтор игры." else "Версии мерил наш симулятор: судьи не было."}\n\n".format(e.played * 1000.0 / (System.currentTimeMillis() - t0)) +
        (if (b.id == 0) "Версии сильнее заводской пока нет.\n" else "Главная версия: **${b.name}**, %.1f ±%.1f из 100 против заводской (${b.bouts} боёв).%s\n".format(b.score, b.error, if (b.id == first.id) " За этот запуск не сменилась." else "")) +
        exam + "\nОчки ниже — из 100 против главной версии того круга.\n\n| Круг | Итог | Что меняли | Отбор | Ворота | Повтор |\n|---|---|---|---|---|---|\n" + (if (log.exists()) log.readLines().takeLast(60).joinToString("\n") else "") + "\n")
    println(File(out, "report.md").readText()) }

    /** Экзамен: пары боёв на одинаковых раскладах с обменом местами. */
    private fun exam(book: CardBook, f: Fighter, exe: String, tables: String, names: String, onnx: ByteArray, cores: Int, pairs: Int): String {
        val decks = Series.decks(book); val at = java.util.concurrent.atomic.AtomicInteger(); val got = Array(pairs) { FloatArray(2) { -1f } }; var bad: Throwable? = null; println("Экзамен против GolemSmash: ${pairs * 2} боёв")
        (0 until cores).map { thread { try { Judge(exe, tables).use { j -> OrtSmash(onnx, 1).use { net -> val w = Words(book, names, onnx, j)
            while (bad == null) { val q = at.getAndIncrement(); if (q >= pairs * 2) break; val k = q / 2; val r = java.util.Random(880_000L + k); r.nextInt(); val da = decks[r.nextInt(decks.size)].cards; val db = decks[r.nextInt(decks.size)].cards
                val our = OurSeat(book, w, f.make(q.toLong()), q.toLong()); val his = SmashSeat(book, w, net, names, q.toLong()); val p = if (q % 2 == 0) bout(j, w, 880_000 + k, da, db, our, his) else bout(j, w, 880_000 + k, da, db, his, our)
                check(p >= 0f) { j.why.take(200) }; got[k][q % 2] = if (q % 2 == 0) p else 1f - p } } } } catch (e: Throwable) { bad = e } } }.forEach { it.join() }; bad?.let { throw it }
        val v = got.map { ((it[0] + it[1]) / 2).toDouble() }; val m = v.average(); return "%.1f ±%.1f из 100 (%d боёв)".format(m * 100, 196 * Math.sqrt(v.sumOf { (it - m) * (it - m) } / (v.size - 1) / v.size), v.size * 2) }
}
