package com.mergetacticsai.map

import kotlin.math.min

/**
 * Симулятор боя Merge Tactics, 12-й сезон (декабрь 2026).
 *
 * ВАЖНО: с настоящей игрой не сверен. Цены, HP, урон и часть способностей взяты из справочников по 12-му сезону
 * и заметок Supercell; чего в источниках нет, задано допущением (est = true или поля [Rules]).
 * HP, урон и скорость удара 15 войск сверены с окнами войск на записях (урон и HP падают примерно на 1,5 % за каждый уровень карты ниже 16-го).
 * Допущения в каждом бою случайно меняются ([Rules.random]): хороший состав должен побеждать при любых разумных значениях.
 */
object S12 {
    enum class T { NOBLE, CLAN, FOREST, UNDEAD, GOBLIN, ACE, WARRIOR, TANK, RANGER, ASSASSIN, SUPERSTAR, BLASTER }

    class Troop(
        val id: String, val cost: Int, val a: T, val b: T, hp1: Float, dmg1: Float,
        val hit: Float, val range: Int, val moveSec: Float,
        /** Только награда за задание: в магазине обычно не встречается. */
        val quest: Boolean = false,
        /** HP и урон — оценка, в источниках чисел 12-го сезона нет. */
        val est: Boolean = false,
    ) {
        /** Рост за звезду зависит от цены: ×1,5 / ×1,6 / ×1,7 / ×1,8 (видно по таблицам баланса). */
        private val grow = when (cost) { 2 -> 1.5f; 3 -> 1.6f; 4 -> 1.7f; else -> 1.8f }
        val hp = FloatArray(4).also { var v = hp1; for (i in 0..3) { it[i] = v; v *= grow } }
        val dmg = FloatArray(4).also { var v = dmg1; for (i in 0..3) { it[i] = v; v *= grow } }
    }

    private const val FAST = 0.45f
    private const val MED = 0.6f
    private const val SLOW = 0.8f

    val troops: List<Troop> = listOf(
        Troop("knight", 2, T.NOBLE, T.TANK, 1040f, 65f, 1.42f, 1, MED),
        Troop("archer", 2, T.CLAN, T.RANGER, 780f, 130f, 1.42f, 3, MED),
        Troop("goblins", 2, T.GOBLIN, T.ASSASSIN, 780f, 111f, 0.9f, 1, FAST, est = true),
        Troop("spear_goblin", 2, T.GOBLIN, T.BLASTER, 520f, 130f, 1.42f, 3, FAST),
        Troop("bomber", 2, T.UNDEAD, T.BLASTER, 780f, 130f, 1.42f, 3, MED),
        Troop("barbarian", 2, T.CLAN, T.ASSASSIN, 1040f, 130f, 1.42f, 1, MED, quest = true),
        Troop("firecracker", 2, T.FOREST, T.BLASTER, 780f, 195f, 2.0f, 3, MED),
        Troop("dart_goblin", 3, T.GOBLIN, T.RANGER, 750f, 93f, 1.11f, 4, FAST),
        Troop("magic_archer", 3, T.FOREST, T.RANGER, 672f, 84f, 1.11f, 4, MED),
        Troop("royal_ghost", 3, T.UNDEAD, T.ASSASSIN, 672f, 111f, 1.11f, 1, FAST),
        Troop("musketeer", 3, T.NOBLE, T.RANGER, 999f, 124f, 1.42f, 3, MED),
        Troop("valkyrie", 3, T.CLAN, T.WARRIOR, 1500f, 93f, 1.42f, 1, MED),
        Troop("pekka", 3, T.ACE, T.SUPERSTAR, 1892f, 354f, 2.0f, 1, SLOW),
        Troop("dark_prince", 3, T.ACE, T.WARRIOR, 1418f, 118f, 1.42f, 1, FAST),
        Troop("executioner", 3, T.ACE, T.BLASTER, 826f, 130f, 2.0f, 4, MED, quest = true, est = true),
        Troop("giant_skeleton", 3, T.UNDEAD, T.TANK, 1418f, 58f, 1.66f, 1, SLOW, quest = true),
        Troop("goblin_demolisher", 3, T.GOBLIN, T.WARRIOR, 750f, 124f, 1.42f, 2, FAST, quest = true, est = true),
        Troop("mini_pekka", 4, T.ACE, T.ASSASSIN, 750f, 124f, 1.42f, 1, FAST),
        Troop("mega_knight", 4, T.ACE, T.TANK, 1792f, 111f, 2.0f, 1, SLOW),
        Troop("giant", 4, T.CLAN, T.TANK, 1999f, 93f, 2.0f, 1, SLOW),
        Troop("witch", 4, T.UNDEAD, T.SUPERSTAR, 945f, 88f, 2.0f, 4, MED),
        Troop("princess", 4, T.NOBLE, T.BLASTER, 672f, 111f, 1.42f, 6, MED),
        Troop("bandit", 4, T.FOREST, T.ASSASSIN, 897f, 111f, 1.42f, 1, FAST),
        Troop("goblin_machine", 4, T.GOBLIN, T.SUPERSTAR, 1345f, 84f, 1.0f, 1, SLOW),
        Troop("royal_giant", 4, T.NOBLE, T.SUPERSTAR, 2080f, 97f, 2.0f, 3, SLOW, quest = true),
        Troop("skeleton_king", 5, T.UNDEAD, T.WARRIOR, 1732f, 107f, 2.0f, 1, SLOW),
        Troop("golden_knight", 5, T.NOBLE, T.WARRIOR, 1300f, 162f, 1.25f, 1, MED),
        Troop("archer_queen", 5, T.CLAN, T.SUPERSTAR, 867f, 107f, 1.42f, 3, MED),
        Troop("boss_bandit", 5, T.FOREST, T.TANK, 1300f, 107f, 1.11f, 1, MED),
    )
    val index: Map<String, Int> = troops.withIndex().associate { it.value.id to it.index }
}

