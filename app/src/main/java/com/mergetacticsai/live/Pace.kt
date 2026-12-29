package com.mergetacticsai.live

/**
 * Пауза между касанием карты и касанием клетки. Чем она короче, тем раньше ход, но если игра не успевает заметить первое касание, карта остаётся
 * в руке. Начинаем с короткой паузы и удлиняем её только после непринятых ходов.
 */
class Pace(gap: Long = SHORT) {
    companion object { const val SHORT = 50L; const val LONG = 170L; const val STEP = 30L; /** Столько принятых подряд ходов доказывают паузу. */ const val PROOF = 20 }
    @Volatile var gap = gap.coerceIn(SHORT, LONG); private set
    /** Принятых подряд, всего принятых и всего непринятых. */ var row = 0; private set; var good = 0; private set; var bad = 0; private set
    val proven get() = row >= PROOF
    fun landed() { row++; good++ }
    fun missed() { bad++; row = 0; gap = (gap + STEP).coerceAtMost(LONG) }
}

/** Сколько заняли шаги хода, в секундах; −1 — ещё не известно. */
class Steps(@JvmField val card: String) { @JvmField var grab = 0f; @JvmField var eyes = 0f; @JvmField var mind = 0f; @JvmField var tap = 0f; /** От кадра до карты на поле. */ @JvmField var total = -1f }

/** Собирает время шагов за бой и говорит, что получилось в середине и в худшем случае. */
class Times {
    private val list = ArrayList<Steps>(); private val gaps = ArrayList<Float>(); private var last = -1f
    @Synchronized fun add(s: Steps) { list += s }
    /** Между двумя кадрами прошло столько: по длинным промежуткам видно паузы. */
    @Synchronized fun frame(now: Float) { if (last >= 0f && now > last) gaps += now - last; last = now }
    private fun mid(l: List<Float>, q: Float = .5f): Float { if (l.isEmpty()) return -1f; val s = l.sorted(); return s[((s.size - 1) * q).toInt()] }
    private fun ms(v: Float) = if (v < 0f) "—" else "${(v * 1000).toInt()}"
    @Synchronized fun report(): String { val done = list.filter { it.total > 0f }
        return "Время, мс (середина и 90%): захват ${ms(mid(list.map { it.grab }))}, зрение ${ms(mid(list.map { it.eyes }))} и ${ms(mid(list.map { it.eyes }, .9f))}, решение ${ms(mid(list.map { it.mind }))}, нажатие ${ms(mid(list.map { it.tap }))}, " +
            "от кадра до карты ${ms(mid(done.map { it.total }))} и ${ms(mid(done.map { it.total }, .9f))} (${done.size} ходов). Кадр раз в ${ms(mid(gaps))}, самая длинная пауза ${ms(gaps.maxOrNull() ?: -1f)}, пауз дольше 0,5 с: ${gaps.count { it > .5f }}" }
}
