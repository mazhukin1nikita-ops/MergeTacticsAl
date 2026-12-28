package com.mergetacticsai.lab

import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.Duel
import com.mergetacticsai.duel.Host
import com.mergetacticsai.duel.Net
import com.mergetacticsai.duel.Weights
import com.mergetacticsai.duel.frameJson
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Лаборатория: серии виртуальных боёв, версии ИИ и эволюция. К экрану игры и к боту отношения не имеет: работает на своих потоках
 * и останавливается, как только бот выходит в настоящий бой ([busy]). Страница шлёт строки «команда|аргументы», обратно идёт JSON через [send].
 */
class LabHost(cards: String, private val factoryNet: String?, private val box: Box, private val cores: Int = Runtime.getRuntime().availableProcessors(), private val busy: () -> Boolean = { false }, private val now: () -> Long = { System.currentTimeMillis() }) {
    private val book = CardBook(cards); private val decks = Series.decks(book); private val store = Versions(box, factoryNet)
    @Volatile var send: (String) -> Unit = {}; /** Открыть окно «Отправить» с файлом. */ @Volatile var share: (String, String) -> Unit = { _, _ -> }
    private val run = Executors.newSingleThreadExecutor { Thread(it, "lab").apply { isDaemon = true } }; private val beat = Executors.newSingleThreadScheduledExecutor { Thread(it, "lab-beat").apply { isDaemon = true } }
    private val saved = box.load("state")?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()
    private var total = saved.optLong("total"); private var secs = saved.optDouble("secs", 0.0); private var rounds = saved.optInt("rounds"); private var seed = saved.optLong("seed", 1)
    private val history = saved.optJSONArray("history") ?: JSONArray(); private var report = saved.optJSONObject("report"); private var tapes = ArrayList<Tape>()
    var threads = saved.optInt("threads", (cores / 2).coerceIn(1, 4)).coerceIn(1, cores); private set
    @Volatile private var series: Series? = null; @Volatile private var evo: Evolution? = null; @Volatile private var title = ""; @Volatile private var goal = 0; @Volatile private var halt = false; @Volatile private var working = false; @Volatile private var began = 0L; @Volatile private var note = ""
    companion object {
        private const val MAX = 4_000_000
        /** Достаёт модель из байтов файла: сам JSON или первый .json внутри zip. */
        fun unpack(b: ByteArray): String { require(b.size <= MAX) { "файл слишком большой" }
            if (b.size < 4 || b[0] != 'P'.code.toByte() || b[1] != 'K'.code.toByte()) return String(b, Charsets.UTF_8)
            java.util.zip.ZipInputStream(b.inputStream()).use { z -> while (true) { val e = z.nextEntry ?: break; if (e.isDirectory || !e.name.endsWith(".json")) continue
                val o = java.io.ByteArrayOutputStream(); val t = ByteArray(8192); while (true) { val n = z.read(t); if (n < 0) break; o.write(t, 0, n); require(o.size() <= MAX) { "файл слишком большой" } }; return o.toString("UTF-8") } }
            throw IllegalArgumentException("в архиве нет модели. Значит, облако не нашло версию сильнее") }
    }
    init { runCatching { box.load("tapes")?.let { t -> val a = JSONArray(t); for (i in 0 until a.length()) tapes += tape(a.getJSONObject(i)) } }
        beat.scheduleWithFixedDelay({ runCatching { if (working) { if (busy()) { note = "Бот вышел в настоящий бой, лаборатория остановлена"; cancel() }; send(live()) } } }, 500, 500, TimeUnit.MILLISECONDS) }
    val running get() = working
    fun close() { cancel(); run.shutdown(); beat.shutdownNow() }
    private fun cancel() { halt = true; series?.cancel(); evo?.cancel() }

