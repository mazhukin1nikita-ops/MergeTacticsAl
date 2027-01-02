package com.mergetacticsai.live

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import com.mergetacticsai.record.ScreenRecorder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Запись обычного боя: кадр в секунду и журнал. По ней видно, где бот не разглядел или сходил зря. Готовый архив — в «Загрузки/MergeTacticsBot». */
class BattleRecord(private val app: Context, private val head: String) {
    companion object { const val MAX = 22_000_000L; private fun clock(p: String) = SimpleDateFormat(p, Locale.US).format(Date())
        fun file(app: Context) = File(File(app.cacheDir, "share").apply { mkdirs() }, "battle_last.zip")
        /** Журналы прошлых боёв без картинок: лежат в каждом новом архиве, чтобы по одному файлу было видно всю серию. */
        const val PAST = 15; fun past(app: Context) = File(app.filesDir, "battles").apply { mkdirs() } }
    private val out = file(app); private var zip: ZipOutputStream? = runCatching { ZipOutputStream(FileOutputStream(out)) }.getOrNull()
    private val name = "battle_${clock("yyyyMMdd_HHmmss")}.zip"; private val text = StringBuilder("$head\nТелефон: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n${heat()}\n"); private var n = 0; private var bytes = 0L; @Volatile private var next = 0L

    /** Нагрев, заряд и экономия: когда телефон горячий или бережёт батарею, зрение бота медленнее, и карты ложатся позже. */
    private fun heat(): String = runCatching { val b = app.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED)); fun x(k: String) = b?.getIntExtra(k, -1) ?: -1
        val p = app.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager; val t = if (Build.VERSION.SDK_INT >= 29) p.currentThermalStatus else -1
        "Батарея ${x("level")}%, ${x("temperature") / 10f}°C, зарядка ${if (x("plugged") > 0) "идёт" else "нет"}, экономия ${if (p.isPowerSaveMode) "включена" else "нет"}, перегрев $t из 6" }.getOrDefault("Батарея: не прочитал")
    @Synchronized fun line(s: String) { text.append('[').append(clock("HH:mm:ss.SSS")).append("] ").append("f$n | ").append(s).append('\n') }
    /** [soon] — кадр после хода, пишем сразу. */
    fun frame(b: Bitmap, json: String?, soon: Boolean) { val now = System.currentTimeMillis(); if (!wants(now, soon)) return; next = now + 1000
        runCatching { val o = ByteArrayOutputStream(60_000); b.compress(Bitmap.CompressFormat.JPEG, 55, o); put(o.toByteArray(), json) } }
    /** Пора ли записывать кадр. */
    fun wants(now: Long, soon: Boolean) = zip != null && (soon || now >= next) && bytes <= MAX
    /** Сжатие идёт без замка: журнал и бой его не ждут. */
    @Synchronized private fun put(a: ByteArray, json: String?) { val z = zip ?: return
        z.putNextEntry(ZipEntry("f_%04d.jpg".format(Locale.US, ++n))); z.write(a); z.closeEntry(); bytes += a.size; if (json != null) line("ВИЖУ $json") }
    /** Снимок карты соперника, 72 × 72. */
    @Synchronized fun face(rgb: ByteArray) { if (faces.size < 80) faces += rgb }
    private val faces = ArrayList<ByteArray>()
    /** Все снимки одним листом, по десять в ряд, в том же порядке, что строки «соперник:» в журнале. */
    private fun sheet(): ByteArray? { if (faces.isEmpty()) return null; val s = Zoom.S; val w = s * 10; val h = s * ((faces.size + 9) / 10); val p = IntArray(w * h)
        for ((i, f) in faces.withIndex()) for (y in 0 until s) for (x in 0 until s) { val o = (y * s + x) * 3; p[(i / 10 * s + y) * w + i % 10 * s + x] = (255 shl 24) or ((f[o].toInt() and 255) shl 16) or ((f[o + 1].toInt() and 255) shl 8) or (f[o + 2].toInt() and 255) }
        val b = Bitmap.createBitmap(p, w, h, Bitmap.Config.ARGB_8888); val o = ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, 82, o); b.recycle(); return o.toByteArray() }
    /** Журнал без строк «ВИЖУ»: в них положение войск каждую секунду, без картинок оно не нужно. */
    private fun brief() = text.lineSequence().filter { "| ВИЖУ {" !in it }.joinToString("\n")
    /** Закрывает архив. Короткие обрывки не сохраняем. */
    @Synchronized fun close(): Boolean { val z = zip ?: return false; zip = null
        line("В конце боя: ${heat()}")
        return runCatching { z.putNextEntry(ZipEntry("battle.txt")); z.write(text.toString().toByteArray()); z.closeEntry()
            val pics = sheet(); if (pics != null) { z.putNextEntry(ZipEntry("faces.jpg")); z.write(pics); z.closeEntry() }
            // На бой приходится два файла: журнал и лист снимков.
            val old = past(app).listFiles().orEmpty().sortedByDescending { it.name }; for (f in old.take(PAST * 2)) { z.putNextEntry(ZipEntry("past/" + f.name)); z.write(f.readBytes()); z.closeEntry() }; for (f in old.drop(PAST * 2)) f.delete()
            if (n >= 5) File(past(app), name.replace(".zip", ".txt")).writeText(brief()); if (n >= 5 && pics != null) File(past(app), name.replace(".zip", ".jpg")).writeBytes(pics); z.close(); if (n < 5) { out.delete(); return false }
            val v = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, name); put(MediaStore.MediaColumns.MIME_TYPE, "application/zip"); put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/" + ScreenRecorder.FOLDER) }
            val u = app.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: return false; app.contentResolver.openOutputStream(u)?.use { o -> FileInputStream(out).use { it.copyTo(o) } }; true }.getOrDefault(false) }
}
