package com.mergetacticsai.strategy

/**
 * Бот проверяет сам себя: какие жесты не срабатывают, где он зациклился, сколько стоял с эликсиром на руках
 * и какие бои кончились не так, как предсказывал симулятор. Итог пишется в журнал после катки и попадает в запись —
 * по нему и правятся ошибки. Чистая логика без Android.
 */
class SelfCheck {
    private class Tally { var ok = 0; var fail = 0 }
    private val acts = LinkedHashMap<String, Tally>()
    /** Неудачи подряд по одной цели в этом раунде: «вид:цель» → сколько. */
    private val streak = HashMap<String, Int>()
    private val loops = LinkedHashSet<String>()
    private var idleMs = 0L; private var idleFrom = 0L; private var idleElixir = 0
    private val unspent = ArrayList<Pair<Int, Int>>()

    private class Fight(val round: Int, val hp: Int, val chance: Float?, val own: String, val foe: String)
    private var fight: Fight? = null
    /** Сколько здоровья отнял последний бой. */
    var lastLost = 0; private set
    private var won = 0; private var lost = 0; private var known = 0; private var right = 0
    private val odd = ArrayList<String>()

    fun clear() {
        acts.clear(); streak.clear(); loops.clear(); idleMs = 0; idleFrom = 0; idleElixir = 0; unspent.clear()
        fight = null; won = 0; lost = 0; known = 0; right = 0; odd.clear()
    }

    fun newRound() = streak.clear()

    /** Итог жеста [kind] над целью [target]. */
    fun act(kind: String, target: Int, ok: Boolean) {
        val t = acts.getOrPut(kind) { Tally() }; if (ok) t.ok++ else t.fail++
        val key = "$kind:$target"
        if (ok) streak.remove(key) else { val n = (streak[key] ?: 0) + 1; streak[key] = n; if (n >= LIMIT) loops += kind }
    }

    /** Три неудачи подряд с одной целью — до конца раунда больше не пробуем: иначе бот тратит на это весь раунд. */
    fun blocked(kind: String, target: Int) = (streak["$kind:$target"] ?: 0) >= LIMIT

    /** Бот ждёт или действует. Простой — это когда можно крутить, эликсир есть, а хода нет. */
    fun wait(waiting: Boolean, elixir: Int, now: Long) {
        if (waiting && elixir >= 4) { if (idleFrom == 0L) { idleFrom = now; idleElixir = elixir } }
        else if (idleFrom != 0L) { if (now - idleFrom in 1500..60_000) idleMs += now - idleFrom; idleFrom = 0L }
    }

    fun battle(round: Int, hp: Int, elixir: Int, chance: Float?, own: String, foe: String) {
        fight = Fight(round, hp, chance, own, foe)
        if (elixir >= 5) unspent += round to elixir
    }

    /** Здоровье в начале следующего раунда (0 — вылетели). Возвращает строку для записи: по таким строкам сверяется симулятор. */
    fun result(hp: Int): String? {
        val f = fight ?: return null; fight = null
        if (f.hp <= 0 || hp > f.hp) return null
        val win = hp == f.hp; lastLost = f.hp - hp
        if (win) won++ else lost++
        val c = f.chance
        if (c != null) {
            known++; if ((c > 0.5f) == win) right++
            if (win && c < 0.2f || !win && c > 0.8f) odd += "р${f.round}: ждали ${(c * 100).toInt()}%, а ${if (win) "выиграли" else "проиграли"}"
        }
        return "ИТОГ БОЯ р${f.round}: ${if (win) "победа" else "поражение −${f.hp - hp}"}, прогноз ${c?.let { "${(it * 100).toInt()}%" } ?: "—"} | свои: ${f.own} | соперник: ${f.foe.ifEmpty { "не прочитан" }}"
    }

    fun report(): List<String> {
        val out = ArrayList<String>()
        if (won + lost > 0) out += "Боёв: выиграно $won из ${won + lost}" + if (known > 0) ", симулятор угадал $right из $known" else ""
        for ((k, t) in acts) if (t.ok + t.fail >= 4 && t.fail * 4 >= t.ok + t.fail) out += "Слабое место: «$k» не срабатывает — ${t.fail} из ${t.ok + t.fail}"
        if (loops.isNotEmpty()) out += "Зацикливался и сам себя остановил: ${loops.joinToString()}"
        if (idleMs > 3000) out += "Стоял с эликсиром без хода: ${idleMs / 1000} с"
        if (unspent.isNotEmpty()) out += "Не потратил эликсир: " + unspent.joinToString { (r, e) -> "р$r — $e" }
        if (odd.isNotEmpty()) out += "Неожиданные бои: " + odd.joinToString("; ")
        return out
    }

    private companion object { const val LIMIT = 3 }
}