/** Быстрый генератор (xorshift): java.util.Random синхронизирован и заметно медленнее. */
class Rng(seed: Long) {
    private var s = seed * -0x61c8864680b583ebL xor 0x5DEECE66DL
    init { if (s == 0L) s = 1L; repeat(8) { next() } }
    fun next(): Long { s = s xor (s shl 13); s = s xor (s ushr 7); s = s xor (s shl 17); return s }
    fun int(n: Int): Int = ((next() ushr 33) % n).toInt()
    fun float(): Float = (next() ushr 40).toFloat() / (1 shl 24)
    fun range(a: Float, b: Float) = a + (b - a) * float()
}

/** Значения, которых нет в источниках или по которым источники расходятся. Одни и те же для обеих сторон боя. */
class Rules {
    var move = 1f; var ability = 1f; var period = 1f; var est = 1f
    /** Сила отдельных свойств относительно справочника. */
    var noble = 1f; var clan = 1f; var forest = 1f; var ace = 1f; var warrior = 1f; var ranger = 1f; var assassin = 1f; var blaster = 1f
    /** Множитель урона ближников: замахи уходят в пустоту, пока цель бегает и толпа не пускает к ней. */
    var melee = 1f
    /** «Ярость» в последние 10 секунд боя: множитель скорости ударов. */
    var frenzy = 1f
    /** Модификаторы: «Зелье роста» (слабейшему +100 % HP и +50 % урона) и «Последний герой» (последнему +100 % урона). */
    var potion = false; var lastHero = false
    /** Множитель силы свойств классов (их числа в справочнике помечены как возможно старые). */
    var cls = 1f
    var bomberRadius = 1
    /** Щит «Танка» относительно справочника (40/80 %). По 76 боям с записей и видео — в 1,7 раза сильнее. */
    var tankShield = 1.7f
    var leap = true
    /** Во сколько раз бонус «Аса» больше у капитана. В описании — втрое, но по 31 бою с записей ближе к полутора. */
    var captain = 1.5f
    val hp = FIX.clone()
    val dmg = FIX.clone()

    fun random(r: Rng): Rules {
        move = r.range(0.7f, 1.4f); ability = r.range(0.6f, 1.4f); period = r.range(0.75f, 1.35f)
        cls = r.range(0.4f, 1.1f); bomberRadius = 1 + r.int(2); tankShield = r.range(1.25f, 2.2f); captain = r.range(1f, 2.4f)
        // Сверка с 61 боем, составы которых переписаны с кадров вручную (tools/arena/truth.txt): ближники бьют на 15 % слабее, а исход случайнее, чем считалось (было ±8 %).
        melee = r.range(0.75f, 0.95f)
        for (i in hp.indices) {
            val w = SPREAD
            hp[i] = FIX[i] * r.range(1 - w, 1 + w)
            dmg[i] = FIX[i] * r.range(1 - w, 1 + w)
            // По окну у П.Е.К.К.А. 354 урона за 2 секунды, но на записях она бьёт слабее ожидаемого: часть замахов уходит в пустоту.
            // По тем же 61 бою она слабее ещё на пятую часть и по урону, и по здоровью.
            if (S12.troops[i].id == "pekka") { dmg[i] = r.range(0.42f, 0.66f) * 0.8f * dmg[i]; hp[i] *= 0.8f }
        }
        return this
    }
    companion object {
        /** Насколько сила войска гуляет от боя к бою: места, предметы и уровни карт, которых бот не знает. */
        /** Номер кинжала среди предметов войска ([Team.gear]) и на сколько ударов его хватает. */
        const val DAGGER = 5
        const val DAGGER_HITS = 8
        /** Как часто бьёт раскрутившаяся Валькирия, с. По справочнику — 0,5, но с этим числом прогноз 270 записанных боёв чуть хуже (0,465 против 0,458), поэтому оставлен обычный темп. */
        @JvmField var SPIN = 9f
        const val SPREAD = 0.35f
        /**
         * Поправка HP и урона по 212 боям с телефона (0.13.0–0.28.0): с этими числами прогноз точнее всего. До 0.30.0 симулятор недооценивал танков и
         * переоценивал мушкетёра: когда у соперника с четвёртого раунда было на 2–3 разных танка больше, он обещал 54 % побед, а выиграно 5 боёв из 16.
         */
        @JvmField val FIX = FloatArray(S12.troops.size) { when (S12.troops[it].id) { "giant" -> 1.2f; "knight" -> 1.15f; "boss_bandit" -> 1.1f; "musketeer" -> 0.9f; else -> 1f } }
    }
}

