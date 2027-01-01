package com.mergetacticsai.live

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import com.mergetacticsai.accessibility.GestureController
import com.mergetacticsai.automation.Timing
import com.mergetacticsai.capture.ScreenCaptureService
import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.Host
import com.mergetacticsai.duel.Smash
import com.mergetacticsai.util.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream

/** Крутит [LiveCore] на телефоне: берёт кадры захвата экрана, нажимает через специальные возможности, пишет бой в архив. */
class LiveLoop(context: Context, private val screen: () -> Pair<Int, Int>, private val canPlay: () -> Boolean) {
    private val app = context.applicationContext; private val prefs = app.getSharedPreferences("live", Context.MODE_PRIVATE)
    private var job: Job? = null
    @Volatile private var core: LiveCore? = null
    @Volatile var state = "off"; private set
    private val lines = ArrayDeque<String>()
    val running get() = job?.isActive == true

    fun log(s: String) { synchronized(lines) { lines.addLast(java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date()) + "  " + s); while (lines.size > 40) lines.removeFirst() }; Logger.log(s) }
    fun tail(): List<String> = synchronized(lines) { lines.toList() }

    private fun text(n: String) = app.assets.open(n).bufferedReader().use { it.readText() }
    private fun geo(): Geo? = prefs.getString("geo40", "")?.split(' ')?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == 9 }?.let { Geo(it[0].toInt(), it[1].toInt(), it[2], it[3], it[4], it[5], it[6], it[7], it[8]) }
    private fun keep(g: Geo) { prefs.edit().putString("geo40", listOf(g.w, g.h, g.tw, g.th, g.ax, g.ay, g.hud, g.clock, g.nx).joinToString(" ")).apply() }
    fun forgetScreen() { prefs.edit().putString("geo40", "").apply(); log("Подгонка экрана сброшена: в следующем бою подгоню заново") }

    /** Как запускать зрение на этом телефоне: меряем один раз после установки новой версии. */
    private fun setup(open: (String) -> ByteArray): String { val ver = "40"; val p = prefs.getString("speed", "")?.split('|').orEmpty(); if (p.size == 2 && p[0] == ver) return p[1]
        val hung = prefs.getString("speedTry", "").orEmpty(); val skip = (prefs.getString("speedSkip", "").orEmpty().split(' ') + hung).filter { it.isNotEmpty() }.toSet(); prefs.edit().putString("speedSkip", skip.joinToString(" ")).commit()
        log("Меряю, как быстрее считать на этом телефоне: несколько секунд"); val save = { k: String? -> prefs.edit().putString("speedTry", k ?: "").commit(); Unit }; val b = OrtNets.tune(open("find.onnx"), Runtime.getRuntime().availableProcessors(), skip, save, { log(it) })
        runCatching { log("Для сравнения, прежняя сеть зрения: ${OrtNets.clock(open("units.onnx"), b)} мс") }
        prefs.edit().putString("speed", "$ver|$b").apply(); return b }

    fun start(scope: CoroutineScope, own: List<String>?, foe: List<String>?, level: String) {
        val old = job; stop(); state = "load"
        job = scope.launch(Dispatchers.Default) {
            // Прошлый запуск ещё закрывает свои сети: дождёмся, иначе он закроет и новые, и бот будет стоять.
            old?.join(); state = "load"
            var nets: OrtNets? = null; var big: OrtSmash? = null; var rec: BattleRecord? = null
            try {
                val book = CardBook(text("duel/cards.txt") + "\n" + text("live/cards_extra.txt")); val v = text("live/cards_vec.txt").lineSequence().filter { it.isNotBlank() }.map { it.split(' ') }.toList()
                val open = { n: String -> app.assets.open("live/$n").use { it.readBytes() } }; nets = OrtNets(open, setup(open))
                val master = if (level == LiveHost.HOG) Master(text("live/master_hog.txt")) else null; val names = text("live/" + (master?.names ?: "smash_names.txt"))
                if (level == LiveHost.SMASH) { log("Загружаю GolemSmash"); big = OrtSmash(app.assets.open("live/smash.onnx").use { it.readBytes() }) }
                if (master != null) { log("Загружаю модель, которая подсказывает «Мастеру» ходы"); big = OrtSmash(app.assets.open("live/" + master.model).use { it.readBytes() }) }
                val mind = big; val rival = Host.RIVALS.firstOrNull { it.key == level } ?: if (level == LiveHost.HOG) Host.RIVALS.last() else Host.RIVALS[3]
                val c = LiveCore(book, runCatching { text("duel/net.txt") }.getOrNull(), nets, v.map { it[0] }, v.map { q -> FloatArray(q.size - 1) { q[it + 1].toFloat() } }.toTypedArray(), foe, rival, geo(), { keep(it) }, { log(it); rec?.line(it) }, mind?.let { m -> { seed: Long -> Smash(book, m, names, seed) } }, own, runCatching { Decks(text("live/decks.txt"), book) }.getOrNull(), master, text("live/badge.txt"), text("live/coach.txt"), runCatching { text("live/drop.txt").split(' ', '\n').filter { it.isNotBlank() } }.getOrDefault(emptyList())); faces(c.minis, false); c.art = { pics(it) }; c.face = { rec?.face(it) }; c.friends = friends(); c.places = runCatching { Places(app.assets.open("live/places.bin").use { it.readBytes() }, book) }.getOrNull(); c.lessons = runCatching { Decks(text("live/coach_decks.txt"), book).also { it.pull = 1.2f; it.hold = 3.5f; it.price = 2.5f } }.getOrNull(); c.classes = runCatching { Classes(text("live/classes.txt")) }.getOrNull()
                c.learned = { d -> prefs.edit().putString("own", d.joinToString(" ")).apply(); log("Запомнил колоду бота на следующие бои") }
                core = c; state = "wait"; log("Бот готов, уровень «${LiveHost.title(level)}». Начни бой: играть начну сам, как увижу поле")
                var up = false; var soon = 0L; var quiet = 0; val base = System.nanoTime()
                // Пауза между касаниями живёт между боями: один раз подобрали — дальше не ищем.
                val pace = Pace(prefs.getLong("gap", Pace.SHORT)); c.tapped = { ok -> if (ok) { pace.landed(); if (pace.row == Pace.PROOF) log("Игра приняла ${pace.row} ходов подряд с паузой ${pace.gap} мс") } else { pace.missed(); prefs.edit().putLong("gap", pace.gap).apply(); log("Игра не заметила касание: пауза между касаниями теперь ${pace.gap} мс") } }
                /** Берёт свежий кадр: картинку и пиксели. */
                fun grab(): Triple<Bitmap, Frame, Float>? { val t = System.nanoTime(); val bmp = ScreenCaptureService.captureFrame() ?: return null; val px = IntArray(bmp.width * bmp.height); bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height); c.grab = (System.nanoTime() - t) / 1e9f; return Triple(bmp, Frame(bmp.width, bmp.height, px), (t - base) / 1e9f) }
                var next: Triple<Bitmap, Frame, Float>? = null; var press: Job? = null; var write: Job? = null
                while (isActive) {
                    if (!canPlay()) { rec?.line("Пропал захват экрана или специальные возможности"); log("Пропал захват экрана или специальные возможности. Включи их и нажми «Запустить» ещё раз"); break }
                    val shot = next ?: grab(); next = null; if (shot == null) { delay(15); if (++quiet == 650) log("Экран не меняется уже 10 секунд"); continue }
                    quiet = 0; val (bmp, frame, at) = shot; val t0 = System.nanoTime()
                    // От кадра до карты: пока не измерили — 1,2 с, дальше то, что показывает сама игра.
                    val was = c.playing; val m = c.frame(frame, at, if (c.real > 0f) c.real else 1.55f)
                    if (c.playing && !was) { state = "play"; rec = BattleRecord(app, "Обычный бой, версия записи 2\nПриложение: ${runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: "?"}\nКолоду бот читает сам, она в строках ВИЖУ\nКолода бота: ${own?.joinToString(" ") ?: "не указана"}\nКолода соперника: ${foe?.joinToString(" ") ?: "не указана"}\nУровень: ${LiveHost.title(level)}\nКадр: ${bmp.width}x${bmp.height}\nЗапуск зрения: ${prefs.getString("speed", "")}, ядер ${Runtime.getRuntime().availableProcessors()}\nСжатые сети: ${nets?.notes?.joinToString("; ")}") }
                    val b = if (prefs.getString("panel", "") == "0") null else c.board(); if (b != null) { PanelView.show(b); up = true } else if (up) { PanelView.hide(); up = false }
                    // Нажимаем в стороне: бот в это время уже смотрит следующий кадр.
                    if (m != null) { press?.join(); press = launch { val t = System.nanoTime(); act(m, pace.gap); c.pressed((System.nanoTime() - t) / 1e9f) }; soon = System.currentTimeMillis() + 900 }
                    c.button?.let { p -> c.button = null; press?.join(); press = launch { val (w, h) = screen(); GestureController.tap(p[0] * w, p[1] * h); delay(Timing.TAP_MS) } }
                    if (c.playing) { next = grab(); next?.let { c.ahead(it.second) } }
                    val now = System.currentTimeMillis(); val s = soon in 1..now; if (s) soon = 0L
                    val book0 = rec; val json = c.last?.json; if (book0 != null && (c.playing || was) && book0.wants(now, s)) { write?.join(); write = launch { book0.frame(bmp, json, s); bmp.recycle() } } else bmp.recycle()
                    if (was && !c.playing) { faces(c.minis, true); state = "wait"; write?.join(); if (rec?.close() == true) log("Запись боя: Загрузки/MergeTacticsBot"); rec = null }
                    if (!c.playing) { val spent = (System.nanoTime() - t0) / 1_000_000; delay(maxOf(15L, 160L - spent)) }
                }
            } catch (e: CancellationException) { rec?.line("Бота остановили, бой не доигран"); throw e
            } catch (e: Throwable) { log("Ошибка: ${e.javaClass.simpleName}: ${e.message}"); rec?.line("Ошибка: ${e.javaClass.simpleName}: ${e.message}")
            } finally { PanelView.hide(); rec?.close(); core?.last?.let { kept = it }; core?.close(); core = null; runCatching { nets?.close() }; runCatching { big?.close() }; state = "off" }
        }
    }
    /** Картинки карт, которые игрок загрузил файлом: лежат только на телефоне. */ private val art = HashMap<String, Pic?>(); val artDir get() = java.io.File(app.filesDir, "cards").apply { mkdirs() }
    val arts get() = artDir.list()?.size ?: 0
    @Synchronized private fun pics(k: String): Pic? = art.getOrPut(k) { runCatching { val b = android.graphics.BitmapFactory.decodeFile(java.io.File(artDir, "$k.jpg").path) ?: return@runCatching null; val p = IntArray(b.width * b.height); b.getPixels(p, 0, b.width, 0, 0, b.width, b.height); val o = ByteArray(p.size * 3); for (i in p.indices) { o[i * 3] = (p[i] shr 16).toByte(); o[i * 3 + 1] = (p[i] shr 8).toByte(); o[i * 3 + 2] = p[i].toByte() }; Pic(b.width, b.height, o).also { _ -> b.recycle() } }.getOrNull() }
    /** Раскладывает архив «имя карты.jpg». Чужие имена и слишком большие файлы пропускаем. */
    fun addArt(zip: java.io.InputStream): Int { var n = 0; java.util.zip.ZipInputStream(zip).use { z -> while (true) { val e = z.nextEntry ?: break; val name = e.name.substringAfterLast('/'); if (e.isDirectory || n >= 300 || !NAME.matches(name)) continue
        val b = ByteArrayOutputStream(); val part = ByteArray(8192); while (b.size() <= 400_000) { val r = z.read(part); if (r < 0) break; b.write(part, 0, r) }; if (b.size() in 200..400_000) { java.io.File(artDir, name).writeBytes(b.toByteArray()); n++ } } }; synchronized(this) { art.clear() }; return n }
    private val NAME = Regex("[a-z_]{2,30}\\.jpg")
    /** Соперники, которые знают про бота и согласны на полоску: буквы имени, по файлу на человека. */
    private val pals get() = java.io.File(app.filesDir, "friends").apply { mkdirs() }
    private fun friends() = pals.listFiles().orEmpty().map { f -> val b = java.nio.ByteBuffer.wrap(f.readBytes()); FloatArray(b.remaining() / 4) { b.getFloat() } }
    val friendCount get() = pals.list()?.size ?: 0
    /** Последний живой соперник остаётся и после того, как бот остановлен. */ private var last: LiveCore.Stranger? = null
    private fun who(): LiveCore.Stranger? { core?.let { last = it.stranger ?: if (it.coach) null else last }; return last }
    fun foe(): String { val s = who()?.shot ?: return ""; val b = Bitmap.createBitmap(IntArray(s.w * s.h) { val o = it * 3; (255 shl 24) or ((s.rgb[o].toInt() and 255) shl 16) or ((s.rgb[o + 1].toInt() and 255) shl 8) or (s.rgb[o + 2].toInt() and 255) }, s.w, s.h, Bitmap.Config.ARGB_8888); val o = ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, 85, o); b.recycle(); return Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP) }
    fun trust(on: Boolean) { if (!on) { pals.listFiles().orEmpty().forEach { it.delete() }; core?.friends = emptyList(); log("Забыл всех отмеченных соперников"); return }
        val s = who() ?: return; val b = java.nio.ByteBuffer.allocate(s.name.size * 4); for (z in s.name) b.putFloat(z); java.io.File(pals, "${System.currentTimeMillis()}").writeBytes(b.array()); core?.trust(s); last = null; log("Отметил соперника: он знает про бота и согласен на полоску") }
    /** Мини-карты: снимки войск соперника с прошлых боёв. Лежат только на телефоне. */
    private fun faces(m: HashMap<String, ByteArray>, save: Boolean) { runCatching { val d = java.io.File(app.filesDir, "mini").apply { mkdirs() }; val n = Zoom.S * Zoom.S * 3
        if (save) for ((k, b) in m) java.io.File(d, k).writeBytes(b) else for (f in d.listFiles().orEmpty()) if (f.length() == n.toLong()) m[f.name] = f.readBytes() } }
    fun stop() { if (job?.isActive == true) log("Бот остановлен"); job?.cancel(); job = null }

    private suspend fun act(m: Move, gap: Long) { val (w, h) = screen()
        if (m.drag) { GestureController.drag(m.cx * w, m.cy * h, m.x * w, m.y * h, 180L); delay(200) }
        else { GestureController.twice(m.cx * w, m.cy * h, m.x * w, m.y * h, gap); delay(Timing.TAP_MS * 2 + gap) } }

    /** Что бот видел последним: картинка поля (JPEG в base64) и данные. */
    private var shown: Shot? = null; private var pic = ""; @Volatile private var kept: Shot? = null
    @Synchronized fun sight(): Pair<String, String>? { val s = core?.last ?: kept ?: return null
        if (s !== shown) { shown = s; val w = Geo.VW; val h = Geo.VH; val p = IntArray(w * h) { val o = it * 3; (255 shl 24) or ((s.view[o].toInt() and 255) shl 16) or ((s.view[o + 1].toInt() and 255) shl 8) or (s.view[o + 2].toInt() and 255) }
            val b = Bitmap.createBitmap(p, w, h, Bitmap.Config.ARGB_8888); val o = ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, 80, o); b.recycle(); pic = Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP) }
        return pic to s.json }
    fun score(): IntArray = core?.score ?: IntArray(3)
}
