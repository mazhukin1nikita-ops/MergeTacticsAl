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
    val price: FloatArray = floatArrayOf(2.212f, 2.109f, 1.609f, 1.347f, 1.139f, 1.693f, 1.580f, 2.391f),
    /** За сколько секунд до боя прекращаем крутить и выставляем лучших. */
    val tail: Float = 3.685f,
    /** За сколько секунд до этого цена капли плавно падает до нуля. Самоигра дважды сошлась около 6. */
    val fade: Float = 9.875f,
    /** Множитель цены капли, когда здоровья 3 и меньше. */
    val danger: Float = 1.418f,
    /** Ценность одиночки: доля прибавки от будущего слияния. */
    val single: Float = 1.294f,
    /** Добавка к цене, когда продажа сразу даёт слияние. */
    val merge: Float = 1.387f,
    /** Выбор карточки для прокрутки: штраф за цену и вес силы войска на 2★. */
    val cheap: Float = 1.515f, val strong: Float = 2.347f,
    /** Цена капли в бою: войска со скамейки пригодятся в следующем раунде. */
    val fight: Float = 0.294f,
    /** Скамейка полная: сколько капель стоит освобождённое место. Без него бот не различал «нужны деньги» и «нужно место» и продавал самых дорогих. */
    val slot: Float = 6.859f,
    /** Сколько капель в секунду успеваем потратить. Что сверх этого до конца раунда, стоит [carry] обычной капли. */
    val spend: Float = 0.566f, val carry: Float = 0.079f,
    /** Насколько ценим копии, которые приближают следующую звезду: [grow] — не продавать, [want] — покупать. */
    val grow: Float = 1.319f, val want: Float = 2.652f,
    /** Карточка из сборки, когда эликсира вдоволь: насколько она важнее дешёвой. */
    val team: Float = 15.400f,
    /** Сколько капель от будущей пары приписываем одиночке, когда решаем, продать ли её: полная скамейка чаще даёт слияние. */
    val pair: Float = 0.670f,
    /** Во сколько раз ценим сборку в раундах 1–3 и 4–5. Меньше нуля — как в остальных. */
    val favEarly: Float = 1.703f, val favMid: Float = 3.248f,
    /** Сколько капель приписываем паре разных гоблинов на поле в раундах 1–2. */
    val gob: Float = 2.000f,
    /** Во сколько раз важнее дешёвая карточка в раундах 1–3. */
    val cheapEarly: Float = 2.078f,
    /** До какого раунда держим пару гоблинов ради бесплатного гоблина и насколько охотнее покупаем второго разного. */
    val gobTill: Float = 2f, val gobBuy: Float = 3f,
) {
    fun toArray() = price + floatArrayOf(tail, fade, danger, single, merge, cheap, strong, fight, slot, spend, carry, grow, want, team, pair, favEarly, favMid, gob, cheapEarly, gobTill, gobBuy)
    companion object {
        /** Для богатой катки: [Brain.tune]. Найдены отдельной самоигрой с добавкой 3–5 капель за раунд и щедрыми режимами. */
        val RICH = of(floatArrayOf(1.685f, 1.442f, 1.456f, 1.152f, 0.961f, 1.510f, 1.455f, 2.774f, 3.539f, 7.226f, 1.557f, 1.179f, 1.500f, 2.399f, 2.652f, 0.236f, 7.306f, 0.941f, 0.065f, 0.923f, 2.847f, 14.471f, 0.698f, 2.311f, 2.155f, 1.735f, 1.032f))
        /** «Умная сделка»: продажи сами приносят капли, придерживать одиночек незачем. Это числа 0.24.0: новые здесь проигрывали им 0,03–0,08 места. */
        val TRADE = of(floatArrayOf(1.820f, 1.276f, 1.297f, 1.056f, 0.931f, 1.356f, 1.366f, 2.519f, 3.520f, 6.293f, 1.484f, 1.077f, 1.215f, 2.240f, 2.417f, 0.281f, 6.836f, 0.911f, 0.052f, 0.967f, 3.332f, 15.008f, 0f, -1f, -1f, 2f, 1f, 2f, 3f))
        fun of(x: FloatArray) = BrainParams(x.copyOf(8), x[8], x[9], x[10], x[11], x[12], x[13], x[14], x[15], x.getOrElse(16) { 0f }, x.getOrElse(17) { 99f }, x.getOrElse(18) { 1f }, x.getOrElse(19) { 0f }, x.getOrElse(20) { 0f }, x.getOrElse(21) { 0f }, x.getOrElse(22) { 0f }, x.getOrElse(23) { -1f }, x.getOrElse(24) { -1f }, x.getOrElse(25) { 0f }, x.getOrElse(26) { 1f }, x.getOrElse(27) { 2f }, x.getOrElse(28) { 3f })
    }
}

/**
 * Стратег. Сборка заранее не задана: ценность каждого войска — это насколько слабее станет лучший состав без него ([Power]).
 * Отсюда и выбор состава, и ответ на вопрос «продать или оставить»: продаём, пока капля эликсира стоит дороже потерянной силы.
 */
