package com.mergetacticsai.record

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import com.mergetacticsai.util.Logger
import com.mergetacticsai.vision.ScreenState
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Запись каток. Каждый матч пишется целиком: кадры экрана (JPEG) и хронология — что бот видел, решил и куда нажал.
 * Матч начинается и заканчивается сам, по арене на экране. После матча пишем ещё 25 секунд (до 14 кадров) — итоги и кнопки.
 * Готовый архив сохраняется в «Загрузки/MergeTacticsBot», хранится [KEEP] последних. Уведомления поверх игры в кадр попадают.
 */
object ScreenRecorder {
    const val FOLDER = "MergeTacticsBot"
    const val KEEP = 10
    private const val JPEG_QUALITY = 34
    /** Чем больше записано, тем реже кадры: архив остаётся до ~25 МБ, а конец длинного матча всё равно попадает в запись. */
    private const val STEP_BYTES = 6_000_000L
    private const val HARD_BYTES = 40_000_000L
    /** Арены нет столько времени — матч закончился. */
    private const val GONE_MS = 5000L
    /** Сколько ещё пишем после матча: экраны итогов и кнопок нужны для разбора. Кадр раз в полторы секунды, не больше [TAIL_FRAMES]. */
    private const val TAIL_MS = 25_000L
    private const val TAIL_FRAMES = 14
    private const val PREFS = "mt_record"

    @Volatile var enabled: Boolean = true
        private set
    /** Что ещё положить в архив (имя → текст): журнал, настройки. */
    @Volatile var extra: () -> Map<String, String> = { emptyMap() }

    private class Session(val dir: File, val startedAt: Long) {
        val plan = RecordPlan(800L, 400L)
        @Volatile var frames = 0
        @Volatile var bytes = 0L
        @Volatile var last = "-"
        @Volatile var events = 0
        var lastArena = startedAt
        var skipped = 0
        var tail = 0
        var tailAt = 0L
    }

