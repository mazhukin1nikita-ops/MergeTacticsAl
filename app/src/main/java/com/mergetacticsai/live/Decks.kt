package com.mergetacticsai.live

import com.mergetacticsai.duel.CardBook

/**
 * Какими колодами играют люди: assets/live/decks.txt, посчитано tools/decks по боям высших лиг. Почти все играют известными колодами, поэтому
 * по трём узнанным картам остальные пять угадываются на три четверти. Бот не верит догадке как факту: она лишь склоняет выбор имени, когда зрение сомневается.
 */
class Decks(text: String, private val book: CardBook) {
    private val lines = text.trim().split('\n'); private val keys = lines[0].trim().split(' ').map { book.cardIx[it] ?: -1 }
    private val count = FloatArray(lines.size - 1); private val cards = Array(lines.size - 1) { i -> val z = lines[i + 1].trim().split(' '); count[i] = z[0].toFloat(); IntArray(z.size - 1) { keys[z[it + 1].toInt()] } }
    val size get() = cards.size
    /** Во сколько раз реже встречается колода, в которой нет уже виденной карты: зрение тоже ошибается, поэтому не в бесконечность. */
    @JvmField var miss = .04f
    /** Насколько список склоняет выбор имени и сколько самое большее; как дорого обходится карта, которой в нём нет. Меньше нуля — как у списка колод высших лиг. */ @JvmField var pull = -1f; @JvmField var hold = -1f; @JvmField var price = .5f

    /** Сколько из виденных карт не влезает даже в самую похожую колоду списка. */
    fun odd(seen: Collection<Int>) = seen.size - (cards.maxOfOrNull { d -> seen.count { it in d } } ?: 0)

    /** Насколько вероятна каждая карта у соперника, если карты [seen] уже видели. */
    fun guess(seen: Collection<Int>): FloatArray { val p = FloatArray(book.cards.size); var all = 0f; val base = FloatArray(p.size)
        for (i in cards.indices) { var w = count[i]; for (c in seen) if (c !in cards[i]) w *= miss; all += w; for (c in cards[i]) if (c >= 0) { p[c] += w; base[c] += count[i] } }
        val sum = count.sum(); // Своя, нигде не виденная колода тоже возможна: чем хуже совпадение, тем меньше веры списку.
        val own = sum * Math.pow(miss.toDouble() * 2, seen.size.toDouble()).toFloat() * .3f
        for (c in p.indices) p[c] = (p[c] + own * base[c] / sum) / (all + own); return p }
}
