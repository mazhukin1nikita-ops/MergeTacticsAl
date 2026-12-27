package com.mergetacticsai.vision

import android.graphics.Bitmap
import com.mergetacticsai.map.HexCell
import kotlin.math.abs

/**
 * Состояние экрана в 12-м сезоне: фаза, готовность магазина, звёзды и окно награды.
 * Пороги проверены на записи матчей 12-го сезона (два матча, 625 с), доли экрана те же, что в [ScreenRegions].
 */
object ScreenState {
    private class Px(val d: IntArray, val w: Int, val h: Int)

    private fun grab(b: Bitmap, l: Float, t: Float, r: Float, bt: Float): Px {
        val x = (l * b.width).toInt().coerceIn(0, b.width - 1); val y = (t * b.height).toInt().coerceIn(0, b.height - 1)
        val w = ((r - l) * b.width).toInt().coerceIn(1, b.width - x); val h = ((bt - t) * b.height).toInt().coerceIn(1, b.height - y)
        val d = IntArray(w * h); b.getPixels(d, 0, w, x, y, w, h)
        return Px(d, w, h)
    }

    private fun r(c: Int) = (c shr 16) and 255
    private fun g(c: Int) = (c shr 8) and 255
    private fun b(c: Int) = c and 255

    /**
     * Доля «человечка» у счётчика N/M. Он белый, пока на поле есть место, и полупрозрачный, когда поле заполнено (6/6):
     * прежняя проверка видела только белый и считала, что с полным полем расстановка закончилась.
     */
    fun deployIcon(bmp: Bitmap): Float {
        val p = grab(bmp, 0.398f, 0.3875f, 0.4676f, 0.4271f)
        var n = 0
        for (c in p.d) {
            val mx = maxOf(r(c), g(c), b(c)); val mn = minOf(r(c), g(c), b(c))
            // Светлее и бледнее травы, без красного и синего оттенка.
            if (mx > 130 && (mx - mn) * 100 < 42 * mx && g(c) >= r(c) - 12 && g(c) >= b(c) - 12) n++
        }
        return n.toFloat() / p.d.size
    }

    /** На поле есть место: счётчик N/M ярко-белый (около 0,37 точек), у заполненного поля он серый (0). */
    fun hasRoom(bmp: Bitmap): Boolean {
        val p = grab(bmp, 0.398f, 0.3875f, 0.4676f, 0.4271f)
        return p.d.count { minOf(r(it), g(it), b(it)) > 200 } > p.d.size * 0.15f
    }

    /** Подпись под номером раунда: «Расстановка», «Готовься сражаться!», «Сражение». NONE — подписи нет или игра не на русском. */
    enum class Phase { DEPLOY, READY, FIGHT, NONE }

    /**
     * Фаза по ширине оранжевой подписи: у трёх надписей она разная (104, 172 и 80 точек при ширине кадра 540).
     * На 2277 кадрах семи записей ширина ни разу не попала в чужой промежуток. Счётчик N/M так не умеет: вспышки в бою 12 раз сошли за него.
     */
    fun phase(bmp: Bitmap): Phase {
        val p = grab(bmp, 0.03f, 0.1715f, 0.5f, 0.1885f)
        var a = -1; var c = -1; var all = 0
        for (x in 0 until p.w) {
            var n = 0
            for (y in 0 until p.h) { val q = p.d[y * p.w + x]; if (r(q) > 200 && g(q) in 131..214 && b(q) < 150 && r(q) - b(q) > 70) n++ }
            if (n >= 2) { if (a < 0) a = x; c = x; all += n }
        }
        val k = bmp.width / 540f
        if (a < 0 || all < 120 * k * k) return Phase.NONE
        return when (((c - a) / k).toInt()) { in 76..90 -> Phase.FIGHT; in 98..112 -> Phase.DEPLOY; in 164..182 -> Phase.READY; else -> Phase.NONE }
    }

    /** Идёт расстановка. Верим подписи, а если её не прочитать — счётчику N/M. */
    fun isDeploy(bmp: Bitmap): Boolean = when (phase(bmp)) { Phase.DEPLOY -> !backButton(bmp); Phase.NONE -> deployIcon(bmp) in 0.2f..0.62f; else -> false }

