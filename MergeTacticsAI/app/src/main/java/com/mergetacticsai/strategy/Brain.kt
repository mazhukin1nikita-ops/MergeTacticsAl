package com.mergetacticsai.strategy

import com.mergetacticsai.map.S12

/** Ход: купить карточку, продать войско, поставить со скамейки, заменить войско на поле, ждать. [a], [b] — номера в [Hand]. */
data class Turn(val kind: Kind, val a: Int = -1, val b: Int = -1) {
    enum class Kind { BUY, SELL, PUT, SWAP, WAIT }
}

/**
 * Настройки стратега. Числа найдены самоигрой (tools/sim/Evolve.kt), а не назначены: поколения стратегий играют катки друг с другом,
 * лучшие дают потомство.
 */
class BrainParams(
    /** Сколько силы состава не жалко за каплю эликсира, по раундам 1–8. Много — крутим всё подряд, 0 — состав не разбираем. */
    val price: FloatArray = floatArrayOf(0.680f, 1.433f, 1.450f, 1.024f, 1.236f, 1.822f, 1.565f, 0.558f),
    /** За сколько секунд до боя прекращаем крутить и выставляем лучших. */
    val tail: Float = 3.710f,
    /** За сколько секунд до этого цена капли плавно падает до нуля. Самоигра дала 0,7, но 6 не хуже (+0,001 ± 0,02), а на телефоне спокойнее. */
    val fade: Float = 6f,
    /** Множитель цены капли, когда здоровья 3 и меньше. */
    val danger: Float = 1.868f,
    /** Ценность одиночки: доля прибавки от будущего слияния. */
    val single: Float = 1.386f,
    /** Добавка к цене, когда продажа сразу даёт слияние. */
    val merge: Float = 1.087f,
    /** Выбор карточки для прокрутки: штраф за цену и вес силы войска на 2★. */
    val cheap: Float = 1.319f, val strong: Float = 1.871f,
    /** Цена капли в бою: войска со скамейки пригодятся в следующем раунде. */
    val fight: Float = 0.295f,
    /** Скамейка полная: сколько капель стоит освобождённое место. Без него бот не различал «нужны деньги» и «нужно место» и продавал самых дорогих. */
    val slot: Float = 5.368f,
    /** Сколько капель в секунду успеваем потратить. Что сверх этого до конца раунда, стоит [carry] обычной капли. */
    val spend: Float = 1.146f, val carry: Float = 0.076f,
) {
    fun toArray() = price + floatArrayOf(tail, fade, danger, single, merge, cheap, strong, fight, slot, spend, carry)
    companion object {
        fun of(x: FloatArray) = BrainParams(x.copyOf(8), x[8], x[9], x[10], x[11], x[12], x[13], x[14], x[15], x.getOrElse(16) { 0f }, x.getOrElse(17) { 99f }, x.getOrElse(18) { 1f })
    }
}

/**
 * Стратег. Сборка заранее не задана: ценность каждого войска — это насколько слабее станет лучший состав без него ([Power]).
 * Отсюда и выбор состава, и ответ на вопрос «продать или оставить»: продаём, пока капля эликсира стоит дороже потерянной силы.
 */
class Brain(@JvmField val p: BrainParams = BrainParams()) {
    private val cnt = IntArray(12)
    private val loss = FloatArray(Hand.MAX)

    private var top = 0f
    /** Сколько из [g] вырученных капель успеем потратить, если на руках уже [e]; лишняя капля стоит [BrainParams.carry] обычной. */
    private fun useful(e: Int, g: Int): Float { val t = top.toInt(); val a = (minOf(e + g, t) - minOf(e, t)).coerceAtLeast(0); return a + p.carry * (g - a) }

    /** Множитель цены капли: больше — крутим смелее, 0 — состав не трогаем. Его подбирает [Lookahead]. */
    @JvmField var bold = 1f

    /** Войска сборки, которую выбрал игрок (биты — номера в S12.troops): ценим их в полтора раза выше. */
    @JvmField var fav = 0L

    fun power(h: Hand, mask: Int) = Power.of(h.id, h.star, h.n, mask, cnt, fav)

