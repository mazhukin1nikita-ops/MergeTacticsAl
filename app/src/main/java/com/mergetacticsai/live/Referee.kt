package com.mergetacticsai.live

import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.CardDef
import com.mergetacticsai.duel.Duel
import com.mergetacticsai.duel.Play
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Судья ходов: проверяет решение модели и отменяет явную ошибку или предлагает ход лучше. Каждое правило включается отдельно, чтобы его пользу
 * можно было измерить на одинаковых раскладах. Числа — из боёв высших лиг: Хога кладут в середине через 10 секунд после того, как он пришёл в руку,
 * девять из десяти раз — раньше 43 секунд; Пушку ставят в клетки 8–9, 21–22.
 */
class Referee(private val book: CardBook) {
    companion object {
        /** Не отвечать на воздух картой, которая по воздуху не бьёт. */ @JvmField var AIR = true
        /** Целить заклинание туда, где войска будут, когда оно долетит. */ @JvmField var AIM = true
        /** Ставить здание до того, как Хог или Гигант дойдёт до моста. */ @JvmField var EARLY = true
        /** Не держать Хога в руке, когда на поле тихо и эликсира хватает. */ @JvmField var HOLD = true
        /** Кто бежит только к зданиям и быстро: ради такой карты и собрана колода. */ private val RUSH = setOf("hog", "ram_rider", "battle_ram", "royal_hogs")
        private const val LEFT = 1.5f; private const val RIGHT = 16.5f; private const val FRONT = 17.5f
    }
    /** Какие правила включены у этого судьи. */ @JvmField var air = AIR; @JvmField var aim = AIM; @JvmField var early = EARLY; @JvmField var hold = HOLD
    private val since = FloatArray(book.cards.size) { -1f }; private val t = Duel(book); private val z = Duel(book)
    var why = ""; private set
    fun reset() { since.fill(-1f) }
    /** Запоминает, с какой секунды каждая карта в руке. */
    fun hand(h: IntArray, now: Float) { for (c in since.indices) if (c in h) { if (since[c] < 0f) since[c] = now } else since[c] = -1f }

    private fun troop(d: Duel, i: Int) = d.side[i] == 1 && d.hp[i] > 0f && !d.u(i).building
    /** Ход бесполезен: у наших ворот только летающие, а карта бьёт лишь по земле. */
    fun useless(d: Duel, c: CardDef, x: Float, y: Float): Boolean {
        if (!air || c.spell || c.key in RUSH || y < 17.2f || c.squads.isEmpty() || c.squads.any { book.units[it.unit].let { u -> u.air || u.bldOnly } }) return false
        var fly = 0; for (i in 6 until d.n) if (troop(d, i) && d.y[i] > 12f && abs(d.x[i] - x) < 8f) { if (!d.u(i).fly) return false; fly++ }
        if (fly == 0) return false; why = "«${c.name}» по воздуху не бьёт"; return true
    }

    /** Насколько поле лучше для нас, в эликсире: войска соперника минус наши, урон башням — по 250 за единицу. */
    private fun worth(d: Duel): Float { var v = 0f; for (i in 0 until d.n) { if (d.hp[i] <= 0f) continue; val s = if (d.side[i] == 1) -1f else 1f; v += s * (if (i < 6) d.hp[i] / 250f else d.u(i).worth * (d.hp[i] + d.shield[i]) / (d.u(i).hp + d.u(i).shield)) }; return v }
    /** Заклинание летит, а войска идут: пробуем клетки вокруг и берём ту, где через нужное время вреда больше. */
    fun aim(d: Duel, c: CardDef, p: Play, lag: Float): Play {
        if (!aim || !c.spell || c.life > 0f || c.type == "deliv") return p
        z.copyFrom(d); z.elixir[1] = 0f; var k = (lag / Duel.DT + .5f).toInt(); while (k-- > 0 && !z.over) z.step(); if (z.over) return p
        val far = c.type == "log"; val time = if (far) 2.2f else 1f + max(0f, 30f - p.y) / max(3f, c.proj)
        fun gain(x: Float, y: Float): Float { t.copyFrom(z); t.cast(0, c, x, y); var n = (time / Duel.DT).toInt(); while (n-- > 0 && !t.over) t.step(); return worth(t) }
        val g0 = gain(p.x, p.y); var best = g0; var bx = p.x; var by = p.y
        for (dy in -3..3) for (dx in -2..2) { if (dx == 0 && dy == 0) continue; val x = p.x + dx; val y = p.y + dy; if (x !in .5f..17.5f || y !in .5f..31.5f || !d.canPlace(0, c, x, y)) continue; val g = gain(x, y) - .06f * (abs(dx) + abs(dy)); if (g > best) { best = g; bx = x; by = y } }
        if (best < g0 + .5f) return p; why = "«${c.name}» целю на ${"%.0f".format(java.util.Locale.US, abs(bx - p.x) + abs(by - p.y))} кл. вперёд"; return Play(p.slot, bx, by).also { it.v = p.v }
    }