    /** Синяя кнопка «Назад» вместо магазина: на экране поле соперника, а не наше. */
    fun backButton(bmp: Bitmap): Boolean {
        val p = grab(bmp, 0.33f, 0.900f, 0.68f, 0.915f); val t = grab(bmp, 0.46f, 0.915f, 0.66f, 0.935f)
        return p.d.count { b(it) > 200 && r(it) < 130 && g(it) in 121..204 } > p.d.size * 0.65f && t.d.count { minOf(r(it), g(it), b(it)) > 215 } > t.d.size * 0.15f
    }
    const val BACK_X = 0.5f
    const val BACK_Y = 0.922f

    /** Надпись «Скамейка заполнена» поперёк поля: она закрывает полоски войск первого ряда. */
    fun bannerShown(bmp: Bitmap): Boolean { val p = grab(bmp, 0.22f, 0.500f, 0.78f, 0.520f); return p.d.count { minOf(r(it), g(it), b(it)) > 225 } > p.d.size * 0.2f }

    /**
     * Мы в катке. Раньше бот узнавал её только по доскам скамейки — пять крупных войск закрывали их все, и он замирал до конца катки.
     * Теперь хватает любого признака: доски, подпись фазы или цифра эликсира рядом с ареной.
     */
    fun inMatch(bmp: Bitmap): Boolean = ownBench(bmp, 4) || phase(bmp) != Phase.NONE || (enemyBench(bmp) && grass(bmp) && DigitReader.elixir(bmp) != null)

    /**
     * Звёзды войска соперника: смотрим только на крайнюю, у самой полоски. Верхний ряд стоит на фоне розовой каменной стены, и прежний счёт
     * по всему месту принимал 1★ за 4★ — отсюда «прогноз 0 %» во втором раунде. На 89 полосках из пяти записей ошибок нет.
     */
    fun foeStars(bmp: Bitmap, f: BarScanner.FoeBar): Int {
        val k = bmp.width / 540f; val cy = (f.y0 + f.y1) / 4800f * bmp.height; val x = f.x0 / 1080f * bmp.width
        val l = (x - 10 * k).toInt(); val t = (cy - 4 * k).toInt(); val w = (8 * k).toInt(); val h = (8 * k).toInt()
        if (l < 0 || t < 0 || w < 2 || l + w > bmp.width || t + h > bmp.height) return 0
        val d = IntArray(w * h); bmp.getPixels(d, 0, w, l, t, w, h)
        var red = 0; var gold = 0; var cream = 0
        for (c in d) {
            val r = r(c); val g = g(c); val b = b(c)
            if (r > 130 && r - g > 45) red++
            if (r > 175 && g > 130 && r - b > 75 && r - g < 75) gold++
            if (r > 205 && g > 205 && b > 150 && r >= b) cream++
        }
        return if (gold > d.size * 0.42f) 3 else if (red > d.size * 0.3f) 1 else if (cream > d.size * 0.18f) 4 else 2
    }

    /** Доля синей ткани по краю места карточки: у готовой карточки её нет, при анимации видно фон магазина. */
    private fun cloth(bmp: Bitmap, i: Int): Float {
        val cx = ScreenRegions.cardX[i]
        val p = grab(bmp, cx - 0.072f, 0.885f, cx + 0.072f, 0.965f)
        val e = (p.w / 11).coerceAtLeast(2); var n = 0; var all = 0
        for (y in 0 until p.h) for (x in 0 until p.w) {
            if (x >= e && x < p.w - e && y >= e && y < p.h - e) continue
            all++
            val c = p.d[y * p.w + x]
            if (b(c) > 150 && b(c) - r(c) > 60 && r(c) in 41..129 && g(c) in 71..149) n++
        }
        return n.toFloat() / all
    }

    /** Все три карточки лежат на месте. Пока они вылетают или спрятаны, распознавать и нажимать нельзя. */
    fun shopReady(bmp: Bitmap): Boolean = (0..2).all { cloth(bmp, it) < 0.15f }

    private class Bar(val x0: Int, val y0: Int, val x1: Int, val y1: Int)