    /** Лучший состав из всего, что есть: маска войск. Чучело со скамейки берём, только если место иначе пропадёт. Жадный выбор и обмены, пока сила растёт. */
    fun best(h: Hand, cap: Int = h.cap): Int {
        val n = h.n
        if (n <= cap) return (1 shl n) - 1
        var mask = 0; var c = 0
        for (i in 0 until n) if (h.stuck[i] && h.field[i] && c < cap) { mask = mask or (1 shl i); c++ }
        val fixed = mask
        while (c < cap) {
            var b = -1; var bw = -1f
            for (i in 0 until n) if (mask shr i and 1 == 0 && !h.stuck[i]) { val w = Power.unit[h.id[i] * 4 + h.star[i] - 1]; if (w > bw) { bw = w; b = i } }
            if (b < 0) { for (i in 0 until n) if (mask shr i and 1 == 0) { b = i; break } }
            if (b < 0) break
            mask = mask or (1 shl b); c++
        }
        var s = power(h, mask)
        for (round in 0 until 3) {
            var bm = 0; var bs = s + 1e-3f
            for (o in 0 until n) if (mask shr o and 1 == 1 && fixed shr o and 1 == 0) for (i in 0 until n) if (mask shr i and 1 == 0 && !h.stuck[i]) {
                val m = mask xor (1 shl o) xor (1 shl i); val q = power(h, m); if (q > bs) { bs = q; bm = m }
            }
            if (bm == 0) break
            mask = bm; s = bs
        }
        return mask
    }

    /** Потеря силы от продажи каждого войска: разница лучших составов с ним и без него плюс надежда на слияние. */
    private fun losses(h: Hand, mask: Int) {
        val s = power(h, mask)
        for (i in 0 until h.n) {
            var l = 0f
            if (mask shr i and 1 == 1) {
                val m = mask xor (1 shl i); var r = power(h, m)
                for (j in 0 until h.n) if (mask shr j and 1 == 0) { val q = power(h, m or (1 shl j)); if (q > r) r = q }
                l = s - r
            }
            val z = h.star[i]
            if (z < 4) l += (Power.unit[h.id[i] * 4 + z] - Power.unit[h.id[i] * 4 + z - 1]) * p.single / z
            loss[i] = l
        }
    }

    fun decide(h: Hand): Turn {
        val deploy = !h.battle
        val spin = h.battle || h.left > p.tail
        val room = deploy && h.onField() < h.cap
        val benchFull = h.onBench() >= 5
        val mask = best(h)
        if (deploy && (!spin || benchFull)) lineUp(h, mask, room, spin)?.let { return it }

        // Слияние по карману — всегда: возвращает 1–2 капли и делает войско сильнее. Из нескольких — самое полезное.
        var pick = -1; var pw = -1f
        for (i in 0..2) if (h.paired(i) && Hand.COST[h.shop[i]] <= h.elixir) {
            val u = h.shop[i]; val w = Power.unit[u * 4 + 1] - Power.unit[u * 4]; if (w > pw) { pw = w; pick = i }
        }
        if (pick >= 0) return Turn(Turn.Kind.BUY, pick)

        losses(h, mask)
        val fadeK = if (h.battle) p.fight else ((h.left - p.tail) / p.fade).coerceIn(0f, 1f)
        val rd = (if (h.battle) h.round + 1 else h.round).coerceIn(1, 8) - 1
        val price = p.price[rd] * fadeK * bold * (if (h.hp <= 3 && deploy) p.danger else 1f)
        top = if (h.battle) 999f else (h.left - p.tail).coerceAtLeast(0f) * p.spend + 3f

        // Эликсира больше, чем успеем потратить: карточки берём сильные, а не дешёвые.
        val rich = if (h.battle) 0f else ((h.elixir - 3f - h.left * .8f) / 6f).coerceIn(0f, 1f)
        // Пара лежит в магазине, а эликсира не хватает: что продать дешевле всего.
        for (i in 0..2) {
            val u = h.shop[i]; if (!h.paired(i)) continue
            val need = Hand.COST[u] - h.elixir
            var b = -1; var bl = Float.MAX_VALUE; var sum = 0; var cheapest = -1; var cr = Float.MAX_VALUE
            for (k in 0 until h.n) {
                if (!sellable(h, k) || (h.id[k] == u && h.star[k] == 1)) continue
                val g = Hand.refund(h.id[k], h.star[k]); if (loss[k] > (price + p.merge * price) * useful(h.elixir, g)) continue
                sum += g
                if (g >= need && loss[k] < bl) { bl = loss[k]; b = k }
                val r = loss[k] / g; if (r < cr) { cr = r; cheapest = k }
            }
            if (b >= 0) return Turn(Turn.Kind.SELL, b)
            if (cheapest >= 0 && sum >= need) return Turn(Turn.Kind.SELL, cheapest)
        }

        // Прокрутка: карточка без пары. Одиночка потом продаётся на каплю дешевле.
        val free = room || !benchFull
        if (free && spin) {
            var b = -1; var bs = -1e9f
            for (i in 0..2) if (h.shop[i] >= 0 && Hand.COST[h.shop[i]] <= h.elixir) {
                val u = h.shop[i]; val s = -p.cheap * (1f - rich) * (Hand.COST[u] - (if (Hand.refund(u, 1) >= Hand.COST[u]) 1 else 0)) + p.strong * Power.unit[u * 4 + 1]
                if (s > bs) { bs = s; b = i }
            }
            if (b >= 0) return Turn(Turn.Kind.BUY, b)
        }
        if (!spin) {
            // Круг окончен, а место на поле пустое и поставить некого: купленная карточка сама встанет на поле.
            if (room && h.left > .5f) { var b = -1; for (i in 0..2) if (h.shop[i] >= 0 && Hand.COST[h.shop[i]] <= h.elixir && (b < 0 || Power.unit[h.shop[i] * 4] > Power.unit[h.shop[b] * 4])) b = i; if (b >= 0) return Turn(Turn.Kind.BUY, b) }
            return Turn(Turn.Kind.WAIT)
        }
        // Нет места или денег: продаём то, что дешевле всего обойдётся составу — в пересчёте на пользу от продажи.
        var min = 9; for (i in 0..2) if (h.shop[i] >= 0) min = minOf(min, Hand.COST[h.shop[i]])
        val place = if (free) 0f else p.slot
        var b = -1; var br = Float.MAX_VALUE; var two = 0; var g1 = 0; var g2 = 0
        for (k in 0 until h.n) if (sellable(h, k)) {
            val g = Hand.refund(h.id[k], h.star[k]); val q = useful(h.elixir, g) + place
            if (q <= 0f || loss[k] > price * q) continue
            two++; if (g > g1) { g2 = g1; g1 = g } else if (g > g2) g2 = g
            if (h.elixir + g < min && free) continue
            val r = loss[k] / q; if (r < br) { br = r; b = k }
        }
        if (b >= 0) return Turn(Turn.Kind.SELL, b)
        if (two >= 4 && h.elixir + g1 + g2 >= min) {
            for (k in 0 until h.n) if (sellable(h, k) && Hand.refund(h.id[k], h.star[k]) == g1 && loss[k] <= price * g1) return Turn(Turn.Kind.SELL, k)
        }
        // Крутить не на что: пустое место на поле занимаем сразу, а не в последние секунды.
        if (room) lineUp(h, mask, true, spin)?.let { return it }
        return Turn(Turn.Kind.WAIT)
    }

