package com.mergetacticsai.strategy

/** Карточка магазина глазами прокрутки. cost — цена (3, если не прочитана). prefer — брать раньше других (гоблины в начале, сборка в конце). */
data class SpinCard(val index: Int, val id: String?, val cost: Int, val affordable: Boolean, val arrow: Boolean, val inBuild: Boolean, val prefer: Int = 0)

/** Войско на скамейке. pair — такая же карточка со стрелкой лежит в магазине: продавать его нельзя. keep — в круге не продаём, [loose] — кроме случая, когда без этого не хватит эликсира на слияние или круг встал. */
data class SpinUnit(val slot: Int, val id: String?, val cost: Int, val stars: Int, val inBuild: Boolean, val pair: Boolean = false, val keep: Boolean = false, val loose: Boolean = false)

sealed class SpinAction {
    abstract val reason: String
    data class Buy(val index: Int, override val reason: String) : SpinAction()
    data class Sell(val slot: Int, override val reason: String) : SpinAction()
    /** Продать прямо с поля: [cell] — номер клетки. */
    data class SellField(val cell: Int, override val reason: String) : SpinAction()
    data class Wait(override val reason: String) : SpinAction()
}

/**
 * Прокрутка магазина. Любая покупка меняет все три карточки, поэтому «крутить» — значит покупать.
 * Продажа одиночки возвращает цену минус 1, то есть одна прокрутка стоит 1 эликсир, а слияние возвращает 1–2.
 * Отсюда порядок: слияние → войско сборки → прокрутка дешёвой карточкой; лишние продаются, когда мешают или нужен эликсир.
 */
object SpinPlanner {
    /** Сколько эликсира оставлять на прокрутку, покупая вторую и следующие копии для сборки (подобрано в tools/sim/Economy.kt). */
    private const val RESERVE = 4

    /** Сколько эликсира вернёт продажа: стоимость всех копий минус 1. */
    fun refund(cost: Int, stars: Int): Int = cost * (1 shl (stars.coerceIn(1, 4) - 1)) - 1

    /** Гоблин-копейщик продаётся дороже: +1 за каждую звезду (по записям каток: 1★ — 2, 2★ — 5). Крутить им бесплатно. */
    fun refund(u: SpinUnit): Int = refund(u.cost, u.stars) + if (u.id == "spear_goblin") u.stars.coerceIn(1, 4) else 0

    /** Сколько слияний за матч закрывают задание целиком (3 → 20 → 45). */
    const val MERGE_GOAL = 45

