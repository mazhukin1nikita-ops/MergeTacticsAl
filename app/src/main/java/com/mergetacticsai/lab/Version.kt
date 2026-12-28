package com.mergetacticsai.lab

import com.mergetacticsai.duel.Ai
import com.mergetacticsai.duel.Net
import com.mergetacticsai.duel.Weights
import org.json.JSONArray
import org.json.JSONObject

/** Версия ИИ, которую можно сохранить, сравнить, передать и вернуть. [net] — текст сети оценки, как в assets/duel/net.txt; null — оценка без сети. */
class Version(val id: Int, val name: String, val parent: Int, val made: Long, val weights: FloatArray, val net: String?, val horizon: Float = 5.5f, val replies: Int = 0, val every: Float = .6f, val note: String = "") {
    /** Сколько побед из 100 взяла у заводской версии и погрешность; −1 — не мерили. */
    @JvmField var score = -1f; @JvmField var error = 0f; @JvmField var bouts = 0
    fun level() = Ai.Level(horizon, replies, 4, .3f, every)
    fun brain(): Net? = net?.let { Net(it) }

    fun json(full: Boolean = true) = JSONObject().put("format", FORMAT).put("v", 1).put("id", id).put("name", name).put("parent", parent).put("made", made).put("horizon", horizon.toDouble()).put("replies", replies).put("every", every.toDouble()).put("note", note)
        .put("score", score.toDouble()).put("error", error.toDouble()).put("bouts", bouts).put("weights", JSONArray().also { a -> weights.forEach { a.put(it.toDouble()) } }).also { if (full) { it.put("net", net ?: ""); it.put("sum", sum(weights, net)) } }

    companion object {
        const val FORMAT = "mergetactics-lab-model"
        private fun sum(w: FloatArray, n: String?): String { var h = 7L; for (x in w) h = h * 1000003 + Math.round(x * 1e4f); for (c in n.orEmpty()) h = h * 31 + c.code; return java.lang.Long.toHexString(h) }
        /** Разбирает версию и проверяет, подходит ли она этому приложению; иначе объясняет, что не так. */
        fun parse(text: String): Version {
            val o = runCatching { JSONObject(text.trim()) }.getOrElse { throw IllegalArgumentException("Это не файл модели лаборатории") }
            require(o.optString("format") == FORMAT) { "Это не файл модели лаборатории" }; require(o.optInt("v") == 1) { "Файл от более новой версии приложения" }
            val a = o.getJSONArray("weights"); require(a.length() == Weights.DEFAULT.size) { "Весов ${a.length()}, а нужно ${Weights.DEFAULT.size}" }
            val w = FloatArray(a.length()) { a.getDouble(it).toFloat() }; require(w.all { it.isFinite() && it in -100f..100f }) { "Веса испорчены" }
            val n = o.optString("net").ifBlank { null }; if (n != null) runCatching { Net(n) }.getOrElse { throw IllegalArgumentException("Сеть не подходит: ${it.message}") }
            require(o.optString("sum") == sum(w, n)) { "Файл повреждён: не совпала контрольная сумма" }
            return Version(o.getInt("id"), o.getString("name").take(60), o.optInt("parent"), o.optLong("made"), w, n, o.optDouble("horizon", 5.5).toFloat().coerceIn(2f, 10f), o.optInt("replies").coerceIn(0, 16), o.optDouble("every", .6).toFloat().coerceIn(.2f, 3f), o.optString("note").take(200)).also { it.score = o.optDouble("score", -1.0).toFloat(); it.error = o.optDouble("error", 0.0).toFloat(); it.bouts = o.optInt("bouts") }
        }
    }
}

/** Где лежат файлы лаборатории: на телефоне — папка приложения. */
interface Box { fun load(name: String): String?; fun save(name: String, text: String); fun drop(name: String) }

/**
 * Хранилище версий. Заводская (номер 0) неизменна. Главная меняется только через [promote], прежние остаются, и к любой можно вернуться.
 */
class Versions(private val box: Box, factoryNet: String?) {
    val factory = Version(0, "Заводская", -1, 0, Weights.DEFAULT.clone(), factoryNet, note = "Та, с которой пришло приложение")
    private val all = LinkedHashMap<Int, Version>(); var champion = 0; private set; /** Версия, которую игрок поставил ИИ приложения. */ var applied = 0; private set
    /** Кто был главным до этого: по этой цепочке идёт откат. */ private val past = ArrayList<Int>()
    init { all[0] = factory.also { it.score = 50f }; box.load("index")?.let { t -> runCatching { val o = JSONObject(t); val l = o.getJSONArray("ids"); for (i in 0 until l.length()) { val k = l.getInt(i); if (k != 0) box.load("v$k")?.let { x -> runCatching { all[k] = Version.parse(x) } } }
        champion = o.optInt("champion").takeIf { it in all } ?: 0; applied = o.optInt("applied").takeIf { it in all } ?: 0; o.optJSONArray("past")?.let { p -> for (i in 0 until p.length()) if (p.getInt(i) in all) past += p.getInt(i) } } } }
    fun list(): List<Version> = all.values.sortedByDescending { it.id }
    fun get(id: Int) = all[id]; val best get() = all.getValue(champion); fun free() = (all.keys.maxOrNull() ?: 0) + 1
    private fun index() = box.save("index", JSONObject().put("champion", champion).put("applied", applied).put("ids", JSONArray(all.keys.toList())).put("past", JSONArray(past)).toString())
    fun add(v: Version): Version { require(v.id !in all) { "Номер занят" }; all[v.id] = v; box.save("v${v.id}", v.json().toString()); trim(); index(); return v }
    fun update(v: Version) { if (v.id != 0) box.save("v${v.id}", v.json().toString()) }
    fun promote(id: Int) { require(id in all); if (id == champion) return; past += champion; champion = id; index() }
    /** Возвращает прежнюю главную версию; нечего возвращать — false. */
    fun rollback(): Boolean { val p = past.removeLastOrNull() ?: return false; if (applied == champion) applied = p; champion = p; index(); return true }
    fun apply(id: Int) { require(id in all); applied = id; index() }
    fun import(text: String): Version { val v = Version.parse(text); return add(Version(free(), v.name + " (загружена)", 0, v.made, v.weights, v.net, v.horizon, v.replies, v.every, v.note).also { it.score = v.score; it.error = v.error; it.bouts = v.bouts }) }
    /** Храним последние сорок; главную, применённую и цепочку отката не трогаем. */
    private fun trim() { val keep = past.takeLast(20).toSet() + champion + applied + 0; while (all.size > 40) { val k = all.keys.firstOrNull { it !in keep && it != all.keys.last() } ?: return; all.remove(k); box.drop("v$k") } }
}