class Brain(@JvmField val poor: BrainParams, @JvmField val rich: BrainParams) {
    constructor(p: BrainParams) : this(p, p)
    constructor() : this(BrainParams(), BrainParams.RICH)
    /** Числа, по которым играем сейчас: когда капель мало — [poor], когда много — [rich]. */
    @JvmField var p = poor
    private var seenRound = 0
    private var full = false
    private var wealthy = false
    /** С таким кошельком в начале раунда катка богатая. */
    @JvmField var wealth = 9
    /**
     * Богатая ли катка: режим сам приносит капли или к началу раунда их накопилось много. Чем беднее, тем важнее дешёвые пары и полная скамейка,
     * и тем позже — Босс-бандитка с танками.
     */
    private fun tune(h: Hand) {
        if (h.battle) return
        if (h.round < seenRound) seenRound = 0
        if (h.round != seenRound) { seenRound = h.round; full = h.round >= 2 && h.elixir >= wealth }
        wealthy = full || h.mod in GENEROUS
        p = if (h.mod == Mod.SMART_TRADE && rich !== poor) BrainParams.TRADE else if (wealthy) rich else poor
    }

    companion object {
        /** Режимы, в которых капель больше обычного. */
        val GENEROUS = setOf(Mod.SMART_TRADE, Mod.FIRST_FREE, Mod.FIRST_CHOICE, Mod.YOURE_MINE, Mod.MERGE_TRAINING, Mod.TRADE_TRAINING)
        /** Капля «Умной сделки» придёт только в следующем раунде, поэтому стоит чуть дешевле обычной. */
        @JvmField var TRADE = 0.8f
        /** Сила состава за каждое активное свойство при «Подарке особенности». */
        @JvmField var GIFT = 0.5f
        /**
         * Сборка по умолчанию: Босс-бандитка и ещё три «Танка» впереди (Мегарыцарь, Гигант, Рыцарь), сзади Хлопушка и Принцесса. Ею играют топ-игроки на видео,
         * и ею же дважды обыграли нас. В настоящих боях с записей сторона с четырьмя разными танками выиграла 14 из 18. Поэтому, пока крутим, её войска ценим
         * в [PRO_K] раза выше, а перед самым боем — в [PRO_END]: выходят те, кто сильнее сейчас.
         */
        val PRO = listOf("knight", "mega_knight", "giant", "boss_bandit", "firecracker", "princess")
        const val PRO_K = 2.2f
        const val PRO_END = 1.5f
        val PRO_MASK = PRO.fold(0L) { m, id -> m or (1L shl S12.index.getValue(id)) }
        /** Сборка для Герцогини кинжалов: та же плюс Валькирия — на видео топ-игроков кинжал к середине катки всегда у неё. */
        val DUCHESS_MASK = PRO_MASK or (1L shl S12.index.getValue("valkyrie"))
        private val TANK = setOf("knight", "mega_knight", "giant", "boss_bandit").map { S12.index.getValue(it) }.toSet()
        private val GOB = S12.troops.indices.filter { S12.troops[it].a == S12.T.GOBLIN || S12.troops[it].b == S12.T.GOBLIN }.fold(0L) { m, i -> m or (1L shl i) }
        private val BOSS = S12.index.getValue("boss_bandit")
        private val MEGA = S12.index.getValue("mega_knight")
        private val GIANT = S12.index.getValue("giant")
        private val AVG2 = Hand.POOL.map { Power.unit[it * 4 + 1] }.average().toFloat()
    }
    private val cnt = IntArray(12)
    private val loss = FloatArray(Hand.MAX)

    private var top = 0f
    /** Сколько ещё магазинов увидим и сколько силы стоит капля — для цены одиночки. */
    private var spins = 0f
    private var worth = 0f
    /** Сколько из [g] вырученных капель успеем потратить, если на руках уже [e]; лишняя капля стоит [BrainParams.carry] обычной. */
    private fun useful(e: Int, g: Int): Float { val t = top.toInt(); val a = (minOf(e + g, t) - minOf(e, t)).coerceAtLeast(0); return a + p.carry * (g - a) }

    /** Пока карточки вылетают, войска основного состава не продаём: решение вслепую, а под боем не отыграть. */
    @JvmField var keepBest = false
    /** Во сколько раз неохотнее продаём Босс-бандитку. Втрое — в самоигре это ничего не стоит (+0,001 ± 0,019), зато сборка собирается вокруг неё. */
    @JvmField var bossK = 1f
    /** Прибавка Босс-бандитке при выборе карточки с раунда [bossFrom], и танку, которого ещё нет. */
    @JvmField var bossBuy = 0f
    @JvmField var tankBuy = 0f
    @JvmField var bossFrom = 3
    /**
     * Танки — основа сборки: прибавка к покупке Босс-бандитки, Мегарыцаря, Гиганта и Рыцаря с раунда [heavyFrom] и во сколько раз неохотнее их продаём.
     * На записях 0.28.0 бот прокрутил 51 магазин из 72 с Босс-бандиткой, 44 из 62 с Гигантом и 21 из 52 с Мегарыцарем: дешёвые карточки до пятого раунда были важнее.
     * Раньше третьего раунда нельзя: с прибавкой во втором теряются пары (+0,06 места), с первого — ещё хуже (+0,13).
     */
    @JvmField var heavy = 0f
    @JvmField var heavyFrom = 3
    @JvmField var tankK = 1f
    private fun heavyBuy(h: Hand, u: Int): Float = if (heavy <= 0f || h.round < heavyFrom || u !in TANK || fav shr u and 1L == 0L) 0f else heavy * (if (u == BOSS || u == MEGA) 1f else if (u == GIANT) .8f else .3f)
    /** До боя больше стольких секунд, а крутить не на что: одиночек отдаём во столько раз охотнее, чем обычно. */
    @JvmField var stirLeft = 14f
    @JvmField var stirK = 4f

