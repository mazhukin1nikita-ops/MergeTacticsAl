package com.mergetacticsai.live

import com.mergetacticsai.duel.*
import kotlin.math.*

/**
 * Круглая кнопка способности справа над рукой. Горит — голубое кольцо и сиреневая капля с ценой, не хватает эликсира — всё серое, героя на поле нет — на её месте арена.
 * На девяти записях состояний ровно три, доли цвета у горящей кнопки от кадра к кадру не меняются: кольцо 0,45, капля 0,38.
 */
object Skill {
    const val NONE = 0; const val GREY = 1; const val READY = 2
    /** Где кнопка относительно четвёртой карты руки, в точках экрана шириной 368. */ private const val DX = 9.5f; private const val DY = -87.4f
    fun at(g: Geo): FloatArray { val s = g.slot(3); return floatArrayOf(s[0] + DX * g.k, s[1] + DY * g.k) }

    fun look(f: Frame, g: Geo): Int {
        val (cx, cy) = at(g); val k = g.k; var ring = 0; var blue = 0; var grey = 0; var drop = 0; var lilac = 0; var dull = 0
        fun px(x: Float, y: Float) = f.px[y.roundToInt().coerceIn(0, f.h - 1) * f.w + x.roundToInt().coerceIn(0, f.w - 1)]
        for (r in RADII) for (i in 0 until 36) { val a = i * 10 * PI / 180; val p = px(cx + (r * k * cos(a)).toFloat(), cy + (r * k * sin(a)).toFloat()); ring++; if (blue(p)) blue++ else if (grey(p)) grey++ }
        for (y in -3..3) for (x in -3..3) { val p = px(cx + (-19f + x * 1.7f) * k, cy + (-18.4f + y * 1.7f) * k); drop++; if (lilac(p)) lilac++ else if (grey(p)) dull++ }
        return if (blue * 100 >= ring * 27 && lilac * 100 >= drop * 22) READY else if (grey * 100 >= ring * 38 && dull * 100 >= drop * 45) GREY else NONE
    }
    private val RADII = floatArrayOf(17.5f, 19f, 20.5f)
    private fun blue(p: Int): Boolean { val r = p shr 16 and 255; val g = p shr 8 and 255; val b = p and 255; return b > 150 && b > r + 60 && b > g + 15 }
    private fun lilac(p: Int): Boolean { val r = p shr 16 and 255; val g = p shr 8 and 255; val b = p and 255; return r > 130 && b > 130 && g < r - 60 && g < b - 60 }
    private fun grey(p: Int): Boolean { val r = p shr 16 and 255; val g = p shr 8 and 255; val b = p and 255; val m = max(r, max(g, b)); return m in 41..234 && m - min(r, min(g, b)) < .14f * m }
}

/**
 * Герой в колоде бота и его способность: цена, через сколько после нажатия она действует, что делает. Числа из таблиц игры, проверены в судье.
 * [solve] — правило, когда её нажимать; null — правила нет: без проверки бот способность не тратит.
 */
class HeroSkill(val card: String, val title: String, val cost: Int, val cast: Float, val about: String, val solve: ((Duel, Int) -> String?)? = null) {
    companion object {
        /** Куда встаёт турель относительно Мушкетёра и откуда она ещё достаёт до башни. */ const val AHEAD = 2.5f; const val REACH = 6.5f
        /** Сколько капель чужих войск рядом ещё не мешает турели бить по башне. */ const val CALM = .6f
        /**
         * Турель: 1536 здоровья, 148 урона дважды в секунду, дальность 4, стоит десять секунд, за бой ставится раз за выход Мушкетёра.
         * На стенде бой ветвили у горящей кнопки: «нажать» и «не нажимать» (66 боёв, 1055 мест). В защите прибавки нет ни при каком числе врагов и эликсира.
         * А когда Мушкетёр подошёл к чужой башне и рядом никого, турель достаёт до башни сама: +0,08 башни за нажатие.
         */
        private fun turret(d: Duel, m: Int): String? { val x = d.x[m]; val y = d.y[m] - AHEAD
            val near = (3..5).filter { d.hp[it] > 0f }.minOfOrNull { hypot(x - d.x[it], y - d.y[it]) } ?: return null; if (near > REACH) return null
            var foes = 0f; for (i in 6 until d.n) if (d.side[i] == 1 && d.hp[i] > 0f && !d.u(i).building && hypot(x - d.x[i], y - d.y[i]) < 6f) foes += d.u(i).worth; return if (foes > CALM) null else "турель достаёт до башни" }
        val ALL = listOf(
            HeroSkill("musketeer", "Турель", 3, .95f, "ставит перед собой турель на 10 с", ::turret),
            HeroSkill("knight", "Вызов", 2, 1.2f, "полный щит на 5 с, враги в радиусе 6,5 четыре секунды бьют только его"),
            HeroSkill("ice_golem", "Вьюга", 2, 0f, "3 с замедляет на 30 % и ранит всех в радиусе 4"),
            HeroSkill("valkyrie", "Вихрь", 3, 0f, "рывок к цели и вращение, радиус 2,5"), HeroSkill("giant", "Способность Гиганта", 2, 0f, ""), HeroSkill("balloon", "Способность Шара", 2, 0f, ""),
            HeroSkill("wizard", "Способность Колдуна", 1, .95f, ""), HeroSkill("mini_pekka", "Способность Мини П.Е.К.К.А.", 1, .95f, ""), HeroSkill("dark_prince", "Способность Тёмного принца", 3, 2f, ""), HeroSkill("bowler", "Способность Вышибалы", 2, 2.5f, ""),
            HeroSkill("mega_minion", "Телепорт", 2, .25f, ""), HeroSkill("magic_archer", "Способность Волшебного лучника", 2, .95f, ""), HeroSkill("berserker", "Ярость", 3, 1.45f, ""))
    }
}

/** Решает, нажать ли горящую кнопку. Войско героя ищет среди своих, правило берёт из [HeroSkill.ALL]. */
class Heroes(private val book: CardBook) {
    private val units = HeroSkill.ALL.associateWith { h -> book.cardIx[h.card]?.let { c -> book.cards[c].squads.firstOrNull()?.unit } ?: -1 }
    /** Чей герой стоит на поле и почему пора нажать; null — рано или правила нет. [deck] — колода бота. */
    fun want(d: Duel, deck: IntArray): Pair<HeroSkill, String>? { for ((h, u) in units) { val f = h.solve ?: continue; if (u < 0 || book.cardIx.getValue(h.card) !in deck) continue
            val m = (6 until d.n).filter { d.side[it] == 0 && d.hp[it] > 0f && d.def[it] == u }.minByOrNull { d.y[it] } ?: continue; f(d, m)?.let { return h to it } }
        return null }
}