/** Состав: войска (индексы в [S12.troops]), звёзды 1..4 и клетки своей половины 0..19 (ряд сверху вниз × 5 + колонка). */
class Team(val unit: IntArray, val star: IntArray, val cell: IntArray, /** Множитель HP и урона: уровень карты ниже 16-го. */ val mul: FloatArray? = null) {
    val size get() = unit.size
    /** Свойство от метки (номер в [S12.T], −1 — нет) и снаряжение (0 — нет, 1 — щит, 2 — топор, 3 — меч, 4 — копьё и прочее «+10 % урона») каждого войска. */
    @JvmField var emblem: IntArray? = null; @JvmField var gear: IntArray? = null
    /** Свойства чучела, биты: каждое добавляет к счётчику единицу. */
    @JvmField var gift = 0
    /** Кто стоит на особой клетке (номер войска, −1 — никто) и что она делает: 1 — прыжок в тыл врага, 2 — невидимость на 5 секунд. */
    @JvmField var tiled = -1; @JvmField var tile = 0
    fun copy() = Team(unit.clone(), star.clone(), cell.clone(), mul).also { it.tiled = tiled; it.tile = tile; it.emblem = emblem?.clone(); it.gear = gear?.clone(); it.gift = gift }
    fun key() = unit.sorted().joinToString(",")
}

/** Один экземпляр — один поток. */
class Battle(seed: Long) {
    private companion object {
        const val N = 40
        const val MAX = 40
        const val DT = 0.1f
        /** Таймер боя в игре — 30 секунд. */
        const val LIMIT = 300
        val DIST = Array(N) { a -> IntArray(N) { b -> HexMap.distance(cellOf(a), cellOf(b)) } }
        /** Расстояние по прямой в сотых клетки: чётные ряды сдвинуты вправо на полклетки. */
        private val LINE = Array(N) { a -> IntArray(N) { b ->
            fun x(i: Int) = i % 5 + (if (i / 5 % 2 == 0) .5 else .0)
            Math.round(100 * Math.hypot(x(a) - x(b), (a / 5 - b / 5) * .866)).toInt() } }
        val NEAR = Array(N) { a -> HexMap.neighbors(cellOf(a)).map { it.row * 5 + it.col }.toIntArray() }
        fun cellOf(i: Int) = HexCell(i / 5, i % 5)
        val KNIGHT = S12.index.getValue("knight"); val ARCHER = S12.index.getValue("archer")
        val BOMBER = S12.index.getValue("bomber"); val FIRE = S12.index.getValue("firecracker")
        val DART = S12.index.getValue("dart_goblin"); val MAGIC = S12.index.getValue("magic_archer")
        val GHOST = S12.index.getValue("royal_ghost"); val MUSK = S12.index.getValue("musketeer")
        val VALK = S12.index.getValue("valkyrie"); val PEKKA = S12.index.getValue("pekka")
        val DARK = S12.index.getValue("dark_prince"); val EXEC = S12.index.getValue("executioner")
        val GSKEL = S12.index.getValue("giant_skeleton"); val DEMO = S12.index.getValue("goblin_demolisher")
        val MINI = S12.index.getValue("mini_pekka"); val MEGA = S12.index.getValue("mega_knight")
        val GIANT = S12.index.getValue("giant"); val WITCH = S12.index.getValue("witch")
        val PRINCESS = S12.index.getValue("princess"); val BANDIT = S12.index.getValue("bandit")
        val MACHINE = S12.index.getValue("goblin_machine"); val RGIANT = S12.index.getValue("royal_giant")
        val SKING = S12.index.getValue("skeleton_king"); val GOLD = S12.index.getValue("golden_knight")
        val QUEEN = S12.index.getValue("archer_queen"); val BOSSB = S12.index.getValue("boss_bandit")
        const val SKELETON = -1
        /** Снайперские выстрелы мушкетёра в начале боя и их радиус в клетках. */
        const val SNIPES = 3; const val SNIPE_REACH = 6
        /** Период способности в секундах по звёздам; 0 — способность не по времени. */
        val PERIOD: Array<FloatArray?> = arrayOfNulls<FloatArray>(S12.troops.size).also {
            it[KNIGHT] = floatArrayOf(5f, 5f, 5f, 5f); it[GHOST] = floatArrayOf(5f, 4f, 3f, 1f)
            it[PEKKA] = floatArrayOf(5f, 4f, 3f, 2f); it[MINI] = floatArrayOf(12f, 10f, 8f, 6f)
            it[MEGA] = floatArrayOf(5f, 4f, 3f, 2f); it[GIANT] = floatArrayOf(5f, 5f, 5f, 5f)
            it[WITCH] = floatArrayOf(5f, 5f, 5f, 5f); it[RGIANT] = floatArrayOf(5f, 4f, 3f, 2f)
        }
    }

