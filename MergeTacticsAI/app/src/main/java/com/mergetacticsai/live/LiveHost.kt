package com.mergetacticsai.live

import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.Host

/** Всё, что экрану «Бот играет обычный бой» нужно от телефона. */
interface Phone {
    val capture: Boolean; val access: Boolean; val running: Boolean; val state: String
    fun askCapture(); fun askAccess(); fun openGame(); fun share()
    fun start(foe: List<String>?, level: String); fun stop(); fun forgetScreen()
    fun log(): List<String>; fun sight(): Pair<String, String>?; fun score(): IntArray
    fun load(k: String): String; fun save(k: String, v: String)
}

/** Мост страницы assets/live/index.html: на вход «команда|аргументы», на выход JSON. Android не нужен. */
class LiveHost(cards: String, private val phone: Phone) {
    companion object {
        /** Колоды, которые можно поставить боту в игре, и сколько боёв из 100 он с ними берёт у «Любителя» в симуляторе (Fin в tools/live/Blind.kt). */
        val TIPS = listOf(
            Tip("Мегарыцарь", Host.DECKS.getValue("Мегарыцарь"), 91),
            Tip("Бочка гоблинов", Host.DECKS.getValue("Бочка гоблинов"), 77),
            Tip("Бур и Хижина, как сейчас", "goblin_drill spear_goblins arrows magic_archer goblin_hut bomber skeletons knight", 52),
            Tip("Кладбище и Яд, из видео", "graveyard poison knight little_prince tesla skeletons ice_spirit barb_barrel", 51),
            Tip("Бур и Пустота, из видео", "goblin_drill knight snowball void bomber fire_spirit skeletons cannon", 45),
        )
    }
    class Tip(val name: String, val cards: String, val win: Int)
    private val book = CardBook(cards)
    private fun q(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ") + "\""
    private fun cards(s: String) = s.split(' ').filter { it in book.cardIx }.distinct()
    var foe = cards(phone.load("foe")).takeIf { it.size == 8 }; private set
    var level = phone.load("level").takeIf { l -> Host.RIVALS.any { it.key == l } } ?: "hard"; private set

    fun receive(cmd: String): String { val z = cmd.split('|')
        when (z[0]) {
            "init" -> return init()
            "foe" -> { foe = cards(z[1]).takeIf { it.size == 8 }; phone.save("foe", foe?.joinToString(" ") ?: "") }
            "level" -> if (Host.RIVALS.any { it.key == z[1] }) { level = z[1]; phone.save("level", level) }
            "capture" -> phone.askCapture(); "access" -> phone.askAccess(); "game" -> phone.openGame(); "share" -> phone.share(); "forget" -> phone.forgetScreen()
            "start" -> if (phone.capture && phone.access) { phone.start(foe, level); if (z.getOrNull(1) == "game") phone.openGame() }
            "stop" -> phone.stop()
            "sight" -> { val s = phone.sight() ?: return "{}"; return "{\"img\":${q(s.first)},\"d\":${s.second}}" }
        }
        return status()
    }
    private fun init(): String { val b = StringBuilder("{\"cards\":["); book.cards.forEachIndexed { i, c -> if (i > 0) b.append(','); b.append("{\"key\":${q(c.key)},\"name\":${q(c.name)},\"icon\":${q(c.icon)},\"cost\":${c.cost}}") }
        b.append("],\"tips\":["); TIPS.forEachIndexed { i, e -> if (i > 0) b.append(','); b.append("{\"name\":${q(e.name)},\"cards\":${q(e.cards)},\"win\":${e.win}}") }
        b.append("],\"decks\":["); Host.DECKS.entries.forEachIndexed { i, e -> if (i > 0) b.append(','); b.append("{\"name\":${q(e.key)},\"cards\":${q(e.value)}}") }
        b.append("],\"levels\":["); Host.RIVALS.forEachIndexed { i, r -> if (i > 0) b.append(','); b.append("{\"key\":${q(r.key)},\"title\":${q(r.title)}}") }
        return b.append("],\"foe\":${q(foe?.joinToString(" ") ?: "")},\"level\":${q(level)},\"s\":${status()}}").toString() }
    private fun status(): String { val s = phone.score(); return "{\"cap\":${phone.capture},\"acc\":${phone.access},\"run\":${phone.running},\"state\":${q(phone.state)},\"score\":[${s.joinToString(",")}],\"log\":[${phone.log().joinToString(",") { q(it) }}]}" }
}