    fun fighters(): List<Fighter> { val e = Evolution(book, store); return store.list().map { e.fighter(it) } + listOf(
        Host.RIVALS[1], Host.RIVALS[4]).map { r -> e.fighter(Version(0, r.title, 0, 0, Weights.DEFAULT, factoryNet, r.lv.horizon, r.lv.replies, r.lv.every)).let { Fighter(r.key, r.title, it.make) } } +
        Fighter("rules", "По правилам, без просчёта") { s -> RulePlayer(book, s) } + Fighter("random", "Случайный") { s -> RandomPlayer(book, s) } }

    fun receive(cmd: String) { runCatching { val z = cmd.split('|', limit = 7)
        when (z[0]) {
            "init" -> send(init())
            "stop" -> { note = "Остановлено"; cancel() }
            "threads" -> { threads = z[1].toInt().coerceIn(1, cores); keep() }
            "series" -> start { battle(z[1], z[2], z[3].toInt().coerceIn(2, 20_000), z[4] == "1", z.getOrElse(5) { "" }) }
            "evo" -> start { evolve(z[1].toInt()) }
            "show" -> show(z[1].toInt())
            "apply" -> { store.apply(z[1].toInt()); say("Версия «${store.get(store.applied)?.name}» теперь играет в «Тренировке 1 на 1»"); send(init()) }
            "test" -> { val v = store.get(z[1].toInt()) ?: return; if (v.id == store.champion) say("Это и есть главная версия") else start { evolve(1, v) } }
            "back" -> { say(if (store.rollback()) "Вернулась версия «${store.best.name}»" else "Возвращаться некуда"); send(init()) }
            "export" -> store.get(z[1].toInt())?.let { share("lab-model-${it.id}.json", it.json().toString()) }
            "export_log" -> share("lab-report.json", JSONObject().put("history", history).put("report", report ?: JSONObject()).put("tapes", JSONArray(tapes.map { json(it) })).toString())
        } }.onFailure { say(it.message ?: it.toString()) } }
    /** Загружает версию из файла: проверяет и кладёт рядом, главную не трогает. */
    fun import(text: String) { runCatching { val v = store.import(text); say("Загружена «${v.name}». Сравни её с главной, прежде чем ставить"); send(init()) }.onFailure { say("Не загрузилась: ${it.message}") } }
    /** То же, но файл может быть архивом: GitHub отдаёт обученную модель в zip. */
    fun import(b: ByteArray) = import(runCatching { unpack(b) }.getOrElse { say("Не загрузилась: ${it.message}"); return })
    private fun say(t: String) = send(JSONObject().put("k", "say").put("text", t).toString())

    private fun start(f: () -> Unit) { if (working) { say("Сначала останови текущую работу"); return }; if (busy()) { say("Бот сейчас играет настоящий бой. Лаборатория подождёт"); return }
        working = true; halt = false; note = ""; began = now(); run.execute { try { f() } catch (e: Throwable) { note = "Ошибка: ${e.message ?: e}" } finally { working = false; series = null; evo = null; keep(); send(init()) } } }
    private fun next(n: Int): Long { val s = seed; seed += n; return s * 1000 }

    private fun battle(x: String, y: String, games: Int, mix: Boolean, deck: String) {
        val l = fighters(); val a = l.first { it.key == x }; val b = l.first { it.key == y }; val d = decks.filter { deck.isBlank() || it.name == deck }.ifEmpty { decks }
        title = "${a.title} — ${b.title}"; goal = games / 2 * 2; val s = Series(book, a, b, games / 2, next(games / 2 / 1000 + 1), d, mix, threads); series = s; if (halt) s.cancel()
        val r = s.run(); count(r.games, r.secs); if (r.games == 0) return
        report = json(r, a.title, b.title); tapes = ArrayList(r.tapes)
    }
    private fun count(n: Int, t: Float) { total += n; secs += t }

