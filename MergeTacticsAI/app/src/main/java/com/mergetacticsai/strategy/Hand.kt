package com.mergetacticsai.strategy

import com.mergetacticsai.map.Rng
import com.mergetacticsai.map.S12

/**
 * Всё, что у игрока на руках: войска на поле и скамейке, магазин, эликсир, время раунда. Правила покупки, слияния и продажи те же, что в игре;
 * на них держатся и подсказки бота на телефоне, и симулятор каток. Магазин выдаёт 24 войска поровну — проверено на 2106 карточках с записей.
 */
class Hand {
    companion object {
        const val MAX = 14
        /** Войска магазина: без тех, что дают только за задания. */
        val POOL: IntArray = S12.troops.indices.filter { !S12.troops[it].quest }.toIntArray()
        val COST = IntArray(S12.troops.size) { S12.troops[it].cost }
        private val SPEAR = S12.index.getValue("spear_goblin")
        fun refund(id: Int, star: Int): Int = COST[id] * (1 shl (star - 1)) - 1 + if (id == SPEAR) star else 0
    }

    val id = IntArray(MAX); val star = IntArray(MAX); val field = BooleanArray(MAX)
    /** Не продаётся и не сливается (чучело). */
    val stuck = BooleanArray(MAX)
    var n = 0
    val shop = IntArray(3) { -1 }
    /** Зелёная стрелка на карточке: игра сама говорит, что пара есть, даже если бот её на руках не узнал. */
    val arrow = BooleanArray(3)
    /** Стрелкам можно верить: магазин успокоился. Тогда пара без стрелки — ошибка бота, а не игры. */
    @JvmField var strict = false
    var elixir = 0; var cap = 2; var round = 1; var merges = 0
    /** Слияния этого раунда, за которые уже дали вторую каплю (первые пять). */
    var bonus = 0
    /** Осталось слияний с добавочной каплей — награда за 20 слияний. */
    var perMerge = 0
    var income = 0; var extraCap = 0
    /** Секунды до конца расстановки. В бою поле не трогаем. */
    var left = 0f; var battle = false; var hp = 10
    /** Слияний без покупки не бывает; здесь — сколько карточек куплено, для статистики. */
    var buys = 0

    fun set(o: Hand) {
        n = o.n
        System.arraycopy(o.id, 0, id, 0, n); System.arraycopy(o.star, 0, star, 0, n); System.arraycopy(o.field, 0, field, 0, n); System.arraycopy(o.stuck, 0, stuck, 0, n)
        arrow[0] = o.arrow[0]; arrow[1] = o.arrow[1]; arrow[2] = o.arrow[2]
        shop[0] = o.shop[0]; shop[1] = o.shop[1]; shop[2] = o.shop[2]
        elixir = o.elixir; cap = o.cap; round = o.round; merges = o.merges; bonus = o.bonus; perMerge = o.perMerge; income = o.income; extraCap = o.extraCap
        left = o.left; battle = o.battle; hp = o.hp; buys = o.buys; strict = o.strict
    }

    fun onField(): Int { var c = 0; for (i in 0 until n) if (field[i]) c++; return c }
    fun onBench(): Int = n - onField()
    fun add(u: Int, s: Int, f: Boolean, fixed: Boolean = false) { if (n >= MAX) return; id[n] = u; star[n] = s; field[n] = f; stuck[n] = fixed; n++ }
    fun remove(i: Int) { n--; id[i] = id[n]; star[i] = star[n]; field[i] = field[n]; stuck[i] = stuck[n] }

    fun roll(r: Rng) {
        val a = r.int(POOL.size); var b = r.int(POOL.size - 1); if (b >= a) b++
        var c: Int; do { c = r.int(POOL.size) } while (c == a || c == b)
        strict = false; arrow.fill(false); shop[0] = POOL[a]; shop[1] = POOL[b]; shop[2] = POOL[c]
    }

    /** Есть ли пара: такая же 1★. В бою войска на поле не сливаются. */
    fun pair(u: Int): Boolean { for (i in 0 until n) if (id[i] == u && star[i] == 1 && !stuck[i] && !(battle && field[i])) return true; return false }

    /** Карточка [i] даст слияние. В бою стрелка светится и для пары на поле, но сольются они только после боя: на полной скамейке покупка не пройдёт. */
    fun paired(i: Int): Boolean = shop[i] >= 0 && (if (battle) pair(shop[i]) else arrow[i] || (!strict && pair(shop[i])))

    fun canBuy(i: Int): Boolean {
        val u = shop[i]; if (u < 0 || COST[u] > elixir) return false
        return onBench() < 5 || (!battle && onField() < cap) || paired(i)
    }

    private fun merged() {
        merges++; elixir++
        if (bonus < 5) { bonus++; elixir++ }
        if (perMerge > 0) { perMerge--; elixir++ }
        when (merges) { 3 -> income = 5; 20 -> perMerge = 10; 45 -> extraCap = 1 }
    }

    /** Покупка с цепочкой слияний и новым магазином. */
    fun buy(i: Int, r: Rng) {
        val u = shop[i]; elixir -= COST[u]; buys++
        val toField = !battle && onField() < cap
        add(u, 1, toField); join(n - 1); roll(r)
    }

    /** Слияние войска [k] со всеми, с кем можно. */
    private fun join(k0: Int) {
        var k = k0
        while (star[k] < 4) {
            var m = -1
            for (i in 0 until n) if (i != k && id[i] == id[k] && star[i] == star[k] && !stuck[i] && !stuck[k] && !(battle && (field[i] || field[k]))) { m = i; if (field[i]) break }
            if (m < 0) return
            star[m]++; if (field[k]) field[m] = true
            remove(k); if (m == n) m = k
            merged(); k = m
        }
    }

    /** Купленное в бою сливается с полем, когда начинается расстановка. */
    fun settle() { var i = 0; while (i < n) { val before = n; join(i); if (n == before) i++ else i = 0 } }

    fun sell(i: Int) { elixir += refund(id[i], star[i]); remove(i) }

    fun startRound(rd: Int, secs: Float) {
        round = rd; bonus = 0; battle = false; left = secs
        elixir += 5 + (if (income > 0) { income--; 1 } else 0)
        cap = intArrayOf(2, 3, 4, 5, 6, 6)[minOf(rd - 1, 5)] + extraCap
        settle()
    }
}