    private var root: File? = null
    private var app: Context? = null
    @Volatile private var cur: Session? = null
    private val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "mt-recorder").apply { isDaemon = true } }
    private val pending = AtomicInteger(0)
    private var checkedAt = 0L
    private var arena = false
    private var deploy = true

    @Synchronized fun init(ctx: Context) {
        if (root != null) return
        val a = ctx.applicationContext
        app = a
        val r = File(a.filesDir, "record").apply { mkdirs() }
        root = r
        enabled = a.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("enabled", true)
        Logger.sink = { event(it) }
        exec.execute {
            // Приложение закрыли посреди матча — сохраняем то, что успело записаться.
            r.listFiles().orEmpty().forEach { f ->
                if (f.isDirectory && f != cur?.dir) { if (f.list().orEmpty().count { it.endsWith(".jpg") } >= 10) pack(f); f.deleteRecursively() }
                else if (f.isFile) f.delete()
            }
        }
    }

    fun setEnabled(on: Boolean) {
        if (!on) finish()
        enabled = on
        app?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putBoolean("enabled", on)?.apply()
    }

    private fun clock(t: Long, pattern: String): String = SimpleDateFormat(pattern, Locale.US).format(Date(t))

    /** Вызывается циклом бота на каждом кадре. Сжатие и запись — в фоне; если не успеваем, кадр пропускается. */
    fun onFrame(bmp: Bitmap, now: Long = System.currentTimeMillis()) {
        val r = root ?: return
        if (!enabled) return
        if (now - checkedAt > 300) { checkedAt = now; arena = ScreenState.arenaVisible(bmp); deploy = ScreenState.isDeploy(bmp) || ScreenState.rewardOpen(bmp) }
        var s = cur
        if (!arena) {
            if (s == null) return
            val gone = now - s.lastArena
            if (gone > TAIL_MS) finish()
            else if (gone > 1500 && s.tail < TAIL_FRAMES && now - s.tailAt > 1500) { s.tail++; s.tailAt = now; write(s, bmp, now) }
            return
        }
        // Арена вернулась после перерыва — это уже следующая катка.
        if (s != null && now - s.lastArena > GONE_MS) { finish(); s = null }
        if (s == null) {
            s = Session(File(r, clock(now, "yyyyMMdd_HHmmss")).apply { mkdirs() }, now)
            cur = s
            event("Матч начался")
        }
        s.lastArena = now
        if (s.bytes > HARD_BYTES || !s.plan.shouldSave(now, slow = !deploy)) return
        // До 12 МБ пишем всё, дальше каждый 2-й, 3-й, 4-й… кадр.
        val every = (s.bytes / STEP_BYTES).toInt().coerceAtLeast(1)
        if (++s.skipped < every) return
        s.skipped = 0
        write(s, bmp, now)
    }

    private fun write(s: Session, bmp: Bitmap, now: Long) {
        if (pending.get() >= 3) return
        val copy = runCatching { bmp.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() ?: return
        pending.incrementAndGet()
        exec.execute {
            try {
                val name = RecordNames.frame(++s.frames, clock(now, "HH-mm-ss-SSS"))
                val f = File(s.dir, name)
                FileOutputStream(f).use { copy.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
                s.bytes += f.length(); s.last = name
            } catch (_: Throwable) {
            } finally { copy.recycle(); pending.decrementAndGet() }
        }
    }

    /** Событие: строка хронологии и более частые кадры в ближайшие секунды. */
    fun event(text: String, now: Long = System.currentTimeMillis()) { cur?.plan?.onEvent(now); note(text, now) }

    /** Подробность (что видно на экране, координаты жеста): только строка, кадры чаще не становятся. */
    fun note(text: String, now: Long = System.currentTimeMillis()) {
        val s = cur ?: return
        s.events++
        exec.execute {
            runCatching { File(s.dir, "timeline.txt").appendText("[" + clock(now, "HH:mm:ss.SSS") + "] " + s.last + " | " + text.replace('\n', ' ') + "\n") }
        }
    }

    /** Бот нажал «Играть ещё»: следующая арена — уже другая катка, даже если загрузка похожа на поле. */
    fun nextMatch() { finish() }

    /** Закрывает текущую запись и сохраняет архив. */
    fun finish() {
        val s = synchronized(this) { cur.also { cur = null } } ?: return
        exec.execute {
            if (s.frames >= 10) pack(s.dir)
            s.dir.deleteRecursively()
        }
    }

    /** Кадров и событий в текущем матче. */
    fun stats(): Pair<Int, Int> = (cur?.frames ?: 0) to (cur?.events ?: 0)

    private fun shareDir(): File? = app?.let { File(it.cacheDir, "share").apply { mkdirs() } }

    /** Последняя готовая катка; если матч идёт, сохраняется его начало. Вызывать не из главного потока. */
    fun latest(): File? {
        finish()
        return runCatching { exec.submit {}.get(); shareDir()?.listFiles()?.filter { it.name.endsWith(".zip") }?.maxByOrNull { it.lastModified() } }.getOrNull()
    }

    /** Сколько каток кладём в пачку и сколько байт кадров на всё: чат принимает файлы примерно до 30 МБ. */
    const val PACK = 10
    private const val PACK_BYTES = 26_000_000L

    /**
     * Последние [PACK] каток одним архивом в «Загрузках/MergeTacticsBot»: сводка, хронология каждой катки целиком и самые важные кадры.
     * Вызывать не из главного потока. Null — записанных каток нет.
     */
    fun bundle(): File? {
        finish()
        return runCatching { exec.submit(java.util.concurrent.Callable { pack10() }).get() }.onFailure { Logger.log("Не удалось собрать пачку: ${it.message}") }.getOrNull()
    }

    private fun pack10(): File? {
        val cr = app?.contentResolver ?: return null
        val ids = ArrayList<Pair<Long, String>>()
        cr.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME),
            MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ? AND " + MediaStore.MediaColumns.DISPLAY_NAME + " LIKE ?",
            arrayOf("%$FOLDER%", "match_%.zip"), MediaStore.MediaColumns.DATE_ADDED + " DESC",
        )?.use { c -> while (c.moveToNext() && ids.size < PACK) { val id = c.getLong(0); if (MatchSummary.real(timeline(cr, id))) ids += id to c.getString(1) } }
        if (ids.isEmpty()) return null
        ids.reverse()
        val dir = app?.let { File(it.cacheDir, "pack").apply { mkdirs() } } ?: return null
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "pack_${clock(System.currentTimeMillis(), "yyyyMMdd_HHmmss")}.zip")
        val sums = ArrayList<MatchSummary>()
        ZipOutputStream(FileOutputStream(out)).use { z ->
            for ((id, name) in ids) runCatching {
                val uri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id); val short = name.removeSuffix(".zip")
                // Первый проход — тексты и размеры кадров, второй — сами кадры: целиком в память катка не влезет.
                val texts = LinkedHashMap<String, ByteArray>(); val frames = ArrayList<Pair<String, Long>>()
                each(cr, uri) { n, zi ->
                    if (n.endsWith(".txt")) { texts.put(n, zi.readBytes()) }
                    else { var k = 0L; val b = ByteArray(16_384); while (true) { val q = zi.read(b); if (q < 0) break; k += q }; frames.add(n to k) }
                }
                val tl = texts["timeline.txt"]?.toString(Charsets.UTF_8).orEmpty()
                sums += MatchSummary.parse(short, tl, texts["settings.txt"]?.toString(Charsets.UTF_8).orEmpty())
                for ((n, b) in texts) put(z, "$short/$n", b)
                val take = FramePick.choose(frames.map { it.first.substringAfterLast('/') to it.second }, tl, PACK_BYTES / ids.size).toHashSet()
                each(cr, uri) { n, zi -> if (n.substringAfterLast('/') in take) { put(z, "$short/$n", zi.readBytes()) } }
            }.onFailure { Logger.log("Катка $name не прочиталась: ${it.message}") }
            put(z, "summary.txt", MatchSummary.all(sums).toByteArray())
        }
        if (sums.isEmpty()) { out.delete(); return null }
        save(out)
        Logger.log("Пачка готова: Загрузки/$FOLDER/${out.name}, каток ${sums.size}, ${out.length() / 1_000_000} МБ")
        return out
    }

    /** Хронология катки из архива: она лежит в начале, поэтому кадры не читаем. */
    private fun timeline(cr: android.content.ContentResolver, id: Long): String = runCatching {
        java.util.zip.ZipInputStream(cr.openInputStream(ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id))!!.buffered()).use { z ->
            while (true) { val e = z.nextEntry ?: break; if (e.name == "timeline.txt") return@use z.readBytes().toString(Charsets.UTF_8) }; "" }
    }.getOrDefault("")

    private fun each(cr: android.content.ContentResolver, uri: android.net.Uri, f: (String, java.util.zip.ZipInputStream) -> Unit) {
        val i = cr.openInputStream(uri) ?: error("файл не открылся")
        java.util.zip.ZipInputStream(i.buffered()).use { z -> while (true) { val e = z.nextEntry ?: break; if (!e.isDirectory) f(e.name, z) } }
    }

    /** Удаляет текущую запись и все сохранённые архивы. */
    fun clear() {
        val s = synchronized(this) { cur.also { cur = null } }
        exec.execute { s?.dir?.deleteRecursively(); shareDir()?.listFiles()?.forEach { it.delete() }; runCatching { prune(0) } }
    }

    private fun pack(dir: File) {
        try {
            if (!MatchSummary.real(File(dir, "timeline.txt").takeIf { it.exists() }?.readText().orEmpty())) return
            val frames = dir.list().orEmpty().filter { RecordNames.indexOf(it) != null }.sortedBy { RecordNames.indexOf(it) }
            val out = shareDir() ?: return
            out.listFiles()?.forEach { it.delete() }
            val zip = File(out, "match_${dir.name}.zip")
            ZipOutputStream(FileOutputStream(zip)).use { z ->
                val info = "Катка Merge Tactics AI, начало ${dir.name}\nТелефон: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n" +
                    "Кадров: ${frames.size}. В timeline.txt у каждой строки указан последний сохранённый кадр.\n"
                put(z, "info.txt", info.toByteArray())
                File(dir, "timeline.txt").takeIf { it.exists() }?.let { put(z, "timeline.txt", it.readBytes()) }
                runCatching { extra() }.getOrDefault(emptyMap()).forEach { (n, t) -> put(z, n, t.toByteArray()) }
                for (n in frames) put(z, "frames/$n", File(dir, n).readBytes())
            }
            save(zip)
            Logger.log("Катка записана: Загрузки/$FOLDER/${zip.name} (${zip.length() / 1_000_000} МБ)")
            runCatching { prune(KEEP) }
        } catch (e: Throwable) { Logger.log("Не удалось сохранить запись катки: ${e.message}") }
    }

    private fun save(zip: File) {
        val cr = app!!.contentResolver
        val v = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, zip.name)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/$FOLDER")
        }
        val uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: error("нет доступа к Загрузкам")
        (cr.openOutputStream(uri) ?: error("файл не открылся")).use { o -> FileInputStream(zip).use { it.copyTo(o) } }
    }

    /** Оставляет [keep] последних архивов в Загрузках (приложение видит и удаляет только свои файлы). */
    private fun prune(keep: Int) {
        val cr = app?.contentResolver ?: return
        val old = ArrayList<Long>()
        cr.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.MediaColumns._ID),
            MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ? AND " + MediaStore.MediaColumns.DISPLAY_NAME + " LIKE ?",
            arrayOf("%$FOLDER%", "match_%"), MediaStore.MediaColumns.DATE_ADDED + " DESC",
        )?.use { c -> while (c.moveToNext()) old += c.getLong(0) }
        old.drop(keep).forEach { cr.delete(ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, it), null, null) }
    }

    private fun put(z: ZipOutputStream, name: String, bytes: ByteArray) {
        val e = ZipEntry(name)
        if (name.endsWith(".jpg")) {
            e.method = ZipEntry.STORED; e.size = bytes.size.toLong(); e.compressedSize = e.size; e.crc = CRC32().apply { update(bytes) }.value
        }
        z.putNextEntry(e); z.write(bytes); z.closeEntry()
    }
}