    /** Множитель цены капли: больше — крутим смелее, 0 — состав не трогаем. Его подбирает [Lookahead]. */
    @JvmField var bold = 1f

    /** Войска сборки, которую выбрал игрок (биты — номера в S12.troops): ценим их в полтора раза выше. */
    @JvmField var fav = 0L
    /** Во сколько раз ценим войска сборки выше: выбранную игроком — в полтора, сборку по умолчанию — чуть-чуть. */
    @JvmField var favK = 1.5f

    /** Сколько капель добавляет продажа по модификатору: у «Умной сделки» капля придёт в следующем раунде. */
    private fun extra(h: Hand, k: Int) = if (h.mod == Mod.SMART_TRADE) TRADE else h.tip(k) * tipK
    /** Доля ценности капель из сферы за продажу 2★: сферу надо ещё забрать. */
    @JvmField var tipK = 1f
    /** Сила за каплю, которую принесёт новый уровень свойства. */
    @JvmField var levelK = 0f

    /** Во сколько раз ценим сборку, когда круг окончен и пора в бой: тут важна настоящая сила, а не мечта. 0 — так же, как [favK]. */
    @JvmField var endK = 0f
    private var far = false

    /** Сборка по умолчанию меняет вес по раундам; у выбранной игроком он постоянный. */
    @JvmField var phased = true
    /** Дешёвые 3★ в начале важнее сборки: их копий 6–8, а у Босс-бандитки и больших танков всего по 4. */
    private fun favNow(h: Hand) = if (!phased) favK else if (h.round <= 3 && p.favEarly >= 0f) p.favEarly else if (h.round <= 5 && p.favMid >= 0f) p.favMid else favK

    /** Войско, которому достанется боевой предмет (топор — Хлопушке): номер, прибавка к силе состава с ним и к его покупке, пока его нет. -1 — некому. */
    @JvmField var carry = -1
    @JvmField var carryK = 1f
    @JvmField var carryBuy = 1f
    /** Во сколько силы за каждую вырученную каплю ценим его старшую копию, когда выбираем, кого продать: купить и тут же продать — потеря капли. */
    @JvmField var carryHold = 0f
    private fun carried(h: Hand, mask: Int): Float { if (carry < 0) return 0f; for (i in 0 until h.n) if (mask shr i and 1 == 1 && h.id[i] == carry) return carryK; return 0f }

    fun power(h: Hand, mask: Int): Float {
        val s = carried(h, mask) + (if (p.gob > 0f && h.round <= p.gobTill) goblins(h, mask) else 0f) + Power.of(h.id, h.star, h.n, mask, cnt, fav, if (far || endK == 0f) favNow(h) else endK, h.gift, if (h.marked) h.emblem else null)
        if (h.mod == Mod.TRAIT_TRAINING && levelK > 0f && h.topTrait < 3) { var c = 0; for (t in 0 until 12) if (cnt[t] > c) c = cnt[t]; var q = s; for (l in h.topTrait + 1..minOf(c / 2, 3)) q += levelK * Hand.LEVEL[l]; return q }
        if (h.mod != Mod.TRAIT_GIFT) return s
        var c = 0; for (t in 0 until 12) if (cnt[t] >= 2) c++; return s + GIFT * c
    }

    /** Лучший состав из всего, что есть: маска войск. Чучело со скамейки берём, только если место иначе пропадёт. Жадный выбор и обмены, пока сила растёт. */
    fun best(h: Hand, cap: Int = h.cap): Int {
        val m = best0(h, cap, -1)
        // «Зеркальная скамейка»: войско, которое каждый раунд даёт копию, на поле не тянем, пока без него состав почти так же силён.
        if (edgeHold <= 0f || h.mod != Mod.ECHO_BENCH || h.round > edgeTill || h.n <= cap) return m
        val a = anchor(h); if (a < 0 || m shr a and 1 == 0) return m
        val o = best0(h, cap, a); return if (power(h, m) - power(h, o) <= edgeHold) o else m
    }

    private fun best0(h: Hand, cap: Int, ban: Int): Int {
        val n = h.n
        if (n <= cap) return (1 shl n) - 1
        var mask = 0; var c = 0
        for (i in 0 until n) if (h.stuck[i] && h.field[i] && c < cap) { mask = mask or (1 shl i); c++ }
        val fixed = mask
        while (c < cap) {
            var b = -1; var bw = -1f
            for (i in 0 until n) if (i != ban && mask shr i and 1 == 0 && !h.stuck[i]) { val w = Power.unit[h.id[i] * 4 + h.star[i] - 1]; if (w > bw) { bw = w; b = i } }
            if (b < 0) break
            mask = mask or (1 shl b); c++
        }
        var s = power(h, mask)
        for (round in 0 until 3) {
            var bm = 0; var bs = s + 1e-3f
            for (o in 0 until n) if (mask shr o and 1 == 1 && fixed shr o and 1 == 0) for (i in 0 until n) if (i != ban && mask shr i and 1 == 0 && !h.stuck[i]) {
                val m = mask xor (1 shl o) xor (1 shl i); val q = power(h, m); if (q > bs) { bs = q; bm = m }
            }
            if (bm == 0) break
            mask = bm; s = bs
        }
        return mask
    }