    /** [given] — вместо поиска потомка провести через ворота готовую версию. */
    private fun evolve(n: Int, given: Version? = null) { var i = 0; val e = Evolution(book, store, threads = threads, now = now); evo = e; if (halt) e.cancel(); while (!halt && (n <= 0 || i < n)) { i++; title = "Эволюция, круг ${rounds + 1}"
        // Один на все круги: бои прошлых кругов остаются в банке, и сеть учится на всё большем числе положений.
        val was = e.played; val t = now(); val r = next(10_000).let { if (given != null) e.judge(rounds + 1, given, it) else e.round(rounds + 1, it) }; count(e.played - was, (now() - t) / 1000f)
        if (r.why == "Остановлено") return
        rounds++; history.put(JSONObject().put("no", rounds).put("at", now()).put("ok", r.taken).put("why", r.why).put("note", (if (given != null) "Проверка «${given.name}»" else r.kid?.note) ?: "").put("id", if (r.taken) r.kid!!.id else -1).put("score", (if (r.taken) r.kid!!.score else store.best.score).toDouble()).put("error", (if (r.taken) r.kid!!.error else store.best.error).toDouble())
            .put("pick", pair(r.pick)).put("gate", pair(r.gate)).put("check", pair(r.check)).put("faults", JSONObject(r.gate?.faults?.mapValues { it.value } ?: emptyMap<String, Int>())))
        while (history.length() > 200) history.remove(0)
        (r.check ?: r.gate ?: r.pick)?.let { q -> tapes = ArrayList(q.tapes); report = json(q, if (r.taken || given != null) r.kid!!.name else "Потомок", "Главная до круга") }
        keep(); send(init()) } }
    private fun pair(r: Report?): Any = r?.let { JSONArray().put(it.score.toDouble()).put(it.error.toDouble()).put(it.games) } ?: JSONObject.NULL

    // ───────── Повтор ─────────

    private fun show(i: Int) { val t = tapes.getOrNull(i) ?: return; val b = StringBuilder("{\"k\":\"clip\",\"i\":$i,\"f\":["); var n = 0
        val r = Bout(book).replay(t.seed, t.decks[0], t.decks[1], t.result.acts, t.mix) { d -> if (n % 4 == 0 || d.over) { if (n > 0) b.append(','); b.append(frameJson(book, d)) }; n++ }
        send(b.append("],\"same\":${r.hash == t.result.hash},\"acts\":").append(acts(t)).append('}').toString()) }
    private fun acts(t: Tape) = JSONArray(t.result.acts.map { JSONArray().put(it.tick / 10.0).put(it.side).put(it.card).put(it.x.toDouble()).put(it.y.toDouble()) })

    // ───────── Хранение и ответы странице ─────────

    private fun keep() { box.save("state", JSONObject().put("total", total).put("secs", secs).put("rounds", rounds).put("seed", seed).put("threads", threads).put("history", history).put("report", report ?: JSONObject.NULL).toString()); box.save("tapes", JSONArray(tapes.map { json(it) }).toString()) }
    private fun json(t: Tape) = JSONObject().put("seed", t.seed).put("mix", t.mix).put("x", t.x).put("names", JSONArray(t.names.toList())).put("decks", JSONArray(t.decks.map { d -> d.joinToString(" ") { book.cards[it].key } })).put("deckNames", JSONArray(t.deckNames.toList())).put("w", t.result.winner).put("time", t.result.time.toDouble()).put("hash", t.result.hash.toString())
        .put("c", JSONArray(t.result.crowns.toList())).put("acts", acts(t))
    private fun tape(o: JSONObject): Tape { val a = o.getJSONArray("acts"); val r = Result(o.getInt("w"), o.getDouble("time").toFloat(), o.getString("hash").toLong()); for (i in 0..1) r.crowns[i] = o.getJSONArray("c").getInt(i)
        for (i in 0 until a.length()) { val q = a.getJSONArray(i); r.acts += Act(Math.round(q.getDouble(0) * 10).toInt(), q.getInt(1), q.getInt(2), q.getDouble(3).toFloat(), q.getDouble(4).toFloat()) }
        fun two(k: String) = Array(2) { o.getJSONArray(k).getString(it) }
        return Tape(o.getLong("seed"), o.getBoolean("mix"), o.getInt("x"), two("names"), two("decks").map { d -> d.split(' ').map { book.cardIx.getValue(it) }.toIntArray() }.toTypedArray(), two("deckNames"), r) }

