package com.mergetacticsai.live

import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.Host

/** Всё, что экрану «Бот играет обычный бой» нужно от телефона. */
interface Phone {
    val capture: Boolean; val access: Boolean; val running: Boolean; val state: String
    fun askCapture(); fun askAccess(); fun openGame(); fun share()
    /** [own] — колода бота, [foe] — колода соперника; null — не вписана. */ fun start(own: List<String>?, foe: List<String>?, level: String); fun stop(); fun forgetScreen()
    fun log(): List<String>; fun sight(): Pair<String, String>?; fun score(): IntArray
    fun load(k: String): String; fun save(k: String, v: String)
    /** Выбрать файл с картинками карт; сколько их уже загружено. */ fun askPics() {}; val pics: Int get() = 0
    /** Картинка с именем последнего живого соперника (JPEG в base64) или пусто; отметить, что он знает про бота, или забыть всех; сколько отмечено. */ fun rival() = ""; fun trust(on: Boolean) {}; val friends: Int get() = 0
}

/** Мост страницы assets/live/index.html: на вход «команда|аргументы», на выход JSON. Android не нужен. */
class LiveHost(cards: String, private val phone: Phone) {
    companion object {
        /** Уровень, на котором ходы выбирает модель GolemSmash. */
        const val SMASH = "smash"
        /** «Мастер», выученный на «Хоге 2.6» ([Master]). */ const val HOG = "hog"
        val LEVELS = Host.RIVALS.map { it.key to it.title } + (HOG to "Мастер · Хог") + (SMASH to "GolemSmash")
        /** Название уровня для записи боя. */ fun title(key: String) = LEVELS.firstOrNull { it.first == key }?.second ?: key
        /** Колоды, которые можно поставить боту в игре, и сколько боёв из 100 с ними берёт GolemSmash у «Сильного» с ошибками зрения (FinS в tools/live/Blind.kt: первые три — 144 боя, ±8, остальные — 48, ±14; симулятор 0.37.0). */
        val TIPS = listOf(
            Tip("Голем GolemSmash", "golem mini_pekka phoenix bomber fireball zap elite_barbarians night_witch", 65),
            Tip("Голем", Host.DECKS.getValue("Голем"), 55),
            Tip("Мегарыцарь", Host.DECKS.getValue("Мегарыцарь"), 47),
            Tip("Гигант и Ночная ведьма", Host.DECKS.getValue("Гигант и Ночная ведьма"), 40),
            Tip("П.Е.К.К.А. у моста", Host.DECKS.getValue("П.Е.К.К.А. у моста"), 40),
        )
    }
    class Tip(val name: String, val cards: String, val win: Int)
    private val book = CardBook(cards)
    private fun q(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ") + "\""
    private fun cards(s: String) = s.split(' ').filter { it in book.cardIx }.distinct()
    var foe = cards(phone.load("foe")).takeIf { it.size == 8 }; private set
    var own = cards(phone.load("own")).takeIf { it.size == 8 }; private set
    var level = phone.load("mind").takeIf { l -> LEVELS.any { it.first == l } } ?: SMASH; private set

    /** Показывать ли поверх игры эликсир и карты соперника. */ var panel = phone.load("panel") != "0"; private set

    fun receive(cmd: String): String { val z = cmd.split('|')
        when (z[0]) {
            "init" -> { fresh(); return init() }
            "foe" -> { val was = foe; foe = cards(z[1]).takeIf { it.size == 8 }; phone.save("foe", foe?.joinToString(" ") ?: ""); if (foe != was) again() }
            "own" -> { val was = own; own = cards(z[1]).takeIf { it.size == 8 }; phone.save("own", own?.joinToString(" ") ?: ""); if (own != was) again() }
            "level" -> if (LEVELS.any { it.first == z[1] }) { val was = level; level = z[1]; phone.save("mind", level); fresh(); if (level != was) again() }
            "capture" -> phone.askCapture(); "access" -> phone.askAccess(); "game" -> phone.openGame(); "share" -> phone.share(); "forget" -> phone.forgetScreen()
            "start" -> if (phone.capture && phone.access) { fresh(); phone.start(own, foe, level); if (z.getOrNull(1) == "game") phone.openGame() }
            "stop" -> phone.stop(); "pics" -> phone.askPics(); "trust" -> phone.trust(z.getOrNull(1) != "0")
            "who" -> return "{\"img\":${q(phone.rival())},\"n\":${phone.friends}}"
            "panel" -> { panel = z[1] != "0"; phone.save("panel", if (panel) "1" else "0") }
            "sight" -> { val s = phone.sight() ?: return "{}"; return "{\"img\":${q(s.first)},\"d\":${s.second}}" }
        }
        return status()
    }
    /** Уровень и колоды бот берёт при запуске. Сменили на ходу — запускаем заново, иначе он доиграет на прежних: так два боя «на GolemSmash» 30.12 сыграл «Мастер · Хог». */
    private fun again() { if (phone.running && phone.capture && phone.access) phone.start(own, foe, level) }
    /** Колоду, которую бот сам прочитал с экрана, берём и сюда. */
    private fun fresh() { cards(phone.load("own")).takeIf { it.size == 8 }?.let { own = it } }
    private fun init(): String { val b = StringBuilder("{\"cards\":["); book.cards.forEachIndexed { i, c -> if (i > 0) b.append(','); b.append("{\"key\":${q(c.key)},\"name\":${q(c.name)},\"icon\":${q(c.icon)},\"cost\":${c.cost}}") }
        b.append("],\"tips\":["); TIPS.forEachIndexed { i, e -> if (i > 0) b.append(','); b.append("{\"name\":${q(e.name)},\"cards\":${q(e.cards)},\"win\":${e.win}}") }
        b.append("],\"decks\":["); Host.DECKS.entries.forEachIndexed { i, e -> if (i > 0) b.append(','); b.append("{\"name\":${q(e.key)},\"cards\":${q(e.value)}}") }
        b.append("],\"levels\":["); LEVELS.forEachIndexed { i, r -> if (i > 0) b.append(','); b.append("{\"key\":${q(r.first)},\"title\":${q(r.second)}}") }
        return b.append("],\"foe\":${q(foe?.joinToString(" ") ?: "")},\"own\":${q(own?.joinToString(" ") ?: "")},\"level\":${q(level)},\"panel\":$panel,\"s\":${status()}}").toString() }
    private fun status(): String { val s = phone.score(); return "{\"cap\":${phone.capture},\"acc\":${phone.access},\"run\":${phone.running},\"pics\":${phone.pics},\"state\":${q(phone.state)},\"score\":[${s.joinToString(",")}],\"log\":[${phone.log().joinToString(",") { q(it) }}]}" }
}
