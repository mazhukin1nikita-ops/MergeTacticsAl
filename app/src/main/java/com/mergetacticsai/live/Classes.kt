package com.mergetacticsai.live

/**
 * Единая таблица классов для чужих наборов разметки (assets/live/classes.txt, собирает tools/data/classes.py). Номера — исходные, из набора
 * SudhishNeel/clash-royale-detection: по ним разметку из других источников и записи боёв этого приложения можно складывать вместе.
 * Обычная карта, эволюция и герой — разные классы, но одно войско: [Row.base] и [Row.form].
 */
class Classes(text: String) {
    enum class Form { BASE, EVO, HERO, NONE }
    /** [unit] — имя войска у сетей приложения ([Names.UNITS]), [card] — ключ карты; пусто — в приложении такого нет. */
    class Row(val id: Int, val name: String, val base: String, val form: Form, val kind: String, val unit: String, val card: String)
    val rows: List<Row> = text.lineSequence().filter { it.isNotBlank() && it[0] != '#' }.map { l -> val z = l.split('|'); require(z.size == 7) { "строка таблицы классов: $l" }
        Row(z[0].toInt(), z[1], z[2], when (z[3]) { "base" -> Form.BASE; "evo" -> Form.EVO; "hero" -> Form.HERO; else -> Form.NONE }, z[4], z[5], z[6]) }.toList()
    private val byName = rows.associateBy { it.name }; private val byUnit = rows.filter { it.unit.isNotEmpty() && it.form == Form.BASE }.associateBy { it.unit }
    init { require(rows.withIndex().all { (i, r) -> r.id == i }) { "номера классов идут не подряд" } }
    fun of(name: String) = byName[name]
    /** Номер класса для войска, которое назвала сеть приложения; −1 — такого класса нет. Вид (эволюция, герой) сеть не различает. */
    fun id(unit: String) = byUnit[unit]?.id ?: -1

    /** Войско на кадре: класс и место в клетках поля, как у [Spot]: нижняя точка войска на 0,65 клетки ниже [y]. Ширина и высота — тоже в клетках. */
    class Box(val id: Int, val x: Float, val y: Float, val w: Float, val h: Float)
    companion object {
        /** Кадр набора: 568 × 896, поле 18 × 32 клетки, левый верхний угол поля и размер клетки в точках. */
        const val W = 568f; const val H = 896f; const val AX = 6f; const val AY = 64f; const val TW = 30.889f; const val TH = 25f; const val FOOT = .65f
        /** Строка YOLO «класс cx cy w h» в долях кадра → клетки поля; null — строка испорчена. */
        fun yolo(line: String): Box? { val z = line.trim().split(' ', '\t').filter { it.isNotEmpty() }; if (z.size != 5) return null; val id = z[0].toIntOrNull() ?: return null; val v = FloatArray(4) { z[it + 1].toFloatOrNull() ?: return null }
            if (id < 0 || v.any { it.isNaN() } || v[2] <= 0f || v[3] <= 0f) return null
            return Box(id, (v[0] * W - AX) / TW, ((v[1] + v[3] / 2) * H - AY) / TH - FOOT, v[2] * W / TW, v[3] * H / TH) }
        /** Обратно: клетки поля → строка YOLO. */
        fun yolo(b: Box): String { val w = b.w * TW / W; val h = b.h * TH / H; return "%d %.6f %.6f %.6f %.6f".format(java.util.Locale.US, b.id, (b.x * TW + AX) / W, ((b.y + FOOT) * TH + AY) / H - h / 2, w, h) }
    }
}