    /** Синие полоски здоровья в строках кадра. Размеры в пикселях эталона 1080x2400. */
    private fun bars(bmp: Bitmap, refTop: Float, refBottom: Float): List<Bar> {
        val p = grab(bmp, 0f, refTop / 2400f, 1f, refBottom / 2400f)
        val top = (refTop / 2400f * bmp.height).toInt()
        val sx = 1080f / bmp.width; val sy = 2400f / bmp.height
        val m = BooleanArray(p.d.size) { BarScanner.isOwn(p.d[it]) }
        val st = IntArray(m.size); val out = ArrayList<Bar>()
        for (s in m.indices) {
            if (!m[s]) continue
            var sp = 0; st[sp++] = s; m[s] = false
            var a = p.w; var c = -1; var t = p.h; var u = -1
            while (sp > 0) {
                val q = st[--sp]; val x = q % p.w; val y = q / p.w
                if (x < a) a = x; if (x > c) c = x; if (y < t) t = y; if (y > u) u = y
                if (x > 0 && m[q - 1]) { m[q - 1] = false; st[sp++] = q - 1 }
                if (x < p.w - 1 && m[q + 1]) { m[q + 1] = false; st[sp++] = q + 1 }
                if (y > 0 && m[q - p.w]) { m[q - p.w] = false; st[sp++] = q - p.w }
                if (y < p.h - 1 && m[q + p.w]) { m[q + p.w] = false; st[sp++] = q + p.w }
            }
            val w = (c - a + 1) * sx
            // Синий плюмаж или предмет под полоской слипается с ней: оставляем только верх нужной высоты.
            if (w in 80f..104f && (u - t + 1) * sy > 36f) u = t + (22f / sy).toInt()
            val h = (u - t + 1) * sy
            if (w in 55f..140f && h in 8f..36f && w >= 2 * h) out.add(Bar(a, t + top, c + 1, u + 1 + top))
        }
        return out
    }

    /** Звёзды слева от полоски: красная — 1, серебряная — 2, золотая — 3, бело-розовая — 4. 0 — не видно. */
    private fun stars(bmp: Bitmap, x: Int, y0: Int, y1: Int): Int {
        val s = bmp.width / 540f
        val l = (x - 17 * s).toInt(); val t = (y0 - 5 * s).toInt(); val w = (15 * s).toInt(); val h = (y1 - y0 + 6 * s).toInt()
        if (l < 0 || t < 0 || t + h >= bmp.height || w < 2) return 0
        val d = IntArray(w * h); bmp.getPixels(d, 0, w, l, t, w, h)
        var red = 0; var silver = 0; var gold = 0; var pink = 0
        for (c in d) {
            val r = r(c); val g = g(c); val b = b(c)
            if (r > 175 && g > 140 && r - b > 75 && r > g) gold++
            else if (r > 130 && r - g > 45) red++
            else if (minOf(r, g, b) > 115 && maxOf(r, g, b) - minOf(r, g, b) < 45) { if (r > g + 6) pink++ else silver++ }
        }
        val need = d.size / 14
        val best = maxOf(red, silver, gold, pink)
        return when { best < need -> 0; best == gold -> 3; best == red -> 1; best == silver -> 2; else -> 4 }
    }

    /** Ваши войска на поле: клетка → звёзды (0, если звёзды прикрыты). */
    fun field(bmp: Bitmap): Map<HexCell, Int> {
        val sx = 1080f / bmp.width; val sy = 2400f / bmp.height
        return BitmapBars.field(bmp).associate { f ->
            f.cell to stars(bmp, ((f.cx - f.w / 2) / sx).toInt(), ((f.cy - f.h / 2) / sy).toInt(), ((f.cy + f.h / 2) / sy).toInt())
        }
    }

    /** Звёзды войск на скамейке по слотам, 0 — не видно. В расстановке звёзды рисуются у полоски, а не под войском. */
    fun benchStars(bmp: Bitmap): IntArray {
        val out = IntArray(5)
        for (q in bars(bmp, 1735f, 1850f)) {
            val c = (q.x0 + q.x1) / 2f / bmp.width - 0.018f
            val i = (0 until 5).minByOrNull { abs(ScreenRegions.benchX[it] - c) }!!
            if (abs(ScreenRegions.benchX[i] - c) < 0.06f) stars(bmp, q.x0, q.y0, q.y1).let { if (it > 0) out[i] = it }
        }
        return out
    }