    /** Кого со скамейки поставить на свободное место поля прямо сейчас. -1 — некого. */
    fun put(h: Hand): Int = if (h.battle || h.onField() >= h.cap) -1 else lineUp(h, best(h), true, true)?.a ?: -1

    /** Что продать, пока вылетают новые карточки: готовое 2★, которое составу почти не нужно. -1 — ничего. */
    fun cash(h: Hand): Int {
        losses(h, best(h)); top = (h.left - p.tail).coerceAtLeast(0f) * p.spend + 3f
        val price = p.price[h.round.coerceIn(1, 8) - 1] * ((h.left - p.tail) / p.fade).coerceIn(0f, 1f) * bold * (if (h.hp <= 3) p.danger else 1f)
        var b = -1; var br = Float.MAX_VALUE
        for (k in 0 until h.n) if (h.star[k] >= 2 && sellable(h, k)) { val r = loss[k] / useful(h.elixir, Hand.refund(h.id[k], h.star[k])).coerceAtLeast(.1f); if (r <= price && r < br) { br = r; b = k } }
        return b
    }

    /** Какое войско со скамейки составу нужно меньше всех: его место понадобилось для награды. -1 — продавать некого. */
    fun spare(h: Hand): Int {
        losses(h, best(h)); var b = -1
        for (k in 0 until h.n) if (!h.field[k] && !h.stuck[k] && (b < 0 || loss[k] < loss[b])) b = k
        return b
    }

    /** 3★ в последние десять секунд не продаём: на прокрутку вырученного уже нет времени (в симуляторе это ничего не стоит: +0,002 ± 0,010). */
    private fun sellable(h: Hand, k: Int) = !h.stuck[k] && !(h.battle && h.field[k]) && !(h.star[k] >= 3 && !h.battle && h.left < 10f)

    /** Выставить лучший состав: на свободное место или вместо того, кто в него не вошёл. */
    private fun lineUp(h: Hand, mask: Int, room: Boolean, spin: Boolean): Turn? {
        var put = -1; var pw = -1f; var out = -1; var ow = Float.MAX_VALUE
        for (i in 0 until h.n) {
            val w = Power.unit[h.id[i] * 4 + h.star[i] - 1]; val inside = mask shr i and 1 == 1
            // Чучело занимает место, пока крутим, — его ставим только в конце.
            if (!h.field[i] && inside && w > pw && !(spin && h.stuck[i])) { pw = w; put = i }
            if (h.field[i] && !inside && !h.stuck[i] && w < ow) { ow = w; out = i }
        }
        if (put < 0) return null
        if (room) return Turn(Turn.Kind.PUT, put)
        if (spin || out < 0) return null
        return Turn(Turn.Kind.SWAP, put, out)
    }
}