    /** Потеря силы от продажи каждого войска: разница лучших составов с ним и без него плюс надежда на слияние. */
    private fun losses(h: Hand, mask: Int, dig: Boolean = true) {
        spins = if (!dig) 0f else if (h.battle) 6f else ((h.left - p.tail) / 1f).coerceIn(0f, 8f)
        worth = p.price[(if (h.battle) h.round + 1 else h.round).coerceIn(1, 8) - 1] * (if (h.battle) p.fight else ((h.left - p.tail) / p.fade).coerceIn(0f, 1f))
        val s = power(h, mask); edge = if (edgeAt >= 0 && edgeAt < h.n && h.battle && h.mod == Mod.ECHO_BENCH) edgeAt else if (edgeKeep && h.mod == Mod.ECHO_BENCH && (h.battle || h.left < p.tail + p.fade)) edge(h) else -1
        for (i in 0 until h.n) {
            var l = if (deny > 0f && (h.others?.get(h.id[i]) ?: 0) >= 2) deny * h.star[i] else 0f
            if (mask shr i and 1 == 1) {
                val m = mask xor (1 shl i); var r = power(h, m)
                for (j in 0 until h.n) if (mask shr j and 1 == 0) { val q = power(h, m or (1 shl j)); if (q > r) r = q }
                l = s - r
            }
            val z = h.star[i]
            if (z < 4) l += (Power.unit[h.id[i] * 4 + z] - Power.unit[h.id[i] * 4 + z - 1]) * p.single / z * odds(h, h.id[i], z)
            // Одиночка на руках — это ещё и шанс, что следующая карточка сольётся: 3 из 24 на каждый магазин.
            if (z == 1 && p.pair > 0f && spins > 0f) l += p.pair * worth * (if (h.bonus < 5) 2f else 1f) * (1f - Math.pow(.875, spins.toDouble()).toFloat()) * (if (odds(h, h.id[i], 1) > .2f) 1f else 0f)
            if (h.id[i] == carry && carryHold > 0f && h.star[i] == top(h, carry)) l += carryHold * Hand.refund(h.id[i], h.star[i])
            loss[i] = (l + spare(h, i, mask)) * (if (h.id[i] == BOSS) maxOf(bossK, tankK) else if (tankK != 1f && h.id[i] in TANK && fav shr h.id[i] and 1L == 1L) tankK else 1f)
        }
    }

    private fun goblins(h: Hand, mask: Int): Float { var m = 0L; for (i in 0 until h.n) if (mask shr i and 1 == 1 && GOB shr h.id[i] and 1L == 1L) m = m or (1L shl h.id[i]); return if (java.lang.Long.bitCount(m) + (h.gift shr S12.T.GOBLIN.ordinal and 1) >= 2) p.gob * p.price[h.round.coerceIn(1, 8) - 1] else 0f }

    /** «Зеркальная скамейка»: войско сборки, которое годится в крайний слот лучше всех, кто есть. */
    private fun seed(h: Hand, u: Int): Float {
        if (edgeBuy <= 0f || h.mod != Mod.ECHO_BENCH || h.round > edgeTill || fav shr u and 1L == 0L) return 0f
        val a = anchor(h); return edgeBuy * (edgeWorth(u, 1) - (if (a < 0) 0f else edgeWorth(h.id[a], h.star[a]))).coerceIn(0f, 6f)
    }
    /** Второй разный гоблин к первому: вместе они каждый бой приносят бесплатного. */
    private fun mate(h: Hand, u: Int): Float {
        if (p.gobBuy <= 0f || h.round > p.gobTill || GOB shr u and 1L == 0L) return 0f
        var m = 0L; for (i in 0 until h.n) if (GOB shr h.id[i] and 1L == 1L) m = m or (1L shl h.id[i])
        if (m shr u and 1L == 1L) return 0f
        return when (java.lang.Long.bitCount(m)) { 1 -> p.gobBuy; 0 -> p.gobBuy * .4f; else -> 0f }
    }

    /** Сколько копий войска [u] на руках и его высшая звезда. */
    private fun copies(h: Hand, u: Int): Int { var c = 0; for (i in 0 until h.n) if (h.id[i] == u) c += 1 shl (h.star[i] - 1); return c }
    private fun top(h: Hand, u: Int): Int { var z = 0; for (i in 0 until h.n) if (h.id[i] == u && h.star[i] > z) z = h.star[i]; return z }

    /**
     * Шанс, что копий войска [u] хватит до следующей звезды после [z]: запас на всех — [Hand.copies], часть уже у нас, часть видели у соперников,
     * часть у них же, но мы её не видели. Поэтому 3★ за 4–5 капель часто недостижимы, а 4★ бывают только у войск за 2.
     */
    private fun odds(h: Hand, u: Int, z: Int): Float {
        val own = copies(h, u); val need = (1 shl z) - own; if (need <= 0) return 1f
        val known = h.others?.get(u) ?: 0; val spare = Hand.copies(u) - own - known - need; if (spare < 0) return 0f
        var all = 0; for (i in 0 until h.n) all += 1 shl (h.star[i] - 1)
        val a = .7f * all / 24f * (if (known > 0) .5f else 1f); var q = Math.exp(-a.toDouble()).toFloat(); var s = 0f
        for (j in 0..spare) { s += q; q *= a / (j + 1) }
        return s.coerceAtMost(1f)
    }