    /**
     * Круг слияний для первых раундов: сборку ещё не бережём, главное — крутить магазин. Каждая покупка без пары теряет 1 эликсир
     * (карточка продаётся на 1 дешевле), каждая с парой приносит 1–2 и двигает задание. Поэтому держим как можно больше РАЗНЫХ одиночек:
     * с ними чаще выпадает пара, — а деньги берём с готовых 2★, и со скамейки, и с поля, даже из сборки.
     * [deep] — можно продать двух одиночек ради одной прокрутки (с 4-го раунда). [saveField] — раунд скоро кончится: с поля больше не продаём, иначе в бой выйдем неполным составом. null — крутить больше нечем.
     */
    fun cycle(cards: List<SpinCard>, bench: List<SpinUnit?>, field: List<SpinUnit>, elixir: Int?, room: Boolean, saveField: Boolean = false, deep: Boolean = false): SpinAction? {
        val e = elixir ?: 0
        val free = room || bench.any { it == null }
        val arrows = cards.filter { it.arrow }
        arrows.filter { it.affordable }.maxWithOrNull(compareBy({ it.prefer }, { it.cost }))?.let { return SpinAction.Buy(it.index, "слияние") }

        class S(val u: SpinUnit, val onField: Boolean) { val gain = refund(u) }
        val own = bench.filterNotNull().map { S(it, false) } + (if (saveField) emptyList() else field.map { S(it, true) })
        // 3★ не трогаем. Две одинаковые 2★ сами станут 3★, но и по отдельности 2★ — это деньги.
        val cash = own.filter { it.u.stars == 2 && !it.u.keep }
            .sortedWith(compareBy({ it.u.inBuild }, { it.onField }, { -it.gain }))
        // Одиночки: сначала лишние и те, что мешают на скамейке. Пару из магазина не продаём.
        val singles = own.filter { it.u.stars == 1 && !it.u.pair && !it.u.keep }
            .sortedWith(compareBy({ it.u.inBuild }, { it.onField }, { -it.gain }))
        fun sell(s: S, why: String) = if (s.onField) SpinAction.SellField(s.u.slot, why) else SpinAction.Sell(s.u.slot, why)

        // Пара есть, а эликсира нет: продаём то, чего хватит за раз, иначе — самое дорогое.
        arrows.minByOrNull { it.cost }?.let { c ->
            val all = cash + singles
            if (all.isNotEmpty() && e + all.sumOf { it.gain } >= c.cost)
                return sell(all.firstOrNull { e + it.gain >= c.cost } ?: all.maxByOrNull { it.gain }!!, "нужен эликсир на слияние")
            // Без оберегаемого гоблина не хватает: слияние важнее.
            own.filter { it.u.keep && it.u.loose && !it.u.pair && e + it.gain >= c.cost }.minByOrNull { it.gain }?.let { return sell(it, "нужен эликсир на слияние") }
        }
        val roll = cards.filter { it.affordable && !it.arrow }.minWithOrNull(compareBy({ -it.prefer }, { it.cost }, { !it.inBuild }))
        if (roll != null && free) return SpinAction.Buy(roll.index, "круг: ищу пару")
        val cheapest = cards.minOfOrNull { it.cost } ?: return null
        cash.firstOrNull { !free || e + it.gain >= cheapest }?.let { return sell(it, "круг: продаю 2★ — эликсир на прокрутку") }
        singles.firstOrNull { !free || e + it.gain >= cheapest }?.let { return sell(it, "круг: меняю одиночку на новую карточку") }
        // Все три карточки дорогие, одной продажи мало: с четырьмя и более одиночками продаём две.
        if (deep && singles.size >= 4 && e + singles[0].gain + singles[1].gain >= cheapest) return sell(singles.take(2).maxByOrNull { it.gain }!!, "круг: коплю на новую карточку")
        // Встали, а время есть: отпускаем самое дешёвое 2★ сборки, у которого есть замена, — прокрутка принесёт больше.
        return own.filter { it.u.keep && it.u.loose && it.u.stars == 2 && e + it.gain >= cheapest }.minByOrNull { it.gain }?.let { sell(it, "круг встал: продаю 2★ сборки") }
    }

    /**
     * Продать 2★, не дожидаясь, пока после покупки вылетят новые карточки: деньги всё равно понадобятся, а это экономит до секунды.
     */
    fun quickCash(bench: List<SpinUnit?>, field: List<SpinUnit>): SpinAction? {
        bench.filterNotNull().filter { it.stars == 2 && !it.keep }.minByOrNull { it.inBuild }?.let { return SpinAction.Sell(it.slot, "круг: продаю 2★ — эликсир на прокрутку") }
        return field.filter { it.stars == 2 && !it.keep }.minByOrNull { it.inBuild }?.let { SpinAction.SellField(it.slot, "круг: продаю 2★ — эликсир на прокрутку") }
    }

