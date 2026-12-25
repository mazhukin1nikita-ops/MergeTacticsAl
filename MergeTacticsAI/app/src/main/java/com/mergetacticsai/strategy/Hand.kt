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
        /** Закрытая карточка «Таинственного магазина»: кто под ней, видно только после покупки. Стоит всегда 3. */
        const val MYSTERY = -2
        private val SPEAR = S12.index.getValue("spear_goblin")
        fun isGoblin(u: Int) = S12.troops[u].a == S12.T.GOBLIN || S12.troops[u].b == S12.T.GOBLIN
        /**
         * Копий войска в общем на всех запасе: за 2 капли — 8, за 3 — 6, за 4 и 5 — по 4 (Supercell, 11-й сезон). На записях то же самое: когда у нас уже
         * все 6 копий за 3 капли, войско выпадало в 0,11 раза от обычного, все 4 за 4 капли — в 0,07, все 4 за 5 — в 0,05.
         */
        fun copies(u: Int) = when (COST[u]) { 2 -> 8; 3 -> 6; else -> 4 }
        /** Капли в сфере за 1, 2 и 3 уровень свойства. */
        val LEVEL = intArrayOf(0, 1, 3, 10)
        fun refund(id: Int, star: Int): Int = COST[id] * (1 shl (star - 1)) - 1 + if (id == SPEAR) star else 0
    }

    val id = IntArray(MAX); val star = IntArray(MAX); val field = BooleanArray(MAX)
    /** Не продаётся и не сливается (чучело). */
    val stuck = BooleanArray(MAX)
    /** Свойство, которое войску дала метка (номер в S12.T), −1 — метки нет. [marked] — есть ли метки вообще: без них расчёт быстрее. */
    val emblem = IntArray(MAX) { -1 }
    @JvmField var marked = false
    /** Свойства чучела на нашем поле, биты. */
    @JvmField var gift = 0
    /** Метки, снятые с проданных войск: игра возвращает их владельцу. */
    @JvmField val loose = ArrayList<Int>()
    /** Награда за задание (3, 20 и 45 слияний). Null — как раньше: капля в начале раунда, капля за слияние, место в команде. */
    @JvmField var onQuest: ((Int) -> Unit)? = null
    /** «Торговля — тренировка»: сколько 2★ уже продано. «Особенности — тренировка»: какого уровня свойство уже достигало. */
    @JvmField var trades = 0
    @JvmField var topTrait = 0
    /** Сколько капель сверх обычного вернёт продажа войска [i] прямо сейчас. */
    fun tip(i: Int) = if (mod == Mod.TRADE_TRAINING && star[i] == 2 && trades < 3) 2 + trades else 0
    /** Самое большое свойство поля дошло до уровня [level]: капли за каждый новый уровень. */
    fun reach(level: Int) { if (mod == Mod.TRAIT_TRAINING) while (topTrait < minOf(level, 3)) { topTrait++; elixir += LEVEL[topTrait] } }
    var n = 0
    val shop = IntArray(3) { -1 }
    /** Зелёная стрелка на карточке: игра сама говорит, что пара есть, даже если бот её на руках не узнал. */
    val arrow = BooleanArray(3)
    /** Стрелкам можно верить: магазин успокоился. Тогда пара без стрелки — ошибка бота, а не игры. */
    @JvmField var strict = false
    var elixir = 0; var cap = 2; var round = 1; var merges = 0
    /** Слияния этого раунда, за которые уже дали вторую каплю (первые пять). */
    var bonus = 0
    /** Наш правитель — Императрица духов: вторая капля за слияние. У соперников в самоигре правители разные. */
    @JvmField var empress = true
    /** Осталось слияний с добавочной каплей — награда за 20 слияний. */
    var perMerge = 0
    var income = 0; var extraCap = 0
    /** Общий на всех игроков запас: сколько копий войска ещё в магазине. Null — не ограничен (на телефоне бот его не видит). */
    @JvmField var pool: IntArray? = null
    /** Сколько копий каждого войска мы видели у соперников. Null — не смотрели. */
    @JvmField var others: IntArray? = null
    /** Модификатор катки. [first] — в этом раунде ещё ничего не купили, [sold] — сколько продано для «Умной сделки». */
    @JvmField var mod = Mod.NONE; @JvmField var first = true; @JvmField var sold = 0
    /** Секунды до конца расстановки. В бою поле не трогаем. */
    var left = 0f; var battle = false; var hp = 10
    /** Слияний без покупки не бывает; здесь — сколько карточек куплено, для статистики. */
    var buys = 0

    fun set(o: Hand) {
        n = o.n
        System.arraycopy(o.id, 0, id, 0, n); System.arraycopy(o.star, 0, star, 0, n); System.arraycopy(o.field, 0, field, 0, n); System.arraycopy(o.stuck, 0, stuck, 0, n)
        System.arraycopy(o.emblem, 0, emblem, 0, n); marked = o.marked; gift = o.gift; onQuest = null; trades = o.trades; topTrait = o.topTrait
        arrow[0] = o.arrow[0]; arrow[1] = o.arrow[1]; arrow[2] = o.arrow[2]
        shop[0] = o.shop[0]; shop[1] = o.shop[1]; shop[2] = o.shop[2]
        elixir = o.elixir; cap = o.cap; round = o.round; merges = o.merges; bonus = o.bonus; empress = o.empress; perMerge = o.perMerge; income = o.income; extraCap = o.extraCap
        left = o.left; others = o.others; battle = o.battle; hp = o.hp; buys = o.buys; strict = o.strict; mod = o.mod; first = o.first; sold = o.sold
    }

    fun onField(): Int { var c = 0; for (i in 0 until n) if (field[i]) c++; return c }
    fun onBench(): Int = n - onField()
    fun add(u: Int, s: Int, f: Boolean, fixed: Boolean = false) { if (n >= MAX) return; id[n] = u; star[n] = s; field[n] = f; stuck[n] = fixed; emblem[n] = -1; n++ }
    fun remove(i: Int) { n--; id[i] = id[n]; star[i] = star[n]; field[i] = field[n]; stuck[i] = stuck[n]; emblem[i] = emblem[n] }

    fun roll(r: Rng) {
        val a: Int; var b: Int; var c: Int; val p = pool
        if (p == null) { a = r.int(POOL.size); b = r.int(POOL.size - 1); if (b >= a) b++; do { c = r.int(POOL.size) } while (c == a || c == b) }
        else { a = draw(p, r, -1, -1); b = draw(p, r, a, -1); c = draw(p, r, a, b) }
        strict = false; arrow.fill(false); shop[0] = POOL[a]; shop[1] = POOL[b]; shop[2] = if (mod == Mod.MYSTERY_SHOP) MYSTERY else POOL[c]
    }

    /** Все войска, у которых остались копии, выпадают одинаково часто; кончились — пропадают из магазина. Так на 1133 магазинах с записей. */
    private fun draw(p: IntArray, r: Rng, x: Int, y: Int): Int {
        var s = 0; for (i in POOL.indices) if (i != x && i != y && p[POOL[i]] > 0) s++
        if (s <= 0) { var k: Int; do { k = r.int(POOL.size) } while (k == x || k == y); return k }
        var q = r.int(s); for (i in POOL.indices) if (i != x && i != y && p[POOL[i]] > 0 && --q < 0) return i
        return 0
    }

    /** Сколько эликсира попросят за карточку [i]. */
    fun cost(i: Int): Int { val u = shop[i]; return if (u == -1) 99 else if (first && mod == Mod.FIRST_FREE) 0 else if (u == MYSTERY) 3 else COST[u] }

    /** Есть ли пара: такая же 1★. В бою войска на поле не сливаются. */
    fun pair(u: Int): Boolean { val z = if (first && mod == Mod.FIRST_CHOICE) 2 else 1; for (i in 0 until n) if (id[i] == u && star[i] == z && !stuck[i] && !(battle && field[i])) return true; return false }

    /** Карточка [i] даст слияние. В бою стрелка светится и для пары на поле, но сольются они только после боя: на полной скамейке покупка не пройдёт. */
    fun paired(i: Int): Boolean = shop[i] >= 0 && (if (battle || (first && mod == Mod.FIRST_CHOICE)) pair(shop[i]) else arrow[i] || (!strict && pair(shop[i])))

    fun canBuy(i: Int): Boolean {
        if (cost(i) > elixir) return false
        return onBench() < 5 || (!battle && onField() < cap) || paired(i)
    }

    private fun merged() {
        merges++; elixir++
        if (mod == Mod.MERGE_TRAINING && merges <= 3) elixir += merges
        if (empress && bonus < 5) { bonus++; elixir++ }
        if (perMerge > 0) { perMerge--; elixir++ }
        val q = onQuest; if (q != null) { if (merges == 3 || merges == 20 || merges == 45) q(merges) } else when (merges) { 3 -> income = 5; 20 -> perMerge = 10; 45 -> extraCap = 1 }
    }

    /** Покупка с цепочкой слияний и новым магазином. */
    fun buy(i: Int, r: Rng) {
        val c = cost(i); val u = if (shop[i] == MYSTERY) POOL[r.int(POOL.size)] else shop[i]; elixir -= c; buys++; pool?.let { it[u]-- }
        val toField = !battle && onField() < cap
        add(u, if (first && mod == Mod.FIRST_CHOICE) 2 else 1, toField); first = false; join(n - 1); roll(r)
    }

    /** Сколько разных гоблинов на поле: метка или чучело со свойством добавляют одного. */
    fun goblins(): Int { var m = 0L; for (i in 0 until n) if (field[i] && !stuck[i] && isGoblin(id[i])) m = m or (1L shl id[i]); return java.lang.Long.bitCount(m) + (gift shr S12.T.GOBLIN.ordinal and 1) }

    /**
     * «Гоблин» в начале боя кидает на скамейку бесплатного гоблина: за двух разных на поле — за 2–3 капли, за четырёх — за 3–4. Видно и на записи 0.25.0
     * (раунд 2: пришли Гоблины и тут же слились в 2★), и на видео игроков с 2800–3700 кубками.
     */
    fun goblinOrb(r: Rng) {
        val g = goblins(); if (g < 2 || onBench() >= 5) return
        val c = if (g >= 4) 3..4 else 2..3; val l = POOL.filter { isGoblin(it) && COST[it] in c && (pool?.get(it) ?: 1) > 0 }; if (l.isEmpty()) return
        val u = l[r.int(l.size)]; pool?.let { it[u]-- }; add(u, 1, false); if (battle) join(n - 1)
    }
    /** Сколько свойств активно на поле. */
    fun traits(): Int { val c = IntArray(12); var seen = 0L; for (i in 0 until n) if (field[i] && seen and (1L shl id[i]) == 0L) { seen = seen or (1L shl id[i]); c[S12.troops[id[i]].a.ordinal]++; c[S12.troops[id[i]].b.ordinal]++ }; return c.count { it >= 2 } }

    /** Слияние войска [k] со всеми, с кем можно. */
    private fun join(k0: Int) {
        var k = k0
        while (star[k] < 4) {
            var m = -1
            for (i in 0 until n) if (i != k && id[i] == id[k] && star[i] == star[k] && !stuck[i] && !stuck[k] && !(battle && (field[i] || field[k]))) { m = i; if (field[i]) break }
            if (m < 0) return
            star[m]++; if (field[k]) field[m] = true
            if (emblem[k] >= 0) { if (emblem[m] < 0) emblem[m] = emblem[k] else loose += emblem[k] }
            remove(k); if (m == n) m = k
            merged(); k = m
        }
    }

    /** Купленное в бою сливается с полем, когда начинается расстановка. */
    fun settle() { var i = 0; while (i < n) { val before = n; join(i); if (n == before) i++ else i = 0 } }

    fun sell(i: Int) { if (emblem[i] >= 0) loose += emblem[i]; elixir += refund(id[i], star[i]) + tip(i); if (tip(i) > 0) trades++; sold++; pool?.let { it[id[i]] += 1 shl (star[i] - 1) }; remove(i) }

    fun startRound(rd: Int, secs: Float) {
        round = rd; bonus = 0; battle = false; left = secs
        elixir += 5 + (if (income > 0) { income--; 1 } else 0)
        if (mod == Mod.SMART_TRADE) elixir += sold
        if (mod == Mod.TRAIT_GIFT && rd > 1) elixir += traits()
        sold = 0; first = true
        cap = intArrayOf(2, 3, 4, 5, 6, 6)[minOf(rd - 1, 5)] + extraCap
        settle()
    }
}