    /** Младшая копия войска, которое стоит в составе: без неё следующая звезда дальше. */
    private fun spare(h: Hand, i: Int, mask: Int): Float {
        if (p.grow <= 0f) return 0f
        val u = h.id[i]; val z = top(h, u); if (z >= 4 || h.star[i] >= z) return 0f
        for (k in 0 until h.n) if (k != i && h.id[k] == u && h.star[k] == z && mask shr k and 1 == 1)
            return p.grow * (Power.unit[u * 4 + z] - Power.unit[u * 4 + z - 1]) * (1 shl (h.star[i] - 1)) / (1 shl (z - 1)) * odds(h, u, z)
        return 0f
    }

    /** Насколько карточка [u] приближает следующую звезду войска, которое уже собрано на 2★ и выше. */
    private fun wish(h: Hand, u: Int): Float {
        if (p.want <= 0f) return 0f
        val z = top(h, u); if (z < 2 || z >= 4) return 0f
        return p.want * (Power.unit[u * 4 + z] - Power.unit[u * 4 + z - 1]) / (1 shl (z - 1)) * odds(h, u, z)
    }

    /** Насколько охотнее берём бесплатно (или сразу 2★) войско сборки: Босс-бандитку, танка, которого ещё нет, остальных. */
    @JvmField var firstFav = 0f
    private fun mine(h: Hand, u: Int): Float = if (firstFav == 0f || fav shr u and 1L == 0L) 0f else firstFav * (if (u == BOSS) 1.5f else if (u in TANK && copies(h, u) == 0) 1.2f else 1f)

    /** Первая карточка раунда: вес силы войска и прибавка за готовую пару. У «Первого выбора» пара не в счёт: самая дорогая карточка сразу 2★ выгоднее (−0,012 ± 0,009 места). */
    @JvmField var firstPow = .5f
    @JvmField var firstPair = 2.5f

    /** Сколько даст карточка [u], если взять её первой в раунде: капли от продажи, сила, место в сборке. */
    private fun firstWorth(h: Hand, u: Int): Float {
        if (u == Hand.MYSTERY) return 2.3f - (if (h.mod == Mod.FIRST_FREE) 0 else 3)
        val z = if (h.mod == Mod.FIRST_CHOICE) 2 else 1
        return Hand.refund(u, z) + firstPow * Power.unit[u * 4 + z] - (if (h.mod == Mod.FIRST_FREE) 0 else Hand.COST[u]) + mine(h, u)
    }

    /** Сколько капель сверх цены карточки должно остаться, чтобы продать бойца, которому нет замены. */
    @JvmField var hole = 0
    /** Придерживать ли магазин ради первой покупки следующего раунда. */
    @JvmField var hold = false

    /**
     * «Первый выбор» и «Первый бесплатно»: магазин, на котором остановились в бою, станет первым магазином следующего раунда. Босс-бандитку не прокручиваем
     * никогда, другое дорогое войско (от четырёх капель) — когда капель осталось две и меньше. На записи 0.26.0 бот прокрутил Босс-бандитку, остался с нулём
     * и взял первой Мага-лучника, хотя она пришла бы сразу 2★.
     * В расстановке так делать не надо: проверено, теряются слияния (+0,018 ± 0,019 места).
     */
    fun holdFirst(h: Hand): Boolean {
        if (!hold || !h.battle || (h.mod != Mod.FIRST_FREE && h.mod != Mod.FIRST_CHOICE)) return false
        for (i in 0..2) { val u = h.shop[i]; if (u >= 0 && (u == BOSS || h.elixir <= 2 && (Hand.COST[u] >= 5 || Hand.COST[u] == 4 && fav shr u and 1L == 1L))) return true }
        return false
    }

    /** «Зеркальная скамейка»: кого держать крайним справа. Каждый раунд он даёт копию 1★, поэтому нужен дорогой, лучше из сборки, и продавать его нельзя. */
    @JvmField var edgeFav = 0f
    /** Бережём крайнего справа. Продажа обошлась бы в копию каждый следующий раунд. */
    @JvmField var edgeKeep = false
    /** Сколько силы состава готовы отдать, чтобы войско с копиями осталось на скамейке, и до какого раунда. 0 — нисколько. */
    @JvmField var edgeHold = 0f
    @JvmField var edgeTill = 6
    /** Прибавка к покупке войска сборки, пока на скамейке нет хорошего войска для копий. */
    @JvmField var edgeBuy = 0f
    /** Кто в бою стоит в крайнем правом слоте (номер войска). Копию даст он, и продавать нельзя именно его: в 0.28.0 бот берёг похожего в соседнем слоте. -1 — не знаем. */
    @JvmField var edgeAt = -1
    private var edge = -1
    /** Кого копировать из всех, кто есть, и с поля тоже. */
    private fun anchor(h: Hand): Int { var b = -1; var bs = -1f; for (i in 0 until h.n) if (!h.stuck[i] && h.star[i] < 4) { val s = edgeWorth(h, i); if (s > bs) { bs = s; b = i } }; return b }
    fun edgeWorth(u: Int, z: Int): Float = Hand.COST[u] * 2 + (if (z == 1) 1f else 0f) + (if (fav shr u and 1L == 1L) edgeFav * (if (u == BOSS) 2.2f else 1f) else 0f) - (if (z >= 4) 6f else 0f)
    /**
     * Насколько одна копия приближает следующую звезду. Гигант 1★ справа и Гигант 2★ на поле — после боя сразу 3★ (запись 0.28.0, 221938, раунд 4):
     * такая копия стоит дороже любой другой. [edgeGain] — вес этого шага, 0 — не смотрим.
     */
    @JvmField var edgeGain = 0f
    fun edgeWorth(h: Hand, i: Int): Float {
        val u = h.id[i]; val base = edgeWorth(u, h.star[i]); if (edgeGain <= 0f) return base
        val c = copies(h, u); if (c >= 8) return base - 6f
        val z = if (c >= 4) 3 else if (c >= 2) 2 else 1
        return base + edgeGain * (Power.unit[u * 4 + z] - Power.unit[u * 4 + z - 1]) / ((1 shl z) - c)
    }
    /** Номер войска скамейки, которому место в крайнем правом слоте. -1 — скамейка пустая. */
    fun edge(h: Hand): Int { var b = -1; var bs = -1f; for (i in 0 until h.n) if (!h.field[i] && !h.stuck[i]) { val s = edgeWorth(h, i); if (s > bs) { bs = s; b = i } }; return b }