    private val rng = Rng(seed)
    private var n = 0
    private val type = IntArray(MAX); private val side = IntArray(MAX); private val st = IntArray(MAX)
    private val pos = IntArray(MAX); private val hp = FloatArray(MAX); private val maxHp = FloatArray(MAX)
    private val dmg = FloatArray(MAX); private val hit = FloatArray(MAX); private val range = IntArray(MAX)
    private val moveS = FloatArray(MAX); private val wait = FloatArray(MAX); private val stun = FloatArray(MAX)
    private val hidden = FloatArray(MAX); private val shield = FloatArray(MAX); private val hits = IntArray(MAX)
    private val clock = FloatArray(MAX); private val healed = BooleanArray(MAX); private val rage = FloatArray(MAX)
    private val rageV = FloatArray(MAX); private val stack = IntArray(MAX); private val steal = FloatArray(MAX)
    private val taunt = IntArray(MAX); private val tauntT = FloatArray(MAX); private val pend = FloatArray(MAX)
    private val extra = IntArray(MAX); private val gear = IntArray(MAX); private val ward = IntArray(MAX)
    private val at = IntArray(N)
    private val tier = Array(2) { IntArray(S12.T.values().size) }
    private lateinit var rules: Rules
    private var now = 0f

    private fun has(i: Int, t: S12.T): Boolean = type[i] >= 0 && (S12.troops[type[i]].a == t || S12.troops[type[i]].b == t || extra[i] == t.ordinal)
    private fun tr(i: Int, t: S12.T): Int = if (has(i, t)) tier[side[i]][t.ordinal] else 0
    private fun pick(t: Int, a: Float, b: Float, c: Float) = when (t) { 0 -> 0f; 1 -> a; 2 -> b; else -> c }

    private fun add(kind: Int, s: Int, star: Int, cell: Int, h: Float, d: Float): Int {
        if (n >= MAX) return -1
        val i = n++
        extra[i] = -1; gear[i] = 0; ward[i] = 0; type[i] = kind; side[i] = s; st[i] = star; pos[i] = cell; hp[i] = h; maxHp[i] = h; dmg[i] = d
        hit[i] = 1.42f; range[i] = 1; moveS[i] = 0.6f; wait[i] = rng.range(0f, 0.3f); stun[i] = 0f; hidden[i] = 0f
        shield[i] = 0f; hits[i] = 0; clock[i] = 0f; healed[i] = false; rage[i] = 0f; rageV[i] = 0f; stack[i] = 0
        steal[i] = 0f; taunt[i] = -1; tauntT[i] = 0f; pend[i] = 0f
        at[cell] = i
        return i
    }