    /** Полоски войск на скамейке: слот → центр и верх полоски в пикселях эталона 1080x2400. */
    fun benchBoxes(bmp: Bitmap): Map<Int, Pair<Float, Float>> {
        val out = HashMap<Int, Pair<Float, Float>>()
        for (q in bars(bmp, 1735f, 1850f)) {
            val c = (q.x0 + q.x1) / 2f / bmp.width - 0.018f
            val i = (0 until 5).minByOrNull { abs(ScreenRegions.benchX[it] - c) }!!
            if (abs(ScreenRegions.benchX[i] - c) < 0.06f) out[i] = (q.x0 + q.x1) / 2f * 1080f / bmp.width to (q.y0 + q.y1) / 2f * 2400f / bmp.height
        }
        return out
    }

    /** В каких слотах скамейки стоит войско: над каждым в расстановке висит синяя полоска здоровья. */
    fun benchBars(bmp: Bitmap): BooleanArray {
        val out = BooleanArray(5)
        for (q in bars(bmp, 1735f, 1850f)) {
            val c = (q.x0 + q.x1) / 2f / bmp.width - 0.018f
            val i = (0 until 5).minByOrNull { abs(ScreenRegions.benchX[it] - c) }!!
            if (abs(ScreenRegions.benchX[i] - c) < 0.06f) out[i] = true
        }
        return out
    }

    /**
     * Занятые слоты скамейки. Слот без дерева ещё не значит войско: модификаторы раунда («Скамейка Пандоры», «Эхо-скамейка»)
     * подсвечивают пустой правый слот синим, а при покупке над скамейкой пролетает золотая вспышка.
     */
    fun benchOccupied(bmp: Bitmap): BooleanArray {
        val bar = benchBars(bmp)
        return BooleanArray(5) { bar[it] && PixelOps.woodFraction(bmp, it) < 0.9f }
    }

    /** Слот подсвечен модификатором: синяя плитка («Скамейка Пандоры») или зелёная («Зеркальная скамейка») вместо дерева. Стоит там кто-нибудь или нет, не важно. */
    fun glowSlot(bmp: Bitmap, slot: Int): Boolean {
        val cx = ScreenRegions.benchX[slot]
        val p = grab(bmp, cx - 0.0519f, 0.7854f, cx + 0.0519f, 0.8188f)
        return p.d.count { b(it) > 115 && b(it) > r(it) && b(it) - g(it) > 20 } > p.d.size * 0.4f || p.d.count { g(it) > 105 && g(it) > r(it) + 4 && g(it) > b(it) + 15 } > p.d.size * 0.35f
    }

    /**
     * Стоит ли войско на подсвеченном слоте. В бою полосок над скамейкой нет, а дерева под подсветкой не видно, зато у любого войска есть тёмные места:
     * на записях 0.28.0 у пустой плитки их не больше 0,7 %, у занятой — от 3 %.
     */
    fun glowFull(bmp: Bitmap, slot: Int): Boolean {
        val cx = ScreenRegions.benchX[slot]
        val p = grab(bmp, cx - 0.030f, 0.772f, cx + 0.030f, 0.812f)
        return p.d.count { r(it) < 90 && g(it) < 90 && b(it) < 90 } > p.d.size * 0.02f
    }

    /** Слот точно пуст: видно дерево или пустую подсвеченную плитку. */
    fun slotEmpty(bmp: Bitmap, slot: Int): Boolean = PixelOps.woodFraction(bmp, slot) >= 0.9f || glowSlot(bmp, slot) && !glowFull(bmp, slot)

    /** Наша скамейка на экране: дерево хотя бы в трёх слотах, подсвеченный слот тоже считается. */
    fun ownBench(bmp: Bitmap, need: Int): Boolean {
        var wood = 0; var glow = 0
        for (i in 0 until 5) if (PixelOps.woodFraction(bmp, i) >= 0.15f) wood++ else if (glowSlot(bmp, i)) glow++
        return wood >= 3 && wood + glow >= need
    }

    /**
     * Видна ли арена. Скамейку соперника в бою закрывает дым, поэтому смотрим и на свою: иначе бой принимался за конец матча,
     * и запись одной катки рвалась на части.
     */
    fun arenaVisible(bmp: Bitmap): Boolean = ownBench(bmp, 3) || (enemyBench(bmp) && grass(bmp)) || phase(bmp) != Phase.NONE

    /** Зелёное поле. На заставке загрузки есть «скамейка» из тёплых цветов, но нет травы: без этой проверки две катки сливались в одну. */
    private fun grass(bmp: Bitmap): Boolean {
        val p = grab(bmp, 0.2f, 0.40f, 0.8f, 0.75f)
        return p.d.count { g(it) > 90 && g(it) > r(it) + 8 && g(it) > b(it) + 40 } > p.d.size * 0.3f
    }