    private fun json(r: Report, a: String, b: String) = JSONObject().put("a", a).put("b", b).put("games", r.games).put("win", r.win).put("draw", r.draw).put("loss", r.loss).put("score", r.score.toDouble()).put("error", r.error.toDouble()).put("time", r.time.toDouble()).put("secs", r.secs.toDouble()).put("base", r.base)
        .put("rows", JSONArray().also { o -> fun row(n: String, v: FloatArray) { o.put(JSONArray().put(n).put(v[0].toDouble()).put(v[1].toDouble())) }
            row("Короны за бой", r.crowns); row("Урон по башням", r.damage); row("Осталось здоровья башен, %", FloatArray(2) { r.left[it] * 100 }); row("Потрачено эликсира", r.spent); row("Пролито эликсира", r.leaked); row("Размен: убито на 1 каплю", FloatArray(2) { r.trade(it) }) })
        .put("deck", table(r.byDeck)).put("style", table(r.byStyle)).put("faults", JSONArray(r.faults.entries.sortedByDescending { it.value }.map { JSONArray().put(it.key).put(it.value) }))
    private fun table(m: Map<String, FloatArray>) = JSONArray(m.entries.sortedByDescending { it.value[0] / it.value[1] }.map { JSONArray().put(it.key).put((it.value[0] / it.value[1] * 100).toDouble()).put(it.value[1].toInt()) })

    private fun live(): String { val e = evo; val s = series; return JSONObject().put("k", "live").put("run", working).put("title", title).put("stage", e?.stage ?: "Идут бои").put("done", e?.done ?: s?.done?.get() ?: 0).put("total", e?.total ?: goal).put("secs", (now() - began) / 1000.0)
        .put("speed", if (e != null) e.played / maxOf(1.0, (now() - began) / 1000.0) else (s?.done?.get() ?: 0) / maxOf(1.0, (now() - began) / 1000.0)).toString() }
    private fun init(): String { val o = JSONObject().put("k", "init").put("run", working).put("note", note).put("total", total).put("secs", secs).put("rounds", rounds).put("threads", threads).put("cores", cores).put("champion", store.champion).put("applied", store.applied)
        o.put("versions", JSONArray(store.list().map { it.json(false) })).put("fighters", JSONArray(fighters().map { JSONArray().put(it.key).put(it.title) })).put("decks", JSONArray(decks.map { JSONArray().put(it.name).put(it.style) }))
        o.put("history", history).put("report", report ?: JSONObject.NULL).put("tapes", JSONArray(tapes.map { t -> JSONObject().put("names", JSONArray(t.names.toList())).put("decks", JSONArray(t.deckNames.toList())).put("c", JSONArray(t.result.crowns.toList())).put("w", t.result.winner).put("time", t.result.time.toDouble()).put("seed", t.seed) }))
        o.put("cards", JSONArray(book.cards.map { c -> JSONObject().put("name", c.name).put("icon", c.icon).put("r", (if (c.spell) (if (c.type == "log") c.lineW else c.r) else 0f).toDouble()).put("log", c.type == "log") }))
        o.put("units", JSONArray(book.units.mapIndexed { i, u -> val c = book.cards.firstOrNull { k -> k.squads.any { it.unit == i } || k.unit == i }; JSONObject().put("i", c?.icon ?: when (u.name) { "PrincessTower" -> "🏯"; "KingTower" -> "👑"; "Golemite" -> "🪨"; "LavaPups" -> "🔥"; "Bat" -> "🦇"; else -> "•" }).put("r", u.rad.toDouble()).put("f", u.fly).put("b", u.building).put("c", c?.id ?: -1) }))
        return o.toString() }
}