    private fun place(t: Team, s: Int) {
        val tiers = tier[s]; tiers.fill(0)
        var seen = 0L
        for (k in 0 until t.size) {
            val bit = 1L shl t.unit[k]
            if (seen and bit != 0L) continue
            seen = seen or bit
            tiers[S12.troops[t.unit[k]].a.ordinal]++; tiers[S12.troops[t.unit[k]].b.ordinal]++
        }
        t.emblem?.let { e -> for (k in 0 until t.size) if (e[k] >= 0) { val u = S12.troops[t.unit[k]]; if (u.a.ordinal != e[k] && u.b.ordinal != e[k]) tiers[e[k]]++ } }
        if (t.gift != 0) for (i in tiers.indices) if (t.gift shr i and 1 == 1) tiers[i]++
        for (i in tiers.indices) tiers[i] = min(3, tiers[i] / 2)
        val c = rules.cls
        var captain = -1; var capPower = 0f
        val first = n
        for (k in 0 until t.size) {
            val tt = S12.troops[t.unit[k]]; val z = t.star[k] - 1
            val own = 20 + t.cell[k]
            val i = add(t.unit[k], s, t.star[k], if (s == 0) own else 39 - own,
                tt.hp[z] * rules.hp[t.unit[k]] * (t.mul?.get(k) ?: 1f), tt.dmg[z] * rules.dmg[t.unit[k]] * (t.mul?.get(k) ?: 1f))
            t.emblem?.let { extra[i] = it[k] }
            t.gear?.let { g -> gear[i] = g[k]; when (g[k]) { 1 -> { shield[i] = maxHp[i] * .1f; ward[i] = 5 }; 2, 4 -> dmg[i] *= 1.1f; 3 -> { dmg[i] *= 1.5f; steal[i] = .2f }; Rules.DAGGER -> dmg[i] *= 1.2f } }
            range[i] = tt.range; moveS[i] = tt.moveSec * rules.move
            var speed = 1f + pick(tr(i, S12.T.FOREST), .15f, .30f, .60f) * rules.forest
            val w = tr(i, S12.T.WARRIOR)
            if (w > 0) { rage[i] = 5f; rageV[i] = pick(w, .4f, .8f, .8f) * c * rules.warrior }
            hit[i] = tt.hit / speed
            val nob = tr(i, S12.T.NOBLE)
            dmg[i] *= 1f + pick(nob, .15f, .30f, .60f) * rules.noble
            if (tt.range == 1) dmg[i] *= rules.melee
            val tk = tr(i, S12.T.TANK)
            if (tk > 0) shield[i] += maxHp[i] * pick(tk, .4f, .8f, 1.2f) * rules.tankShield
            if (tr(i, S12.T.BLASTER) > 0) range[i]++
            if (gear[i] == Rules.DAGGER) range[i]++
            val ace = tr(i, S12.T.ACE)
            if (ace > 0) {
                val v = pick(ace, .08f, .15f, .30f) * rules.ace
                dmg[i] *= 1f + v; steal[i] += v
            }
            val ss = tr(i, S12.T.SUPERSTAR)
            PERIOD.getOrNull(t.unit[k])?.let { clock[i] = it[z] * rules.period * (1f - pick(ss, .5f, 1f, 1f)) }
            if (ss > 0 && PERIOD[t.unit[k]] == null) hits[i] = 2
            val p = maxHp[i] * dmg[i] / hit[i]
            if (p > capPower) { capPower = p; captain = i }
        }
        if (tiers[S12.T.ACE.ordinal] > 0 && captain >= 0) {
            // «Капитан» — сильнейший союзник: тройной бонус.
            val v = pick(tiers[S12.T.ACE.ordinal], .08f, .15f, .30f) * rules.ace
            val had = if (has(captain, S12.T.ACE)) 1f + v else 1f
            dmg[captain] *= (1f + rules.captain * v) / had; steal[captain] = maxOf(steal[captain], rules.captain * v)
        }
        if (rules.potion && first < n) {
            var w = first; for (i in first until n) if (maxHp[i] < maxHp[w]) w = i
            maxHp[w] *= 2f; hp[w] *= 2f; dmg[w] *= 1.5f
        }
    }

    private fun alive(i: Int) = hp[i] > 0f

    /** [k] — множитель урона. Урон копится и применяется в конце тика, поэтому порядок ходов не даёт преимущества. */
    private fun strike(i: Int, j: Int, k: Float) {
        if (!alive(j)) return
        if (ward[j] > 0) { ward[j]--; return }
        var d = dmg[i] * k
        val b = tr(i, S12.T.BLASTER)
        if (b > 0) d *= 1f + DIST[pos[i]][pos[j]] * pick(b, .10f, .15f, .15f) * rules.cls * rules.blaster
        d *= 1f - (pick(tr(j, S12.T.NOBLE), .15f, .30f, .60f) * rules.noble).coerceAtMost(.8f)
        if (rules.lastHero && lone(side[i]) == i) d *= 2f
        pend[j] += d
        if (steal[i] > 0f) hp[i] = min(maxHp[i], hp[i] + d * steal[i])
    }

    private fun lone(s: Int): Int { var w = -1; for (i in 0 until n) if (side[i] == s && alive(i) && type[i] >= 0) { if (w >= 0) return -1; w = i }; return w }

    private fun splash(i: Int, center: Int, radius: Int, k: Float, skip: Int = -1) {
        for (j in 0 until n) if (j != skip && side[j] != side[i] && alive(j) && DIST[center][pos[j]] <= radius) strike(i, j, k)
    }

    private fun control(j: Int, sec: Float) {
        if (shield[j] > 0f && has(j, S12.T.TANK)) return
        stun[j] = maxOf(stun[j], sec)
    }

    private fun freeNear(cell: Int): Int {
        var best = -1; var bd = 99
        for (c in 0 until N) if (at[c] < 0 && DIST[cell][c] < bd) { bd = DIST[cell][c]; best = c }
        return best
    }

    private fun jump(i: Int, near: Int) {
        val c = freeNear(near)
        if (c >= 0 && DIST[c][near] <= DIST[pos[i]][near]) { at[pos[i]] = -1; pos[i] = c; at[c] = i }
    }

    private fun farthest(i: Int, max: Int): Int {
        var b = -1; var bd = -1
        for (j in 0 until n) if (side[j] != side[i] && alive(j) && hidden[j] <= 0f) {
            // При равном числе клеток дальше тот, до кого дальше по прямой: сосед Хлопушки с другой от стрелка стороны, а не она сама.
            val d = DIST[pos[i]][pos[j]]; if (d > max) continue
            val q = d * 1000 + LINE[pos[i]][pos[j]]; if (q > bd) { bd = q; b = j }
        }
        return b
    }

