package com.mergetacticsai.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.provider.MediaStore
import com.mergetacticsai.util.Logger
import com.mergetacticsai.vision.PixelOps
import com.mergetacticsai.vision.ScreenRegions
import com.mergetacticsai.vision.ScreenState

/**
 * Собирает картинки для обучения нейросети: карточки магазина и занятые слоты скамейки.
 * Сохраняет в галерею: Pictures/MergeTacticsDataset/{shop,bench}. Почти одинаковые кадры пропускает.
 */
class DatasetCollector(context: Context) {
    private val app = context.applicationContext
    private val seen = HashMap<String, MutableList<Long>>()
    private var lastAt = 0L
    private var saved = 0

    fun onFrame(bmp: Bitmap) {
        val now = System.currentTimeMillis()
        if (now - lastAt < INTERVAL_MS || saved >= LIMIT) return
        lastAt = now
        runCatching {
            for (i in 0 until 3) keep("shop", PixelOps.cardCrop(bmp, i))
            val busy = ScreenState.benchOccupied(bmp)
            for (i in 0 until 5) if (busy[i]) keep("bench", benchCrop(bmp, i))
        }.onFailure { Logger.log("Сбор картинок: ${it.message}") }
    }

    private fun benchCrop(bmp: Bitmap, slot: Int): Bitmap {
        val x = ((ScreenRegions.benchX[slot] - 0.065f) * bmp.width).toInt().coerceIn(0, bmp.width - 2)
        val y = (0.755f * bmp.height).toInt()
        val w = (0.13f * bmp.width).toInt().coerceIn(2, bmp.width - x)
        val h = (0.08f * bmp.height).toInt()
        return Bitmap.createBitmap(bmp, x, y, w, h)
    }

    private fun keep(kind: String, crop: Bitmap) {
        try {
            val hash = dHash(crop)
            val list = seen.getOrPut(kind) { mutableListOf() }
            if (list.any { java.lang.Long.bitCount(it xor hash) <= SAME }) return
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "${kind}_${System.currentTimeMillis()}_$saved.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/MergeTacticsDataset/$kind")
            }
            val uri = app.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return
            app.contentResolver.openOutputStream(uri)?.use { crop.compress(Bitmap.CompressFormat.PNG, 100, it) }
            list += hash
            saved++
            if (saved % 50 == 0) Logger.log("Сбор картинок: сохранено $saved")
        } finally {
            crop.recycle()
        }
    }

    private fun dHash(src: Bitmap): Long {
        val small = Bitmap.createScaledBitmap(src, 9, 8, true)
        val px = IntArray(72)
        small.getPixels(px, 0, 9, 0, 0, 9, 8)
        if (small !== src) small.recycle()
        var hash = 0L
        var bit = 0
        for (row in 0 until 8) for (col in 0 until 8) {
            if (lum(px[row * 9 + col + 1]) > lum(px[row * 9 + col])) hash = hash or (1L shl bit)
            bit++
        }
        return hash
    }

    private fun lum(c: Int) = ((c shr 16) and 255) * 299 + ((c shr 8) and 255) * 587 + (c and 255) * 114

    private companion object {
        const val INTERVAL_MS = 1500L
        const val SAME = 4
        /** Предел за один запуск приложения, чтобы не забить память. */
        const val LIMIT = 3000
    }
}