    /** Чужой Хог, Гигант или Голем подходит к мосту, а здания у нас нет: ставим его заранее. */
    fun early(d: Duel, hand: IntArray, e: Float): Play? {
        if (!early) return null; val s = hand.indices.firstOrNull { hand[it] >= 0 && book.cards[hand[it]].let { c -> c.kind == CardDef.Kind.BUILDING && c.cost <= e && c.squads.any { q -> book.units[q.unit].dmg > 0f && book.units[q.unit].range in 3f..8f } } } ?: return null
        for (i in 6 until d.n) if (d.side[i] == 0 && d.hp[i] > 0f && d.u(i).building) return null
        for (i in 6 until d.n) { if (!troop(d, i) || !d.u(i).bldOnly || d.u(i).fly && !book.units[book.cards[hand[s]].squads[0].unit].air || d.u(i).worth < 3f) continue
            val left = (15f - d.y[i]) / max(.4f, d.u(i).speed); if (left > 1.6f || d.y[i] > 17f) continue
            val c = book.cards[hand[s]]; for (y in floatArrayOf(21.5f, 22.5f, 20.5f)) { val x = if (d.x[i] < 9f) 8.5f else 9.5f; if (d.canPlace(0, c, x, y)) { why = "${d.u(i).name} у моста: «${c.name}» заранее"; return Play(s, x, y) } } }
        return null
    }

    /** Хог залежался: на поле тихо, эликсира хватает на него и на защиту. */
    fun rush(d: Duel, hand: IntArray, e: Float, now: Float): Play? {
        if (!hold) return null; val s = hand.indices.firstOrNull { hand[it] >= 0 && book.cards[hand[it]].key in RUSH } ?: return null; val c = book.cards[hand[s]]; val fast = d.time >= 120f
        if (since[c.id] < 0f || now - since[c.id] < (if (fast) 14f else 25f) || e < min(9f, c.cost + (if (fast) 2.5f else 3.5f))) return null
        for (i in 6 until d.n) if (troop(d, i) && d.y[i] > 13f) return null
        // Топы почти всегда бьют в одну и ту же башню — ту, что уже ранена. Здание на пути притянет Хога, поэтому такую сторону обходим.
        fun lane(left: Boolean): Float { val h = d.hp[if (left) 3 else 4]; if (h <= 0f) return -9f; var v = -h / d.u(3).hp * 2f; for (i in 6 until d.n) if (d.side[i] == 1 && d.hp[i] > 0f) { val near = if (left) d.x[i] < 9f else d.x[i] >= 9f; if (near) v -= if (d.u(i).building) .8f else .25f * d.u(i).worth }; return v }
        val l = lane(true); val r = lane(false); if (l <= -9f && r <= -9f) return null; why = "«${c.name}» в руке ${(now - since[c.id]).toInt()} с, на поле тихо"; return Play(s, if (l > r) LEFT else RIGHT, FRONT)
    }
}