    private fun nearest(i: Int): Int {
        if (tauntT[i] > 0f && taunt[i] >= 0 && alive(taunt[i])) return taunt[i]
        var b = -1; var bd = 99
        for (j in 0 until n) if (side[j] != side[i] && alive(j) && hidden[j] <= 0f) {
            val d = DIST[pos[i]][pos[j]]
            if (d < bd || (d == bd && hp[j] < hp[b])) { bd = d; b = j }
        }
        return b
    }

    /** Способность по времени. false — применить не вышло, попробуем в следующий тик. */
    private fun cast(i: Int, tgt: Int): Boolean {
        val a = rules.ability; val z = st[i] - 1
        when (type[i]) {
            KNIGHT -> for (j in 0 until n) if (side[j] != side[i] && alive(j) && DIST[pos[i]][pos[j]] <= 2) { taunt[j] = i; tauntT[j] = 2f }
            GHOST -> hidden[i] = 3f * a
            PEKKA -> {
                if (tgt < 0 || DIST[pos[i]][pos[tgt]] > 1) return false
                val reach = if (z == 3) 4 else 3
                line(i, tgt, reach, 1.25f)
            }
            MINI -> {
                // Блинчик повышает уровень случайного союзника.
                var c = 0; var who = -1
                for (j in 0 until n) if (side[j] == side[i] && alive(j) && j != i && type[j] >= 0 && st[j] < 4) { c++; if (rng.int(c) == 0) who = j }
                if (who >= 0) { val g = 1.6f; maxHp[who] *= g; hp[who] *= g; dmg[who] *= g; st[who]++ }
            }
            MEGA -> {
                var best = -1; var bc = 0
                for (j in 0 until n) if (side[j] != side[i] && alive(j)) {
                    var c = 0
                    for (q in 0 until n) if (side[q] != side[i] && alive(q) && DIST[pos[j]][pos[q]] <= 1) c++
                    if (c > bc) { bc = c; best = j }
                }
                if (best < 0) return false
                jump(i, pos[best])
                for (j in 0 until n) if (side[j] != side[i] && alive(j) && DIST[pos[i]][pos[j]] <= 1) { strike(i, j, a); control(j, 2f * a) }
            }
            GIANT -> {
                if (tgt < 0 || DIST[pos[i]][pos[tgt]] > 1) return false
                pend[tgt] += maxHp[tgt] * 0.15f * a; control(tgt, 1f)
            }
            WITCH -> {
                val c = freeNear(pos[i])
                if (c >= 0) add(SKELETON, side[i], 1, c, maxHp[i] * 0.2f, dmg[i] * 0.2f)
            }
            RGIANT -> {
                if (tgt < 0 || DIST[pos[i]][pos[tgt]] > range[i]) return false
                strike(i, tgt, 2f); control(tgt, if (z == 3) 2f else 1f)
            }
        }
        return true
    }

    /** Удар по линии: цель и враги за ней в пределах [reach] клеток. */
    private fun line(i: Int, tgt: Int, reach: Int, k: Float) {
        val d0 = DIST[pos[i]][pos[tgt]]
        for (j in 0 until n) if (side[j] != side[i] && alive(j)) {
            val d = DIST[pos[i]][pos[j]]
            if (j == tgt || (d in d0..reach && DIST[pos[tgt]][pos[j]] == d - d0)) strike(i, j, k)
        }
    }

    /**
     * Сколько ждать до следующего удара. Валькирия, раскрутившись, бьёт каждые 0,5 с (mergetactics.gg, сезон 12), а не раз в 1,42 с, как считал симулятор до 0.31.0.
     * Кинжал герцогини: первые восемь ударов на 180 % чаще, на 20 % сильнее и на клетку дальше — потом до конца боя он пуст.
     */
    private fun pause(i: Int): Float {
        if (gear[i] == Rules.DAGGER && hits[i] == Rules.DAGGER_HITS) { dmg[i] /= 1.2f; range[i]-- }
        val t = if (type[i] == VALK && hits[i] > 6 - (st[i] - 1)) minOf(hit[i], Rules.SPIN) else hit[i]
        return if (gear[i] == Rules.DAGGER && hits[i] < Rules.DAGGER_HITS) t / 2.8f else t
    }