    private fun enemyBench(bmp: Bitmap): Boolean {
        val p = grab(bmp, 0.287f, 0.31f, 0.843f, 0.343f)
        var n = 0
        for (c in p.d) {
            val mx = maxOf(r(c), g(c), b(c)); val d = mx - minOf(r(c), g(c), b(c))
            if (r(c) > g(c) && g(c) > b(c) && mx > 100 && d * 10 > mx * 2 && d * 100 < mx * 72) n++
        }
        return n > p.d.size / 5
    }

    /** Сколько времени фазы осталось, 0..1: голубая полоса у нижнего края экрана. */
    fun timeLeft(bmp: Bitmap): Float {
        val p = grab(bmp, 0f, 0.990f, 1f, 0.996f)
        val y = p.h / 2
        var last = -1
        for (x in 0 until p.w) { val c = p.d[y * p.w + x]; if (b(c) > 190 && g(c) > 150 && r(c) < 130) last = x }
        return (last + 1f) / p.w
    }

    /** Центры двух наград в окне задания, доли экрана. */
    val rewardY = floatArrayOf(0.435f, 0.575f)
    const val REWARD_X = 0.6f

    /** Открыто ли окно выбора награды: красный крестик справа вверху и две цветные плашки. */
    fun rewardOpen(bmp: Bitmap): Boolean {
        val p = grab(bmp, 0.86f, 0.343f, 0.915f, 0.372f)
        val red = p.d.count { r(it) > 170 && g(it) < 80 && b(it) < 90 }.toFloat() / p.d.size
        val q = grab(bmp, 0.22f, 0.50f, 0.80f, 0.512f)
        val dark = q.d.count { maxOf(r(it), g(it), b(it)) < 110 && b(it) >= g(it) - 5 }.toFloat() / q.d.size
        return red > 0.15f && dark > 0.6f
    }

    /** Знак задания над правителем пожелтел: награда ждёт, нужно нажать на него. */
    fun questReady(bmp: Bitmap): Boolean {
        val a = grab(bmp, 0.905f, 0.632f, 0.965f, 0.638f); val c = grab(bmp, 0.955f, 0.64f, 0.972f, 0.655f)
        fun gold(p: Px) = p.d.count { r(it) > 170 && g(it) > 120 && b(it) < 110 }
        return (gold(a) + gold(c)) > (a.d.size + c.d.size) * 0.48f
    }
    const val QUEST_X = 0.933f
    const val QUEST_Y = 0.645f

    /**
     * Какую из двух наград брать: 0 — верхнюю, 1 — нижнюю. По цвету плашки видно ступень (синяя, оранжевая, фиолетовая), по рамке — вид.
     * 1-я: эликсир или снаряжение, 2-я: «эликсир за слияния», затем метка, 3-я: место в команде или войско 3★. Случайный новобранец — последним.
     */
    fun bestReward(bmp: Bitmap): Int {
        fun score(i: Int): Int {
            val y = rewardY[i]
            val icon = grab(bmp, 0.21f, y - 0.03f, 0.34f, y + 0.03f)
            val gray = icon.d.count { val mx = maxOf(r(it), g(it), b(it)); mx in 95..190 && mx - minOf(r(it), g(it), b(it)) < 22 }
            if (gray > icon.d.size * 0.35f) return 0
            val plate = grab(bmp, 0.65f, y - 0.028f, 0.76f, y - 0.018f)
            val blue = plate.d.count { b(it) > r(it) + 60 && r(it) < 110 } > plate.d.size / 2
            val framed = rewardFramed(bmp, i)
            return if (framed != blue) 2 else 1
        }
        return if (score(1) > score(0)) 1 else 0
    }

    const val ITEM_Y = 0.8475f
    fun itemX(i: Int) = 0.241f + 0.089f * i

