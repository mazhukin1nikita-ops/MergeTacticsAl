package com.mergetacticsai.live

import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.Host

/** Всё, что экрану «Бот играет обычный бой» нужно от телефона. */
interface Phone {
    val capture: Boolean; val access: Boolean; val running: Boolean; val state: String
    fun askCapture(); fun askAccess(); fun openGame(); fun share()
    fun start(deck: List<String>, foe: List<String>?, level: String); fun stop(); fun forgetScreen()
    fun log(): List<String>; fun sight(): Pair<String, String>?; fun score(): IntArray
    fun load(k: String): String; fun save(k: String, v: String)
}

/** Мост страницы assets/live/index.html: на вход «команда|аргументы», на выход JSON. Android не нужен. */
class LiveHost(cards: String, private val phone: Phone) {
    companion object {
        /** С этой колодой бот с его неидеальным зрением сыграл в симуляторе лучше всего (tools/live/Blind.kt). */
        const val BEST = "Мегарыцарь"
        /** Доля побед у «Любителя» по колодам, проценты. */
        val POWER = mapOf("Мегарыцарь" to 92, "Бочка гоблинов" to 79, "Арбалет" to 50, "П.Е.К.К.А. у моста" to 40, "Голем" to 39, "Шахтёр и Яд" to 35, "Гончая и Шар" to 31, "Королевские кабаны" to 28, "Королевский гигант" to 26, "Кладбище" to 25, "Хог 2.6" to 24, "Гигант и Ночная ведьма" to 17)
    }
    private val book = CardBook(cards)
    private fun q(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ") + "\""
    private fun cards(s: String) = s.split(' ').filter { it in book.cardIx }.distinct()
    var deck = cards(phone.load("deck")).takeIf { it.size == 8 } ?: cards(Host.DECKS.getValue(BEST)); private set
    var foe = cards(phone.load("foe")).takeIf { it.size == 8 }; private set
    var level = phone.load("level").takeIf { l -> Host.RIVALS.any { it.key == l } } ?: "hard"; private set

    fun receive(cmd: String): String { val z = cmd.split('|')
        when (z[0]) {
            "init" -> return init()
            "deck" -> cards(z[1]).takeIf { it.size == 8 }?.let { deck = it; phone.save("deck", it.joinToString(" ")) }
            "foe" -> { foe = cards(z[1]).takeIf { it.size == 8 }; phone.save("foe", foe?.joinToString(" ") ?: "") }
            "level" -> if (Host.RIVALS.any { it.key == z[1] }) { level = z[1]; phone.save("level", level) }
            "capture" -> phone.askCapture(); "access" -> phone.askAccess(); "game" -> phone.openGame(); "share" -> phone.share(); "forget" -> phone.forgetScreen()
            "start" -> if (phone.capture && phone.access) { phone.start(deck, foe, level); if (z.getOrNull(1) == "game") phone.openGame() }
            "stop" -> phone.stop()
            "sight" -> { val s = phone.sight() ?: return "{}"; return "{\"img\":${q(s.first)},\"d\":${s.second}}" }
        }
        return status()
    }
    private fun init(): String { val b = StringBuilder("{\"cards\":["); book.cards.forEachIndexed { i, c -> if (i > 0) b.append(','); b.append("{\"key\":${q(c.key)},\"name\":${q(c.name)},\"icon\":${q(c.icon)},\"cost\":${c.cost}}") }
        b.append("],\"decks\":["); Host.DECKS.entries.forEachIndexed { i, e -> if (i > 0) b.append(','); b.append("{\"name\":${q(e.key)},\"cards\":${q(e.value)},\"win\":${POWER[e.key] ?: -1}}") }
        b.append("],\"levels\":["); Host.RIVALS.forEachIndexed { i, r -> if (i > 0) b.append(','); b.append("{\"key\":${q(r.key)},\"title\":${q(r.title)}}") }
        return b.append("],\"deck\":${q(deck.joinToString(" "))},\"foe\":${q(foe?.joinToString(" ") ?: "")},\"level\":${q(level)},\"s\":${status()}}").toString() }
    private fun status(): String { val s = phone.score(); return "{\"cap\":${phone.capture},\"acc\":${phone.access},\"run\":${phone.running},\"state\":${q(phone.state)},\"score\":[${s.joinToString(",")}],\"log\":[${phone.log().joinToString(",") { q(it) }}]}" }
}