    /**
     * [bench] — ровно 5 слотов, null — пусто. [copies] — сколько копий каждого войска уже есть (2★ = 2, 3★ = 4), вместе с полем.
     * [elixir] — null, если не прочитан. [field] — войска на поле (slot — номер клетки). [late] — раунд почти кончился:
     * поле ради одной прокрутки уже не трогаем, иначе место может остаться пустым.
     */
    fun decide(
        cards: List<SpinCard>, bench: List<SpinUnit?>, copies: Map<String, Int>, elixir: Int?,
        field: List<SpinUnit> = emptyList(), late: Boolean = false,
    ): SpinAction {
        // Эликсир не прочитан — считаем, что осталось 2: лучше продать лишнего, чем стоять весь раунд.
        val e = elixir ?: 2
        // Лишние на поле: не из сборки и не половина пары, которая сейчас лежит в магазине. Сначала 2★ — они дают больше.
        val idle = field.filter { !it.inBuild && !it.pair && !it.keep }.sortedWith(compareByDescending<SpinUnit> { it.stars }.thenBy { it.cost })
        val free = bench.count { it == null }
        val spare = bench.filterNotNull().filter { !it.inBuild && !it.pair && !it.keep }
            // Сначала 2★ и выше (больше эликсира), затем дорогие одиночки: дешёвые чаще находят пару.
            .sortedWith(compareByDescending<SpinUnit> { it.stars }.thenByDescending { it.cost })

        cards.filter { it.arrow && it.affordable }
            .minWithOrNull(compareBy({ !it.inBuild }, { if (it.inBuild) -it.cost else it.cost }))
            ?.let { return SpinAction.Buy(it.index, "слияние") }

        // На слияние не хватает: продаём со скамейки (сначала лишних, затем сборку), если этого хватит за одну-две продажи.
        val any = spare + bench.filterNotNull().filter { it.inBuild && !it.pair && !it.keep }.sortedWith(compareByDescending<SpinUnit> { it.stars }.thenByDescending { it.cost })
        cards.filter { it.arrow }.minByOrNull { it.cost - (if (it.inBuild) 2 else 0) }?.let { c ->
            if (any.isNotEmpty() && e + any.take(2).sumOf { refund(it) } >= c.cost)
                return SpinAction.Sell(any.first().slot, "нужен эликсир на слияние")
        }
        // Со скамейки не хватает — добираем с поля. Войско должно окупиться: слитое сильнее проданного или нужно сборке.
        cards.filter { (it.arrow || (it.inBuild && (copies[it.id] ?: 0) == 0)) && !it.affordable }
            .sortedWith(compareBy({ !it.arrow }, { !it.inBuild }, { it.cost })).forEach { c ->
                val worth = c.cost * (if (c.arrow) 2 else 1)
                // Незнакомое войско (id = null) может оказаться дорогим: продаём его только ради слияния.
                val sell = idle.filter { it.cost * (1 shl (it.stars - 1)) < worth + (if (c.inBuild) 2 else 0) && (c.arrow || it.id != null) &&
                    // Эликсир неизвестен — рискуем только 2★ и только ради слияния: одиночка может не покрыть цену, и место останется пустым.
                    (elixir != null || (c.arrow && it.stars >= 2)) }
                val fromBench = spare.sumOf { refund(it) }
                if (sell.isNotEmpty() && e + fromBench + sell.take(2).sumOf { refund(it) } >= c.cost) {
                    val why = if (c.arrow) "нужен эликсир на слияние" else "нужен эликсир на войско сборки"
                    // Одного лишнего хватает — берём самого дешёвого из подходящих.
                    val one = sell.filter { e + refund(it) >= c.cost }.minByOrNull { refund(it) }
                    if (one != null) return SpinAction.SellField(one.slot, why)
                    return if (spare.isNotEmpty()) SpinAction.Sell(spare.first().slot, why) else SpinAction.SellField(sell.first().slot, why)
                }
            }

        val wanted = cards.filter { it.affordable && it.inBuild }
            // Сначала те, кого ещё нет, потом те, кто ближе к следующей звезде.
            .minWithOrNull(compareBy({ (copies[it.id] ?: 0) > 0 }, { -(copies[it.id] ?: 0) }))
        val affordable = wanted != null && ((copies[wanted.id] ?: 0) == 0 || elixir == null || elixir - wanted.cost >= RESERVE)
        if (wanted != null && affordable && free > 0) return SpinAction.Buy(wanted.index, "войско сборки")

        if (free == 0) {
            spare.firstOrNull()?.let { return SpinAction.Sell(it.slot, if (it.stars > 1) "продаю ${it.stars}★ не из сборки" else "скамейка полна — освобождаю место") }
            // На скамейке только сборка: жертвуем самой дешёвой одиночкой, иначе прокрутка встанет.
            bench.filterNotNull().filter { it.stars == 1 && !it.pair && !it.keep }.minByOrNull { it.cost }
                ?.let { return SpinAction.Sell(it.slot, "скамейка забита сборкой — освобождаю место") }
            return SpinAction.Wait("скамейка полна, продавать нечего")
        }

        cards.filter { it.affordable }.minWithOrNull(compareBy({ it.cost }, { -(copies[it.id] ?: 0) }))
            ?.let { return SpinAction.Buy(it.index, "прокрутка") }

        // Ничего не купить. Продаём, только если вырученного хватит на самую дешёвую карточку.
        val cheapest = cards.minOfOrNull { it.cost } ?: return SpinAction.Wait("магазин не прочитан")
        if (spare.isNotEmpty() && e + spare.sumOf { refund(it) } >= cheapest)
            return SpinAction.Sell(spare.first().slot, if (spare.first().stars > 1) "продаю ${spare.first().stars}★ не из сборки" else "эликсир на прокрутку")
        // 2★ с поля окупает прокрутку, а на его место встанет новое войско.
        if (!late) idle.firstOrNull { it.stars >= 2 && it.id != null && it.cost * (1 shl (it.stars - 1)) <= 6 && e + refund(it) >= cheapest }
            ?.let { return SpinAction.SellField(it.slot, "продаю лишнего ${it.stars}★ с поля — эликсир на прокрутку") }
        return SpinAction.Wait("эликсир кончился")
    }
}