    /** Картинка предмета на месте [i]: 8x8 средних цветов, для [com.mergetacticsai.strategy.ItemBook]. */
    fun itemLook(bmp: Bitmap, i: Int): IntArray {
        val s = 40f / 540f
        val p = grab(bmp, itemX(i) - s / 2, ITEM_Y - 20f / 1200f, itemX(i) + s / 2, ITEM_Y + 20f / 1200f)
        return IntArray(64) { q ->
            val cy = q / 8; val cx = q % 8; var sr = 0; var sg = 0; var sb = 0; var n = 0
            for (y in cy * p.h / 8 until (cy + 1) * p.h / 8) for (x in cx * p.w / 8 until (cx + 1) * p.w / 8) { val c = p.d[y * p.w + x]; sr += r(c); sg += g(c); sb += b(c); n++ }
            if (n == 0) 0 else ((sr / n) shl 16) or ((sg / n) shl 8) or (sb / n)
        }
    }

    /** Кнопки после катки. LEAVE — «Наблюдать / Выйти», AGAIN — «Играть ещё / OK». */
    enum class End { NONE, LEAVE, AGAIN }
    const val END_LEFT_X = 0.28f
    const val END_RIGHT_X = 0.722f
    const val END_Y = 0.92f

    /**
     * Экран после катки: жёлтая кнопка слева и синяя справа внизу. Две точки-странички над кнопками есть только на экране итогов,
     * там жёлтая — «Играть ещё»; без точек жёлтая — «Наблюдать», а выход — синяя.
     */
    fun endScreen(bmp: Bitmap): End {
        fun yellow(c: Int) = r(c) > 215 && g(c) in 130..215 && b(c) < 110
        fun blue(c: Int) = b(c) > 200 && r(c) < 130 && g(c) in 120..205
        val a = grab(bmp, 0.12f, 0.905f, 0.42f, 0.935f); val c = grab(bmp, 0.57f, 0.905f, 0.87f, 0.935f)
        if (a.d.count { yellow(it) } < a.d.size * 0.4f || c.d.count { blue(it) } < c.d.size * 0.4f) return End.NONE
        val d = grab(bmp, 0.42f, 0.80f, 0.58f, 0.865f)
        val dots = d.d.count { yellow(it) }.toFloat() * 540 * 540 / (bmp.width.toFloat() * bmp.width)
        return if (dots in 35f..400f) End.AGAIN else End.LEAVE
    }

    /**
     * Место в катке по цвету большой цифры в венке: 1 — золотая, 2 — серебряная, 3 — бронзовая, 4 — фиолетовая. На экране «Выйти» цифра ниже, чем на экране
     * итогов. 0 — цифры не видно. До 0.27.0 бот считал экран без «Выйти» победой и записывал поражения в последнем бою как выигранные.
     */
    fun place(bmp: Bitmap): Int {
        fun at(t: Float, bt: Float): Int {
            val p = grab(bmp, 0.40f, t, 0.61f, bt); var silver = 0; var violet = 0; var warm = 0; var bright = 0; val ratio = IntArray(101)
            for (c in p.d) {
                val x = r(c); val y = g(c); val z = b(c)
                if (x > 90 && x - y > 25 && y - z > 5) { warm++; if (x > 215) bright++; ratio[y * 100 / x]++ }
                if (z > 185 && x > 130 && abs(x - y) < 45 && z - x > 8) silver++
                if (z > 115 && z - y > 40 && x - y > 5 && x < 175) violet++
            }
            val n = p.d.size.toFloat()
            if (warm > n * .15f) {
                // Экран проявляется постепенно, и полупрозрачное золото похоже на бронзу: семь первых мест подряд записались третьими. Ждём полной яркости
                // и сравниваем оттенок: у золота зелёного около 67 % от красного, у бронзы — 56 %.
                if (bright < warm * .35f) return 0
                var c = 0; val mid = ratio.indices.first { c += ratio[it]; c * 2 >= warm }
                return if (mid >= 62) 1 else 3
            }
            return if (violet > n * .12f) 4 else if (silver > n * .15f) 2 else 0
        }
        // Вокруг цифры темно. Список игроков (вторая страница итогов) светлый, в нём серебристых точек тоже много.
        val dark = grab(bmp, 0.04f, 0.05f, 0.96f, 0.12f).let { q -> q.d.sumOf { r(it) + g(it) + b(it) } / 3f / q.d.size }
        if (dark > 45f) return 0
        val up = at(0.179f, 0.3375f); val low = at(0.3585f, 0.5165f)
        // На второй странице под «цифрой» тянутся серые строки игроков, а под настоящей — почти чёрный фон.
        val under = grab(bmp, 0.40f, 0.3585f, 0.61f, 0.5165f).let { q -> q.d.count { b(it) > 185 && r(it) > 130 && abs(r(it) - g(it)) < 45 && b(it) - r(it) > 8 }.toFloat() / q.d.size }
        return if (up == 2) (if (under < .05f) 2 else 0) else if (up > 0) up else low
    }