    private fun attack(i: Int, tgt: Int) {
        val z = st[i] - 1; val a = rules.ability
        hits[i]++
        if (gear[i] == 2 && hits[i] <= 3) splash(i, pos[tgt], 1, 1f, tgt)
        if (has(i, S12.T.RANGER) && tier[side[i]][S12.T.RANGER.ordinal] > 0 && stack[i] < 10) stack[i]++
        when (type[i]) {
            // Окно лучницы: после 6/5/4/3 ударов стрелы до конца боя сильнее на 100 % (4★ — на 200 %).
            ARCHER -> strike(i, tgt, if (hits[i] > 6 - z) (if (z == 3) 3f else 2f) else 1f)
            DART -> strike(i, tgt, if (hits[i] > 6 - z) 1f + 0.5f * a else 1f)
            BOMBER -> splash(i, pos[tgt], rules.bomberRadius, 1f)
            FIRE -> {
                strike(i, tgt, 1f)
                val d0 = DIST[pos[i]][pos[tgt]]
                for (j in 0 until n) if (j != tgt && side[j] != side[i] && alive(j) &&
                    DIST[pos[tgt]][pos[j]] <= (if (z == 3) 4 else 2) && DIST[pos[i]][pos[j]] > d0) strike(i, j, 0.2f)
            }
            MAGIC, EXEC -> line(i, tgt, range[i] + 1, 1f)
            // Снайпер: первые три выстрела боя — по самому дальнему врагу в радиусе 6, сильнее обычных и с оглушением. Дальше стреляет как все.
            MUSK -> if (hits[i] <= SNIPES) { strike(i, tgt, if (z == 3) 3f else 2f); control(tgt, 0.5f) } else strike(i, tgt, 1f)
            // Окно Валькирии: после 6/5/4/3 ударов она до конца боя вращается и бьёт всех вокруг.
            VALK -> if (hits[i] > 6 - z) splash(i, pos[i], if (z == 3) 3 else 1, 1f) else strike(i, tgt, 1f)
            DARK -> {
                if (hits[i] == 1 || (hits[i] == 3 && tier[side[i]][S12.T.SUPERSTAR.ordinal] > 0)) { strike(i, tgt, 1f + a); control(tgt, 1f) } else strike(i, tgt, 1f)
            }
            PRINCESS -> { val f = farthest(i, range[i]); splash(i, pos[if (f >= 0) f else tgt], 1, 1f) }
            BANDIT -> if (hits[i] % (5 - z) == 0) {
                val f = farthest(i, 3).let { if (it >= 0) it else tgt }
                jump(i, pos[f]); strike(i, f, 2f); control(f, 1f)
            } else strike(i, tgt, 1f)
            MACHINE -> {
                strike(i, tgt, 1f)
                if (hits[i] % 4 == 0) { val f = farthest(i, 99); if (f >= 0) splash(i, pos[f], 1, 1.5f * a) }
            }
            SKING -> { strike(i, tgt, 1f); splash(i, pos[tgt], 1, 0.6f * a, tgt) }
            QUEEN -> {
                strike(i, tgt, 1f)
                if (hits[i] % (5 - z) == 0) {
                    var left = 3
                    for (j in 0 until n) if (left > 0 && j != tgt && side[j] != side[i] && alive(j) && DIST[pos[i]][pos[j]] <= range[i]) { strike(i, j, 1f); left-- }
                }
            }
            BOSSB -> strike(i, tgt, if (rng.float() < 0.15f) 2f + a else 1f)
            else -> strike(i, tgt, 1f)
        }
        val kill = pend[tgt] >= hp[tgt] + shield[tgt]
        if (kill) {
            val s = tr(i, S12.T.ASSASSIN)
            if (s > 0) { rage[i] = 3f; rageV[i] = pick(s, .3f, .6f, .6f) * rules.cls * rules.assassin }
            if (type[i] == SKING) { val c = freeNear(pos[tgt]); if (c >= 0) add(SKELETON, side[i], 1, c, maxHp[i] * 0.15f, dmg[i] * 0.3f) }
            if (type[i] == GOLD) {
                var low = -1
                for (j in 0 until n) if (j != tgt && side[j] != side[i] && alive(j) && hidden[j] <= 0f && (low < 0 || hp[j] < hp[low])) low = j
                if (low >= 0) { jump(i, pos[low]); strike(i, low, 1f + a) }
            }
        }
    }

    private fun die(i: Int) {
        hp[i] = 0f
        at[pos[i]] = -1
        if (type[i] == GSKEL) for (j in 0 until n) if (side[j] != side[i] && alive(j) && DIST[pos[i]][pos[j]] <= 1) {
            pend[j] += dmg[i] * 3f * rules.ability; control(j, if (st[i] == 4) 4f else 2f)
        }
        // Нежить крепнет за каждого побеждённого врага.
        val u = tier[1 - side[i]][S12.T.UNDEAD.ordinal]
        if (u > 0) {
            val v = 1f + pick(u, .01f, .03f, .05f)
            for (j in 0 until n) if (side[j] != side[i] && alive(j) && has(j, S12.T.UNDEAD)) { hp[j] *= v; maxHp[j] *= v; dmg[j] *= v }
        }
    }

    /** Возвращает итог для первой стороны: 1 — победа, 0 — поражение, между ними — ничья по времени (доля оставшегося HP). */
    private fun tiled(i: Int, kind: Int) { if (kind == 1) { val col = pos[i] % 5; jump(i, if (side[i] == 0) col else 35 + col) } else if (kind == 2) hidden[i] = 5f }

