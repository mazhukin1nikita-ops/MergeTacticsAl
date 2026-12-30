package com.mergetacticsai.live

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.mergetacticsai.accessibility.GameAccessibilityService

/** Окно полоски. Касаний не ловит: игра под ним работает как обычно. Отдельного разрешения не просит, рисует через уже включённые специальные возможности. */
object PanelView {
    private val main = Handler(Looper.getMainLooper()); private var view: Face? = null; private var host: WindowManager? = null
    fun show(b: Board) { main.post { runCatching { val s = GameAccessibilityService.instance ?: return@runCatching drop(); val v = view ?: add(s) ?: return@runCatching; v.board = b; v.invalidate() } } }
    fun hide() { main.post { drop() } }
    private fun drop() { val v = view ?: return; view = null; runCatching { host?.removeView(v) }; host = null }
    private fun add(s: Context): Face? { val w = s.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return null; val v = Face(s); val wide = s.resources.displayMetrics.widthPixels
        val l = WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, (Panel.HIGH * wide / 1080f).toInt(), WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT)
        l.gravity = Gravity.TOP or Gravity.START; if (Build.VERSION.SDK_INT >= 30) l.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS else if (Build.VERSION.SDK_INT >= 28) l.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        w.addView(v, l); view = v; host = w; return v }

    private class Face(c: Context) : View(c), Pen {
        var board: Board? = null; private var on: Canvas? = null; private val fill = Paint(Paint.ANTI_ALIAS_FLAG); private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
        private val art = Paint(Paint.FILTER_BITMAP_FLAG); private val pale = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(.1f) }); private val shots = HashMap<ByteArray, Bitmap>()
        override fun onDraw(canvas: Canvas) { val b = board ?: return; val k = width / 1080f; canvas.save(); canvas.scale(k, k); on = canvas; Panel.draw(this, b); on = null; canvas.restore() }
        override fun box(x: Float, y: Float, w: Float, h: Float, color: Int, round: Float) { fill.color = color; on?.drawRoundRect(RectF(x, y, x + w, y + h), round, round, fill) }
        override fun drop(x: Float, y: Float, w: Float, h: Float, color: Int) { val p = Path(); p.moveTo(x + w * .62f, y); p.cubicTo(x + w * .72f, y + h * .28f, x + w, y + h * .4f, x + w, y + h * .64f); p.cubicTo(x + w, y + h * .88f, x + w * .78f, y + h, x + w * .5f, y + h); p.cubicTo(x + w * .22f, y + h, x, y + h * .88f, x, y + h * .62f); p.cubicTo(x, y + h * .32f, x + w * .4f, y + h * .25f, x + w * .62f, y); p.close(); fill.color = color; on?.drawPath(p, fill) }
        override fun text(s: String, x: Float, y: Float, size: Float, color: Int, edge: Int) { pen.textSize = size; if (edge != 0) { pen.style = Paint.Style.STROKE; pen.strokeWidth = size * .16f; pen.color = edge; on?.drawText(s, x, y, pen) }; pen.style = Paint.Style.FILL; pen.color = color; on?.drawText(s, x, y, pen) }
        override fun pic(p: Pic, x: Float, y: Float, w: Float, h: Float, dim: Boolean) { val b = shots.getOrPut(p.rgb) { if (shots.size > 60) shots.clear(); val c = p.rgb; Bitmap.createBitmap(IntArray(p.w * p.h) { val o = it * 3; (255 shl 24) or ((c[o].toInt() and 255) shl 16) or ((c[o + 1].toInt() and 255) shl 8) or (c[o + 2].toInt() and 255) }, p.w, p.h, Bitmap.Config.ARGB_8888) }
            val cut = (p.h * w / h).toInt().coerceIn(8, p.w); art.colorFilter = if (dim) pale else null; on?.drawBitmap(b, Rect((p.w - cut) / 2, 0, (p.w + cut) / 2, p.h), RectF(x, y, x + w, y + h), art) }
    }
}