    /** Лежит ли над магазином предмет или метка на месте [i]: сравниваем с пустым местом. */
    fun itemAt(bmp: Bitmap, i: Int): Boolean {
        val s = 40f / 540f
        val p = grab(bmp, itemX(i) - s / 2, ITEM_Y - 20f / 1200f, itemX(i) + s / 2, ITEM_Y + 20f / 1200f)
        var diff = 0
        for (cy in 0 until 8) for (cx in 0 until 8) {
            var sr = 0; var sg = 0; var sb = 0; var n = 0
            for (y in cy * p.h / 8 until (cy + 1) * p.h / 8) for (x in cx * p.w / 8 until (cx + 1) * p.w / 8) { val c = p.d[y * p.w + x]; sr += r(c); sg += g(c); sb += b(c); n++ }
            if (n == 0) return false
            val at = (cy * 8 + cx) * 6
            val e = EMPTY_ITEM[i].substring(at, at + 6).toInt(16)
            if (maxOf(abs(sr / n - r(e)), abs(sg / n - g(e)), abs(sb / n - b(e))) > 45) diff++
        }
        return diff > 38
    }

    /** Пустые места предметов, 8x8 цветов: медиана по трём записям матчей. */
    private val EMPTY_ITEM = arrayOf(
        "cdbc6092843a94873d9287418b86418c8836b6af4fe5c8596f64375d4f325f51345d51365b52395a513a5e5738919350635f4d6c6b616d6b616d6b616d6b616d6a63625f555d593776727675757976767a76767a76767a757579767578746f6ba7a4b3a6a4b1a6a4b1a6a4b1a6a4b1a6a4b1a7a4b1a69eada5a2b8a4a0b9a4a1b9a29fb5a3a0b2a4a1b3a6a2b1a59fa59e91a2a498aaa699aba69dafa19eb1a3a0b3a5a0b5a59bb66863746965746965746e6a7b7e7b8e8885988887a3727cb9",
        "e3c254e4c053e4c154dec453d5c94edccd61af9b529483439998569a96559e99589f9a55a29c4d9e97515d522e564e3c5b57345b56345b57355a56355856365d594166625468685f726d69726d69726d6a726d69726c6c736c74746d79747478a79faea79faeaaa2b1aaa2aeaaa3ada89fb1a39bb1a9a7b4a69db1a59eaea6a2aca5a2aba5a0ada29dad9f9aaea5a5bba59dada69bb2a698b5a49ab5a19eb1a09db09d9aaf9ea0b98495b3919fb09f9eaea29bab9e9bae9e9bae9c99ae9d9fb8",
        "e1ce63e5ce56e8d159e4d158dfd358dfd358e1d258e8d1598f89529e99529d98519d98519e97519e97519e98519d98515a56415d55385d55385c5636595834595834595834575933756f74756c70756b70726a6c726d69726d6a736d6a736e6aa9a7b7aaa6baa8a4b99f99aba59dadaaa2b1aba3b2ada5b4a3a4b9a3a4b9a4a4ba9a99aca39eafa8a3b3a8a4b3a9a5b1a0a2bba0a2bba2a4bd9797ad9f9cafa29fb2a29fb2a2a0af9ea0b99fa1ba9d9fb89797ae9d9aad9f9cafa09db0a09cb3",
    )

    /** Награда [i] нарисована карточкой в рамке (войско, +1 к команде), а не предметом: предмет бот надеть не умеет. */
    fun rewardFramed(bmp: Bitmap, i: Int): Boolean {
        val y = if (i == 0) 0.40f else 0.538f
        fun edge(l: Float): Boolean {
            val p = grab(bmp, l, y, l + 0.05f, y + 0.06f)
            return (0 until p.w).any { x -> (0 until p.h).count { k -> maxOf(r(p.d[k * p.w + x]), g(p.d[k * p.w + x]), b(p.d[k * p.w + x])) < 60 } > p.h * 0.8f }
        }
        return edge(0.185f) && edge(0.345f)
    }
}