    /** Копия, которая нужна сопернику: насколько неохотнее возвращаем её в общий магазин. */
    @JvmField var deny = 0f
    /** Насколько смелее крутим, когда до награды за 20 или 45 слияний осталось не больше [aimAt]. */
    @JvmField var aim = 0f
    @JvmField var aimAt = 5

    fun decide(h: Hand): Turn {
        tune(h)
        val deploy = !h.battle
        val spin = h.battle || h.left > p.tail
        far = spin && deploy; val room = deploy && h.onField() < h.cap
        val benchFull = h.onBench() >= 5
        val mask = best(h); core = mask
        if (deploy && (!spin || benchFull)) lineUp(h, mask, room, spin)?.let { return it }

        // Первая карточка раунда бесплатная или сразу 2★: берём ту, от которой больше всего толку, — пару или самую дорогую.
        if (h.first && !h.battle && (h.mod == Mod.FIRST_FREE || h.mod == Mod.FIRST_CHOICE)) {
            val z = if (h.mod == Mod.FIRST_CHOICE) 2 else 1; var fb = -1; var fs = -1f
            for (i in 0..2) if (h.shop[i] != -1 && h.canBuy(i)) {
                val s = firstWorth(h, h.shop[i]) + (if (h.mod == Mod.FIRST_FREE && h.paired(i)) firstPair else 0f); if (s > fs) { fs = s; fb = i }
            }
            if (fb >= 0) return Turn(Turn.Kind.BUY, fb)
        }
        if (holdFirst(h)) return Turn(Turn.Kind.WAIT)
        // Слияние по карману — всегда: возвращает 1–2 капли и делает войско сильнее. Из нескольких — самое полезное.
        var pick = -1; var pw = -1f
        for (i in 0..2) if (h.paired(i) && Hand.COST[h.shop[i]] <= h.elixir) {
            val u = h.shop[i]; val w = Power.unit[u * 4 + 1] - Power.unit[u * 4]; if (w > pw) { pw = w; pick = i }
        }
        if (pick >= 0) return Turn(Turn.Kind.BUY, pick)

        losses(h, mask)
        val fadeK = if (h.battle) p.fight else ((h.left - p.tail) / p.fade).coerceIn(0f, 1f)
        val rd = (if (h.battle) h.round + 1 else h.round).coerceIn(1, 8) - 1
        val near = if (aim == 0f) 0 else if (h.merges < 20) 20 - h.merges else if (h.merges < 45) 45 - h.merges else 99
        val price = p.price[rd] * fadeK * bold * (if (aim != 0f && near <= aimAt) 1f + aim else 1f) * (if (h.hp <= 3 && deploy) p.danger else 1f)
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
                val g = Hand.refund(h.id[k], h.star[k]); if (loss[k] > (price + p.merge * price) * (useful(h.elixir, g) + extra(h, k))) continue
                sum += g
                if (g >= need && loss[k] < bl) { bl = loss[k]; b = k }
                val r = loss[k] / g; if (r < cr) { cr = r; cheapest = k }
            }
            if (b >= 0) return Turn(Turn.Kind.SELL, b)
            if (cheapest >= 0 && sum >= need) return Turn(Turn.Kind.SELL, cheapest)
        }

        // Прокрутка: карточка без пары. Одиночка потом продаётся на каплю дешевле.
        // Пора ли за дорогими: Босс-бандиткой и танками.
        val big = h.round >= (if (wealthy) minOf(3, bossFrom) else bossFrom)
        val free = room || !benchFull; val cheap = p.cheap * (if (h.round <= 3) p.cheapEarly else 1f)
        if (free && spin) {
            var b = -1; var bs = -1e9f
            for (i in 0..2) if (h.shop[i] == Hand.MYSTERY && h.cost(i) <= h.elixir) {
                // Под закрытой карточкой в среднем войско дороже трёх: теряем на ней меньше, чем на любой другой.
                val s = -cheap * (1f - rich) * (3f - .7f) + p.strong * AVG2; if (s > bs) { bs = s; b = i }
            } else if (h.shop[i] >= 0 && Hand.COST[h.shop[i]] <= h.elixir) {
                val u = h.shop[i]; val s = -cheap * (1f - rich) * (Hand.COST[u] - (if (Hand.refund(u, 1) >= Hand.COST[u]) 1 else 0)) + p.strong * Power.unit[u * 4 + 1] + wish(h, u) + mate(h, u) + seed(h, u) + heavyBuy(h, u) + (if (u == carry && copies(h, u) == 0) carryBuy else 0f) + (if (fav shr u and 1L == 1L) p.team * ((h.elixir - Hand.COST[u] - 4f) / 6f).coerceIn(0f, 1f) else 0f) + (if (u == BOSS && big) bossBuy else if (tankBuy > 0f && big && fav shr u and 1L == 1L && u in TANK && copies(h, u) == 0) tankBuy else 0f)
                if (s > bs) { bs = s; b = i }
            }
            if (b >= 0) return Turn(Turn.Kind.BUY, b)
        }
        if (!spin) {
            // Круг окончен, а место на поле пустое и поставить некого: купленная карточка сама встанет на поле.
            if (room && h.left > .5f) { var b = -1; for (i in 0..2) if (h.shop[i] >= 0 && Hand.COST[h.shop[i]] <= h.elixir && (b < 0 || Power.unit[h.shop[i] * 4] > Power.unit[h.shop[b] * 4])) b = i; if (b >= 0) return Turn(Turn.Kind.BUY, b) }
            if (lastBuy > 0f && h.round <= lastTill && h.left > 1.6f && !benchFull && !room && h.n < Hand.MAX) lastCard(h, mask)?.let { return it }
            return Turn(Turn.Kind.WAIT)
        }
        // Нет места или денег: продаём то, что дешевле всего обойдётся составу — в пересчёте на пользу от продажи.
        var min = 9; for (i in 0..2) if (h.shop[i] != -1) min = minOf(min, h.cost(i))
        val place = if (free) 0f else p.slot
        // Лишних нет: каждый проданный — дыра на поле. Цифра эликсира иногда отстаёт на каплю, и тогда новой карточки не купить: в эмуляторе бот так отдал
        // последних Гоблинов и вышел впятером из шести, а на записи 0.24.0 — в шестом раунде с пустой скамейкой. Поэтому продаём с запасом.
        val thin = if (h.battle || hole == 0) 0 else { var c = 0; for (i in 0 until h.n) if (!h.stuck[i]) c++; if (c <= h.cap) hole else 0 }
        var b = -1; var br = Float.MAX_VALUE
        for (k in 0 until h.n) if (sellable(h, k)) {
            val g = Hand.refund(h.id[k], h.star[k]); val q = useful(h.elixir, g) + place + extra(h, k)
            if (q <= 0f || loss[k] > price * q) continue
            if (h.elixir + g < min + thin && free) continue
            val r = loss[k] / q; if (r < br) { br = r; b = k }
        }
        if (b >= 0) return Turn(Turn.Kind.SELL, b)
        if (min < 9) {
            // Одной продажи на карточку не хватит: продаём самых ненужных по очереди, если вместе они её окупят. Раньше бот с одной каплей и тремя лишними войсками стоял весь раунд.
            val stir = if (!h.battle && h.left > stirLeft) stirK else 1f
            var e = h.elixir; var first = -1; var used = 0
            while (e < min + thin) {
                var c = -1; var cr = Float.MAX_VALUE
                for (k in 0 until h.n) if (used shr k and 1 == 0 && sellable(h, k)) { val g = Hand.refund(h.id[k], h.star[k]); if (g <= 0) continue; val r = loss[k] / g; if (r <= price * stir && r < cr) { cr = r; c = k } }
                if (c < 0) break
                if (first < 0) first = c; used = used or (1 shl c); e += Hand.refund(h.id[c], h.star[c])
            }
            if (e >= min + thin && first >= 0) return Turn(Turn.Kind.SELL, first)
        }
        // Крутить не на что: пустое место на поле занимаем сразу, а не в последние секунды.
        if (room) lineUp(h, mask, true, spin)?.let { return it }
        return Turn(Turn.Kind.WAIT)
    }

    /** Круг окончен, капли остались: карточка, которая прямо сейчас усилит поле хотя бы на [lastBuy] за каплю. 0 — не ищем. */
    @JvmField var lastBuy = 0f
    @JvmField var lastTill = 8
    private fun lastCard(h: Hand, mask: Int): Turn? {
        val now = power(h, mask); var b = -1; var bs = lastBuy
        for (i in 0..2) { val u = h.shop[i]; if (u < 0 || h.cost(i) > h.elixir) continue
            h.add(u, 1, false); val g = (power(h, best(h)) - now) / Hand.COST[u]; h.n--
            if (g > bs) { bs = g; b = i } }
        return if (b >= 0) Turn(Turn.Kind.BUY, b) else null
    }

    /** Кого со скамейки поставить на свободное место поля прямо сейчас. -1 — некого. */
    fun put(h: Hand): Int { far = false; return put0(h) }
    private fun put0(h: Hand): Int = if (h.battle || h.onField() >= h.cap) -1 else lineUp(h, best(h), true, true)?.a ?: -1

    /** Что продать, пока вылетают новые карточки: готовое 2★, которое составу почти не нужно. -1 — ничего. */
    fun cash(h: Hand): Int {
        far = true; core = best(h); losses(h, core); top = (h.left - p.tail).coerceAtLeast(0f) * p.spend + 3f
        val price = p.price[h.round.coerceIn(1, 8) - 1] * ((h.left - p.tail) / p.fade).coerceIn(0f, 1f) * bold * (if (h.hp <= 3) p.danger else 1f)
        var b = -1; var br = Float.MAX_VALUE
        for (k in 0 until h.n) if (h.star[k] >= 2 && sellable(h, k)) { val r = loss[k] / (useful(h.elixir, Hand.refund(h.id[k], h.star[k])) + h.tip(k) * tipK).coerceAtLeast(.1f); if (r <= price && r < br) { br = r; b = k } }
        return b
    }

    /**
     * Что продать, не дожидаясь новых карточек: скамейка полная, и следующим ходом всё равно придётся освобождать место. -1 — ничего.
     * Пока карточки вылетают, купить нельзя, поэтому такая продажа не стоит времени.
     */
    fun ahead(h: Hand): Int {
        if (h.battle.not() && h.onField() < h.cap || h.onBench() < 5) return if (h.battle || h.elixir > 2) -1 else cash(h)
        far = !h.battle; val m = best(h); core = m; losses(h, m); top = if (h.battle) 999f else (h.left - p.tail).coerceAtLeast(0f) * p.spend + 3f
        val fadeK = if (h.battle) p.fight else ((h.left - p.tail) / p.fade).coerceIn(0f, 1f)
        val price = p.price[(if (h.battle) h.round + 1 else h.round).coerceIn(1, 8) - 1] * fadeK * (if (h.hp <= 3 && !h.battle) p.danger else 1f)
        var b = -1; var br = Float.MAX_VALUE
        for (k in 0 until h.n) if (sellable(h, k) && !(keepBest && m shr k and 1 == 1)) {
            // Одиночка может оказаться парой новой карточке: 3 из 24.
            val q = useful(h.elixir, Hand.refund(h.id[k], h.star[k])) + p.slot + extra(h, k); val l = loss[k] + (if (h.star[k] == 1) .125f * p.merge * price * 2f else 0f)
            if (l > price * q) continue
            val r = l / q; if (r < br) { br = r; b = k }
        }
        return b
    }

    /** Насколько сильнее станет лучший состав, если к свойству [t] прибавится единица: столько стоит метка этого свойства. */
    fun traitGain(h: Hand, t: Int): Float {
        if (h.n == 0 || t !in 0..11 || h.gift shr t and 1 == 1) return 0f
        far = false; val was = power(h, best(h)); h.gift = h.gift or (1 shl t); val now = power(h, best(h)); h.gift = h.gift and (1 shl t).inv(); return now - was
    }

    /** Какое войско со скамейки составу нужно меньше всех: его место понадобилось для награды. -1 — продавать некого. */
    fun spare(h: Hand): Int {
        losses(h, best(h), dig = false); var b = -1
        for (k in 0 until h.n) if (!h.field[k] && !h.stuck[k] && (b < 0 || loss[k] < loss[b])) b = k
        return b
    }

    /** 3★ в последние десять секунд не продаём: на прокрутку вырученного уже нет времени (в симуляторе это ничего не стоит: +0,002 ± 0,010). */
    private fun sellable(h: Hand, k: Int) = !h.stuck[k] && k != edge && !(h.battle && h.field[k]) && !(h.star[k] >= 3 && !h.battle && h.left < 10f) &&
        !(hold3 && h.star[k] >= 3 && h.field[k] && !h.battle) && !(core != 0 && core shr k and 1 == 1 && h.star[k] >= (if (h.round >= iron2 && (!(h.elixir < 2 && h.left > ease) || (h.round >= ironTank && h.id[k] in TANK))) 2 else if (h.round >= iron3) 3 else 9))
    /**
     * Состав, который бережём: войска от 3★ в нём не продаём с раунда [iron3], 2★ — с раунда [iron2]. На записи 0.18.0 бот продал Принцессу 3★ за 15 капель,
     * и до боя сила к прежней не вернулась. В самоигре запрет сам по себе стоит +0,01…0,03 места, после переобучения с ним — уже ничего.
     */
    private var core = 0
    @JvmField var iron3 = 99
    /** 3★ на поле не продаём ради эликсира, даже если расчёт предпочёл ему 1★ со свойством. */
    @JvmField var hold3 = false
    @JvmField var iron2 = 99
    /** Эликсир кончился, а до боя больше стольких секунд: слабейшее 2★ всё же можно продать, иначе бот простоит полраунда. */
    @JvmField var ease = 99f
    /** С этого раунда танков сборки 2★ не продаём даже ради прокрутки с пустым кошельком. */
    @JvmField var ironTank = 99

    /** Выставить лучший состав: на свободное место или вместо того, кто в него не вошёл. */
    private fun lineUp(h: Hand, mask: Int, room: Boolean, spin: Boolean): Turn? {
        var put = -1; var pw = -1f; var out = -1; var ow = Float.MAX_VALUE
        for (i in 0 until h.n) {
            val w = Power.unit[h.id[i] * 4 + h.star[i] - 1]; val inside = mask shr i and 1 == 1
            // Чучело ставит сам бот: места бойца оно не занимает.
            if (!h.field[i] && inside && w > pw && !h.stuck[i]) { pw = w; put = i }
            if (h.field[i] && !inside && !h.stuck[i] && w < ow) { ow = w; out = i }
        }
        if (put < 0) return null
        if (room) return Turn(Turn.Kind.PUT, put)
        if (spin || out < 0) return null
        return Turn(Turn.Kind.SWAP, put, out)
    }
}