    fun fight(own: Team, enemy: Team, r: Rules): Float {
        rules = r; n = 0; now = 0f
        at.fill(-1)
        place(own, 0); place(enemy, 1)
        if (r.leap) for (i in 0 until n) if (tr(i, S12.T.ASSASSIN) > 0) {
            // Прыжок в тыл: самая дальняя от себя половина врага, та же колонка.
            val col = pos[i] % 5
            jump(i, if (side[i] == 0) col else 35 + col)
        }
        if (own.tiled >= 0) tiled(own.tiled, own.tile)
        if (enemy.tiled >= 0) tiled(own.size + enemy.tiled, enemy.tile)
        val flip = rng.int(2)
        var forestClock = 0f
        for (tick in 0 until LIMIT) {
            now += DT; forestClock += DT
            val count = n
            for (q in 0 until count) {
                val i = if (flip == 0) q else count - 1 - q
                if (!alive(i)) continue
                if (hidden[i] > 0f) hidden[i] -= DT
                if (tauntT[i] > 0f) tauntT[i] -= DT
                if (stun[i] > 0f) { stun[i] -= DT; continue }
                var speed = 1f
                if (rage[i] > 0f) { rage[i] -= DT; speed += rageV[i] }
                if (stack[i] > 0) speed += stack[i] * pick(tr(i, S12.T.RANGER), .10f, .15f, .15f) * rules.cls * rules.ranger
                if (tick >= 200) speed *= rules.frenzy
                wait[i] -= DT * speed
                val snipe = if (type[i] == MUSK && hits[i] < SNIPES && tauntT[i] <= 0f) farthest(i, SNIPE_REACH) else -1
                val tgt = if (snipe >= 0) snipe else nearest(i)
                if (type[i] >= 0) {
                    val p = PERIOD[type[i]]
                    if (p != null) {
                        clock[i] -= DT
                        if (clock[i] <= 0f && cast(i, tgt)) {
                            // Блинчик мини-пекки — один за бой.
                            clock[i] = if (type[i] == MINI) 1e6f else p[st[i] - 1] * rules.period
                            val ss = tr(i, S12.T.SUPERSTAR)
                            if (ss > 0 && rng.int(2) == 0) cast(i, tgt)
                        }
                    }
                }
                if (tgt < 0 || wait[i] > 0f) continue
                val d = DIST[pos[i]][pos[tgt]]
                if (d <= range[i] || snipe >= 0) { attack(i, tgt); wait[i] = pause(i) }
                else {
                    var nx = -1; var nd = 99
                    for (c in NEAR[pos[i]]) if (at[c] < 0) {
                        val e = DIST[c][pos[tgt]]; if (e < nd || (e == nd && rng.int(2) == 0)) { nd = e; nx = c }
                    }
                    if (nx >= 0 && nd <= d) { at[pos[i]] = -1; pos[i] = nx; at[nx] = i; wait[i] = moveS[i] }
                }
            }
            // Лес: союзник с наименьшим HP прячется на 2 секунды.
            for (s in 0..1) {
                val f = tier[s][S12.T.FOREST.ordinal]
                if (f > 0 && (tick % (if (f == 1) 45 else 35)) == 44 % (if (f == 1) 45 else 35)) {
                    var low = -1
                    for (j in 0 until n) if (side[j] == s && alive(j) && has(j, S12.T.FOREST) && (low < 0 || hp[j] < hp[low])) low = j
                    if (low >= 0) hidden[low] = 2f
                }
            }
            var a0 = false; var a1 = false
            for (j in 0 until n) {
                if (!alive(j)) continue
                if (pend[j] > 0f) {
                    var d = pend[j]; pend[j] = 0f
                    if (shield[j] > 0f) { val x = min(shield[j], d); shield[j] -= x; d -= x }
                    hp[j] -= d
                    if (hp[j] <= 0f) { die(j); continue }
                    if (!healed[j] && hp[j] < maxHp[j] * 0.5f) {
                        healed[j] = true
                        val c = tr(j, S12.T.CLAN)
                        if (c > 0) {
                            hp[j] = min(maxHp[j], hp[j] + maxHp[j] * pick(c, .3f, .5f, 1f) * rules.clan)
                            rage[j] = 3f; rageV[j] = pick(c, .15f, .30f, .60f)
                        }
                        if (type[j] == QUEEN) { hidden[j] = 2f * rules.ability; dmg[j] *= 1f + 0.3f * rules.ability }
                        if (type[j] == DEMO) { splash(j, pos[j], 1, 3f * rules.ability) }
                    }
                }
                if (side[j] == 0) a0 = true else a1 = true
            }
            if (!a0 || !a1) return if (a0) 1f else if (a1) 0f else 0.5f
        }
        var x = 0f; var y = 0f
        for (j in 0 until n) if (alive(j)) { if (side[j] == 0) x += hp[j] else y += hp[j] }
        return x / (x + y)
    }

    /** Сколько войск стороны [s] выжило в последнем бою (призванные не считаются): столько же плюс 1 здоровья теряет проигравший правитель. */
    fun survivors(s: Int): Int = (0 until n).count { side[it] == s && alive(it) && type[it] >= 0 }
}
