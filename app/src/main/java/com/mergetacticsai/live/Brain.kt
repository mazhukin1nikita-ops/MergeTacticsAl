package com.mergetacticsai.live

import com.mergetacticsai.duel.Ai
import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.CardDef
import com.mergetacticsai.duel.Duel
import com.mergetacticsai.duel.Memory
import com.mergetacticsai.duel.Net
import com.mergetacticsai.duel.Play
import com.mergetacticsai.duel.Shown
import com.mergetacticsai.duel.Smash
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Войско, за которым следим от кадра к кадру. */
class Track(@JvmField val id: Int, @JvmField val side: Int, @JvmField var x: Float, @JvmField var y: Float, @JvmField val born: Float) {
    /** Сколько взглядов подряд уверены, что здесь другое войско, и с какой секунды. */ @JvmField var clash = 0; @JvmField var clashAt = 0f; /** Не карта соперника: своё войско или без часиков, см. [Dials]. */ @JvmField var dumb = false; /** Заметили не сразу, а под чужим именем: где войско поставили, уже не узнать. */ @JvmField var taken = false
    @JvmField var vx = 0f; @JvmField var vy = 0f; @JvmField var last = born; @JvmField var hits = 1; @JvmField var top = 0f; @JvmField val name = FloatArray(Names.N)
    /** Среднее место: здание с него не сходит, см. Tracker.ROOT. */ @JvmField var ax = x; @JvmField var ay = y
    /** Где появилось. */ @JvmField val x0 = x; @JvmField val y0 = y; /** Своё войско, за которым стоит сыгранная карта, см. Brain.vouch. */ @JvmField var own = false
    /** Войско сети ([Names.UNITS]) и насколько мы в этом уверены. */
    @JvmField var unit = -1; @JvmField var sure = 0f; /** Уже учтено в эликсире соперника. */ @JvmField var paid = false
    /** Карта, за которую по этому следу списали эликсир, и сколько кадров подряд войско зовётся уже иначе. */ @JvmField var card = -1; @JvmField var flip = 0
    /** Насколько уверенно войско звалось именем той карты, за которую списали эликсир. */ @JvmField var base = 0f
    /** Сколько кадров прошло с появления: вместе с [hits] говорит, насколько войско заметно. */
    @JvmField var frames = 1
    /** Насколько лучшее имя вообще обходит лучшее из разрешённых, и сколько весят голоса: если намного, колода соперника названа неверно. */
    @JvmField var odd = 0f; @JvmField var weight = 0f
    /** Сколько раз над войском видели значок его стороны и сколько раз видели само войско без значка. */
    @JvmField var marks = 0; @JvmField var bare = 0; /** Сколько весят все голоса за имя. */ @JvmField var mass = 0f; /** Насколько вторая сеть не узнаёт войско: 1 — совсем не похоже ни на кого. */ @JvmField var doubt = 0f
    /** За какую карту и под какими часиками это войско уже подало голос и с каким весом, см. Brain.later2. */ @JvmField var say = -1; @JvmField var sayTo: Brain.Put? = null; @JvmField var said = 0f
    /** Имя, на котором сошлась вся пачка: одиночные голоса его уже не меняют. */ @JvmField var fixed = -1; /** Имя дали по часикам. */ @JvmField var clock = false
    /** Доля здоровья по полосе над войском, −1 — ещё не видели, и когда её видели. */ @JvmField var hp = -1f; @JvmField var hpAt = -99f; /** Сколько раз подряд полоса показала больше прежнего; сколько раз войско видели без полосы. */ @JvmField var more = 0; @JvmField var clean = 0
    /** Можно ли верить следу. Над чужим войском всегда висит красный значок: без него ждём, пока войско покажется четырежды. */
    val firm get() = (hits >= 2 || top >= .75f) && (side == 0 || marks * 5 >= hits * 2 || bare >= 4)
}

/**
 * Склеивает кадры: одно войско — один след. Сеть на отдельном кадре пропускает примерно каждое четвёртое войско и путает имена,
 * а за несколько кадров подряд ошибки гасят друг друга.
 */
class Tracker(/** Настолько разные войска, что сеть их не путает: скелет и рыцарь. Скелет на месте рыцаря — это другое войско. */ private val unlike: (Int, Int) -> Boolean = { _, _ -> false }, /** Одно летает, другое ходит, или одно намного крепче другого. */ private val apart: (Int, Int) -> Boolean = { _, _ -> false }, private val still: (Int) -> Boolean) {
    companion object { /** Заводить новый след, когда над старым уверенно видно другое войско. */ @JvmField var SPLIT = true; @JvmField var OPEN = .42f; const val KEEP = .22f; /** Насколько имя из своей колоды может уступать лучшему имени. */ var OWN = 2.5f; /** Сколько самое большее прибавляет имени то, что такое войско у соперника уже видели. */ @JvmField var MET = 1.2f }
    val list = ArrayList<Track>(); private var next = 1
    /** Недавно пропавшие. */
    val lost = ArrayList<Track>()
    /** Какие войска вообще могут быть у стороны; null — любые. */
    val allowed = arrayOfNulls<BooleanArray>(2)
    /** Кого за бой уже видели у каждой стороны: в колоде всего восемь карт, поэтому виденное вероятнее нового. */
    private val met = Array(2) { FloatArray(Names.N) }
    /** Насколько войско ожидаемо у соперника, судя по известным колодам ([Decks]): плюс — ждём, минус — удивимся. */ @JvmField val hint = FloatArray(Names.N)
    private fun bonus(i: Int, s: Int) = (if (met[s][i] <= 0f) 0f else min(MET, .8f * Math.log(1.0 + met[s][i]).toFloat())) + (if (s == 1) hint[i] else 0f)
    /** Имена стороны [s] набираем заново: прежние выбирали не из тех войск. */
    fun forget(s: Int) { for (t in list) if (t.side == s) { t.unit = best(t.name, s); t.odd = 0f; t.weight = 0f; t.paid = false }; met[s].fill(0f) }
    fun reset() { list.clear(); lost.clear(); met.forEach { it.fill(0f) }; hint.fill(0f); sure = 0; plain = 0 }

    /** Заметные чужие следы: сколько было и сколько из них без значка. Если без значка большинство, значки на этом экране не читаются. */
    private var sure = 0; private var plain = 0
    /** Верим ли значкам. */
    val strict get() = !(sure >= 8 && plain * 10 > sure * 6)
    /** Сколько своих войск сеть приняла за чужие. */
    var turned = 0; private set

    /** Чья отметка на самом деле. Сеть путает стороны на праздничных аренах, а значок — нет. */
    private fun sort(spots: List<Spot>, t: Float): List<Spot> { val out = ArrayList<Spot>(spots.size); val late = ArrayList<Spot>()
        for (q in spots) { val s = if (HOME && q.side == 1) home(q, spots, t) else q; if (s.mark > 0 || !strict) { out += s; continue }
            if (s.side == 1) {
                // Значок мог закрыть текст или вспышка: если здесь только что был доказанный чужой, это он.
                val old = list.any { it.side == 1 && it.marks > 0 && dist(it.x, it.y, s.x, s.y) < 1.8f }
                if (!(old && s.mark == 0) && own(s)) late += Spot(0, s.x, s.y, s.p * .9f, s.name, if (s.mark < 0) 1 else 0, s.blind, if (s.mark < 0) s.hp else -1f, s.odd) else out += if (s.mark < 0) Spot(1, s.x, s.y, s.p, s.name, 0, s.blind, -1f, s.odd) else s
            } else if (s.mark < 0 && !own(s) && list.none { it.side == 0 && it.hits >= 2 && dist(it.x, it.y, s.x, s.y) < 1.8f }) late += Spot(1, s.x, s.y, s.p, s.name, 1, false, s.hp, s.odd)
            else out += Spot(s.side, s.x, s.y, s.p, s.name, 0, s.blind, -1f, s.odd) }
        for (s in late) if (out.none { it.side == s.side && dist(it.x, it.y, s.x, s.y) < 1.1f }) { out += s; if (s.side == 0) turned++ }
        return out }
    /** Свой Всадник в толпе врагов: ближайший значок красный, и его записывали в чужие. Если соперник такой карты не ждёт, а своё такое войско только что было здесь, это оно. */ @JvmField var HOME = true
    private fun home(s: Spot, all: List<Spot>, t: Float): Spot { val a = allowed[0] ?: return s; val u = loudest(s.name); if (!a[u] || hint[u] > -.8f) return s
        val o = (list + lost).filter { it.side == 0 && it.unit == u && t - it.last < 1.6f }.minByOrNull { dist(it.x, it.y, s.x, s.y) } ?: return s; if (dist(o.x, o.y, s.x, s.y) > 1.4f + 2.2f * (t - o.last)) return s
        if (all.any { it.side == 0 && loudest(it.name) == u && dist(it.x, it.y, o.x, o.y) < 2.2f }) return s
        turned++; return Spot(0, s.x, s.y, s.p, s.name, 0, s.blind, -1f, s.odd) }
    /** Насколько клеток здание может «сдвинуться» из-за дрожания рамки; дальше — это уже другое войско. В бою b31 башня сломалась, а её имя переехало на Рыцаря, который рядом шёл к нашей башне. 0 — не проверять. */ @JvmField var ROOT = 1.4f
    private fun rooted(r: Track, x: Float, y: Float) = ROOT > 0f && r.hits >= 5 && r.unit >= 0 && still(r.unit) && dist(x, y, r.ax, r.ay) > ROOT
    private fun loudest(n: FloatArray): Int { var b = 0; for (i in n.indices) if (n[i] > n[b]) b = i; return b }
    /** Похоже ли войско на кого-то из колоды бота. */
    private fun own(s: Spot): Boolean { val a = allowed[0] ?: return false; var top = -1e9f; var mine = -1e9f; for (i in 0 until Names.N) { if (Names.UNITS[i] !in Names.IGNORE && s.name[i] > top) top = s.name[i]; if (a[i] && s.name[i] > mine) mine = s.name[i] }; return mine > top - OWN }

    fun update(seen: List<Spot>, t: Float) { val spots = sort(seen, t)
        class Pair3(val c: Float, val i: Int, val k: Int)
        val pairs = ArrayList<Pair3>()
        for ((i, s) in spots.withIndex()) for ((k, r) in list.withIndex()) { if (r.side != s.side) continue
            val dt = min(1f, t - r.last); val d = dist(s.x, s.y, r.x + r.vx * dt, r.y + r.vy * dt); if (d > 1.5f + 1.4f * dt) continue; if (rooted(r, s.x, s.y)) continue
            val b = best(s.name, s.side); if (r.hits >= 3 && r.unit >= 0 && b != r.unit && r.sure > 1.5f && s.name[b] - s.name[r.unit] > 2.5f && unlike(b, r.unit)) continue
            pairs += Pair3(d + (if (r.unit >= 0 && b != r.unit) .7f else 0f), i, k) }
        for (q in list) q.frames++
        pairs.sortBy { it.c }; val us = BooleanArray(spots.size); val ur = BooleanArray(list.size)
        val gone = ArrayList<Track>()
        for (p in pairs) { if (us[p.i] || ur[p.k]) continue; val s = spots[p.i]; val r = list[p.k]
            // Бочка со скелетами пролетала над Разрядником и до самой башни звалась Разрядником: след был его. Два взгляда подряд уверены в другом войске, и спутать их нельзя — это новый след.
            val b = best(s.name, s.side); r.clash = if (SPLIT && b != r.unit && r.unit >= 0 && r.hits >= 5 && r.sure > 5f && s.name[b] - s.name[r.unit] > 4f && s.mark > 0 && apart(b, r.unit)) r.clash + 1 else 0
            if (r.clash == 1) r.clashAt = t; if (r.clash >= 2) { us[p.i] = true; ur[p.k] = true; gone += r; val n = Track(next++, s.side, s.x, s.y, r.clashAt); n.taken = true; n.top = s.p; mark(n, s); life(n, s, t); repeat(2) { vote(n, s) }; n.hits = 2; n.frames = 2; n.marks = 2; n.last = t; list += n; continue }
            us[p.i] = true; ur[p.k] = true; val dt = max(.05f, t - r.last)
            val nx = r.x + r.vx * dt; val ny = r.y + r.vy * dt; val a = .65f; val x = nx + (s.x - nx) * a; val y = ny + (s.y - ny) * a
            val vx = ((x - r.x) / dt).coerceIn(-2.5f, 2.5f); val vy = ((y - r.y) / dt).coerceIn(-2.5f, 2.5f); r.vx += (vx - r.vx) * .35f; r.vy += (vy - r.vy) * .35f
            r.x = x; r.y = y; r.last = t; r.hits++; val w = 1f / min(r.hits, 10); r.ax += (s.x - r.ax) * w; r.ay += (s.y - r.ay) * w; r.top = max(r.top, s.p); mark(r, s); life(r, s, t); vote(r, s) }
        for (r in gone) { list.remove(r); if (r.firm) lost += r }
        for ((i, s) in spots.withIndex()) if (!us[i] && s.p >= OPEN) { val r = Track(next++, s.side, s.x, s.y, t); r.top = s.p; mark(r, s); life(r, s, t); vote(r, s); list += r }
        // Заметное войско пропало — значит, погибло; плохо заметному даём больше времени показаться снова.
        lost.removeAll { t - it.last > 6f }
        for (s in spots) { var top = -1e9f; for (i in 0 until Names.N) if (s.name[i] > top) top = s.name[i]
            var z = 0f; for (i in 0 until Names.N) z += Math.exp(((s.name[i] - top) * 2f).toDouble()).toFloat(); for (i in 0 until Names.N) { val d = s.name[i] - top; if (d > -3f) met[s.side][i] += Math.exp((d * 2f).toDouble()).toFloat() / z * s.p * .25f } }
        list.removeAll { r -> val dim = 1f - (r.hits + 1f) / (r.frames + 1f); val out = t - r.last > (if (!r.firm) .55f else if (r.unit >= 0 && still(r.unit)) .7f + 2.5f * dim else .4f + 2f * dim); if (out && r.side == 1 && r.hits >= 3 && r.top >= .7f) { sure++; if (r.marks == 0) plain++ }; if (out && r.firm) lost += r; out }
    }
    /** Здоровье по полосе. Вниз верим сразу, вверх — только если полоса дважды подряд показала больше: войска почти не лечатся, а соседняя полоса бывает рядом. */
    private fun life(r: Track, s: Spot, t: Float) {
        if (s.hp >= 0f && s.mark > 0) { if (r.hp < 0f || s.hp <= r.hp + .04f || ++r.more >= 2) { r.hp = s.hp; r.more = 0 }; r.hpAt = t }
        // Над целым своим войском нет ни значка, ни полосы.
        else if (r.side == 0 && s.mark == 0) { if (r.hp < 0f || r.hp == 1f) { if (++r.clean >= 2) { r.hp = 1f; r.hpAt = t } } }
    }
    private fun mark(r: Track, s: Spot) { if (s.mark > 0) r.marks++ else if (!s.blind) r.bare++ }
    private fun vote(r: Track, s: Spot) { if (s.odd >= 0f) r.doubt = if (r.hits <= 1) s.odd else r.doubt * .7f + s.odd * .3f
        if (allowed[r.side] != null) { var a = -1e9f; var b = -1e9f; for (i in 0 until Names.N) { if (s.name[i] > a && Names.UNITS[i] !in Names.IGNORE) a = s.name[i]; if (ok(i, r.side) && s.name[i] > b) b = s.name[i] }; r.odd = r.odd * .9f + max(0f, a - b) * s.p; r.weight = r.weight * .9f + s.p }; for (i in 0 until Names.N) r.name[i] = r.name[i] * .9f + s.name[i] * s.p; r.mass = r.mass * .9f + s.p; r.unit = if (r.fixed >= 0 && ok(r.fixed, r.side)) r.fixed else best(r.name, r.side)
        fun of(i: Int) = r.name[i] + (if (r.side == 1) hint[i] else 0f)
        // Список колод может заставить сомневаться, но не заменяет увиденного: уверенность не выше той, что дало зрение.
        var o = -1e9f; var q = -1e9f; for (i in 0 until Names.N) if (i != r.unit && ok(i, r.side)) { if (r.name[i] > o) o = r.name[i]; if (of(i) > q) q = of(i) }; r.sure = if (r.unit >= 0) min(r.name[r.unit] - o, of(r.unit) - q) else 0f }
    private fun ok(i: Int, s: Int) = allowed[s]?.get(i) ?: true
    private fun best(n: FloatArray, s: Int): Int { var b = -1; for (i in 0 until Names.N) if (ok(i, s) && (b < 0 || n[i] + bonus(i, s) > n[b] + bonus(b, s))) b = i; return b }
    private fun dist(a: Float, b: Float, c: Float, d: Float) = sqrt((a - c) * (a - c) + (b - d) * (b - d))
}

/** Что прочитано с одного кадра. −1 — не видно. */
/** Заклинание соперника на экране: номер карты и где оно сейчас. */
class Bolt(@JvmField val card: Int, @JvmField val x: Float, @JvmField val y: Float)

class Reading(val spots: List<Spot>, val clock: Float, val elixir: Int, val towers: IntArray, val bars: BooleanArray, /** Карты в руке и следующая: номера в [CardBook]. [NONE] — пустое место, [ODD] — карта, которой у нас нет. */ val hand: IntArray, val next: Int,
    /** На какие башни смотрели в этом кадре; null — на все. */ val looked: BooleanArray? = null,
    /** Насколько закрашена полоса здоровья башни; −1 или null — не видно. */ val fill: FloatArray? = null,
    /** Во сколько раз быстрее идёт эликсир, по капле под часами; 0 — не смотрели или не разобрали. */ val boost: Int = 0,
    /** Числа над башнями, в которых сеть не уверена. */ val weak: IntArray? = null, /** Середина круга Кладбища соперника. */ val yard: FloatArray? = null,
    /** Заклинания соперника, которые видны прямо сейчас. */ val air: List<Bolt> = emptyList(), /** Часики над картами, которые только что положили. */ val dials: List<Dial> = emptyList()) {
    companion object { const val NONE = -1; const val ODD = -2 }
}

/** Ход бота: какую карту руки и в какую клетку. */
class Order(val slot: Int, val card: CardDef, val x: Float, val y: Float, val gain: Float)

/**
 * Играет настоящий бой: копит прочитанное с экрана, складывает из этого положение для [Duel] и спрашивает у [Ai], что делать.
 * Свою колоду узнаёт по ходу боя ([learn]). [foe] — колода соперника, если она известна: тогда войска узнаются лучше. Время везде в секундах боя.
 */
class Brain(private val book: CardBook, net: String?, deck: IntArray, private var foe: IntArray?, private val level: Ai.Level, seed: Long = 7,
            /** Если задана, ходы выбирает она, а не [Ai]. */ private val smash: Smash? = null, /** Известные колоды: по ним угадываем карты соперника. */ private var decks: Decks? = null) {
    private val units = Names.UNITS; private val sim = IntArray(Names.N) { i -> Names.sim(units[i])?.let { book.unitIx[it] } ?: -1 }
    /** Узнанные карты своей колоды. */
    var mine: IntArray = deck; private set
    val ai = Ai(book, seed = seed, net = net?.let { Net(it) }).also { it.pro = 3 }
    /** Положение, как его видит бот: для учёбы. */ val view: Duel get() = now
    /** Просчёт ждёт, пока прошлая карта ляжет на поле. С картой в пути он ошибался: у судьи против «Мастера» с колодами высших лиг 26 % побед с ожиданием и 13 % без него. */ @JvmField var calm = false
    val tracks = Tracker(still = { sim[it] >= 0 && book.units[sim[it]].building }, unlike = { a, b -> sim[a] >= 0 && sim[b] >= 0 && book.units[sim[a]].hp.let { p -> val q = book.units[sim[b]].hp; max(p, q) > 600f && min(p, q) < 320f } }, apart = { a, b -> sim[a] >= 0 && sim[b] >= 0 && (book.units[sim[a]].fly != book.units[sim[b]].fly || book.units[sim[a]].hp.let { p -> val q = book.units[sim[b]].hp; max(p, q) > 2.5f * min(p, q) }) })
    private val now = Duel(book); private val tmp = Duel(book)
    /** Здоровье башен: сейчас и полное. */
    val hp = FloatArray(6); private val full = FloatArray(6); private val gone = FloatArray(6); private val low = IntArray(6)
    /** Время боя по часам игры и своё, по часам телефона: по второму следим за войсками, оно не замирает, если часы не прочитались. */
    var time = 0f; private set
    var tick = 0f; private set
    /** Бой начинается с шести капель: так в записи настоящего боя. */
    var elixir = Duel.START_ELIXIR; private set
    var rival = Duel.START_ELIXIR; private set
    val memory = Memory(book)
    private var lastSeen = -1f; private var eInt = -1; private var eAt = 0f
    private class Cast(val card: CardDef, val x: Float, val y: Float, val at: Float)
    private val casts = ArrayList<Cast>(); private val lastPaid = FloatArray(book.cards.size) { -99f }
    val log = ArrayList<String>()
    companion object { /** Сколько секунд бот может стоять с полной шкалой, прежде чем ходить станет сторож. */ const val STAND = 2.5f; /** Во столько логитов чужое имя должно обходить своё. */ var ALIEN = 2.8f; /** На столько логитов общее имя пачки может уступать своему имени каждого. */ var PACK = 2.5f
        /** Подстраховка: на сколько секунд вперёд смотреть, сколько урона башням — уже беда, сколько терпеть молчание модели, какой ход считать полезным. */
        var AHEAD = 6f; var HURT = 500f; var WAIT = .8f; var FULL = 2f; var GAIN = 2f; /** С каким эликсиром и через сколько секунд молчания после падения башни ходить за модель. */ var GIVE = 6f; var CALM = 1f; val LOOK = Ai.Level(5.5f, 0, 1, 0f, .3f)
        /** Показывать модели поле с поправкой на задержку; выключается только для сравнений. */ @JvmField var AHEAD_ON = true
        /** Время своей карты берём с её синих часиков, а не с тени; выключается только для сравнений. */ @JvmField var CLOCKED = true
        /** Долгий взгляд на войско исправляет имя, данное по часикам; [LATE_W] — вес одного взгляда, [LATE_MAX] — всех вместе, [LATE_GAP] — насколько имя должно обходить другие. */ @JvmField var LATE = true; @JvmField var LATE_W = .45f; @JvmField var LATE_MAX = 10f; @JvmField var LATE_GAP = .8f
        /** Отвечать на летящую Бочку, даже если прошлая карта ещё не легла; выключается только для сравнений. */ @JvmField var HURRY = true
        /** С каким перевесом имени верим новой карте соперника и карте, которую уже видели. */ @JvmField var SURE = 5f; @JvmField var MAYBE = 2f
        /** Насколько список известных колод склоняет выбор имени и сколько самое большее. */ @JvmField var TWINS = true /* не считать своё войско дважды; выключается только для сравнений */; @JvmField var HINT = .6f; @JvmField var HOLD = 1.5f
        /** Насколько капель другая клетка должна быть лучше, чтобы Всадник пошёл оттуда. */ @JvmField var PASS = .8f
        /** Связки в порядке битов [chain]; следующий бит за ними — просто ставить Всадника на 16:17. Клетки для правой линии. */
        @JvmField var LINKS = arrayOf(Link("skeletons", 14, 18, .4f, 16, 17), Link("ice_spirit", 13, 17, .4f, 16, 17), Link("knight", 14, 17, 3f, 16, 17), Link("musketeer", 13, 19, 2.5f, 16, 17), Link("ice_golem", 15, 17, .4f, 16, 17))
        /** Верить полосам здоровья над войсками; выключается только для сравнений. */ @JvmField var BARS = true
        /** Новые правила учёта колоды соперника; выключается только для сравнений. */ /** Не верить двузначному здоровью короля без полосы; выключается только для сравнений. */ @JvmField var BARE = true; /** Эликсир соперника считать заново по всему бою. */ @JvmField var TALLY = true; /** Списывать эликсир за войско, имя которого ещё не доказано. */ @JvmField var HASTE = true; /** Девять скелетов разом — Армия, а не «Скелеты» за одну каплю. */ @JvmField var HERD = true
        /** Своё войско на поле должно объясняться картой, которую сыграл бот; выключается только для сравнений. */ @JvmField var ALIBI = true
        /** Сеть «какая карта вышла под часиками», см. [Under]; выключается только для сравнений. */ @JvmField var CUE = true; /** Вес её ответа, вес имени войска и сколько секунд решает она. */ @JvmField var CUE_W = .55f; @JvmField var CUE_T = .6f; @JvmField var CUE_WAIT = 3.6f; /** Сколько весит ответ «не узнал». */ @JvmField var NO_CARD = -9f
        const val BOMB = -1000; const val OTHER = -2000; private const val MISS = -6f
        /** Считать карты соперника по часикам, см. [Dials]; выключается только для сравнений. */ @JvmField var SIEGE = true; const val SIEGE_T = 4.5f; @JvmField var DIAL = true; /** Войску без часиков не верить; выключается для записей с редкими кадрами. */ @JvmField var STRICT = true; /** Какого перевеса имени хватает, когда есть часики и карта могла вернуться в руку. */ @JvmField var SOFT = 1.5f; /** Насколько ниже клетки нарисованы часики. */ const val PUT_Y = .45f
        @JvmField var LOOSE = true; /** Дробная часть эликсира, полное время высадки и приход следующей карты; выключается только для сравнений. */ @JvmField var FRAC = true
        /** Писать в журнал, почему карта соперника посчитана или нет: для разбора записей. */ var WHY = false }
    /** Очередь карт бота: что уже сыграно, появится нескоро. */
    private val queue = ArrayList<Int>()
    private var full10 = 0f; private val spell = foe?.map { book.cards[it] }?.filter { it.spell }?.map { it.cost }?.average()?.toFloat()?.takeIf { !it.isNaN() } ?: 3f

    /** Сколько стоит карта, которой бот не увидел. */ private var guess = Count.GUESS
    /** Насколько ждём от соперника каждую карту. */ private var odds: FloatArray? = null; private var known = -1
    private val byCard by lazy { Array(book.cards.size) { allow(intArrayOf(it)) } }
    /** Соперник — тренер игры, а у него всего несколько готовых колод: ждём карты только из них. */ fun school(k: Decks) { if (common != null) return; common = decks; decks = k; known = -1; for (p in puts) p.rate = null }
    /** Список колод людей, пока вместо него стоит список тренера. Три карты не сходятся ни с одной его колодой или первые же две в них не встречаются — значит, колода новая, и список тренера только мешает. */ private var common: Decks? = null
    /** Пересчитывает ожидания, когда узнали новую карту. */
    private fun expect() { val k = decks ?: return; if (foe != null || closed) { if (known != -2) { known = -2; tracks.hint.fill(0f); odds = null; guess = Count.GUESS }; return }
        val sign = memory.seen.fold(7) { a, c -> a * 31 + c }; if (sign == known) return
        common?.let { c -> if (k !== c && k.odd(memory.seen).let { it >= 3 || it == 2 && memory.seen.size == 2 }) { decks = c; log += "у тренера колода не из списка"; for (p in puts) p.rate = null; return expect() } }
        known = sign; val p = k.guess(memory.seen); odds = p
        // Невидимая карта — почти всегда заклинание: цену берём ту, что чаще бывает в таких колодах.
        var a = 0f; var w = 0f; for (c in p.indices) { val d = book.cards[c]; if (!d.spell || d.type == "zone" || c in memory.seen) continue; val q = p[c] * p[c]; w += q; a += q * d.cost }; guess = if (w > .01f) a / w else Count.GUESS
        for (i in 0 until Names.N) { var q = 0f; for (c in p.indices) if (p[c] > q && byCard[c][i]) q = p[c]; val h = if (k.hold > 0f) k.hold else HOLD; tracks.hint[i] = ((if (k.pull > 0f) k.pull else HINT) * Math.log((q + .004) / .08).toFloat()).coerceIn(-h, h * .3f) } }

    init { hp.fill(1f); full.fill(0f); gone.fill(-1f); tracks.allowed[0] = allow(mine); tracks.allowed[1] = foe?.let { allow(it) } ?: any() }

    /** Уточняет свою колоду: чего в ней нет, то своим войском быть не может. */
    fun learn(cards: IntArray) { if (cards.toSet() == mine.toSet()) return; mine = cards; tracks.allowed[0] = allow(cards) }

    /** Какие войска может выставить колода, вместе с теми, кого они порождают. */
    private fun allow(d: IntArray): BooleanArray {
        val s = HashSet<Int>(); fun add(u: Int) { if (u >= 0 && s.add(u)) { add(book.units[u].spawn); add(book.units[u].death) } }
        for (c in d) { book.cards[c].squads.forEach { add(it.unit) }; add(book.cards[c].unit); if (book.cards[c].key == "goblin_drill") add(book.unitIx.getValue("Goblin_Stab")); if (book.cards[c].key == "goblin_giant") add(book.unitIx.getValue("SpearGoblin")) }
        fun plain(n: String) = when (n) { "Goblin", "BarrelGoblin" -> "Goblin_Stab"; "DeliveryRecruit" -> "Recruit"; "ThreeMusk" -> "Musketeer"; else -> n }
        val t = s.map { book.unitIx[plain(book.units[it].name)] ?: it }.toSet()
        return BooleanArray(Names.N) { sim[it] in t && (Names.exact(units[it]) || units[it] == "hog") && units[it] !in Names.IGNORE }
    }
    /** Карта соперника, которая ставит это войско сама (а не порождает). */
    private fun cardOf(t: Track): CardDef? { val n = book.units[sim[t.unit]].name; val pool = foe?.map { book.cards[it] } ?: book.cards.toList()
        val c = pool.filter { k -> k.squads.any { book.units[it.unit].name == n } || (k.key == "goblin_barrel" && n == "Goblin_Stab") || (k.key == "royal_delivery" && n == "Recruit") || (k.key == "barb_barrel" && n == "Barbarian") || (k.key == "three_musketeers" && n == "Musketeer") }
        if (c.size < 2) return c.firstOrNull()
        // Одних и тех же гоблинов ставят разные карты: бочка падает у наших башен, банда приходит вместе с копейщиками.
        val deep = t.y > 19f; val pack = tracks.list.count { it.side == 1 && it.unit == t.unit && abs(it.born - t.born) < 1.2f }
        return c.minByOrNull { k -> val n0 = k.squads.sumOf { it.n }; (if (k.key != "barb_barrel" && k.anywhere != deep) 6 else 0) + abs(n0 - pack) + (if (HERD && pack > n0 + 1) 6 else 0) - (if (k.id in memory.seen) 3 else 0) - (odds?.let { (1.5f * Math.log((it[k.id] + .01) / .08)).toInt().coerceIn(-3, 3) } ?: 0) + (if (k.squads.size > 1) (if (tracks.list.any { o -> o.side == 1 && o.unit >= 0 && o.unit != t.unit && abs(o.born - t.born) < 1.5f && k.squads.any { q -> sim[o.unit] == q.unit } }) -2 else 2) else 0) + (if (tick - lastPaid[k.id] < 8f) 5 else 0) } }

    /** Русское имя войска для картинки «что видит бот». */
    fun title(u: Int): String { val n = sim[u]; if (n < 0) return units[u]; val c = book.cards.filter { k -> k.squads.any { it.unit == n } }.minByOrNull { it.squads.size * 10 + it.cost }; return c?.name ?: units[u].replace('_', ' ') }

    fun see(r: Reading, wall: Float) {
        val dt = if (lastSeen < 0f) 0f else (wall - lastSeen).coerceIn(0f, 3f); lastSeen = wall
        // Часы идут целыми секундами: между ними считаем сами.
        tick += dt; time += dt; if (r.clock >= 0f) sync(r.clock); if (r.boost > 0) { boost = r.boost; boostAt = tick }
        val rate = pace()
        if (r.elixir >= 0) { if (r.elixir != eInt) { val f = if (FRAC) part(r.elixir, dt, rate) else 0f; eInt = r.elixir; eAt = time - f / rate }; elixir = min(10f, r.elixir + ((time - eAt) * rate).coerceIn(0f, .9f)) }
        if (settled >= 0f && TALLY && plain()) rival = settled
        rival = min(10f, rival + dt * rate); made += dt * rate
        // Заклинания на поле не видны. Если по расчёту соперник давно сидит с полной шкалой, он, скорее всего, что-то кинул.
        if (rival > 9.7f && !(TALLY && plain())) { full10 += dt; if (full10 > 1.5f) { full10 = 0f; rival -= spell } } else full10 = 0f
        for (i in 0 until 6) { val v0 = r.towers[i]; val part = r.fill?.get(i) ?: -1f
            // Короля начинают бить, когда боковую башню уже видели: полное здоровье у него в 1,58 раза больше.
            if (i % 3 == 2 && full[i] == 0f && part >= 0f) full[i] = 4824f * (full[i / 3 * 3].takeIf { it > 0f } ?: 3052f) / 3052f
            // Число, которое спорит с полосой здоровья, прочитано неверно: из «1461» получается «146». Неуверенное число берём, только если полоса его подтверждает.
            val w = r.weak?.get(i) ?: -1; val sum = part >= 0f && full[i] > 0f
            val v = if (v0 > 0) (if (sum && abs(v0 / full[i] - part) > .09f || BARE && bare(i, v0, part)) -1 else v0) else if (w > 0 && sum && abs(w / full[i] - part) < .035f && w <= hp[i] * full[i] + 3) w else -1
            // Башню сочли упавшей, а полоса снова видна: значит, её просто закрывало войско.
            if (hp[i] <= 0f && i % 3 != 2 && r.looked?.get(i) != false) { if (r.bars[i] && part > 0f) { if (++back[i] >= 3) { hp[i] = part; gone[i] = -1f; back[i] = 0; log += "башня " + (if (i < 3) "бота" else "соперника") + " стоит, обознался" } } else back[i] = 0 }
            if (v > 0 && hp[i] > 0f) {
                if (full[i] == 0f) { full[i] = v.toFloat(); val m = if (i % 3 == 2) -1 else i / 3 * 3 + 1 - i % 3; if (m >= 0 && full[m] > full[i]) full[i] = full[m]; if (i % 3 == 2) full[i] = max(full[i], 4824f * (full[i / 3 * 3].takeIf { it > 0f } ?: 3052f) / 3052f) }
                health(i, v, part); gone[i] = -1f; mute[i] = 0
            } else if (part >= .02f && hp[i] > 0f && full[i] > 0f) { gone[i] = -1f; low[i] = 0
                // Числа не видно, полосу видно: верим ей, когда она дважды подряд показала одно и то же.
                // Башня не лечится: полоса, которая «выросла», — это блик или соседнее войско, если только мы сами раньше не ошиблись вниз.
                if (mute[i] > 0 && abs(part - bar[i]) < .03f && part < hp[i] - .03f) hp[i] = part
                if (part > hp[i] + .07f) { if (++rise[i] >= 5) { hp[i] = part; rise[i] = 0 } } else rise[i] = 0
                bar[i] = part; mute[i]++
            } else if (i % 3 != 2 && hp[i] > 0f && r.looked?.get(i) != false) { if (r.bars[i] || BARE && w >= 100) gone[i] = -1f else { if (gone[i] < 0f) { gone[i] = time; miss[i] = 0 }; miss[i]++; if (time - gone[i] > 2.5f && miss[i] >= 4 && full[i] > 0f) { hp[i] = 0f; log += "упала башня " + (if (i < 3) "бота" else "соперника") } } } }
        flying(r); tracks.update(r.spots, tick); unpack(); clocks(r.dials); vouch(r.dials); siege(); if (r.air.isNotEmpty() || bolts.isNotEmpty()) bolt(r.air); doubt(); if (r.yard != null) ring(r.yard) else if (rings > 0) rings--; charge(); if (DIAL) { tie(); note() }
        if (began < 0f && synced) began = if (time < 12f) 0f else time
        if (began >= 0f) { val all = if (closed) memory.seen else foe?.toList() ?: emptyList(); settled = count.run(shown, time, began, all, miss = guess); val e = count.run(shown, time, began, all, fresh(), guess, if (DIAL) memory.seen else emptyList()); if (TALLY && plain()) rival = e }
    }

    /**
     * Дробная часть эликсира. На экране видно только целое число. Когда оно подросло, капля только что набралась. А когда упало, это карта списала целую
     * цену, и дробная часть осталась прежней: раньше бот считал её нулём и до полкапли терял — модель зря ждала.
     */
    private fun part(n: Int, dt: Float, rate: Float): Float { if (eInt < 0) return 0f; if (n > eInt) return min(.5f, dt * rate * .5f)
        val was = min(10f, eInt + min(.99f, (time - eAt) * rate)); val cost = sent.firstOrNull { was - it.card.cost in n - .4f..n + 1.4f }?.card?.cost ?: Math.round(was - n - .5f); return (was - cost - n).coerceIn(0f, .97f) }

    /**
     * Число над королём без полосы. До первого удара у короля нет ни числа, ни полосы, а сеть иногда читает там «6» от его уровня. Тренер Чеддер, 30.12:
     * бот решил, что у чужого короля 6 здоровья, бросил в него Огненный шар и разбудил его пушку. Двузначному числу без полосы не верим.
     */
    private fun bare(i: Int, v: Int, part: Float) = i % 3 == 2 && part < 0f && v < 100 && hp[i] > .12f

    private var synced = false; private var skew = 0f; private var skews = 0; private var boost = 0; private var boostAt = -99f
    /**
     * Часы игры. Назад время не идёт: «1:53» дополнительного времени — это 187-я секунда, а не 67-я. Если же часы три раза подряд
     * говорят одно и то же, а наше время с ними спорит, значит, ошиблись мы.
     */
    private fun sync(c0: Float) {
        val c = if (c0 in 60f..180f && abs(c0 + 120f - time) < abs(c0 - time)) c0 + 120f else c0; val d = c - time
        if (!synced || d > .2f && d < 6f) { time = if (synced) c else c0; if (!synced) { made += gain(time); rival = min(10f, rival + gain(time)) }; synced = true; skews = 0; return }
        if (d >= -1.2f && d < 6f) { skews = 0; return }
        if (skews > 0 && abs(c - tick - skew) < 1.6f) skews++ else { skew = c - tick; skews = 1 }
        if (skews >= 3) { time = c; skews = 0 }
    }
    /** Сколько эликсира накапало к секунде [t], если бот включился посреди боя. */
    private fun gain(t: Float) = min(t, 120f) / 2.8f + max(0f, min(t, 240f) - 120f) / 1.4f + max(0f, t - 240f) / .933f
    /** Свои карты: по ним тем же счётом считаем свой эликсир и сверяем с настоящей шкалой. */ private val laid = ArrayList<Shown>(); val mineCount get() = Count.sum(laid.map { it.at to book.cards[it.card].cost.toFloat() }, time, max(0f, began))
    /** Счёт по всему бою сразу, см. [Count]. */ val count = Count(book); private var began = -1f
    /** Обычный бой: капли прибывают по часам. В особых режимах скорость другая, там считаем по-старому. */ private fun plain() = began >= 0f && (boost <= 0 || tick - boostAt >= 4f || abs(boost / 2.8f - 1f / now.rate(time)) < .1f || abs(time - 120f) < 3f || abs(time - 240f) < 3f)
    /** Сколько эликсира прибывает в секунду: по капле под часами, а пока её не разобрали — по времени боя. */
    private fun pace() = if (boost > 0 && tick - boostAt < 4f) boost / 2.8f else 1f / now.rate(time)

    /** Кадры после конца боя: панели уже нет, но поле ещё видно. По ним узнаём, какая башня упала последней. */
    private val left = IntArray(6); private var ends = 0
    fun ending(hpNow: IntArray, bars: BooleanArray) { if ((0 until 6).count { hpNow[it] > 0 || bars[it] } < 2) return; ends++; for (i in 0 until 6) if (hpNow[i] > 0 || bars[i]) left[i]++ }
    fun resume() { ends = 0; left.fill(0) }
    /** Итог боя: сколько корон у бота и у соперника. */
    fun crowns(): IntArray {
        // Пропало сразу несколько крепких башен — это камера отъехала, а не башни упали.
        val many = ends >= 2 && (0 until 6).count { it % 3 != 2 && hp[it] > 0f && full[it] > 0f && left[it] * 3 < ends } >= 2
        // В дополнительное время бой кончает и боковая башня, поэтому крепкого короля упавшим не считаем: его полоса просто уехала вместе с камерой.
        val alive = if (time > 181f) .35f else .97f
        fun of(a: Int): Int { if (hp[a + 2] <= 0f) return 3; return (if (hp[a] <= 0f) 1 else 0) + (if (hp[a + 1] <= 0f) 1 else 0) }
        // В дополнительное время при равном счёте падает ровно одна башня. Камера отъехала, пропали обе слабые — упала та, у которой оставалось меньше.
        val over = synced && time in 181f..297f; val even = of(3) == of(0); val down = ArrayList<Int>()
        for (i in 0 until 6) { val side = i % 3 != 2
            // После боя башни не видно на большинстве кадров, а раньше она стояла — значит, упала последней.
            val fell = if (ends >= 2) left[i] * 3 < ends && (if (side) full[i] > 0f && (!many || hp[i] < .5f) else hp[i] < alive)
                // Кадров после боя нет: верим тому, что полоса слабой башни пропала перед самым концом.
                else side && hp[i] > 0f && hp[i] <= .3f && gone[i] >= 0f && time - gone[i] > .5f
            if (fell) down += i }
        // Бой 31.12 в 19:59: у нашего короля оставался 1 %, у чужого 78 %, но после конца чужого заслонила надпись, и поражение записалось победой. Король с большим запасом за миг не падает.
        for (k in intArrayOf(2, 5)) { val o = 7 - k; if (k in down && hp[k] > .3f && hp[o] > 0f && hp[o] < hp[k] * .4f) { down -= k; if (o !in down) down += o } }
        if (over && !even) down.clear() else if (over && down.size > 1) { val i = down.minByOrNull { hp[it] * full[it].coerceAtLeast(1f) }!!; down.clear(); down += i }; for (i in down) hp[i] = 0f
        // Панель пропала, часы ещё шли, а дополнительного времени не было: так бой кончается, только когда упал король.
        if (ends >= 1 && synced && time < 178f && hp[2] > 0f && hp[5] > 0f) hp[if (hp[2] * 10f + hp[0] + hp[1] <= hp[5] * 10f + hp[3] + hp[4]) 2 else 5] = 0f
        // В дополнительное время бой кончается с первой же упавшей башней. Счёт равный, а часы ещё шли — значит, упала самая слабая.
        // Камера могла отъехать так, что башен не видно ни на одном кадре, поэтому кадров после конца не ждём.
        if (over && of(3) == of(0)) (0 until 6).filter { hp[it] > 0f && hp[it] < .5f }.minByOrNull { hp[it] * full[it].coerceAtLeast(1f) }?.let { hp[it] = 0f }
        return intArrayOf(of(3), of(0))
    }

    /**
     * Новое число над башней. Надпись сыгранной карты закрывает часть цифр: из 3588 остаётся «35». Поэтому резкому падению верим не сразу,
     * а если цифр стало меньше на две и больше — только когда за три секунды число не вернулось. Ошиблись — поправляемся вверх.
     */
    private fun health(i: Int, v: Int, part: Float) {
        val q = min(1f, v / full[i]); val was = (hp[i] * full[i]).toInt()
        if (q > hp[i] + .004f) { if (part >= 0f && abs(q - part) < .05f && q > hp[i] + .05f || part < 0f && q > hp[i] + .02f) { if (up[i] > 0 && abs(up[i] - v) < full[i] * .15f) { if (++rise[i] >= (if (part >= 0f) 3 else 1)) { hp[i] = q; up[i] = 0; rise[i] = 0 } } else { up[i] = v; rise[i] = 0 } }; low[i] = 0; return }
        up[i] = 0; if (q > hp[i]) return
        if (hp[i] - q <= .3f || part >= 0f && abs(q - part) < .06f) { hp[i] = q; low[i] = 0; return }
        val cut = v.toString().length <= was.toString().length - 2
        if (low[i] == 0 || v > low[i] * 1.1f + 5) { low[i] = v; lowAt[i] = tick; return }
        if (!cut || tick - lowAt[i] >= 3f) { hp[i] = q; low[i] = 0 }
    }
    /** Сколько раз подряд посмотрели на башню и не нашли полосы; сколько раз подряд увидели полосу упавшей. */ private val miss = IntArray(6); private val back = IntArray(6)
    /** Сколько раз подряд здоровье показалось больше прежнего. */ private val rise = IntArray(6)
    private val mute = IntArray(6); private val bar = FloatArray(6)
    private val up = IntArray(6); private val lowAt = FloatArray(6)

    /** Сколько разных войск соперника явно не из названной колоды. */
    private val alien = HashSet<Int>(); private val met = HashSet<Int>(); private var owed = 0f
    /** Кем на самом деле похожи быть войска, которых в «известной» колоде нет: имя → когда появились. */ private val strange = HashMap<Int, ArrayList<Float>>()
    /** Колода соперника названа неверно? Тогда чужие войска получают чужие имена: Спарки становится Пушкой. Два таких случая — и колоду забываем. */
    private fun doubt() {
        if (foe == null && !closed) return
        for (t in tracks.list) if (t.side == 1 && t.firm && t.hits >= 3) { met += t.id; if (t.odd > ALIEN * t.weight) alien += t.id else alien -= t.id }
        // Одного и того же незнакомца видели дважды: значит, в «известную» колоду попала лишняя карта, а его карты там нет.
        if (closed && LOOSE) for (t in tracks.list) { if (t.side != 1 || !t.firm || t.hits < 4 || t.marks == 0 || t.odd <= ALIEN * t.weight) continue
            var b = -1; for (i in 0 until Names.N) if (sim[i] >= 0 && Names.exact(units[i]) && (b < 0 || t.name[i] > t.name[b])) b = i; if (b < 0 || tracks.allowed[1]?.get(b) != false) continue
            val l = strange.getOrPut(b) { ArrayList() }; if (l.none { abs(it - t.born) < 3f }) l += t.born
            if (l.size >= 2) { closed = false; strange.clear(); alien.clear(); met.clear(); tracks.allowed[1] = any(); val done = tracks.list.filter { it.side == 1 && it.paid && it.card >= 0 }; tracks.forget(1); done.forEach { it.paid = true }
                evict(); return } }
        if (alien.size >= 2 && alien.size * 3 >= met.size && closed) { closed = false; tracks.allowed[1] = any(); val done = tracks.list.filter { it.side == 1 && it.paid }; tracks.forget(1); done.forEach { it.paid = true }; alien.clear(); met.clear(); strange.clear(); log += "в колоде соперника есть незнакомая карта: снова смотрю все"; if (LOOSE) evict(); return }
        if (alien.size >= 2 && alien.size * 3 >= met.size) { foe = null; tracks.allowed[1] = any(); tracks.forget(1)
            // Списанное под чужими именами возвращаем: сейчас те же войска посчитаются заново.
            rival = min(10f, rival + owed); owed = 0f; spent = 0f; drops.clear(); memory.seen.clear(); memory.order.clear(); shown.clear(); lastPaid.fill(-99f); log += "похоже, у соперника другая колода: дальше узнаю его карты сам" }
    }
    /** Незнакомцу нужно место среди восьми карт: убираем ту, которую видели реже и хуже всех. Без этого колода тут же «закрывалась» снова, с той же ошибкой. */
    private fun evict() { memory.seen.filter { !book.cards[it].spell }.minWithOrNull(compareBy({ times[it] }, { proof[it] }))?.let { log += "лишняя карта в колоде соперника: ${book.cards[it].name}"; forget(it) } }
    private fun any() = BooleanArray(Names.N) { units[it] !in Names.IGNORE && sim[it] >= 0 }

    /** Карты соперника по порядку: какая, когда и где. */
    private val shown = ArrayList<Shown>()

    /** Сколько эликсира соперник получил с начала боя и сколько потратил на увиденные карты. */
    private var made = Duel.START_ELIXIR; private var spent = 0f; private val after = FloatArray(book.cards.size)
    val foeSpent get() = spent; val foeMade get() = made
    /** Через сколько секунд соперник может сыграть ту же карту снова: до этого нужно сыграть четыре других и накопить на все пять. */
    private fun cycle(c: CardDef): Float { if (lastPaid[c.id] < 0f) return 0f
        val others = memory.seen.filter { it != c.id }.map { book.cards[it].cost }.sorted().take(4).toMutableList(); while (others.size < 4) others += 1; others.sort()
        return max(5f, .8f * (others.take(4).sum() + c.cost - after[c.id] - 1f) / pace()) }
    /** Мог ли соперник поставить карту туда, где войско появилось: на свою половину, а после падения нашей башни — и чуть дальше. */
    private fun placed(c: CardDef, t: Track): Boolean = t.taken || c.anywhere || c.spell || t.born < 3f || lastPaid[c.id] < 0f && t.marks >= 2 && t.sure > 2f || t.y0 < 17.6f || t.y0 < 21.6f && (if (t.x0 < 9f) hp[0] <= 0f || gone[0] >= 0f else hp[1] <= 0f || gone[1] >= 0f)

    private class Drop(val card: CardDef, val born: Float)
    private val drops = ArrayList<Drop>()

    /** Бочка со скелетами лопается над башней: семь скелетов из неё бот считал Кладбищем за пять капель. */ private val mothers = listOf("witch", "night_witch", "tombstone", "skeleton_king", "skeleton_barrel").map { units.indexOf(it) }; private val kids = listOf("skeleton", "bat").map { units.indexOf(it) }
    /** Скелет или мышь рядом с ведьмой, Гробницей, Королём скелетов или на Кладбище: их привела другая карта. Ищем и среди тех, кого только что потеряли из виду. */
    private val giant = units.indexOf("goblin_giant"); private val sack = listOf("goblin", "spear_goblin").map { units.indexOf(it) }
    private fun kid(t: Track) = t.unit in sack && (tracks.list + tracks.lost).any { o -> o.side == 1 && o.unit == giant && o.born < t.born && t.born - o.last < 3f && abs(o.x - t.x0) + abs(o.y - t.y0) < 4.5f } || t.unit in kids && (t.born - yardAt < 11f || (tracks.list + tracks.lost).any { o -> o.side == 1 && o.unit in mothers && o.born <= t.born + .5f && t.born - o.last < 4f && abs(o.x - t.x0) + abs(o.y - t.y0) < 7f })

    /** Отбился от своей стаи: рядом уже бегут такие же, и за них заплачено. Армия скелетов рассыпается, и каждый новый след казался отдельной картой «Скелеты». */
    private fun flock(t: Track, c: CardDef) = c.squads.sumOf { it.n } >= 3 && (tracks.list + tracks.lost).any { o -> o !== t && o.side == 1 && o.paid && o.unit >= 0 && sim[o.unit] >= 0 && kind(sim[o.unit]) == kind(sim[t.unit]) && o.born < t.born - .6f && t.born - o.last < 1.5f && abs(o.x - t.x0) + abs(o.y - t.y0) < 5.5f }

    /** Скелеты ведьмы и гробницы, гоблины из куста: их привела другая карта. */
    private fun born(t: Track) = tracks.list.any { o -> o !== t && o.side == 1 && o.firm && o.unit >= 0 && sim[o.unit] >= 0 && (book.units[sim[o.unit]].spawn == sim[t.unit]) && abs(o.x - t.x) + abs(o.y - t.y) < 5f } || kid(t)
    /** Потерянный и найденный след — не новая карта. */
    private fun again(t: Track) = tracks.lost.any { o -> o.side == 1 && o.paid && o.unit == t.unit && o.last < t.born + .1f && t.born - o.last < 5f && abs(o.x - t.x) + abs(o.y - t.y) < 1.5f + 1.5f * (t.born - o.last) } ||
        tracks.lost.any { o -> o.side == 1 && o.unit >= 0 && sim[o.unit] >= 0 && book.units[sim[o.unit]].death.let { it >= 0 && kind(it) == kind(sim[t.unit]) } && abs(o.x - t.x) + abs(o.y - t.y) < 4f }
    /**
     * Войска, которые уже на поле, но имя ещё не доказано. Эликсир за них соперник отдал в ту же секунду, поэтому списываем сразу, по самой похожей карте:
     * Ночную ведьму бот пять секунд путал с Тёмным принцем, и всё это время полоска показывала десять капель.
     */
    private fun fresh(): List<Count.Play> { val l = ArrayList<Count.Play>(); if (!HASTE) return l; val near = HashMap<Put, CardDef>()
        if (DIAL) for (t in tracks.list) { if (t.side != 1 || t.paid || t.unit < 0 || t.sure < .5f || !Names.exact(units[t.unit])) continue; val c = cardOf(t) ?: continue; val p = putOf(t, c) ?: continue; if (p !in near) near[p] = c }
        // Часики были, а войско не узнали: эликсир за него всё равно потрачен.
        for (p in puts) if (p.real && p.card < 0) { val c = near[p]; val at = time - (tick - p.at); l += if (c != null) Count.Play(-1, at, c.cost.toFloat()) else Count.Play(-1, at, 3.5f, could = could(p)) }
        for (t in tracks.list) { if (DIAL && t.side == 1 && t.unit >= 0 && (ours(t) || watched(t.born) || putOf(t, null) != null)) continue
            if (t.side != 1 || t.paid || !t.firm || t.unit < 0 || t.marks < (if (tracks.allowed[0]?.get(t.unit) == true) 2 else 1) || t.y0 > 17.6f || tick - t.born !in .15f..7f || !Names.exact(units[t.unit])) continue
            val c = cardOf(t) ?: continue; val at = time - (tick - t.born); if (tick - lastPaid[c.id] < cycle(c) || !placed(c, t) || born(t) || again(t)) continue
            if (l.any { abs(it.at - at) < 1.3f } || drops.any { abs(it.born - t.born) < 1.3f && makes(it.card, t.unit) }) continue
            l += Count.Play(-1, at, c.cost.toFloat()) }
        return l }
    /** Эликсир соперника без ещё не узнанных войск: от него считаем, когда карта узнана. */ private var settled = -1f
    /** Снимки для записи: карта соперника и где её видно. */ val faces = ArrayList<Face>()
    class Face(@JvmField val card: Int, @JvmField val x: Float, @JvmField val y: Float)

    /** Карта соперника, которую видно по часикам: где и в какую секунду её положили. [card] −1 — ещё не узнали, какая она. */
    class Put(@JvmField val x: Float, @JvmField val y: Float, @JvmField val t0: Float, @JvmField val d0: Float) { @JvmField var at = t0 - (if (d0 > .96f) 1.2f else d0); @JvmField var last = t0; @JvmField var done = d0; @JvmField var hits = 1; @JvmField var card = -1
        /** Стрелка посреди круга — это точно часики; полный круг проверяем вторым кадром. */ @JvmField var real = d0 in .02f.. .96f; @JvmField var len = 1f; @JvmField var told = false
        /** Ответы сети под часиками: логарифмы вероятности каждой карты, сложенные по кадрам, и сколько их. */ @JvmField var votes: FloatArray? = null; @JvmField var looks = 0; /** Карту назвала эта сеть, а не войско на поле. */ @JvmField var cued = false; @JvmField var rate: FloatArray? = null; @JvmField var told2 = 0; /** Часики над бомбой, а не над картой. */ @JvmField var bomb = false; /** Какой картой уже стоит в просчёте раньше глаз и чьи это войска, см. Brain.early. */ @JvmField var shown = -1; @JvmField val uids = HashSet<Int>()
        /** Что потом увидели глаза: войско, которое долго и уверенно зовётся картой, которой по часикам не было. */ @JvmField var late: FloatArray? = null }
    /** Часики, под которыми сейчас стоит посмотреть, какая карта вышла. */
    fun asks(): List<Put> = puts.filter { it.real && it.looks < 9 && tick - it.at in Under.FROM..Under.TILL }
    /** Ответ сети [l] по часикам [p]; [kinds] — номер карты для каждого места в ответе. */
    fun vote(p: Put, l: FloatArray, kinds: IntArray) { val v = p.votes ?: FloatArray(book.cards.size + 1).also { p.votes = it }; val got = FloatArray(v.size) { MISS }
        for (i in kinds.indices) { val c = kinds[i]; if (c == OTHER) continue; val j = if (c == BOMB) book.cards.size else c; got[j] = max(got[j], l[i]) }; for (i in v.indices) v[i] += max(got[i], MISS); p.looks++ }
    /** Насколько каждая карта подходит к часикам [p]: ответ сети и имена войск рядом. Последнее место — «не карта». */
    private fun rate(p: Put): FloatArray { val v = p.votes!!; val k = CUE_W * min(p.looks, 4).toFloat() / p.looks; val s = FloatArray(v.size) { v[it] * k }; val told = foe
        for (c in book.cards) if (c.spell && c.type != "zone" || told != null && c.id !in told) s[c.id] = -99f
        for (t in tracks.list) { if (t.side != 1 || t.unit < 0 || t.fixed >= 0 || !t.firm || t.sure <= 0f || ours(t) || !Names.exact(units[t.unit])) continue; if (t.born < p.at - .3f || t.born - p.at > 2.6f || off(p, t.born, t.x0, t.y0, 3f) >= 1f) continue
            val c = cardOf(t) ?: continue; val add = CUE_T * min(t.sure, 5f) / (1 + tracks.list.count { it !== t && it.side == 1 && it.unit == t.unit && abs(it.born - t.born) < 1.2f }); s[c.id] += add }
        // Арбалет в этом бою уже прятался под этим именем: второй раз не верим.
        if (mask >= 0) s[bow] = max(s[bow], s[mask] + 2f)
        return s }
    /** Все часики боя разом: какие восемь карт их объясняют и что где вышло, см. [Guess]. Имя прежней карты может смениться. */
    private fun cue() { if (!CUE) return; val news = later2(); if (!news && puts.none { it.votes != null && it.looks != it.told2 && it.looks >= 2 }) return
        val l = puts.filter { it.real && it.votes != null && it.looks >= 2 }; if (l.isEmpty()) return; for (p in l) if (tick - p.at < 3.4f || p.rate == null) { p.rate = rate(p); p.told2 = p.looks }
        val z = book.cards.size; for (p in l) { val r = p.rate!!; var b = 0; for (i in 0 until z) if (r[i] > r[b]) b = i; if (p.looks >= 3 && r[z] > r[b] + 1f && p.card < 0) { p.real = false; if (WHY) log += "?? под часиками бомба" } }
        for (p in l) if (p.real && blown(p)) { if (p.card >= 0) undo(p); p.real = false; p.bomb = true; bombs++; log += "это не карта, а бомба" }
        val q = l.filter { it.real }.sortedBy { it.at }; if (q.isEmpty()) return
        // Заклинания и карты без часиков тоже занимают место в колоде и в круге.
        val free = shown.filter { x -> val c = book.cards[x.card]; c.spell && c.type != "zone" }; val room = max(1, 8 - free.map { it.card }.distinct().size)
        val q0 = decks?.price ?: .5f; val price = FloatArray(z) { i -> -q0 * Math.log((((odds?.get(i) ?: .05f) + .01f) / .06f).toDouble()).toFloat().coerceIn(-3f, 3f) }
        val pick = Guess.run(q.map { z0 -> val e = z0.late; val b = z0.rate!!; if (e == null) b else FloatArray(b.size) { b[it] + e[it] } }, FloatArray(q.size) { q[it].at }, FloatArray(free.size) { tick - (time - free[it].at) }, price, room, NO_CARD)
        for ((i, p) in q.withIndex()) { val c = pick[i]; if (c < 0 || c == p.card) continue; if (p.card < 0 && p.looks < 3 && p.rate!![c] < NO_CARD + 2.5f) continue; if (p.card >= 0 && p.rate!![c] + (p.late?.get(c) ?: 0f) < p.rate!![p.card] + (p.late?.get(p.card) ?: 0f) + 1f && p.card in pick) continue; swap(p, book.cards[c]) } }
    /** Не считать часики над бомбой погибшего войска картой. */ @JvmField var BOMBS = true; /** Сколько бомб за бой узнал. */ var bombs = 0; private set
    private val bombers by lazy { setOf("GiantSkeleton", "Balloon").mapNotNull { book.unitIx[it] }.toSet() }
    /** Бой 01.01 (09:45): Гигантский скелет погиб, над его бомбой пошли такие же красные часики, и бот списал сопернику Колдуна за 5 эликсира.
     * Сама бомба для глаз похожа на скелета, зато стрелка над ней ползёт три секунды, а над войском — одну. */
    private fun blown(p: Put): Boolean = BOMBS && p.len >= 2.2f && p.hits >= 2 && (tracks.list + tracks.lost).any { t -> t.side == 1 && t.unit >= 0 && sim[t.unit] in bombers && t.hits >= 4 && t.last > p.t0 - 1.5f && t.born < p.t0 - 1f && abs(t.x - p.x) < 2.2f && abs(t.y - p.y + PUT_Y) < 2.6f }
    /** Карта, которая ставит ровно одно войско [u]; null — такое ставят несколько карт или пачкой. */
    private val alone1 by lazy { arrayOfNulls<CardDef>(Names.N).also { o -> for (u in 0 until Names.N) { if (sim[u] < 0 || !Names.exact(units[u]) || units[u] in Names.IGNORE) continue; val k = book.cards.filter { c -> !c.spell && c.squads.any { kind(it.unit) == kind(sim[u]) } }; o[u] = k.singleOrNull()?.takeIf { c -> c.squads.sumOf { it.n } == 1 } } } }
    /**
     * Сеть под часиками смотрит две секунды, а войско потом видно ещё десять. Мини П.Е.К.К.А. в бою 31.12 (12:18) глаза узнавали десятки кадров подряд, но имя «Тёмный
     * принц», данное по часикам, уже не менялось. Если войско долго и уверенно зовётся картой, которой у соперника не числится, ищем часики, из-под которых оно могло выйти.
     */
    private fun later2(): Boolean { if (!LATE) return false; var any = false
        for (t in tracks.list) { if (t.side != 1 || !t.firm || t.hits < 5 || tick - t.last > .05f || t.mass < 2.5f || t.marks < 3) continue
            var a = -1; for (i in 0 until Names.N) if (sim[i] >= 0 && units[i] !in Names.IGNORE && (a < 0 || t.name[i] > t.name[a])) a = i; val c = alone1[a] ?: continue; if (foe?.contains(c.id) == false) continue
            var b = -1e9f; for (i in 0 until Names.N) if (sim[i] >= 0 && units[i] !in Names.IGNORE && kind(sim[i]) != kind(sim[a]) && t.name[i] > b) b = t.name[i]; val gap = (t.name[a] - b) / t.mass; if (gap < LATE_GAP) continue
            // Своё войско с чужим значком рядом: такую же карту недавно сыграл бот.
            if (ours(t) || owns.any { it.card?.id == c.id && tick - it.at < 15f }) continue
            val v = book.units[c.squads[0].unit].speed
            fun far(p: Put) = dist(p.x, p.y - PUT_Y, t.x, t.y)
            fun can(p: Put): Boolean { val age = tick - p.at; return p.real && p.votes != null && p.rate != null && age in 1.5f..25f && t.y >= p.y - 3f && far(p) <= 3f + v * max(0f, age - 1f) * 1.2f }
            fun add(p: Put): FloatArray { val l = p.late ?: FloatArray(book.cards.size + 1).also { p.late = it }; 
                // Чем увереннее сеть под часиками, тем труднее взгляду её переспорить.
                // Глаза передумали: прежний голос этого же войска забираем назад.
                if (t.say != c.id || t.sayTo !== p) { val was = t.sayTo?.late; if (was != null && t.say >= 0) { was[t.say] = max(0f, was[t.say] - t.said); any = true }; t.say = c.id; t.sayTo = p; t.said = 0f }
                val cap = min(LATE_MAX, 2.5f - 4f * (p.votes!!.max() / p.looks).coerceAtMost(-.35f)); if (l[c.id] < cap) { val z = LATE_W * min(gap, 2.5f); l[c.id] += z; t.said += z; any = true }; return l }
            // Карта уже названа верно: взгляд её подтверждает, чтобы следующие часики не сбили.
            val same = puts.filter { it.real && it.card == c.id && tick - it.at < 45f }; if (same.isNotEmpty()) { same.filter { can(it) }.maxByOrNull { it.at }?.let { add(it); if (t.fixed >= 0 && kind(sim[t.fixed]) != kind(sim[a])) t.fixed = -1 }; continue }
            if (tick - lastPaid[c.id] < 45f) continue
            var q: Put? = null; var w = -1e9f
            for (p in puts) { if (!can(p)) continue; val age = tick - p.at; val o = if (p.card >= 0) book.cards[p.card] else null; if (o != null && o.squads.sumOf { it.n } > 1) continue
                // Своё войско этих часиков тоже на поле и узнано — значит, это не оно.
                if (o != null && tracks.list.any { z -> z !== t && z.side == 1 && z.firm && z.hits >= 5 && z.unit >= 0 && sim[z.unit] >= 0 && o.squads.any { kind(it.unit) == kind(sim[z.unit]) } && z.name[z.unit] >= z.name.max() - .1f && dist(p.x, p.y, z.x, z.y) < 3f + v * age }) continue
                val e = p.rate!![c.id] - (if (o != null) p.rate!![o.id] else -9f) - .1f * far(p) - .1f * age; if (e > w) { w = e; q = p } }
            add(q ?: continue) }
        return any }
    /** Часикам [p] даём карту [c], а прежнюю, если была, забираем вместе с её эликсиром. */
    /** Башня бота, секунда и сколько здоровья ушло: последние падения. */ private class Fall(val tower: Int, val at: Float, val by: Float)
    private val falls = ArrayDeque<Fall>(); private val was = floatArrayOf(1f, 1f, 1f)
    /** Под каким чужим именем в этом бою прятался Арбалет: номер карты; −1 — ни под каким. */ var mask = -1; private set
    private val bow by lazy { book.cardIx["xbow"] ?: -1 }; private val bowUnit by lazy { if (bow < 0) -1 else { val n = book.units[book.cards[bow].squads[0].unit].name; units.indices.firstOrNull { sim[it] >= 0 && Names.exact(units[it]) && book.units[sim[it]].name == n } ?: -1 } }
    /**
     * Бой 31.12 в 19:59: Арбалет все четыре раза назван Пушкой, и бот смотрел, как он расстреливает башни из-за реки. Глаза могут ошибиться и дальше, а физика нет:
     * башня быстро и ровно теряет здоровье, рядом с ней никого, а здание соперника стоит там, откуда со своим именем не достаёт. Так бьёт только Арбалет.
     */
    private fun siege() { if (!SIEGE || bow < 0 || bowUnit < 0) return
        for (i in 0..2) { if (hp[i] < was[i] - .004f) falls.addLast(Fall(i, tick, was[i] - hp[i])); was[i] = hp[i] }
        while (falls.isNotEmpty() && tick - falls.first().at > SIEGE_T) falls.removeFirst()
        for (i in 0..2) { val f = falls.filter { it.tower == i }; if (f.size < 3 || f.last().at < tick - .01f) continue; val lost = f.sumOf { it.by.toDouble() }.toFloat() - f[0].by; val span = f.last().at - f[0].at
            if (span < 1.2f || lost < .05f || lost / span < .025f || f.any { it.by > .16f }) continue
            val tx = if (i == 0) 3.5f else if (i == 1) 14.5f else 9f; val ty = if (i == 2) 29f else 25.5f; fun house(t: Track) = t.unit >= 0 && sim[t.unit] >= 0 && book.units[sim[t.unit]].building
            if (tracks.list.any { it.side == 1 && tick - it.last < 1.5f && !house(it) && dist(it.x, it.y, tx, ty) < 8f }) continue
            // Арбалет или Мортира уже узнаны и достают: всё объяснено.
            val near = tracks.list.filter { it.side == 1 && it.firm && it.hits >= 4 && tick - it.last < 2f && house(it) && dist(it.x, it.y, tx, ty) < 13.6f }; if (near.any { dist(it.x, it.y, tx, ty) < book.units[sim[it.unit]].range + 2.6f }) continue
            // Арбалет уже найден и ещё стоит: виноват он, а не постройка рядом. Глаза могли его переименовать — возвращаем имя.
            val had = puts.lastOrNull { it.real && it.card == bow && tick - it.at < 35f && dist(it.x, it.y - PUT_Y, tx, ty) < 13.6f }
            if (had != null) { near.filter { dist(had.x, had.y - PUT_Y, it.x, it.y) < 1.8f }.minByOrNull { dist(had.x, had.y - PUT_Y, it.x, it.y) }?.let { it.fixed = bowUnit; it.unit = bowUnit; it.sure = max(it.sure, 3f); it.card = bow; it.paid = true }; continue }
            val t = near.maxByOrNull { (it.name[bowUnit] - it.name[it.unit]) / max(1f, it.mass) } ?: continue
            val q = puts.filter { it.real && it.at < tick && dist(it.x, it.y - PUT_Y, t.x, t.y) < 1.8f }.maxByOrNull { it.at }; val old = if (q != null && q.card >= 0) q.card else t.card; if (old == bow) { t.fixed = bowUnit; t.unit = bowUnit; continue }
            if (old >= 0 && !book.cards[old].spell && book.cards[old].squads.any { book.units[it.unit].building }) mask = old
            log += "башню бьёт издалека не ${if (old >= 0) book.cards[old].name else "что-то"}, а Арбалет"
            if (q != null) { (q.late ?: FloatArray(book.cards.size + 1).also { q.late = it })[bow] += 20f; if (q.rate == null) q.rate = q.votes?.let { rate(q) }; swap(q, book.cards[bow]) }
            t.fixed = bowUnit; t.unit = bowUnit; t.sure = max(t.sure, 3f); t.card = bow; t.paid = true; falls.clear(); return } }
    /** Часики назвали одну карту, а глаза вышедшее из-под них войско уверенно зовут другой: какой она на самом деле была, см. [mend]. */
    private class Spat(val p: Put, val t: Track, val c: CardDef, val unit: Int, val gap: Float)
    private fun spats(): List<Spat> { val l = ArrayList<Spat>(); if (!DIAL || !CUE) return l
        for (t in tracks.list) { if (t.side != 1 || !t.firm || t.hits < 3 || t.mass < 1.2f || tick - t.last > .05f || ours(t)) continue
            var a = -1; for (i in 0 until Names.N) if (sim[i] >= 0 && units[i] !in Names.IGNORE && (a < 0 || t.name[i] > t.name[a])) a = i; if (a < 0 || !Names.exact(units[a])) continue; val c = alone1[a] ?: continue
            val p = puts.filter { it.real && it.at - t.born in -2.6f..0.7f && off(it, t.born, t.x0, t.y0, 2.4f) < 1f }.minByOrNull { off(it, t.born, t.x0, t.y0, 2.4f) + abs(it.at - t.born) * .2f } ?: continue
            if (p.card < 0 || p.card == c.id || tick - p.at > 6f) continue; val o = book.cards[p.card]; if (o.spell || o.squads.sumOf { it.n } > 1 && o.squads.size < 1 || makes(o, a)) continue
            var b = -1e9f; for (i in 0 until Names.N) if (sim[i] >= 0 && units[i] !in Names.IGNORE && kind(sim[i]) != kind(sim[a]) && t.name[i] > b) b = t.name[i]; l += Spat(p, t, c, a, (t.name[a] - b) / t.mass) }; return l }
    private fun undo(p: Put) { val o = p.card
        if (o >= 0) { val d = book.cards[o]; val at = time - (tick - p.at); if (times[o] <= 1) forget(o) else { times[o]--; spent = max(0f, spent - d.cost); shown.indices.filter { shown[it].card == o }.minByOrNull { abs(shown[it].at - at) }?.let { shown.removeAt(it) } }; rival = min(10f, rival + d.cost)
            for (t in tracks.list) if (t.card == o && abs(t.born - p.at) < 2.6f) { t.card = -1; t.fixed = -1 }; if (closed) { closed = false; tracks.allowed[1] = null }; log += "поправка: под часиками была не ${d.name}"; p.card = -1; fixed2++ } }
    private fun swap(p: Put, c: CardDef) { undo(p)
        if (memory.seen.size >= 8 && c.id !in memory.seen) memory.seen.filter { x -> !book.cards[x].spell && puts.none { it !== p && it.card == x } }.minByOrNull { proof[it] }?.let { forget(it) }
        proof[c.id] = max(proof[c.id], 6f); p.card = -1; val keep = puts.filter { it !== p }.associateWith { it.card }; buy(c, p.at, p.x, p.y - PUT_Y); for ((k, v) in keep) k.card = v; p.card = c.id; p.cued = true; drops += Drop(c, p.at + .9f); if (drops.size > 12) drops.removeAt(0); cued++ }
    /** Сколько имён исправлено задним числом. */ var fixed2 = 0; private set
    /** Войска, которые вышли из-под этих часиков, — это войска той же карты: чужое имя им больше не дать. */
    private fun christen() { if (!CUE) return
        for (p in puts) { if (!p.cued || p.card < 0 || tick - p.at !in .8f..3.4f) continue; val c = book.cards[p.card]; if (c.squads.isEmpty()) continue; val n = c.squads.sumOf { it.n }; val wide = if (n >= 3) 4.2f else 2.4f
            val first = book.units[c.squads[0].unit].name; val u = units.indices.firstOrNull { sim[it] >= 0 && Names.exact(units[it]) && book.units[sim[it]].name == first } ?: continue
            for (t in tracks.list) { if (t.side != 1 || t.fixed >= 0 || t.unit < 0 || t.born < p.at - .3f || t.born > p.at + 2.6f || ours(t)) continue; val d = off(p, t.born, t.x0, t.y0, wide); if (d >= 1f || puts.any { it !== p && it.real && abs(it.at - p.at) < 3f && off(it, t.born, t.x0, t.y0, wide) < d }) continue
                if (sim[t.unit] >= 0 && makes(c, t.unit)) { t.paid = true; if (t.card < 0) t.card = c.id; continue }
                if (n > 1 && c.squads.size > 1 || c.death(t)) continue; if (GLANCE && hazy(p) && sees(t, u) >= 0) { t.paid = true; t.card = -1; continue }; t.clock = hazy(p); t.fixed = u; t.unit = u; t.sure = max(t.sure, 3f); t.paid = true; t.card = c.id } } }
    /** Бой 01.01 в 18:21: Бревно закрыло карту под часиками, сеть назвала её Мегарыцарем, а глаза потом девять секунд видели Колдуна. Имя по часикам было сильнее,
     *  бот ждал у башни танка, которого нет, а Колдун тем временем снял с неё 30 %. Теперь, если войско уверенно выглядит другим, на поле стоит то, что видно. Счёт карт соперника при этом исправляет [cue]. */
    @JvmField var GLANCE = true; @JvmField var GLANCE_GAP = 2f; @JvmField var GLANCE_N = 6
    /** Сеть под часиками сомневалась. Когда она уверена, верим ей: Берсерка глаза трижды за бой звали Электроколдуном. На 16 записях все её ошибки были с ответом слабее −0,6. */
    private fun hazy(p: Put): Boolean = p.votes?.let { it.max() / max(1, p.looks) < -.5f } ?: true
    /** Войско, которым [t] выглядит вместо [u], или −1, если уверенности мало. */
    private fun sees(t: Track, u: Int): Int { if (t.hits < GLANCE_N || t.mass < 1.2f) return -1; var a = -1; for (i in 0 until Names.N) if (sim[i] >= 0 && units[i] !in Names.IGNORE && (a < 0 || t.name[i] > t.name[a])) a = i
        if (a < 0 || !Names.exact(units[a]) || kind(sim[a]) == kind(sim[u]) || tracks.allowed[1]?.get(a) == false) return -1; var b = -1e9f; for (i in 0 until Names.N) if (sim[i] >= 0 && kind(sim[i]) == kind(sim[u]) && t.name[i] > b) b = t.name[i]; return if ((t.name[a] - b) / t.mass >= GLANCE_GAP) a else -1 }
    /** Сколько раз глаза отменили имя, данное по часикам. */ var relooked = 0; private set
    private fun relook() { if (!GLANCE) return; for (t in tracks.list) if (t.side == 1 && t.clock && t.fixed >= 0 && tick - t.last < .05f) { val a = sees(t, t.fixed); if (a >= 0) { t.fixed = -1; t.clock = false; t.card = -1; t.unit = a; t.sure = max(t.sure, 2.1f); relooked++ } } }
    /** Войско, которое выпускает само войско карты: скелеты Ведьмы, гоблины Хижины. */
    private fun CardDef.death(t: Track) = sim[t.unit] >= 0 && squads.any { q -> val a = book.units[q.unit]; a.spawn == sim[t.unit] || a.death == sim[t.unit] }
    /** Сколько карт назвала сеть под часиками. */ var cued = 0; private set
    val puts = ArrayList<Put>(); private val looks = ArrayDeque<Float>()
    private fun clocks(l: List<Dial>) { looks.addLast(tick); while (looks.size > 60) looks.removeFirst(); if (!DIAL) return
        for (d in l) { if (d.side != 1) continue
            val p = puts.lastOrNull { abs(it.x - d.x) < .7f && abs(it.y - d.y) < .7f && tick - it.last < 1.6f && d.done >= it.done - .2f && tick - it.at < it.len + 1f }
            if (p == null) { puts += Put(d.x, d.y, tick, d.done); continue }
            // Почти все войска выходят за секунду, но есть и медленные: тогда стрелка ползёт дольше.
            if (d.done < .97f && d.done - p.d0 > .2f) { p.len = ((tick - p.t0) / (d.done - p.d0)).coerceIn(.7f, 4f); if (p.len < 1.5f) p.len = 1f; p.at = p.t0 - p.d0 * p.len }
            p.last = tick; p.done = max(p.done, d.done); p.hits++; if (!p.bomb) p.real = true } }
    /** Смотрел ли бот на поле без пропусков, когда появилось войско, и видел ли уже часики в этом бою: тогда войско без часиков — не новая карта. */
    private fun watched(at: Float): Boolean { if (!DIAL || !STRICT || puts.count { it.real && it.hits >= 2 } < 2) return false
        var n = 0; var old = at - 1.6f; for (z in looks) { if (z < at - 1.6f || z > at + .5f) continue; if (z - old > .65f) return false; old = z; n++ }; return n >= 4 }
    /** Бой 01.01 в 18:21: Валькирия вышла из-за башни короля, часики над ней прочлись как Колдун, и бот списал сопернику обе карты. Войско, которое вышло из-под уже
     *  посчитанных часиков, второй раз не считаем: верное имя им потом даст [later2]. */ @JvmField var AGAIN = true; /** Сколько раз за бой не посчитал карту дважды. */ var once = 0; private set
    private fun same(t: Track, c: CardDef): Boolean { if (!DIAL || !CUE) return false
        val p = puts.filter { it.real && it.y - PUT_Y < 3f && it.at - t.born in -5f..0.7f && off(it, t.born, t.x0, t.y0, 3.5f) < 1f }.minByOrNull { off(it, t.born, t.x0, t.y0, 3.5f) + abs(it.at - t.born) * .2f } ?: return false
        if (!p.cued || p.card < 0 || p.card == c.id) return false; val o = book.cards[p.card]
        // Своя карта этих часиков тоже на поле — значит, рядом вышла ещё одна.
        return tracks.list.none { z -> z !== t && z.side == 1 && z.firm && z.unit >= 0 && makes(o, z.unit) && off(p, z.born, z.x0, z.y0, 3f) < 1f } }
    /** Часики, под которыми вышло войско [t], если за них ещё никто не ответил. */
    private fun putOf(t: Track, c: CardDef?): Put? { if (!DIAL) return null; val n = c?.squads?.sumOf { it.n } ?: 1; val wide = if (c?.key == "royal_recruits" || c?.key == "royal_hogs") 8f else if (n >= 3) 4.2f else 2.6f
        return puts.filter { it.real && it.card < 0 && t.born > it.at - .7f && t.born - it.at < 9f && off(it, t.born, t.x0, t.y0, wide) < 1f }.minByOrNull { off(it, t.born, t.x0, t.y0, wide) + max(0f, t.born - it.at - 1.2f) * .2f } }
    /** Далеко ли от часиков [p] войско, которое в секунду [born] стояло в ([x], [y]): до единицы — могло выйти из-под них. */
    private fun off(p: Put, born: Float, x: Float, y: Float, wide: Float): Float { val late = max(0f, born - p.at - 1.2f); return abs(p.x - x) / (wide + late * 1.2f) + abs(p.y - PUT_Y - y) / (3f + late * 2f) }
    /** Карта, которую засчитали раньше, чем разглядели её часики. */
    private class Paid(val card: Int, val born: Float, val x: Float, val y: Float, var put: Put?)
    private val paid = ArrayList<Paid>()
    private fun tie() { for (p in puts) { if (!p.real || p.card >= 0 || CUE && p.votes != null && tick - p.at < CUE_WAIT) continue
        val q = paid.filter { it.put == null && it.card in memory.seen && it.born > p.at - .9f && it.born - p.at < 4f && off(p, it.born, it.x, it.y, 3f) < 1f }.minByOrNull { abs(it.born - p.at) } ?: continue
        q.put = p; p.card = q.card; val z = shown.indices.filter { shown[it].card == q.card }.minByOrNull { abs(shown[it].at - (time - (tick - q.born))) } ?: continue; val o = shown[z]; if (abs(o.at - (time - (tick - q.born))) < 2f) shown[z] = Shown(o.card, time - (tick - p.at), o.x, o.y) } }
    /** Чем могла быть неузнанная карта с часиками: это войско, постройка или Ярость, и её не было среди соседних по кругу. Пары «цена, насколько вероятна». */
    private fun could(p: Put): FloatArray { val at = time - (tick - p.at); val near = (shown.filter { it.at < at }.sortedBy { -it.at }.take(3) + shown.filter { it.at > at }.sortedBy { it.at }.take(3)).map { it.card }.toSet(); val l = ArrayList<Float>()
        for (c in book.cards) { if (c.id in near || c.spell && c.type != "zone") continue; val q = if (c.id in memory.seen) 1f else if (memory.seen.size >= 8) continue else odds?.get(c.id)?.let { it * it } ?: .01f; if (q > .0005f) { l += c.cost.toFloat(); l += q } }
        return l.toFloatArray() }
    /** По строке в запись на каждые часики: по ним потом видно, где бот не узнал войско или не увидел карту. */
    private fun note() { for (p in puts) { if (!p.real || p.told || p.card < 0 && tick - p.at < 4f) continue; p.told = true
        log += "часики на ${"%.1f".format(java.util.Locale.US, time - (tick - p.at))} с в клетке ${p.x.toInt()}, ${(p.y - PUT_Y).toInt()}: ${if (p.card < 0) "не узнал" else book.cards[p.card].name}, кадров ${p.hits}" } }
    /** Не меньше четырёх других карт с прошлого раза: столько нужно, чтобы карта вернулась в руку. */
    private fun legal(c: CardDef, p: Put): Boolean { val was = puts.lastOrNull { it !== p && it.card == c.id } ?: return lastPaid[c.id] < 0f; return puts.count { it.real && it !== p && it.at > was.at && it.at < p.at } >= 4 }
    /** Своё войско под чужим значком: рыцарь бота дрался вплотную с Тёмным принцем, и бот засчитал сопернику Рыцаря. */
    private fun ours(t: Track): Boolean = tracks.allowed[0]?.get(t.unit) == true && (tracks.list + tracks.lost).any { o -> o.side == 0 && (o.own || !ALIBI) && o.unit == t.unit && o.hits >= 2 && tick - o.last < 2.5f && abs(o.x - t.x) + abs(o.y - t.y) < 3.5f }

    /** Соперник что-то выставил: списываем эликсир и запоминаем карту. */
    private fun charge() {
        expect(); review(); cue(); christen(); relook()
        if (WHY) for (z in spats()) log += "?? спор %.1f часики %s перевес %.1f ответ %.2f взглядов %d | глаза %s перевес %.2f кадров %d значков %d след %d, через %.1f с".format(java.util.Locale.US, time - (tick - z.p.at), book.cards[z.p.card].key, lead(z.p), (z.p.votes?.max() ?: 0f) / max(1, z.p.looks), z.p.looks, z.c.key, z.gap, z.t.hits, z.t.marks, z.t.id, tick - z.p.at)
        for (t in tracks.list) { if (t.side != 1 || t.paid || !t.firm || t.unit < 0 || tick - t.born < .35f) continue
            pack(t)
            // Остальные из той же пачки: карта за них уже посчитана.
            if (drops.any { d -> makes(d.card, t.unit) && abs(d.born - t.born) < 2.5f }) { t.paid = true; continue }
            val c = cardOf(t)
            // Скелеты ведьмы и гробницы, потерянный и найденный след — не новая карта.
            val put = putOf(t, c); /** Часики говорят, что карта новая, и она как раз могла вернуться в руку. */ val back = put != null && c != null && c.id in memory.seen && legal(c, put); val born = !back && born(t); val again = put == null && again(t)
            if (put == null && !born && !again && buried(t)) continue
            if (LOOSE && c != null && put == null && flock(t, c)) { t.paid = true; continue }
            // Своё войско или такое, над которым не было часиков: пока оно зовётся так, это не карта соперника. Назовётся иначе — посмотрим снова.
            if (DIAL && c != null && put == null && (ours(t) || !c.spell && !c.anywhere && watched(t.born))) { if (WHY && !t.dumb) log += "?? ${c.name} след ${t.id} в ${"%.1f %.1f".format(java.util.Locale.US, t.x0, t.y0)}: без часиков${if (ours(t)) ", своё" else ""}"; t.dumb = true; continue }
            if (AGAIN && c != null && put == null && same(t, c)) { t.paid = true; once++; if (WHY) log += "?? ${c.name} след ${t.id}: это та же карта, что под часиками"; continue }
            t.paid = true; if (c == null || !Names.exact(units[t.unit])) continue
            // Сеть под часиками ещё смотрит: ждём её ответа, эликсир за карту уже списан вчерне, см. fresh.
            if (put != null && CUE && put.votes != null && tick - put.at < CUE_WAIT) { t.paid = false; continue }
            val early = tick - lastPaid[c.id] < cycle(c) && !(put != null && (back || legal(c, put))); val placed = put != null || placed(c, t)
            if (WHY) log += "?? ${c.name} след ${t.id} в ${"%.1f %.1f".format(java.util.Locale.US, t.x0, t.y0)} значков ${t.marks} из ${t.hits}, уверенность ${"%.1f".format(java.util.Locale.US, t.sure)}, порождён $born, найден $again, место $placed, рано $early, часики ${put?.let { "%.1f".format(java.util.Locale.US, it.at - t.born) }}, потрачено $spent из $made"
            if (born || again || !placed || early) continue
            // Имя, в котором сеть сомневается, ждёт: через две секунды уже виденной карте хватит и небольшого перевеса.
            if (foe == null && t.sure < (if (back && tick - put!!.at > 1.3f && t.hits >= 4) SOFT else if (HERD && tracks.list.count { it.side == 1 && it.unit == t.unit && abs(it.born - t.born) < 1.2f } >= 5) 1.5f else if (t.taken) MAYBE else if (put != null && tick - put.at > 1f && t.hits >= 4) 3f else if (c.id in memory.seen && tick - t.born > 2f && t.hits >= 3) MAYBE else SURE)) { t.paid = false; continue }
            // Потратить больше, чем накапало с начала боя, нельзя: значит, это старое войско под новым именем.
            if (spent + c.cost > made + 1.5f || !room(c, strength(t))) continue
            faces += Face(c.id, t.x, t.y); t.card = c.id; proof[c.id] = max(proof[c.id], strength(t)); lastPaid[c.id] = tick; memory.played(c.id); shown += Shown(c.id, time - (tick - (put?.at ?: t.born)), t.x, t.y); if (put != null) put.card = c.id; paid += Paid(c.id, t.born, t.x0, t.y0, put); if (paid.size > 40) paid.removeAt(0); spent += c.cost; drops += Drop(c, t.born); if (drops.size > 12) drops.removeAt(0); after[c.id] = max(0f, rival - c.cost); rival = after[c.id]; owed += c.cost; times[c.id]++
            log += "соперник: ${c.name}, эликсира у него около ${"%.0f".format(java.util.Locale.US, rival)}"
            // Колода соперника известна целиком, когда каждую из восьми карт видели дважды или долго и уверенно: одна ошибка не должна закрыть настоящую карту.
            if (foe == null && !closed && memory.seen.size == 8 && memory.seen.all { times[it] >= 2 || !LOOSE && proof[it] >= 8f || LOOSE && book.cards[it].spell && proof[it] >= 13f }) { closed = true; alien.clear(); met.clear(); tracks.allowed[1] = allow(memory.seen.toIntArray()); log += "колода соперника известна: " + memory.seen.joinToString { book.cards[it].name } }
        }
    }
    private val times = IntArray(book.cards.size)
    /** Насколько уверенно видели каждую карту соперника. */ private val proof = FloatArray(book.cards.size); private var closed = false
    private fun strength(t: Track) = min(t.hits, 12) * min(1f, t.sure / 3f)
    /** В колоде восемь карт. Девятая может появиться, только если одну из прежних видели мельком и хуже, чем эту: тогда та была ошибкой. */
    private fun room(c: CardDef, w: Float): Boolean {
        if (foe != null || c.id in memory.seen || memory.seen.size < 8) return true
        val weak = memory.seen.filter { times[it] == 1 }.minByOrNull { proof[it] } ?: return false; if (proof[weak] >= w) return false; forget(weak); return true }
    private fun forget(id: Int) { memory.seen.remove(id as Any); memory.order.removeAll { it == id }; shown.removeAll { it.card == id }; spent = max(0f, spent - book.cards[id].cost * times[id]); times[id] = 0; proof[id] = 0f; lastPaid[id] = -99f }
    /** Войско долго зовётся иначе, чем когда за него списали эликсир: значит, сначала обознались. Меняем карту на верную. */
    private fun review() { if (foe != null) return
        for (t in tracks.list) { if (t.side != 1 || t.card < 0 || t.unit < 0) continue; val was = book.cards[t.card]
            if (makes(was, t.unit)) { t.flip = 0; t.base = max(t.base, strength(t)); proof[was.id] = max(proof[was.id], strength(t)); continue }
            if (t.sure < 1.5f || !Names.exact(units[t.unit]) || ++t.flip < 4) continue
            // Войско долго и уверенно звалось своим именем — значит, это было оно, а на его место пришло другое.
            if (LOOSE && t.base >= 8f) { t.card = -1; t.flip = 0; continue }
            val c = cardOf(t) ?: continue; val old = tick - t.born; rival = min(10f, rival + was.cost); if (times[was.id] <= 1) forget(was.id) else { times[was.id]--; spent -= was.cost; if (TALLY) shown.indexOfLast { it.card == was.id && abs(it.at - (time - old)) < 2.5f }.let { if (it >= 0) shown.removeAt(it) } }
            t.card = -1; t.flip = 0; log += "обознался: не ${was.name}, а ${c.name}"; val put = puts.lastOrNull { it.card == was.id && abs(it.at - t.born) < 9f }; if (put != null) put.card = -1
            // Верную карту могли уже посчитать по соседнему войску той же пачки.
            if (tick - lastPaid[c.id] < old + 3f || !room(c, strength(t))) continue
            t.card = c.id; if (put != null) put.card = c.id; proof[c.id] = strength(t); lastPaid[c.id] = t.born; memory.played(c.id); shown += Shown(c.id, time - (put?.let { tick - it.at } ?: old), t.x0, t.y0); spent += c.cost; rival = max(0f, rival - c.cost); times[c.id]++; after[c.id] = rival } }
    private val barrel = book.cardIx["skeleton_barrel"]?.let { book.cards[it] }
    private val skeleton = book.unitIx["Skeleton"] ?: -1; private val yard = book.cardIx["graveyard"]?.let { book.cards[it] }; private var yardAt = -99f; private val deep = ArrayList<Track>()
    /** Кладбище, которое ещё не положили в просчёт: первый скелет. */ private var yardBy: Track? = null
    private val rage = book.cardIx["rage"]?.let { book.cards[it] }
    private var rings = 0; private var ringAt = -99f; private var circle: FloatArray? = null; private var circleAt: FloatArray? = null; private var ringSeen = -99f; private var bright = 0f; /** Насколько закрашен край круга по сравнению с серединой и по скольким кадрам это видели. */ private var wide = 0f; private var wides = 0
    /** На земле виден круг Кладбища: верим со второго кадра. Он появляется раньше первого скелета. */
    private fun ring(at: FloatArray) {
        // Круг стоит на месте девять секунд. Вспышки, следы и сияние войск бывают такого же цвета, но прыгают или сразу гаснут.
        if (WHY) log += "?? круг ${at.joinToString(" ") { "%.2f".format(java.util.Locale.US, it) }}"
        val old = circleAt; if (rings == 0 || old == null || abs(old[0] - at[0]) + abs(old[1] - at[1]) > 1.1f) { ringAt = tick; rings = 0; circleAt = at; bright = 0f }; if (rings == 0) { wide = 0f; wides = 0 }; rings = min(4, rings + 1); ringSeen = tick; bright = max(bright, at.getOrElse(2) { 1f }); val c = yard ?: return
        // Ярость Дровосека оставляет такой же лиловый круг, но радиусом три клетки, а не четыре: у края она уже пустая. Первую секунду не смотрим: вспышка шире самого круга.
        val edge = if (at.size > 5) at[4] / max(.05f, at[5]) else 1f; if (tick - ringAt >= 1.2f) { wide += min(edge, 1.3f); wides++ }
        if (DIAL && wides >= 1 && wide / wides < .66f && rage != null && tick - lastPaid[rage.id] > 6f) { val p = puts.lastOrNull { it.real && it.card < 0 && tick - it.at < 6f && abs(it.x - at[0]) < 1.6f && abs(it.y - PUT_Y - at[1]) < 1.8f }; if (p != null) { buy(rage, p.at, p.x, p.y - PUT_Y); return } }
        if (LOOSE && (wides < 2 || wide / wides < .66f)) return
        if (rings < 2 || tick - ringAt < .7f || bright < .42f || tick - yardAt < 10f || foe?.contains(c.id) == false || tracks.list.any { it.side == 1 && it.unit >= 0 && units[it.unit] == "lumberjack" }) return
        yardAt = ringAt; circle = at; deep.clear(); buy(c, ringAt, at[0], at[1])
    }
    /** Летящее заклинание соперника. */
    private class Fly(val card: CardDef, val x0: Float, val y0: Float, val born: Float) { var x = x0; var y = y0; var last = born; var hits = 1; var vx = 0f; var vy = 0f; var paid = false; var cast = false }
    private val bolts = ArrayList<Fly>()
    /**
     * Заклинания соперника. Без них модель не готовилась к бочке и бревну, а эликсир соперника считался на две-три капли больше.
     * Верим со второго кадра: одиночная вспышка картой не считается.
     */
    private fun bolt(seen: List<Bolt>) {
        bolts.removeAll { tick - it.last > (if (it.card.type == "barrel") 2.4f else 1.2f) }
        for (b in seen) { val c = book.cards[b.card]
            // Бочка летит к одной из двух башен, и второй такой же к ней не бывает: ту же бочку узнаём по стороне.
            val f = if (c.type == "barrel") bolts.lastOrNull { it.card.id == b.card && it.last < tick && (it.x < 9f) == (b.x < 9f) && tick - it.born < 3.2f } else bolts.filter { it.card.id == b.card && it.last < tick }.minByOrNull { val g = tick - it.last; abs(it.x + it.vx * g - b.x) + abs(it.y + it.vy * g - b.y) }?.takeIf { val g = tick - it.last; abs(it.x + it.vx * g - b.x) + abs(it.y + it.vy * g - b.y) < 2f + 12f * g }
            if (f == null) { bolts += Fly(c, b.x, b.y, tick); continue }
            val g = tick - f.last; val k = if (f.hits == 1) 1f else .5f; f.vx += ((b.x - f.x) / g - f.vx) * k; f.vy += ((b.y - f.y) / g - f.vy) * k; f.x = b.x; f.y = b.y; f.last = tick; f.hits++
            // Бочка летит. То, что стоит на месте, — прицел или рисунок арены.
            if (f.paid || c.type == "barrel" && b.y - f.y0 < 3f * (tick - f.born)) continue; f.paid = true
            if (tick - lastPaid[c.id] < 4f) continue
            val t = if (thrown(c)) mark(now, f.x, f.y) else floatArrayOf(f.x0, f.y0); val fly = if (!thrown(c)) 0f else dist(9f, 3f, t[0], t[1]) / c.proj
            buy(c, f.born, t[0], t[1], fly); if (c.unit >= 0) { drops += Drop(c, f.born + (if (thrown(c)) fly else c.len / max(1f, c.proj)) + .3f); if (drops.size > 12) drops.removeAt(0) } } }
    private fun thrown(c: CardDef) = (c.type == "hit" || c.type == "barrel") && c.proj > 0f
    private fun dist(x: Float, y: Float, a: Float, b: Float) = kotlin.math.sqrt((a - x) * (a - x) + (b - y) * (b - y))
    /** Кладёт летящее заклинание в просчёт: откуда летит, видно, а куда — угадываем по прямой от короля. */
    private fun throwIn(d: Duel) { for (f in bolts) { if (!f.paid) continue; val c = f.card; val g = tick - f.last; val x = (f.x + f.vx * g).coerceIn(0f, 18f); val y = (f.y + f.vy * g).coerceIn(0f, 32f)
        if (thrown(c) || c.type == "log") {
            if (!f.cast) { f.cast = true; val n = d.pn; if (c.type == "log") d.cast(1, c, x, y) else { val t = mark(d, x, y); d.cast(1, c, t[0], t[1]) }; for (i in n until d.pn) { d.pw[i] = 0f; d.px[i] = x; d.py[i] = y} }
            else if (g < .3f) for (i in 0 until d.pn) if (d.ps[i] == 1 && d.pc[i] == c.id && (c.type != "barrel" || (d.tx[i] < 9f) == (f.x < 9f))) { d.px[i] = x; d.py[i] = y; if (c.type == "log") d.tx[i] = x } }
            // Бочка летит в башню. У самого короля её направление видно плохо, и бот целился в пустоту рядом: поэтому цель — башня с той стороны, куда она летит.
            if (c.type == "barrel") { val k = if (x < 9f) 0 else 1; if (d.hp[k] > 0f) for (i in 0 until d.pn) if (d.ps[i] == 1 && d.pc[i] == c.id && (d.tx[i] < 9f) == (x < 9f)) { d.tx[i] = d.x[k]; d.ty[i] = d.y[k] } }
        else if (!f.cast) { f.cast = true; val n = d.zn; d.cast(1, c, x, y); if (d.zn == n + 1) d.zt[n] = tick - f.born } } }
    /** Куда летит снаряд от чужого короля через точку ([x], [y]): в нашу башню на этой прямой или в самое дорогое войско рядом с ней. */
    private fun mark(d: Duel, x: Float, y: Float): FloatArray { val k = (x - 9f) / max(1f, y - 3f); fun off(tx: Float, ty: Float) = abs(9f + k * (ty - 3f) - tx)
        for (i in 0..1) if (d.hp[i] > 0f && off(d.x[i], d.y[i]) < 1.8f) return floatArrayOf(d.x[i], d.y[i])
        var b = -1; var v = 0f; for (i in 6 until d.n) if (d.side[i] == 0 && d.hp[i] > 0f && d.y[i] > y && off(d.x[i], d.y[i]) < 1.5f && d.u(i).worth > v) { v = d.u(i).worth; b = i }
        if (b >= 0) return floatArrayOf(d.x[b], d.y[b]); return floatArrayOf((9f + k * 22.5f).coerceIn(1f, 17f), 25.5f) }
    /** Соперник бросил заклинание [c] в секунду [born]: списываем эликсир и запоминаем карту. */
    private fun buy(c: CardDef, born: Float, x: Float, y: Float, fly: Float = 0f) {
        val sureIt = if (LOOSE && c.spell && c.id != yard?.id) 14f else 9f; if (!room(c, sureIt)) return; proof[c.id] = max(proof[c.id], sureIt); faces += Face(c.id, x, y)
        puts.filter { it.real && it.card < 0 && abs(it.at - born) < 2.5f && abs(it.x - x) < 2.5f && abs(it.y - PUT_Y - y) < 2.5f }.minByOrNull { abs(it.at - born) }?.card = c.id
        lastPaid[c.id] = tick; memory.played(c.id); shown += (time - (tick - born)).let { Shown(c.id, it, x, y, it + fly) }; spent += c.cost; after[c.id] = max(0f, rival - c.cost); rival = after[c.id]; owed += c.cost; times[c.id]++
        log += "соперник: ${c.name}, эликсира у него около ${"%.0f".format(java.util.Locale.US, rival)}"
    }
    /**
     * Скелеты, которые выходят по одному у наших башен, — это Кладбище: само заклинание на экране не прочитать. Возвращает true, если со следом
     * разобрались или ещё нужно подождать второго скелета.
     */
    private fun buried(t: Track): Boolean {
        val c = yard ?: return false; if (sim[t.unit] != skeleton || t.y0 < 19f || foe?.contains(c.id) == false) return false
        if (t.born - yardAt < 10f) { t.paid = true; return true }
        // Скелеты есть, а круга Кладбища на земле нет, и Бочку соперник уже показывал: это они из неё и высыпались.
        if (DIAL && tick - ringSeen > 2.5f && barrel != null && (barrel.id in memory.seen || watched(t.born))) { t.paid = true; return true }
        if (t !in deep) deep += t; deep.removeAll { tick - it.born > 6f }
        // Кладбище даёт скелетов по одному. Четыре и больше сразу — лопнула Бочка, которую бот не разглядел в полёте.
        if (tick - ringSeen > 2.5f && deep.count { it !== t && abs(it.born - t.born) < .35f && abs(it.x0 - t.x0) + abs(it.y0 - t.y0) < 5f } >= 3) { for (q in tracks.list) if (q.side == 1 && !q.paid && q.unit == t.unit && abs(q.born - t.born) < 1.5f && abs(q.x - t.x) + abs(q.y - t.y) < 7f) q.paid = true; deep.clear()
            val z = book.cardIx["skeleton_barrel"]?.let { book.cards[it] } ?: return true; if (tick - lastPaid[z.id] > 9f && foe?.contains(z.id) != false) buy(z, t.born - 4.5f, t.x0, t.y0); return true }
        val near = deep.filter { it !== t && abs(t.born - it.born) in .25f..3.5f && abs(it.x0 - t.x0) + abs(it.y0 - t.y0) < 9f }; val first = near.minByOrNull { it.born }
        // Без круга на земле двух скелетов мало: по двое их приводят Ведьма и Гробница.
        if (first == null || near.size < (if (tick - ringSeen < 2.5f) 1 else 3)) return tick - t.born < 2.8f
        val a = if (first.born < t.born) first else t; yardAt = a.born; yardBy = a; for (q in deep) q.paid = true; deep.clear()
        buy(c, a.born - 2.2f, a.x0, a.y0); return true
    }
    /** Это войско ставит карта [c]? */ fun shows(c: CardDef, u: Int) = sim[u] >= 0 && makes(c, u)
    private fun makes(c: CardDef, u: Int) = c.squads.any { kind(it.unit) == kind(sim[u]) } || c.unit >= 0 && kind(c.unit) == kind(sim[u])
    /**
     * Общее имя пачки. Рекруты, кабаны и разрядники появляются сразу по трое и больше, а сеть иногда называет каждого по-своему.
     * Поодиночке ошибки не видно, а вместе голоса пачки указывают на одну карту.
     */
    private fun pack(t: Track) {
        val p = tracks.list.filter { it.side == 1 && it.unit >= 0 && it.marks > 0 && abs(it.born - t.born) < 1.3f && abs(it.y0 - t.y0) < 3.6f }; if (p.size < 3 || p.none { it.unit != t.unit }) return
        fun sum(u: Int) = p.sumOf { o -> var top = -1e9f; for (i in 0 until Names.N) if (tracks.allowed[1]?.get(i) != false && o.name[i] > top) top = o.name[i]; ((o.name[u] - top) / o.mass).toDouble() }
        var best = -1; var b = -1e9; for (u in 0 until Names.N) { if (tracks.allowed[1]?.get(u) == false || sim[u] < 0) continue; if (book.cards.none { c -> c.squads.any { it.n >= 3 && kind(it.unit) == kind(sim[u]) } }) continue; val v = sum(u); if (v > b) { b = v; best = u } }
        if (best < 0 || b < -PACK * p.size) return
        for (o in p) { if (APART && loud(o, best) >= 0) continue; o.fixed = best; o.unit = best; o.sure = max(o.sure, 1.6f) }
    }
    /** Не делить имя пачки с тем, кто явно не из неё. Ведьма выходит вместе со своими скелетами: в бою 1.01 в 09:45 сеть на каждом кадре звала её верно, а бот четырнадцать секунд считал скелетом. */ @JvmField var APART = true
    /** Кем след сам себя называет, если он громко спорит с именем [u]: голос сильный, а войска разного калибра. −1 — не спорит. */
    private fun loud(o: Track, u: Int): Int { if (o.mass <= 0f || sim[u] < 0) return -1; var top = -1; for (i in 0 until Names.N) if (sim[i] >= 0 && units[i] !in Names.IGNORE && tracks.allowed[1]?.get(i) != false && (top < 0 || o.name[i] > o.name[top])) top = i
        if (top < 0 || (o.name[top] - o.name[u]) / o.mass < 2f) return -1; val a = book.units[sim[top]].hp; val b = book.units[sim[u]].hp; return if (a > 450f && b < 320f || a < 320f && b > 450f) top else -1 }
    /** Имя дали по пачке, а следующие взгляды уверенно твердят другое: возвращаем войску его имя. */
    private fun unpack() { if (!APART) return; for (t in tracks.list) if (t.side == 1 && t.fixed >= 0 && t.hits >= 5 && t.card < 0) { val u = loud(t, t.fixed); if (u >= 0) { t.fixed = -1; t.unit = u; t.sure = max(t.sure, 1f) } } }

    /** Ход, который ещё не на поле. [el] — сколько эликсира было на экране: игра спишет его, только когда карта ляжет. */
    private class Sent(val slot: Int, val card: CardDef, val x: Float, val y: Float, val at: Float, var el: Int, val from: Float) { /** Эликсир с экрана уже списан, хотя карта ещё не легла. */ var paid = false }
    private val sent = ArrayList<Sent>()
    /** Сколько прошло от кадра, по которому решили сыграть карту, до карты на поле; −1 — новых нет. */ var landed = -1f
    /** Когда в руку пришла последняя карта. Новая приходит сразу, как легла прежняя, но не чаще раза в секунду. */ private var drawAt = -9f
    private fun draw(ahead: Float): Int { if (!FRAC) return -1; val t = tick + ahead; return ((if (t < drawAt) drawAt - t else max(0f, 1f - (t - drawAt))) * 1000f).toInt() }
    /** Почему бот сходил или не сходил: для журнала. */ var why = ""
    /** Карта не легла: забываем про неё. */
    fun failed(o: Order) { laid.indexOfLast { it.card == o.card.id }.let { if (it >= 0) laid.removeAt(it) }; sent.removeAll { it.slot == o.slot && it.card.id == o.card.id }; owns.indexOfLast { it.card?.id == o.card.id && !it.seen }.let { if (it >= 0) owns.removeAt(it) }; casts.removeAll { it.card.id == o.card.id && it.at > tick } }
    /**
     * Какие карты ещё летят на поле. После нажатия место в руке пустеет сразу, а эликсир игра списывает примерно через секунду, когда карта ложится;
     * ещё чуть позже на пустое место приходит следующая карта.
     */
    private fun flying(r: Reading): List<Sent> {
        for (s in sent.toList()) { val h = r.hand[s.slot]
            val less = r.elixir >= 0 && s.el >= 0 && r.elixir <= s.el - s.card.cost + (if (s.card.cost > 1) 1 else 0); val clock = DIAL && CLOCKED
            if (clock && less && !s.paid) { s.paid = true; for (q in sent) if (q !== s && !q.paid && q.el >= 0) q.el -= s.card.cost }
            val down = h != s.card.id && h != Reading.NONE || less && (!clock || tick >= s.at - .06f)
            if (down) { laid.indexOfLast { it.card == s.card.id }.let { if (it >= 0) laid[it] = Shown(s.card.id, time - .1f, s.x, s.y) }; if (!CLOCKED || !DIAL) landed = tick - s.from; drawAt = if (tick - .1f >= drawAt + 1f) tick - .1f else drawAt + 1f; sent -= s; if (!s.paid) for (q in sent) if (q.el >= 0) q.el -= s.card.cost } else if (tick > s.at + (if (h == s.card.id) 1.2f else .6f)) sent -= s }
        return sent
    }
    /** Бот сыграл карту: в просчёте она появится через [lag] секунд, глаза её потом подтвердят. */
    fun played(o: Order, lag: Float = .3f) { laid += Shown(o.card.id, time + lag, o.x, o.y); sent += Sent(o.slot, o.card, o.x, o.y, tick + lag, eInt, tick); if (o.card.squads.isNotEmpty()) owns += Own(o.card, tick + lag, o.x, o.y, tick); casts += Cast(o.card, o.x, o.y, tick + lag); val c = o.card.id; queue.remove(c); queue += c; elixir = max(0f, elixir - o.card.cost) }

    /** Когда войско просчёта (по его номеру) в последний раз видели глазами. */
    private val seenAt = HashMap<Int, Float>()

    /**
     * Положение на поле. Просчёт боя идёт рядом с настоящим всё время: он помнит здоровье войск, летящие стрелы и цели, которых на экране не
     * прочитать. Глаза его поправляют: двигают войска, добавляют новых и убирают тех, кого на экране уже нет.
     */
    fun world(hand: IntArray, next: Int): Duel {
        now.sides = sides == 1
        val d = now; if (!begun) { begun = true; val z = IntArray(8) { it }; d.start(z, z, 1); d.time = time; done = tick }
        val known = memory.seen.take(8); val all = (foe?.toList() ?: known); val back = if (TALLY && began >= 0f) count.queue.filter { it >= 0 } else memory.order.takeLast(4)
        val pool = (all.filter { it !in back } + back + all).distinct().toMutableList(); var z = 0; while (pool.size < 8) { if (z !in pool) pool += z; z++ }
        deckOrder(hand, next).copyInto(d.deck[0]); d.shut = (0..3).fold(0) { a, i -> if (hand[i] < 0) a or (1 shl i) else a }; for (i in 0..7) d.deck[1][i] = pool[i]
        var k = ((tick - done) / Duel.DT + .5f).toInt().coerceIn(0, 30); d.time = time - k * Duel.DT
        while (k-- > 0) {
            val q = casts.iterator(); while (q.hasNext()) { val c = q.next(); if (done >= c.at) {
                // Глаза могли заметить войско раньше, чем оно легло по расчёту. Тогда это оно и есть, а не второе такое же.
                val twin = HashSet<Int>(); var first = 99f; if (TWINS) for (i in 6 until d.n) { val b = eyed[d.uid[i]] ?: continue; if (d.side[i] == 0 && d.hp[i] > 0f && done - b < 2f && c.card.squads.any { kind(it.unit) == kind(d.def[i]) } && abs(d.x[i] - c.x) + abs(d.y[i] - c.y) < 3.5f) { twin += d.uid[i]; first = min(first, b) } }
                if (twin.isNotEmpty()) d.hide(0) { it in twin }
                val m = d.n; d.cast(0, c.card, c.x, c.y); for (i in m until d.n) { if (twin.isNotEmpty() && d.deploy[i] > 0f && !(CLOCKED && DIAL)) d.deploy[i] = max(.01f, d.deploy[i] - (done - first)); seenAt[d.uid[i]] = done + d.deploy[i] + .1f }; q.remove() } }
            d.over = false; d.winner = -1; d.elixir[0] = 5f; d.elixir[1] = 5f; towers(d); d.step(); done += Duel.DT
        }
        d.time = time; done = tick; d.over = false; d.winner = -1; d.elixir[0] = elixir; d.elixir[1] = rival; towers(d); if (LIVE) alive(d)
        val used = BooleanArray(Duel.MAX); val n0 = d.n
        class M(val c: Float, val t: Track, val j: Int)
        val pairs = ArrayList<M>(); val hit = HashSet<Track>(); val firm = tracks.list.filter { it.firm && it.unit >= 0 && sim[it.unit] >= 0 && (it.side == 1 || it.own || !ALIBI) && !shade(it) }
        for (t in firm) { val g = tick - t.last; val x = t.x + t.vx * g; val y = t.y + t.vy * g
            for (j in 6 until n0) { if (d.side[j] != t.side) continue; val same = kind(d.def[j]) == kind(sim[t.unit]); val q = abs(d.x[j] - x) + abs(d.y[j] - y); if (q < (if (same) 4f else 1.4f)) pairs += M(q + (if (same) 0f else 3f), t, j) } }
        pairs.sortBy { it.c }
        for (m in pairs) { val t = m.t; val j = m.j; if (used[j] || t in hit) continue
            // Имя на экране ещё неуверенное, а просчёт знает, кто здесь был, — верим просчёту.
            if (kind(d.def[j]) != kind(sim[t.unit]) && t.sure > 2f && t.hits >= 3) continue
            used[j] = true; hit += t; if (kind(d.def[j]) == kind(sim[t.unit])) faint -= d.uid[j]; if (t.last > tick - .05f || (seenAt[d.uid[j]] ?: 0f) < t.last) seenAt[d.uid[j]] = max(seenAt[d.uid[j]] ?: 0f, t.last)
            if (BARS && t.hp >= 0f && tick - t.hpAt < .7f) { val f = d.u(j).hp; val want = max(1f, t.hp * f); if (t.hp >= 1f) { d.hp[j] = f; d.shield[j] = d.u(j).shield } else if (abs(want - d.hp[j]) > f * .04f) { d.hp[j] = want; d.shield[j] = 0f } }
            val g = tick - t.last; val x = t.x + t.vx * g; val y = t.y + t.vy * g; val a = if (d.u(j).building) .2f else if (d.deploy[j] > 0f) .3f else (.55f - g).coerceIn(.1f, .55f); val dx = x - d.x[j]; val dy = y - d.y[j]
            if (abs(dx) + abs(dy) > .5f) { d.x[j] = (d.x[j] + dx * a).coerceIn(.4f, 17.6f); d.y[j] = land(j.let { d.u(it).fly || d.u(it).jump }, d.x[j], (d.y[j] + dy * a).coerceIn(.4f, 31.6f)) } }
        // Сеть видит одно войско там, где стоят два вплотную: рыцаря среди скелетов на экране нет, но он там. Таким верим дольше.
        val near = tracks.list.filter { tick - it.last < .06f }
        for (j in 6 until n0) if (near.any { it.side == d.side[j] && abs(it.x - d.x[j]) < 1.6f && abs(it.y - d.y[j]) < 1.6f && it !in alone(d, j, hit) && !(TWINS && it in hit && it.unit >= 0 && sim[it.unit] >= 0 && kind(sim[it.unit]) == kind(d.def[j]) && single(d.def[j])) }) {
            val u = d.uid[j]; val t = seenAt[u] ?: continue; if (GLANCE && u in faint) continue; if (tick - t > .6f && tick - t < (if (d.hp[j] > 350f) 5f else 1.6f)) covered += u }
        circle?.let { d.yard(yard!!, 1, it[0], it[1], tick - yardAt); circle = null }
        yardBy?.let { d.grave(yard!!, 1, it.x0, it.y0, tick - it.born); yardBy = null }
        if (bolts.isNotEmpty()) throwIn(d)
        d.hide(0) { it !in covered && gone(it) }; if (HIDDEN > .8f) for (j in 6 until d.n) if (d.side[j] == 1 && d.hp[j] > 350f && !d.u(j).building && d.uid[j] !in faint && single(d.def[j])) { val t = seenAt[d.uid[j]] ?: continue; if (tick - t in .8f..HIDDEN && tracks.list.none { it.side == 1 && it.unit >= 0 && sim[it.unit] >= 0 && kind(sim[it.unit]) == kind(d.def[j]) && tick - it.last < .3f && dist(it.x, it.y, d.x[j], d.y[j]) < 5f }) covered += d.uid[j] }; d.hide(1) { it !in covered && gone(it) }; covered.clear()
        if (ROOM) crowd(d)
        for (t in firm) { if (t in hit || tick - t.last > .06f) continue; val u = sim[t.unit]
            val i = d.seen(u, t.side, t.x, land(book.units[u].fly || book.units[u].jump, t.x, t.y), if (BARS && t.hp >= 0f) max(.01f, t.hp) else if (tick - t.born > 2f) .6f else 1f, landing(t, u)); if (i < 0) break; seenAt[d.uid[i]] = t.last; if (t.side == 0) eyed[d.uid[i]] = tick }
        if (EARLY && DIAL) early(d)
        if (seenAt.size > 400) { val ids = (0 until d.n).map { d.uid[it] }.toSet(); seenAt.keys.retainAll(ids); eyed.keys.retainAll(ids); faint.retainAll(ids) }
        return d
    }
    /** Карту под красными часиками бот узнаёт раньше, чем глаза разглядят само войско: его закрывают часики, а у короля ещё и башня. Раньше просчёт всё это время считал поле пустым.
     *  Теперь войско стоит в просчёте с той секунды, как названа карта, а если глаза его потом так и не увидели, пропадает. */ @JvmField var EARLY = true
    /** Сколько карт соперника попало в просчёт раньше, чем их увидели глаза. */ var ahead = 0; private set
    /** Насколько карта под часиками обходит вторую похожую: ставим в просчёт, только когда сомнений мало. */ @JvmField var SOON = 2f
    private fun lead(p: Put): Float { val r = p.rate ?: return if (p.cued) 0f else 9f; var b = -99f; for (i in r.indices) if (i != p.card && r[i] > b) b = r[i]; return r[p.card] - b }
    /** Войска, которых глаза ещё не подтвердили: стоят в просчёте только по часикам. */ private val faint = HashSet<Int>()
    private fun early(d: Duel) { for (p in puts) { if (!p.real || p.bomb) continue
        if (p.shown >= 0 && p.shown != p.card) { d.hide(1) { it in p.uids && (seenAt[it] ?: 0f) > tick + .05f }; p.uids.clear(); p.shown = -1 }
        if (p.card < 0 || p.shown >= 0 || tick - p.at !in -.1f..2.4f) continue; val c = book.cards[p.card]; if (c.spell || c.squads.isEmpty() || lead(p) < SOON) continue; val y = (p.y - PUT_Y).coerceIn(.6f, 31.4f)
        if (tracks.list.any { it.side == 1 && it.unit >= 0 && it.firm && it.born > p.at - .7f && tick - it.last < 1f && dist(it.x0, it.y0, p.x, y) < 3.5f }) continue
        if ((6 until d.n).any { d.side[it] == 1 && d.hp[it] > 0f && dist(d.x[it], d.y[it], p.x, y) < 3.5f && c.squads.any { q -> kind(q.unit) == kind(d.def[it]) } && (seenAt[d.uid[it]] ?: 0f) > p.at - .3f }) continue
        val m = d.n; d.cast(1, c, p.x, y); for (i in m until d.n) { val full = d.deploy[i]; d.deploy[i] = max(.01f, full - (tick - p.at)); d.spawnT[i] += 2f; p.uids += d.uid[i]; faint += d.uid[i]; seenAt[d.uid[i]] = p.at + full + (if (y < 4f) 2f else .6f) }; p.shown = p.card; if (d.n > m) ahead++ } }
    /** Не держать в просчёте больше войск отряда, чем соперник мог выставить. */ @JvmField var ROOM = true
    /** Отряд из четырёх кабанов мог раздвоиться: одних видно, а прежних просчёт ещё помнит заслонёнными. Лишних из тех, кого сейчас не видно, убираем. */
    private fun crowd(d: Duel) { val seen = HashMap<Int, Int>(); for (j in 6 until d.n) if (d.side[j] == 1 && d.hp[j] > 0f) seen.merge(kind(d.def[j]), 1, Int::plus)
        for ((k, have) in seen) { var most = 0; for (q in shown) if (q.at > time - 30f) for (z in book.cards[q.card].squads) if (kind(z.unit) == k && z.n in 2..6) most += z.n; if (most == 0 || have <= most) continue
            val spare = (6 until d.n).filter { d.side[it] == 1 && d.hp[it] > 0f && kind(d.def[it]) == k && (seenAt[d.uid[it]] ?: -9f) < tick - .06f }.sortedBy { seenAt[d.uid[it]] ?: -9f }.take(have - most).map { d.uid[it] }.toSet(); if (spare.isNotEmpty()) d.hide(1) { it in spare } } }
    /** Карта, которую сыграл бот: только она объясняет своё войско на поле. [card] null — видны одни синие часики, значит, сходил сам игрок. */
    private inner class Own(val card: CardDef?, /** Когда карта легла: сначала по расчёту, потом точно, по синим часикам. */ var at: Float, val x0: Float, val y0: Float, /** Кадр, по которому её решили сыграть. */ val from: Float = -1f) { var timed = false; var lx = x0; var ly = y0; var last = at; var seen = false; val who = HashSet<Int>()
        /** Сколько войск может за ней стоять: скелеты с эволюцией ещё и размножаются. */ val room = card?.squads?.sumOf { it.n }?.let { if (it >= 3) 8 else it } ?: 8
        val speed = card?.squads?.maxOfOrNull { book.units[it.unit].speed } ?: 2f
        /** На сколько клеток войско может отойти назад: кто бежит только к зданиям, не отходит вовсе, остальные могут развернуться к врагу за спиной. */ val back = if (card == null) 99f else if (card.squads.all { book.units[it.unit].bldOnly }) 1.8f else 4f }
    private val owns = ArrayList<Own>(); private var opened = -1f
    /**
     * Своя карта появляется на экране почти сразу, но это тень: на поле она ложится, когда над ней пошли синие часики. От кадра до этого проходит 1,4–1,7 с, а бот
     * до 0.54.0 считал, что 0,65: принимал тень за войско, и всё, что он играл, приходило на 0,9 с позже, чем он рассчитал.
     */
    private fun strike(l: List<Dial>) { for (z in l) { if (z.side != 0 || z.done !in .03f.. .96f) continue; val at = tick - z.done
        val o = owns.filter { !it.timed && it.from >= 0f && at - it.from in .7f..2.9f && abs(it.x0 - z.x) < 1.3f && abs(it.y0 - z.y + PUT_Y) < 1.6f }.minByOrNull { abs(it.at - at) } ?: continue
        o.timed = true; landed = at - o.from; casts.indexOfFirst { it.card === o.card && abs(it.at - o.at) < .05f }.let { if (it >= 0) casts[it] = Cast(casts[it].card, casts[it].x, casts[it].y, at) }; o.at = at } }
    /** Своя карта ещё не легла: на экране только её тень. */
    private fun shade(t: Track) = CLOCKED && DIAL && t.side == 0 && owns.any { it.from >= 0f && it.at > tick && (t.id in it.who || abs(it.x0 - t.x) + abs(it.y0 - t.y) < 3f && it.card != null && shows(it.card, t.unit)) }
    /** Своих войск на поле не может быть больше, чем выставил бот. На записях каждое пятое «своё» войско оказалось призраком: сеть принимала за Мушкетёра
     *  башню и гоблинов возле неё. Бот думал, что защита уже стоит, и ждал с Бревном в руке. */
    private fun vouch(l: List<Dial>) { if (CLOCKED && DIAL) strike(l); if (!ALIBI) return; if (opened < 0f) opened = tick; val mine = tracks.list.filter { it.side == 0 }; for (t in mine) t.own = false
        for (d in l) if (d.side == 0 && d.done in .03f.. .96f && owns.none { tick - it.at < 3.5f && abs(it.x0 - d.x) < 1.7f && abs(it.y0 - d.y + PUT_Y) < 2f }) owns += Own(null, tick - d.done, d.x, d.y - PUT_Y)
        // Бота включили посреди боя: кто уже стоит, того не проверить.
        if (tick - opened < 3f && time > 15f) for (t in mine) if (t.firm && owns.none { t.id in it.who }) owns += Own(null, t.born, t.x0, t.y0).also { it.who += t.id }
        owns.removeAll { tick - it.last > (if (it.seen) 7f else 14f) }
        class Tie(val c: Float, val o: Own, val t: Track, val fits: Boolean); val ties = ArrayList<Tie>()
        for (t in mine) { if (!t.firm || t.unit < 0) continue
            for (o in owns) { val bound = t.id in o.who; if (!bound && t.born < o.at - 1.6f) continue; val far = if (o.room > 1) 2.5f else 0f
                val d = if (bound) 0f else dist(t.x0, t.y0, o.lx, o.ly); if (d > 2.4f + far + o.speed * 1.3f * max(0f, t.born - o.last) || BACK && !bound && o.seen && t.y0 - o.ly > o.back) continue; val fits = o.card == null || shows(o.card, t.unit)
                ties += Tie((if (!bound) 0f else if (HEIR && tick - t.last > .3f) 3f else -2.5f) + d * .5f + (if (fits) 0f else 3f) - min(t.hits, 10) * .1f, o, t, fits) } }
        ties.sortBy { it.c }; val got = HashMap<Own, ArrayList<Track>>()
        for (z in ties) { val g = got.getOrPut(z.o) { ArrayList() }; if (z.t.own || g.size >= z.o.room) continue; g += z.t; z.t.own = true
            // Место и время верные, а имя другое: верим тому, что бот сам сюда поставил.
            if (!z.fits && z.o.card != null) unitOf(z.o.card)?.let { z.t.unit = it } }
        for ((o, g) in got) { if (g.isEmpty()) continue; o.who.clear(); for (t in g) o.who += t.id; o.seen = true; o.last = g.maxOf { it.last }; o.lx = g.map { it.x }.average().toFloat(); o.ly = g.map { it.y }.average().toFloat() }
        for (t in mine) if (t.own) spooks -= t.id else if (t.firm && t.hits >= 4 && tick - t.born > .8f) spooks += t.id }
    /** Свои войска идут вперёд. Всадник, погибший у чужой башни, не может через две секунды стоять у моей: там сеть приняла за него Бревно или вспышку. В бою 1.01 в 11:30
     *  бот три раза подряд видел такого «Всадника» у своей башни, считал, что она прикрыта, и ждал, пока Мини П.Е.К.К.А. сносила половину её здоровья. */ @JvmField var BACK = true
    /** Быстрый Всадник между кадрами убегал дальше, чем след успевал за ним: у войска заводился новый след, а карту держал прежний, уже пустой. Новый считался призраком,
     *  и бот не знал, что его Всадник бьёт башню. Теперь карта переходит к тому следу, который видно сейчас. */ @JvmField var HEIR = true
    /** Сколько своих войск-призраков бот отсеял за бой. */ val spooks = HashSet<Int>()
    private fun unitOf(c: CardDef): Int? { val u = c.squads.firstOrNull()?.unit ?: return null; return (0 until Names.N).firstOrNull { sim[it] >= 0 && kind(sim[it]) == kind(u) && tracks.allowed[0]?.get(it) != false } }
    /** Сколько войску ещё высаживаться. Кто уже идёт, ранен или только что терялся из виду, тот высадился раньше. */
    private fun landing(t: Track, u: Int): Float { if (CLOCKED && DIAL && t.side == 0) owns.firstOrNull { t.id in it.who && it.from >= 0f }?.let { return max(0f, book.units[u].deploy - (tick - it.at)) }; val age = tick - t.born; if (!FRAC) return max(0f, .6f - age); if (age > 3f || t.hp in 0f.. .95f || abs(t.x - t.x0) + abs(t.y - t.y0) > .7f || kid(t)) return 0f
        if (tracks.lost.any { o -> o.side == t.side && o.unit == t.unit && o.last < t.born && t.born - o.last < 3f && abs(o.x - t.x0) + abs(o.y - t.y0) < 4f }) return 0f; return max(0f, book.units[u].deploy - age - .05f) }
    /** Свои войска, которые первыми заметили глаза, и когда. */ private val eyed = HashMap<Int, Float>()
    /** Карта ставит только одно такое войско: рядом второго быть не может. */ private val ones by lazy { BooleanArray(book.units.size) { u -> val c = book.cards.filter { k -> k.squads.any { kind(it.unit) == kind(u) } }; c.isNotEmpty() && c.all { k -> k.squads.filter { kind(it.unit) == kind(u) }.sumOf { it.n } == 1 } } }
    private fun single(u: Int) = ones[u]
    private val covered = HashSet<Int>()
    /** Следы, которые сами и есть это войско под неуверенным именем: заслонить его они не могут. */
    private fun alone(d: Duel, j: Int, hit: Set<Track>) = tracks.list.filter { it !in hit && it.unit >= 0 && sim[it.unit] >= 0 && kind(sim[it.unit]) == kind(d.def[j]) }
    /** Сколько секунд помнить крепкое войско соперника, которое вдруг пропало из виду: его закрывает надпись «Скелеты ур. 16» или взрыв. */ @JvmField var HIDDEN = 2f
    private var begun = false; private var done = 0f
    /** Войско просчёта давно не подтверждали глазами. Порождённых и мелких глаза видят хуже, им даём больше времени. */
    private fun gone(id: Int): Boolean { val t = seenAt.getOrPut(id) { tick + .6f }; return tick - t > .8f }
    private fun land(free: Boolean, x: Float, y: Float) = if (free || y <= Duel.RIVER_TOP || y >= Duel.RIVER_BOT || abs(x - 3.5f) < 1.4f || abs(x - 14.5f) < 1.4f) y else if (y < 16f) Duel.RIVER_TOP - .05f else Duel.RIVER_BOT + .05f
    private val kinds = IntArray(book.units.size) { i -> val n = book.units[i].name; book.unitIx[when (n) { "Goblin", "BarrelGoblin" -> "Goblin_Stab"; "DeliveryRecruit" -> "Recruit"; "ThreeMusk" -> "Musketeer"; "GoblinDemolisherRun" -> "GoblinDemolisher"; "BushGoblin" -> "Goblin_Stab"; "PhoenixSmall" -> "Phoenix"; else -> n }] ?: i }
    private fun kind(u: Int) = kinds[u]
    /**
     * Раз карты в руке ещё видны, бой идёт. А по правилам после 180-й секунды при неравных коронах он окончен: значит, ошиблись часы или башня.
     * Просчёту такое поле кажется доигранным, выгоды нет ни у одного хода, и бот стоял до конца боя. Поэтому считаем с запасом до конца.
     */
    private fun alive(d: Duel) { val cap = if (d.crowns[0] != d.crowns[1] && d.time >= Duel.NORMAL - 8f && time >= Duel.NORMAL) Duel.NORMAL - 8f else if (d.time > Duel.TOTAL - 8f) Duel.TOTAL - 8f else return; d.time = min(d.time, cap) }
    @JvmField var LIVE = true
    private fun towers(d: Duel) {
        for (i in 0 until 6) { val f = book.units[if (i % 3 == 2) book.king else book.princess].hp; d.tower(i, f * hp[i]) }
        for (s in 0..1) { d.crowns[s] = (if (hp[(1 - s) * 3] <= 0f) 1 else 0) + (if (hp[(1 - s) * 3 + 1] <= 0f) 1 else 0); d.awake[s] = hp[s * 3 + 2] < .999f || hp[s * 3] <= 0f || hp[s * 3 + 1] <= 0f }
    }
    /** Порядок карт для симулятора: четыре места руки, следующая, потом недавно сыгранные — последними. Неизвестное заполняем чем угодно. */
    private fun deckOrder(hand: IntArray, next: Int): IntArray {
        val r = IntArray(8) { -1 }; for (i in 0..3) if (hand[i] >= 0) r[i] = hand[i]; if (next >= 0 && next !in r) r[4] = next
        val rest = ArrayDeque(mine.filter { it !in r }.sortedBy { queue.indexOf(it) }); var z = 0
        for (i in intArrayOf(4, 5, 6, 7, 0, 1, 2, 3)) if (r[i] < 0) { r[i] = rest.removeFirstOrNull() ?: run { while (z in r || z in rest) z++; z } }
        return r
    }

    /** Что делать сейчас. [lag] — сколько пройдёт от кадра до появления карты на поле. */
    private val heroes = Heroes(book); /** Нажимать ли способности героев. */ @JvmField var SKILL = true
    /** Кнопка способности горит: пора ли её нажать и почему. Поле берём то, что посчитано к этому кадру. */
    fun ability(r: Reading): String? { if (!SKILL) return null; val (h, why) = heroes.want(world(r.hand, r.next), mine) ?: return null; return "${h.title}: $why" }
    /**
     * Связки: войско выходит первым, толкает или прикрывает Всадника, и тот бьёт башню, а не защитное здание. Места и паузы найдены перебором в точном симуляторе:
     * 555 тысяч пробных атак, потом лучшие 836 — каждая против шести зданий на восьми местах в шесть разных мгновений. [chain] — какие связки можно, по битам.
     */
    class Link(@JvmField val mate: String, @JvmField val x: Int, @JvmField val y: Int, @JvmField val gap: Float, @JvmField val hx: Int, @JvmField val hy: Int)
    /** Всегда проверять Всадника у обоих краёв поля, 1:17 и 16:17. */ @JvmField var edges = false
    /** Предел взгляда вбок у охотников за зданиями, см. Duel.SIDES: 0 — не учитывать, 1 — во всём просчёте, 2 — только когда бот уже решил пустить Всадника и выбирает, откуда. */ @JvmField var sides = 0
    /** Сколько раз Всадник пошёл не там, где собирался, чтобы пробежать мимо здания. */ var bypass = 0; private set; private val far = Duel(book); private val narrow = Ai.Level(5.5f, 0, 1, 0f, 1f, 0)
    /** Чужое здание стоит, а Всадник уже выбран: сравниваем его клетки ещё раз, зная, что вбок он видит не дальше 6,7 клетки. */
    private fun around(p: Play, l: List<Play>, d: Duel): Play { if (sides != 2 || book.cards[d.deck[0][p.slot]].key != "hog" || p.y < 16f || d.hp[3] <= 0f || d.hp[4] <= 0f) return p
        if ((6 until d.n).none { d.side[it] == 1 && d.hp[it] > 0f && d.u(it).building }) return p; val z = far.copyFrom(d); z.sides = true
        val g = ArrayList<Play>(); fun add(x: Float, y: Float) { if (g.none { abs(it.x - x) < .3f && abs(it.y - y) < .3f }) g += Play(p.slot, x, y, 0f) }; add(p.x, p.y); add(1.5f, 17.5f); add(16.5f, 17.5f); for (q in l.filter { it.slot == p.slot && it.y > 16f && it.after == 0f }.sortedByDescending { it.v }.take(3)) add(q.x, q.y)
        ai.plays(z, 0, narrow, null, g); val b = g.maxByOrNull { it.v } ?: return p; if (b === g[0] || b.v < g[0].v + PASS) return p
        bypass++; return Play(p.slot, b.x, b.y, p.v + b.v - g[0].v) }
    @JvmField var chain = 0; /** Сколько связок начал и сколько довёл до Всадника. */ @JvmField val linked = IntArray(2)
    /** Вторая карта начатой связки: куда, когда и до какого времени она ещё нужна. */ private class Duty(@JvmField val card: CardDef, @JvmField val x: Float, @JvmField val y: Float, @JvmField val at: Float, @JvmField val till: Float)
    private var duty: Duty? = null
    /** Просчёт выбрал Всадника: если под рукой есть напарник и эликсира хватит на обоих, начинаем связку. */
    private fun link(p: Play, c: CardDef, hand: IntArray): Order? { if (chain == 0 || c.key != "hog" || duty != null || p.y < 16f) return null; val right = p.x > 9f; val cell = { x: Int -> (if (right) x else 17 - x) + .5f }; val rate = 1f / now.rate(time)
        for ((i, l) in LINKS.withIndex()) { if ((chain shr i) and 1 == 0) continue; val k = hand.indexOfFirst { it >= 0 && book.cards[it].key == l.mate }; if (k < 0) continue; val m = book.cards[hand[k]]
            if (m.cost > elixir || m.cost + c.cost > elixir + l.gap * rate) continue
            duty = Duty(c, cell(l.hx), l.hy + .5f, tick + l.gap, tick + l.gap + 2.5f); linked[0]++; why = "связка: «${m.name}», через ${"%.1f".format(java.util.Locale.US, l.gap)} с «${c.name}»"; return Order(k, m, cell(l.x), l.y + .5f, p.v) }
        return if (chain shr LINKS.size and 1 == 1 && p.y > 16f) Order(p.slot, c, cell(16), 17.5f, p.v) else null }
    /** Идёт ли связка: true — ход уже решён в [pending] или надо ждать. */ private var pending: Order? = null
    private fun chained(hand: IntArray): Boolean { pending = null; val q = duty ?: return false; val i = hand.indexOf(q.card.id)
        if (tick > q.till || tick >= q.at && i < 0) { duty = null; return false }; if (tick < q.at - .08f || elixir < q.card.cost) { why = "связка: жду «${q.card.name}»"; return true }
        duty = null; linked[1]++; why = "связка: «${q.card.name}» вслед за напарником"; pending = Order(i, q.card, q.x, q.y, 0f); return true }
    fun decide(r: Reading, lag: Float = .5f): Order? {
        val hand = r.hand; if (hand.none { it >= 0 }) { why = "карт в руке не вижу"; return null }
        if (chained(hand)) return pending
        if (smash != null && trust <= 0f) return strong(smash, r, lag)
        val o = plan(r, lag); if (o != null) { stuck = -1f; return o }
        return if (WATCH) watch(r) else null
    }
    /** С какого времени шкала полная, а хода нет; сколько раз сторож сходил сам. */ private var stuck = -1f; var woken = 0; private set
    @JvmField var WATCH = true
    /** Сторож: что бы ни сломалось в расчёте, с полной шкалой бот не стоит дольше [STAND] секунд. */
    private fun watch(r: Reading): Order? {
        if (r.elixir < 10 || casts.any { it.at > tick }) { stuck = -1f; return null }; if (stuck < 0f) stuck = tick; if (tick - stuck < STAND) return null
        val was = why; val d = world(r.hand, r.next); val m = smash; var p: Play? = null
        if (m != null) { m.view(d, 0, elixir, rival, shown); m.decide(0, 0f); p = m.forced(0) }
        if (p == null || r.hand[p.slot] < 0) { val i = (0..3).filter { r.hand[it] >= 0 && !book.cards[r.hand[it]].spell }.minByOrNull { book.cards[r.hand[it]].cost } ?: return null; p = Play(i, 9f, 27f, 0f) }
        stuck = -1f; woken++; why = "сторож: полная шкала, а хода нет ($was)"; return Order(p.slot, book.cards[r.hand[p.slot]], p.x, p.y, 0f)
    }
    private fun plan(r: Reading, lag: Float): Order? { val hand = r.hand
        // Бочку ждать нельзя: пока прошлая карта ложится, время для Бревна пройдёт.
        val z = world(hand, r.next); val busy = casts.any { it.at > tick }; val rush = busy && HURRY && ai.falling(z, 0).isNotEmpty(); if (calm && busy && !rush) { why = "карта в пути"; return null }
        val d = if (calm && !busy) { val d = tmp.copyFrom(z); for (c in casts) if (c.at > tick) d.cast(0, c.card, c.x, c.y); var k = (lag / Duel.DT).toInt(); while (k-- > 0 && !d.over) d.step(); d } else later(z, lag, true)
        if (d.over) { why = "просчёт считает бой оконченным"; return null }
        d.elixir[0] = min(d.elixir[0], elixir)
        val seen = memory.hand(); val known = if (seen.isEmpty()) null else seen; val p = (if (smash != null) advised(smash, d, known, r.elixir) else ai.decide(d, 0, level, known)) ?: run { why = "просчёт советует ждать$hold"; return null }; why = "просчёт: польза ${"%.1f".format(java.util.Locale.US, p.v)}"
        if (hand[p.slot] < 0) { why = "карта ещё не пришла в руку"; return null }
        val c = book.cards[hand[p.slot]]; if (c.cost > r.elixir.let { if (it < 0) elixir.toInt() else it }) { why = "не хватает эликсира на выбранную карту"; return null }
        return link(p, c, hand) ?: Order(p.slot, c, p.x, p.y, p.v)
    }

    private val soon = Duel(book)
    /** Поле через [s] секунд: карты, которые за это время лягут, уже на нём. */
    private fun later(d: Duel, s: Float, stop: Boolean = false): Duel {
        val t = soon.copyFrom(d); val k = (s / Duel.DT + .5f).toInt()
        for (i in 1..k) { for (c in casts) if (c.at > tick + (i - 1) * Duel.DT && c.at <= tick + i * Duel.DT) t.cast(0, c.card, c.x, c.y); t.elixir[0] = 5f; t.elixir[1] = 5f; if (!t.over) t.step() }
        if (stop && t.over) return t; t.over = false; t.winner = -1; t.elixir[0] = d.elixir[0]; t.elixir[1] = d.elixir[1]; return t
    }

    /**
     * Ход модели GolemSmash. Она привыкла, что карта ложится через [Smash.DELAY] после того, что она видит. На телефоне от кадра до карты проходит
     * больше, поэтому показываем ей поле на разницу вперёд: иначе заклинания падают туда, где войск уже нет.
     */
    private fun strong(m: Smash, r: Reading, lag: Float): Order? {
        // Модель училась на поле, где карта в пути ещё лежит в руке, а её эликсир ещё не списан. Не скажешь ей об этом — сыграет ту же карту второй раз.
        val fly = flying(r); val hand = r.hand.clone(); for (s in fly) hand[s.slot] = s.card.id
        val d = world(hand, r.next); val e = min(10f, (if (r.elixir < 0) elixir else elixir.coerceIn(r.elixir.toFloat(), r.elixir + .99f)) + fly.sumOf { if (it.paid) it.card.cost else 0 })
        val ahead = if (AHEAD_ON) (lag - Smash.DELAY).coerceIn(0f, .8f) else 0f; val v = if (ahead > .04f) later(d, ahead) else d
        val waits = fly.map { Smash.Wait(it.slot, it.card.id, it.x, it.y, max(.05f, it.at - tick - ahead)) }
        // Пока карта видна в руке, на экране её цена ещё не списана: модель вычтет её сама.
        val steps = if (pace && asked >= 0f) ((tick - asked) / .25f).coerceIn(1f, 8f) else 1f; asked = tick
        m.draw = draw(ahead); m.view(v, 0, e, rival, shown, waits); val own = m.decide(0, steps); val sure = "%.0f%%".format(java.util.Locale.US, m.play * 100)
        why = if (own != null) "ход модели, уверенность $sure" else if (!m.any()) (if (fly.isNotEmpty()) "карта в пути, на другую не хватает эликсира" else "не хватает эликсира ни на одну карту") else "модель ждёт, ход хочет на $sure"
        val p = check(m, d, r.hand, e, own, lag, waits.isNotEmpty()) ?: guard(m, d, e, waits.isNotEmpty()) ?: return null
        if (r.hand[p.slot] < 0) { why = "карта ещё не пришла в руку"; return null }; val c = book.cards[r.hand[p.slot]]; if (c.cost > e - fly.sumOf { it.card.cost } + 1e-3f) { why = "не хватает эликсира на «${c.name}»"; return null }
        quiet = -1f; idle = -1f; gave = -1f; return Order(p.slot, c, p.x, p.y, p.v)
    }

    /** Сколько капель весит совет модели, выученной на ходах топов, рядом с просчётом «Мастера»; 0 — модель ходит сама. */ @JvmField var trust = 0f; /** Насколько желание модели сходить сдвигает порог просчёта. */ @JvmField var lean = 0f; /** Сколько клеток на карту она предлагает. */ @JvmField var hints = 4
    /** С какого эликсира ждать уже нельзя; 0 — можно всегда. Без этого на спокойном поле бот стоял с полной шкалой: выгоды просчёт не видит, поле не меняется, и ответ всё тот же. */ @JvmField var brim = 0f; /** Вес совета модели в ходе от полной шкалы. */ @JvmField var press = 0f
    /** Насколько сильно модель может удерживать от хода. На телефоне она видит поле хуже, чем при обучении, и зря ждёт с 8–9 каплями. */ @JvmField var shy = 3f
    /**
     * Прибавка Хогу, пока защитное здание соперника не вернулось ему в руку; 0 — выключено. В 5710 боях топов с «Хогом 2.6» он идёт в 40–47 % ходов сразу после
     * здания соперника и только в 18–26 %, когда оно снова в руке.
     */ @JvmField var outs = 0f; /** Сколько раз правило сработало: в плюс и в минус. */ @JvmField val outed = IntArray(2)
    /**
     * Во сколько обходится потратить Бревно, когда у соперника в руке Бочка с гоблинами; 0 — выключено. У точного судьи Бочка без ответа снимает 29 % башни, с духом
     * или скелетами — 12–20 %, а с Бревном — 0. Просчёт смотрит на несколько секунд вперёд и этого не видит.
     */ @JvmField var keep = 0f; /** Сколько раз берёг заклинание от Бочки; сколько раз ждал, пока она долетит. */ var kept = 0; private set; /** Когда подумать снова, не дожидаясь очереди: настал миг для ответа на Бочку. */ var again = -1f; var waited = 0; private set
    private val gang = book.cardIx["goblin_barrel"] ?: -1
    private fun save(l: List<Play>, d: Duel) { if (gang < 0 || gang !in memory.seen || ai.falling(d, 0).isNotEmpty()) return; val at = count.line.indexOf(gang); if (at !in 0..4) return; var any = false
        for (p in l) { val c = book.cards[d.deck[0][p.slot]]; if (c.spell && c.cost <= 3 && c.dmg > 200f && (c.type == "log" || c.type == "hit")) { p.v -= if (at < 4) keep else keep / 2; any = true } }; if (any) kept++ }
    private fun house(l: List<Play>, d: Duel) { val b = memory.seen.filter { c -> book.cards[c].squads.any { book.units[it.unit].building } }; if (b.isEmpty()) return; val q = count.queue
        val out = b.all { it in q }; if (!out && b.none { rival >= book.cards[it].cost - .5f }) return; val add = if (out) outs / 2 else -outs / 2; var any = false
        for (p in l) { val c = book.cards[d.deck[0][p.slot]]; if (c.key == "hog") { p.v += add; any = true } }; if (any) outed[if (out) 0 else 1]++ }
    /** Модель предлагает ходы, просчёт проверяет их и свои, а решает сумма: выгода в каплях плюс привычность хода для топа. */
    /** Книга мест, см. [Places], и насколько ей верить; 0 — не заглядывать. */ var places: Places? = null; @JvmField var place = 0f; /** Сколько раз книга подошла к положению. */ var placed = 0; private set
    private fun advised(m: Smash, d: Duel, known: IntArray?, el: Int): Play? {
        hold = ""
        m.view(d, 0, d.elixir[0], rival, shown); m.decide(0, 0f); if (!m.any()) return null; var mine: List<Play> = m.ideas(0, hints)
        val at = if (place > 0f) places?.find(d) else null; val pl = places
        if (at != null && pl != null) mine = mine + (0..3).filter { d.affordable(0, it) }.flatMap { i -> pl.best(at, d.deck[0][i], 3).map { q -> Play(i, q[0], q[1], 0f) } }
        // У самого края реки Всадник не замечает здание по ту сторону центра: обе такие клетки просчёт всегда проверяет сам, даже если модель их не предложила.
        if (edges) { val i = (0..3).firstOrNull { d.affordable(0, it) && book.cards[d.deck[0][it]].key == "hog" }; if (i != null) mine = mine + listOf(1.5f, 16.5f).filter { x -> mine.none { it.slot == i && abs(it.x - x) < .3f && abs(it.y - 17.5f) < .3f } }.map { Play(i, it, 17.5f, 0f) } }
        val l = ai.plays(d, 0, level, known, mine); if (l.isEmpty()) return null
        // Полная шкала: эликсир уже пропадает, ждать нельзя. Заклинание в пустоту хуже пропавшей капли, поэтому берём войско или здание, а место — привычное для топа.
        val must = brim > 0f && d.elixir[0] >= brim; val raw = if (WHY) l.map { Triple(it.slot, floatArrayOf(it.x, it.y), it.v) } else emptyList()
        if (WHY) lastPlays = l.map { Play(it.slot, it.x, it.y, it.v) }
        if (outs > 0f) house(l, d); if (keep > 0f) save(l, d)
        // Книга мест сравнивает клетки одной карты между собой; средняя оценка карты остаётся прежней, поэтому ходит бот не чаще и не реже.
        if (at != null && pl != null) { for (i in 0..3) { val g = l.filter { it.slot == i && it.after == 0f }; val v = g.map { pl.value(at, d.deck[0][i], it.x, it.y) }; val k = v.filter { !it.isNaN() }; if (k.size < 2) continue; val mean = k.average().toFloat(); val low = k.min(); for ((j, p) in g.withIndex()) p.v += place * at.share * ((if (v[j].isNaN()) low else v[j]) - mean) }; placed++ }
        // Бочка в воздухе: модель оценивает только «сейчас», и её вкус не должен перевесить точный расчёт.
        val air = ai.falling(d, 0)
        for (p in l) { val t = (if (must) max(trust, press) else trust) * m.taste(0, p); val c = book.cards[d.deck[0][p.slot]]; p.v += if (air.isNotEmpty() && c.spell && air.any { abs(it.x - p.x) < 1.5f && p.y - it.y in -1f..4f }) max(t, -.5f) else t }
        if (WHY) plan = "поле: " + (6 until d.n).filter { d.hp[it] > 0f }.joinToString(" ") { "%s%s(%.0f,%.0f)%.0f%%".format(if (d.side[it] == 0) "" else "В:", d.u(it).name.take(10), d.x[it], d.y[it], 100 * d.hp[it] / d.u(it).hp) } + "; ходы: " + raw.groupBy { it.first }.values.map { g -> g.maxByOrNull { it.third }!! }.sortedByDescending { it.third }.joinToString(" ") { z -> val c = book.cards[d.deck[0][z.first]].key; "%s(%.0f,%.0f) выгода %.1f вкус %.1f".format(c, z.second[0], z.second[1], z.third, m.taste(0, Play(z.first, z.second[0], z.second[1], 0f))) }
        val p = l.maxByOrNull { it.v }!!
        if (p.after > 0f && p.v > 0f) { waited++; again = tick + p.after; hold = " (летит Бочка: «${book.cards[d.deck[0][p.slot]].name}» через ${"%.1f".format(java.util.Locale.US, p.after)} с)"; return null }
        if (must) { hold = ""; return if (p.v > 0f || !book.cards[d.deck[0][p.slot]].spell) around(p, l, d) else l.filter { !book.cards[d.deck[0][it.slot]].spell }.maxByOrNull { it.v } ?: p }
        // Топ в таком положении обычно ходит — порог ниже, обычно ждёт — выше.
        val go = Math.log((m.play / (1f - m.play).coerceAtLeast(1e-3f)).coerceAtLeast(1e-4f).toDouble()).toFloat(); val bar = ai.bar(d, 0) - lean * (go + 2.5f).coerceIn(-shy, 4f)
        if (p.v > bar) return around(p, l, d)
        hold = " (лучше всех «${book.cards[d.deck[0][p.slot]].name}»: ${"%.1f".format(java.util.Locale.US, p.v)} при пороге ${"%.1f".format(java.util.Locale.US, bar)}, желание ${"%.0f".format(java.util.Locale.US, m.play * 100)}%)"; return null }
    /** Для разбора записей: поле просчёта и лучшие ходы, см. [WHY]. */ var plan = ""; var lastPlays: List<Play>? = null
    /** Чем кончился последний отказ от хода: идёт в запись, чтобы потом было видно, почему бот стоял. */ private var hold = ""

    /** Проверяет решение модели; null — решает она одна. На одинаковых раскладах правила прибавки не дали (0.41.0), поэтому судья выключен. */ @JvmField var referee: Referee? = null
    /** Сколько раз судья отменил ход, поправил прицел, поставил здание заранее и отправил Хога. */ val fixes = IntArray(4)
    private fun check(m: Smash, d: Duel, hand: IntArray, e: Float, own: Play?, lag: Float, busy: Boolean): Play? {
        val f = referee ?: return own; f.hand(hand, tick); fun card(k: Int) = hand[k].let { if (it >= 0) book.cards[it] else null }
        var p = own; val c = p?.let { card(it.slot) }
        if (p != null && c != null && f.useless(d, c, p.x, p.y)) { fixes[0]++; val note = f.why; p = m.other(0) { k -> card(k).let { it == null || it.cost > e || f.useless(d, it, 9f, 22f) } }; why = "судья: $note" + (if (p == null) ", жду" else "") }
        val q = p?.let { card(it.slot) }; if (p != null && q != null) { val a = f.aim(d, q, p, lag); if (a !== p) { fixes[1]++; p = a; why = "судья: ${f.why}" } }
        if (p == null && !busy) { f.early(d, hand, e)?.let { fixes[2]++; p = it; why = "судья: ${f.why}" }; if (p == null) f.rush(d, hand, e, tick)?.let { fixes[3]++; p = it; why = "судья: ${f.why}" } }
        return p }

    /**
     * Ходить за молчащую GolemSmash просчётом, когда башня под ударом. Выключено: без подстраховки она выигрывает чаще. У судьи вся подстраховка против никакой:
     * с точным полем 29 % против 43 % (83 расклада), со зрением телефона 10 % против 17 % (121). Без одного этого шага, на других раскладах, — 15 % (115).
     */ @JvmField var rescue = false
    /** Подстраховка включена; спрашивать модель с поправкой на редкие кадры. */ @JvmField var care = true; @JvmField var pace = true
    /** Когда спросили модель в прошлый раз; с какого времени она молчит под ударом и с полным эликсиром. */ private var asked = -1f; private var quiet = -1f; private var idle = -1f; private var gave = -1f
    /** Сколько раз подстраховка сходила за модель: под ударом и при полном эликсире. */ val saved = IntArray(2)
    /**
     * Модель молчит. В безнадёжном на её взгляд бою она перестаёт ходить совсем: десять эликсира, у короля Гигант, а она ждёт. Поэтому если без
     * нашего хода башни вот-вот потеряют много здоровья, ход выбирает [Ai] на симуляторе, а при полном эликсире — сама модель, но ждать ей нельзя.
     */
    private fun guard(m: Smash, d: Duel, e: Float, busy: Boolean): Play? {
        if (!care || busy) { quiet = -1f; gave = -1f; return null }
        val t = tmp.copyFrom(d); t.elixir[0] = 0f; t.elixir[1] = 0f; var k = (AHEAD / Duel.DT).toInt(); while (k-- > 0 && !t.over) t.step()
        val hurt = (d.hp[0] - max(0f, t.hp[0])) + (d.hp[1] - max(0f, t.hp[1])) + 1.5f * (d.hp[2] - max(0f, t.hp[2]))
        if (hurt < HURT) quiet = -1f else if (quiet < 0f) quiet = tick
        if (rescue && quiet >= 0f && tick - quiet >= WAIT) { val q = ai.plays(d.also { it.elixir[0] = e }, 0, LOOK, null).firstOrNull(); if (q != null && q.v >= GAIN) { saved[0]++; why = "модель молчит, башня под ударом: ход просчёта"; return q } }
        // Башня упала, враг на нашей половине, эликсир есть, а модель уверена, что надо ждать: она сдалась. Так она ведёт себя и на точном повторе игры.
        val lost = d.hp[0] <= 0f || d.hp[1] <= 0f; val near = (6 until d.n).any { d.side[it] == 1 && d.hp[it] > 0f && d.y[it] > 16f }
        if (!lost || !near || e < GIVE || m.play > .05f) gave = -1f else if (gave < 0f) gave = tick
        if (gave >= 0f && tick - gave >= CALM) { val q = m.forced(0); if (q != null) { saved[0]++; why = "модель сдалась после падения башни: её лучшая карта"; return q } }
        if (e < 9.9f) idle = -1f else if (idle < 0f) idle = tick
        if (idle >= 0f && tick - idle >= FULL) { val q = m.forced(0); if (q != null) { saved[1]++; why = "эликсир полный, ждать нельзя: лучшая карта модели"; return q } }
        return null
    }

}
