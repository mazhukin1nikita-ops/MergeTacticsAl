package com.mergetacticsai.live

import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.Rival
import com.mergetacticsai.duel.Smash
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.abs
import kotlin.math.min

/** Куда нажать: карта и клетка, в долях экрана. [drag] — перетащить, а не нажать дважды. */
class Move(val cx: Float, val cy: Float, val x: Float, val y: Float, val order: Order, val drag: Boolean)

/** Всё, что нужно страниц и записи: последнее, что бот видел и сделал. */
class Shot(val view: ByteArray, val json: String, /** Эликсир бота на шкале. */ val el: Int = -1)

/**
 * Один бой от начала до конца, без Android: на вход кадры экрана и время, на выход — нажатия. Меню и поиск боя не трогает:
 * начинает играть, когда на экране появились часы и полоса эликсира, и останавливается, когда они пропали.
 */
class LiveCore(
    private val book: CardBook, private val net: String?, private val nets: Nets, private val names: List<String>, private val vecs: Array<FloatArray>,
    private val foe: List<String>?, private val rival: Rival,
    private var geo: Geo?, private val keep: (Geo) -> Unit, private val log: (String) -> Unit,
    /** Делает модель GolemSmash для нового боя; null — играет наш ИИ. */ private val smash: ((Long) -> Smash)? = null,
    /** Колода бота, если её вписали: тогда карты в руке узнаются надёжнее. */ private val own: List<String>? = null,
    /** Какими колодами играют люди. */ private val decks: Decks? = null, /** «Мастер», выученный на своей колоде. */ private val master: Master? = null,
    /** Образцы значков эволюции, см. [Proof.teach]. */ marks: String = "", /** Строка «Королевские тренеры», см. [Tutor]. */ tutor: String = "",
    /** Карты, которые знает сеть под часиками, по порядку её ответов, см. [Under]. */ drops: List<String> = emptyList(),
) {
    private val kinds = drops.map { if (it == Under.NONE) Brain.BOMB else book.cardIx[it] ?: Brain.OTHER }.toIntArray()
    /** Спрашивает сеть, какая карта вышла под каждыми часиками. */
    private fun under(f: Frame, g: Geo, b: Brain) { if (!Brain.CUE || kinds.isEmpty()) return; val q = b.asks(); if (q.isEmpty()) return; val z = System.nanoTime(); val p = nets.drop(q.size, Under.cut(f, g, q)) ?: return
        for ((i, x) in q.withIndex()) b.vote(x, p[i], kinds); dropMs += ((System.nanoTime() - z) / 1e6f / q.size - dropMs) * .1f }
    private var dropMs = 0f
    private val hud = Hud(nets, names, vecs); private val proof = Proof().apply { teach(marks) }; private val fit = Fit(hud); private val hand = Hand(hud)
    private val foeIds = foe?.map { book.cardIx.getValue(it) }?.toIntArray()
    var brain: Brain? = null; private set
    val playing get() = brain != null
    /** Общая таблица классов; null — номера в запись не пишем. */ var classes: Classes? = null
    /** Сколько боёв сыграно, выиграно и проиграно с запуска. */
    val score = IntArray(3)
    private var nextLook = 0f; private var gone = 0f; private var nextMove = 0f; private var free = 0f; private var seed = 1L; private var refit = 0f; private var fits = 0; private var said = 0; private val told = HashSet<String>(); private var turn = 0; private var ck = -1f
    /** Нейросеть войск считается в своём потоке, пока остальное читает панель и башни. */
    private val pool = Executors.newSingleThreadExecutor { Thread(it, "live-eyes").apply { isDaemon = true } }
    /** Подгонка поля долгая, поэтому идёт в стороне и бою не мешает. */
    private val spare = Executors.newSingleThreadExecutor { Thread(it, "live-fit").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }
    private val aside by lazy { Fit(Hud(nets, names, vecs)) }; private var fitting: Future<Pair<Geo?, String>>? = null
    fun close() { pool.shutdownNow(); spare.shutdownNow() }
    /** Колода, которую бот прочитал с экрана. */
    var deck: List<String> = emptyList(); private set
    private class Wait(val m: Move, val at: Float, val elixir: Int, val again: Boolean)
    private var wait: Wait? = null; private var retry: Move? = null
    private var view = ByteArray(Geo.VW * Geo.VH * 3)
    @Volatile var last: Shot? = null; private set
    /** Сколько миллисекунд занял последний кадр: зрение и решение. */
    var eyesMs = 0; private set
    var thinkMs = 0; private set
    @Volatile private var netMs = 0
    /** Игра приняла ход (или нет): по этому [Pace] подбирает паузу между касаниями. */ var tapped: (Boolean) -> Unit = {}
    /** Время шагов за бой и измеренное время от кадра до карты на поле; −1 — ещё не мерили. */ var times = Times(); private set
    var real = -1f; private set
    /** Сколько ушло на захват последнего кадра. */ @Volatile var grab = 0f
    /** Сколько миллисекунд занимает поиск часиков. */ private var dialMs = 0f
    /** Последний разобранный кадр: для разбора записей. */ private var lastR: Reading? = null
    private var step: Steps? = null
    /** Сколько раз бот решил не ходить и почему. */ private val skips = HashMap<String, Int>(); private var plays = 0; private val DIGITS = Regex("[0-9]+%?")
    /** Сеть войск для следующего кадра можно запустить заранее, пока решается ход по этому. */
    private var early: Pair<Frame, Future<Seen>>? = null; private var other = ByteArray(Geo.VW * Geo.VH * 3)
    private fun scan(f: Frame, g: Geo, to: ByteArray): Future<Seen> { val old = strange; strange = false; return pool.submit(Callable { val z = System.nanoTime(); g.view(f, to); val here = nets.find(to)
        // Имена даёт вторая сеть. Большую зовём, только когда та не узнаёт войско: новых карт она не знает.
        val s = if (here == null) nets.units(to) else if (old) nets.units(to).let { Seen(here, it.prob, it.fix) } else Seen(here, NO, NO); s.fly = nets.fly(to); netMs = ((System.nanoTime() - z) / 1_000_000).toInt(); s }) }
    /** На поле есть войско, которое вторая сеть не узнаёт; когда большую сеть звали в последний раз. */ private var strange = false; private var asked = -9f
    private val NO = FloatArray(0)
    fun ahead(f: Frame) { val g = geo ?: return; if (brain == null || early != null) return; early = f to scan(f, g, other) }

    /** [now] — время в секундах по часам телефона, [lag] — сколько обычно проходит от кадра до карты на поле. */
    fun frame(f: Frame, now: Float, lag: Float): Move? {
        val b = brain
        if (b == null) { if (now < nextLook) return null; nextLook = now + .7f; look(f, now); return null }
        val t0 = System.nanoTime(); val g = geo!!; times.frame(now)
        val pre = early; early = null; val see: Future<Seen>; if (pre != null && pre.first === f) { see = pre.second; val v = view; view = other; other = v } else { if (pre != null) pre.second.get(); see = scan(f, g, view) }
        turn++; val el = hud.elixir(f, g)
        if (el < 0) { if (gone == 0f) gone = now; see.get(); if (now - gone > 4f) finish() else { val (h, bars) = hud.towers(f, g); val (_, up) = hud.bars(f, g); for (i in 0 until 6) if (i % 3 != 2) bars[i] = up[i]; b.ending(h, bars) }; return null }
        if (gone != 0f) { gone = 0f; b.resume() }
        // Часы и башни меняются редко: часы смотрим через кадр, башни — по две.
        ck = -1f; if (turn % 2 == 0 || turn == 1) { val (txt, conf) = hud.clockText(f, g); if (conf >= Hud.SURE) ck = Hud.clock(txt); if (ck in 60f..180f && hud.extra(f, g)) ck += 120f }
        val fast = if (turn % 5 == 0) hud.boost(f, g) else 0
        val two = turn % 3; val which = if (b.time < 4f || turn < 6) Hud.ALL else intArrayOf(two, two + 3); val (hp, bars) = hud.towers(f, g, which); val (part, up) = hud.bars(f, g); for (i in which) if (i % 3 != 2) bars[i] = up[i] || hp[i] > 0; hand.hot = wait?.m?.order?.slot ?: -1; hand.look(f, g)
        if (hand.wrong) say("Вписанная колода бота не совпала с картами на экране: читаю их сам")
        if (hand.deck.size != deck.size || !deck.containsAll(hand.deck)) { deck = hand.deck; b.learn(deck.mapNotNull { book.cardIx[it] }.toIntArray()); if (deck.size == 8) { say("Колоду прочитал: " + deck.joinToString(", ") { title(it) }); if (deck.toSet() != mine?.toSet() && deck.all { it in book.cardIx }) { mine = deck.toList(); learned(deck.toList()) } }; if (master != null && !master.smash && deck.size == 8 && "hog" !in deck) say("«Мастер · Хог» учился только на колодах со Всадником на кабане: с этой колодой лучше другой уровень") }
        for (c in deck) if (c !in book.cardIx) say("Карту «$c» я играть не умею, пропускаю её")
        fun id(n: String?) = if (n == null) Reading.NONE else book.cardIx[n] ?: Reading.ODD
        val z0 = System.nanoTime(); val dials = Dials.look(f, g); dialMs += ((System.nanoTime() - z0) / 1e6f - dialMs) * .05f; val s = see.get(); val alive = BooleanArray(6) { b.hp[it] > 0f }; val air = flying(s); val spots = lift(f, g, pack(swarm(zoom(f, g, proof.check(view, Look.spots(s, Tracker.KEEP, alive).filter { q -> q.mark > 0 || barrels.none { abs(it.x - q.x) < 1.5f && abs(it.y - q.y) < 1.9f } }, if (ck >= 0f) ck else if (turn < 3) 99f else b.time, now, alive), b.tracks.list))))
        val r = Reading(spots, ck, el, hp, bars, IntArray(4) { id(hand.name(it)) }, id(hand.nextName), BooleanArray(6) { it in which }, part, fast, hud.weak.clone(), proof.yard, air, dials)
        lastR = r; b.see(r, now); under(f, g, b); meet(f); portrait(f, g, b); if (b.faces.isNotEmpty()) { for (q in b.faces) face(Zoom.cut(f, g, listOf(Spot(1, q.x, q.y, 1f, NO)))); b.faces.clear() }; eyesMs = ((System.nanoTime() - t0) / 1_000_000).toInt()
        while (said < b.log.size) log(b.log[said++])
        // Подгонку, сделанную в спешке, уточняем в первые секунды боя: тогда целы все башни. Считает её отдельный поток, а бот в это время играет.
        val ready = fitting; if (ready != null && ready.isDone) { fitting = null; val (q, note) = runCatching { ready.get() }.getOrDefault(null to ""); if (q != null) { if (q != g) proof.reset(); geo = q; keep(q); fits = 0; log("Экран подогнан точнее: $note") } }
        if (fitting == null && fits in 1..3 && now > refit && b.time < 60f) { refit = now + 2.5f; fits++; fitting = spare.submit(Callable { val was = aside.rate(f, g); val q = aside.run(f, g); (if (q != null && aside.score >= 5.4f && aside.rate(f, q) > was + .5f) q else null) to aside.note }) }
        if (now - asked > 2.5f && b.tracks.list.any { it.side == 1 && it.marks >= 3 && it.hits >= 3 && it.doubt > .55f }) { strange = true; asked = now }
        confirm(r, now)
        times(b); val again = retry; retry = null; b.why = if (wait != null) "карта в пути" else "между решениями"
        val t1 = System.nanoTime(); var m: Move? = null
        if (again != null && now < free + 2f) { m = again; b.failed(again.order); b.played(again.order, lag); wait = Wait(again, now, el, true) }
        else if (!mute && wait == null && now >= free && now >= nextMove) { nextMove = now + if (master == null && smash != null) .1f else (master?.lv ?: rival.lv).every * .5f
            val o = b.decide(r, lag); if (o != null) { step = Steps(o.card.name).also { it.grab = grab; it.eyes = eyesMs / 1000f; it.mind = (System.nanoTime() - t1) / 1e9f; times.add(it) }; val c = g.slot(o.slot); m = Move(c[0] / f.w, c[1] / f.h, g.sx(o.x) / f.w, g.sy(o.y) / f.h, o, false); b.played(o, lag); wait = Wait(m, now, el, false); plays++; log("Ставлю «${o.card.name}» в клетку ${o.x.toInt()}, ${o.y.toInt()} (эликсир $el). Причина: ${b.why}") } else { if (b.again > now) nextMove = min(nextMove, b.again); b.again = -1f; skips.merge(b.why.substringBefore(" (").replace(DIGITS, "").trim(), 1, Int::plus) } }
        // Способность героя: кнопка справа над рукой. Один палец — одно дело, поэтому только когда карту сейчас не ставим.
        val lit = Skill.look(f, g); if (lit == Skill.READY) charged++ else charged = 0
        if (charged >= 2 && !mute && m == null && wait == null && now >= skillAt) b.ability(r)?.let { why -> skillAt = now + 1.6f; skills++; free = maxOf(free, now + .35f); val c = Skill.at(g); button = floatArrayOf(c[0] / f.w, c[1] / f.h); log("Жму способность героя. $why (эликсир $el)") }
        skill = lit
        thinkMs = ((System.nanoTime() - t1) / 1_000_000).toInt()
        last = Shot(view.copyOf(), json(b, r), r.elixir); return m
    }

    /** Имена крупным планом: каждую отметку смотрит вторая сеть и убирает те, где войска нет. */
    private fun zoom(f: Frame, g: Geo, l: List<Spot>, tr: List<Track>): List<Spot> { if (l.isEmpty()) return l
        // Войско, чьё имя уже доказано, крупно смотрим через два кадра на третий: имя берём из его следа, а время идёт на новых.
        val old = arrayOfNulls<Spot>(l.size); for ((i, s) in l.withIndex()) { val near = tr.filter { hypot(it.x + it.vx * .2f - s.x, it.y + it.vy * .2f - s.y) < 1.6f }; val t = near.singleOrNull() ?: continue
            if (t.side == s.side && t.hits >= 6 && t.mass > 1f && t.sure > SURE && t.doubt in 0f..<.35f && t.clash == 0 && (t.id + turn) % 3 != 0 && l.none { it !== s && hypot(it.x - s.x, it.y - s.y) < 1.8f }) old[i] = Spot(s.side, s.x, s.y, s.p, FloatArray(t.name.size) { t.name[it] / t.mass }, s.mark, s.blind, s.hp, t.doubt) }
        val ask = l.filterIndexed { i, _ -> old[i] == null }; spared += l.size - ask.size; asks += ask.size; if (ask.isEmpty()) return old.map { it!! }
        val p = nets.names(ask.size, Zoom.cut(f, g, ask)) ?: return l; var k = 0; return l.indices.mapNotNull { i -> old[i] ?: Zoom.merge(l[i], p[k++]) } }
    /** Из пятнадцати скелетов Армии сеть отмечала двух или трёх, и бот шёл в неё Хогом. Лишние красные значки рядом с мелким войском — такие же, как оно. */
    private fun swarm(l: List<Spot>): List<Spot> { if (!SWARM || proof.spare.size < 2) return l
        val out = ArrayList(l); val free = ArrayList(proof.spare); val herd = l.filter { it.side == 1 && it.mark > 0 && small(it.name) }.toMutableList(); if (herd.isEmpty()) return l
        while (true) { var best = NEAR; var at: FloatArray? = null; var by: Spot? = null; for (q in free) for (s in herd) { val d = hypot(q[0] - s.x, q[1] - s.y); if (d < best) { best = d; at = q; by = s } }
            val q = at ?: break; val s = by!!; free.remove(q); if (best < .3f) continue; val n = Spot(1, q[0], q[1], .6f, s.name, 1, false, 1f, s.odd); out += n; herd += n }
        return if (out.size - l.size < 2) l else out }
    /** Значок над полем есть, а большая сеть под ним никого не нашла: войско вышло из-за башни короля или стоит в толпе. Смотрим под значок крупно, и если там уверенно видно войско — верим. */
    private fun lift(f: Frame, g: Geo, l: List<Spot>): List<Spot> { if (!LIFT || proof.lone.isEmpty()) return l
        val q = proof.lone.filter { o -> (o[3] == 1f || LIFT0) && l.none { it.side == o[3].toInt() && hypot(it.x - o[0], it.y - o[1]) < CLEAR } && barrels.none { abs(it.x - o[0]) < 1.5f && abs(it.y - o[1]) < 1.9f } }.take(4).map { Spot(it[3].toInt(), it[0], it[1], .6f, FloatArray(Names.N), 1, false, it[2]) }; if (q.isEmpty()) return l
        val p = nets.names(q.size, Zoom.cut(f, g, q)) ?: return l; val add = q.indices.mapNotNull { i -> if ((0 until Zoom.NONE).maxOf { p[i][it] } < Math.log(CERTAIN.toDouble())) null else Zoom.merge(q[i], p[i]) }; lifted += add.size; return if (add.isEmpty()) l else l + add }
    /** Искать ли войска под значками, которые остались без хозяина; с какой уверенности имени верить; сколько клеток вокруг должно быть свободно. */ @JvmField var LIFT = true; @JvmField var LIFT0 = true; @JvmField var CERTAIN = .8f; @JvmField var CLEAR = 1.3f
    /** Сколько таких войск найдено за бой. */ var lifted = 0; private set
    private fun pack(l: List<Spot>): List<Spot> { if (!PACK) return l; val o = squads.fill(l, proof.orphans, WIDE); packed += o.size - l.size; return o }
    /** Сколько товарищей по отряду добавлено за бой. */ var packed = 0; private set
    private val squads by lazy { Pack(book) { it in LITTLE } }
    /** Летящие бочки соперника. Своя такая карта в колоде — не ищем: своя летит так же. */
    private fun flying(s: Seen): List<Bolt> { barrels = emptyList(); val c = book.cardIx["goblin_barrel"] ?: return emptyList(); if ("goblin_barrel" in deck) return emptyList(); barrels = Barrels.read(s.fly)
        return barrels.map { f -> val g = f.ground(book.cards[c].proj); Bolt(c, g[0], g[1]) } }
    /** Бочки этого кадра. Обычное зрение принимает их за войска: такие отметки убираем. */ private var barrels: List<Barrels.Fly> = emptyList()
    private fun small(n: FloatArray): Boolean { var b = 0; for (i in n.indices) if (n[i] > n[b]) b = i; return b in LITTLE }
    /** Книга мест, assets/live/places.bin. */ var places: Places? = null
    /** Готовые колоды тренера игры, assets/live/coach_decks.txt. */ var lessons: Decks? = null
    private val referee = Tutor(tutor); /** Соперник — тренер игры или человек, который знает про бота и согласен: можно показывать полоску. */ var coach = false; private set
    /** Имена тех, кто знает про бота и согласен, см. [Header]. */ var friends: List<FloatArray> = emptyList()
    /** Последний живой соперник, о котором ещё не спрашивали: буквы имени и картинка. */ class Stranger(val name: FloatArray, val shot: Pic); @Volatile var stranger: Stranger? = null
    private fun meet(f: Frame) { if (turn > 61 || coach) return
        if (turn >= 2 && turn % 2 == 0 && turn <= 60) { if (referee.sees(f)) { coach = true; stranger = null; say("Соперник — тренер игры"); lessons?.let { brain?.school(it) } } else if (friends.any { Header.like(f, it) > Header.SAME }) { coach = true; stranger = null; say("Этот соперник знает про бота: показываю полоску") } }
        if (!coach && turn == 8) stranger = Header.letters(f)?.let { Stranger(it, Header.shot(f)) }
        if (!coach && turn == 61) say("Соперник — живой игрок. Полоску не показываю: если он знает про бота и согласен, отметь это в окне бота") }
    /** Игрок отметил последнего соперника: полоска появится сразу, если бой ещё идёт. */
    fun trust(s: Stranger) { friends = friends + listOf(s.name); if (stranger === s) { stranger = null; if (playing) coach = true } }
    /** Снимки войск соперника с поля: ими бот рисует мини-карты. Живут между боями. */ val minis = HashMap<String, ByteArray>(); private val best = HashMap<String, Float>()
    private fun portrait(f: Frame, g: Geo, b: Brain) { if (turn % 3 != 0) return
        for (t in b.tracks.list) { if (t.side != 1 || t.card < 0 || t.unit < 0 || t.hits < 3 || b.tick - t.last > .05f || t.y < 1.5f || t.y > 30f) continue; val c = book.cards[t.card]; if (!b.shows(c, t.unit)) continue
            // Лучший снимок — уверенное имя, целое войско и никого рядом.
            val v = min(t.sure, 6f) + (if (t.hp < 0f || t.hp > .8f) 2f else 0f) - b.tracks.list.count { it !== t && hypot(it.x - t.x, it.y - t.y) < 1.6f } + min(t.hits, 6) * .3f
            if (v > (best[c.key] ?: 1.5f) + .3f) { best[c.key] = v; minis[c.key] = Zoom.cut(f, g, listOf(Spot(1, t.x, t.y, 1f, t.name))) } } }
    /** Картинка карты, если её загрузили. */ var art: (String) -> Pic? = { null }
    /** Снимок 72 × 72 каждой карты, которую бот засчитал сопернику: идёт в запись, чтобы потом проверить, не обознался ли он. */ var face: (ByteArray) -> Unit = {}
    /** Что показать на полоске; null — боя нет, соперник не тренер или счёт ещё не начат. */
    fun board(): Board? { val b = brain ?: return null; if (!playing || !coach || b.time < 3f) return null
        fun mini(c: Int) = if (c < 0) null else book.cards[c].let { Mini(it.key, it.icon, it.cost, art(it.key) ?: minis[it.key]?.let { p -> Pic(Zoom.S, Zoom.S, p) }) }
        return Board(b.rival, b.count.rough, b.count.hand.map { mini(it) }, b.count.queue.map { mini(it) }, b.mineCount, last?.el ?: -1) }
    private fun hypot(a: Float, b: Float) = kotlin.math.sqrt(a * a + b * b)
    /** Колода бота: какую вписали, а потом — какую сам прочитал с экрана. Иначе он каждый бой первые полминуты искал бы Пушку, которой в колоде давно нет. */ private var mine = own; var learned: (List<String>) -> Unit = {}
    /** Только смотреть и помнить, ходов не делать: для разбора записей. */ @JvmField var mute = false
    /** Добавлять ли по значкам товарищей по отряду; на сколько клеток отряд тянется от одного к соседнему. */ @JvmField var PACK = true; @JvmField var WIDE = 2.2f; /** Считать ли войска в толпе по значкам; какие войска ходят толпой. */ @JvmField var SWARM = true; /** На сколько клеток тянется толпа от одного войска к соседнему. */ @JvmField var NEAR = 1.4f; private val LITTLE = listOf("skeleton", "bat", "goblin", "spear_goblin", "minion").map { Names.UNITS.indexOf(it) }.toSet()
    /** Карты в руке по номерам. */ fun palm() = IntArray(4) { i -> hand.name(i)?.let { book.cardIx[it] } ?: -1 }
    /** С какой уверенности имя войска считаем доказанным. */ @JvmField var SURE = 8f
    /** Сколько войск за бой смотрели крупно и сколько обошлись именем из следа. */ var asks = 0; private set
    var spared = 0; private set

    /** Сработало ли нажатие: карта ушла из руки или эликсир упал. */
    /** Куда нажать, чтобы сработала способность героя, в долях экрана; забирает тот, кто нажимает. */ @Volatile var button: FloatArray? = null
    /** Кнопка в этом кадре, см. [Skill]; сколько кадров подряд горит, когда можно нажать снова и сколько раз нажали за бой. */ private var skill = Skill.NONE; private var charged = 0; private var skillAt = 0f; var skills = 0; private set
    private fun confirm(r: Reading, now: Float) { val w = wait ?: return; val i = w.m.order.slot; val still = r.hand[i] == w.m.order.card.id
        if (!still || r.elixir <= w.elixir - w.m.order.card.cost + 1 && w.m.order.card.cost > 1) { wait = null; free = now + .05f; if (!w.again) tapped(true); return }
        if (now - w.at < 1.3f) return
        wait = null; free = now
        if (!w.again) tapped(false); if (!w.again) { log("Карта не ушла из руки, перетаскиваю"); retry = Move(w.m.cx, w.m.cy, w.m.x, w.m.y, w.m.order, true) } else { log("«${w.m.order.card.name}» не ставится, думаю заново"); brain?.failed(w.m.order); free = now + .6f } }

    /** Карта легла: теперь известно, сколько на самом деле прошло от кадра, по которому её решили сыграть. */
    private fun times(b: Brain) { val t = b.landed; if (t < 0f) return; b.landed = -1f; if (t !in .3f..3f) return; real = if (real < 0f) t else real + (t - real) * .3f
        val s = step; step = null; if (s != null) { s.total = t; log("«${s.card}» на поле через %.2f с: захват %d мс, зрение %d, решение %d, нажатие %d".format(java.util.Locale.US, t, (s.grab * 1000).toInt(), (s.eyes * 1000).toInt(), (s.mind * 1000).toInt(), (s.tap * 1000).toInt())) } }
    /** Сколько заняло нажатие последнего хода. */
    fun pressed(sec: Float) { step?.tap = sec }

    private fun say(s: String) { if (told.add(s)) log(s) }
    private fun look(f: Frame, now: Float) {
        // Сначала готовая разметка: своя с прошлого боя, потом типовая для такого экрана. Полный перебор — только если обе не подошли.
        val ready = listOfNotNull(geo?.takeIf { it.w == f.w && it.h == f.h }, Geo.guess(f.w, f.h))
        for (g in ready) if (fit.fits(f, g)) { if (geo != g) { geo = g; keep(g) }
            // Прочитаны не все башни — играем сразу, а разметку уточняем в первые секунды: у праздничных арен поле лежит чуть иначе.
            fits = if (fit.score >= 5.4f) 0 else 1; refit = now + 1f; begin(); return }
        // В начале боя башни ещё закрыты надписями: пару раз подождём, прежде чем перебирать.
        val (t, c) = hud.clocks(f, ready).maxByOrNull { it.second }!!; if (c >= .9f && Hud.clock(t) >= 0f && waits++ < 3) return
        waits = 0; val job = fitting ?: spare.submit(Callable { aside.run(f, ready[0]) to aside.note }).also { fitting = it }; if (!job.isDone) return
        fitting = null; val (q, note) = runCatching { job.get() }.getOrDefault(null to ""); if (q == null) { if (note != "не вижу часов" && note.isNotEmpty()) say("Похоже на бой, но $note"); return }
        geo = q; fits = if (aside.score >= 5.4f) 0 else 1; refit = now + 1.5f; if (fits == 0) keep(q); log("Экран подогнан: $note"); begin()
    }
    private var waits = 0
    private fun title(k: String) = book.cardIx[k]?.let { book.cards[it].name } ?: k
    private fun begin() { deck = emptyList(); turn = 0; waits = 0; brain = Brain(book, master?.net ?: net, IntArray(0), foeIds, master?.lv ?: rival.lv, ++seed, smash?.invoke(System.nanoTime() or 1L), decks).also { master?.tune(it); it.places = places }; hand.reset(mine); proof.reset(); coach = false; best.clear(); last = null; wait = null; retry = null; free = 0f; nextMove = 0f; gone = 0f; said = 0; told.clear(); times = Times(); step = null; skips.clear(); plays = 0; asks = 0; spared = 0; packed = 0; lifted = 0; skill = Skill.NONE; charged = 0; skillAt = 0f; skills = 0; button = null; log("Бой начался") }
    private fun finish() { val b = brain ?: return; brain = null; val (my, his) = b.crowns(); score[0]++
        log("Бой окончен. Короны: бот $my, соперник $his. ${if (my > his) "Победа" else if (his > my) "Поражение" else "Ничья"}. Время ${b.time.toInt()} с. Убрано ложных отметок: ${proof.dropped}, своих принято за чужих и исправлено: ${b.tracks.turned}"); if (my > his) score[1]++ else if (his > my) score[2]++; last?.let { last = Shot(it.view, it.json) }; log(times.report()); log("Ходов $plays. Почему не ходил: " + skips.entries.sortedByDescending { it.value }.joinToString { "${it.key} — ${it.value}" }); log("Имён крупным планом $asks, взято из следа $spared. Судья: отменил ${b.fixes[0]}, поправил прицел ${b.fixes[1]}, здание заранее ${b.fixes[2]}, отправил Хога ${b.fixes[3]}. Товарищей по отряду нашёл по значкам: $packed, войск под ничьими значками: $lifted, бомб под часиками: ${b.bombs}. Способность героя нажал $skills раз, в книгу мест заглянул ${b.placed}"); b.puts.filter { it.real }.let { l -> log("Часиков соперника ${l.size}, из них не узнал ${l.count { it.card < 0 }}, искал ${"%.1f".format(java.util.Locale.US, dialMs)} мс на кадр. Своих войск-призраков отсеял ${b.spooks.size}. Сеть под часиками: назвала ${b.cued}, исправила задним числом ${b.fixed2}, ${"%.0f".format(java.util.Locale.US, dropMs)} мс на взгляд. Ждал, пока долетит Бочка: ${b.waited} раз. Карта ложится через ${"%.2f".format(java.util.Locale.US, real)} с после кадра") } }

    private fun json(b: Brain, r: Reading): String { val q = StringBuilder("{\"time\":${b.time.toInt()},\"el\":${r.elixir},\"foe\":${"%.1f".format(java.util.Locale.US, b.rival)},\"mine\":${"%.1f".format(java.util.Locale.US, b.mineCount)},\"turn\":[${(b.count.hand + b.count.queue).joinToString(",") { c -> if (c < 0) "\"?\"" else "\"${book.cards[c].key}\"" }}],\"hand\":["); r.hand.forEachIndexed { i, h -> if (i > 0) q.append(','); q.append(if (h < 0) "\"\"" else "\"${book.cards[h].key}\"") }
        q.append("],\"next\":\"${if (r.next < 0) "" else book.cards[r.next].key}\",\"deck\":\"${deck.joinToString(" ")}\",\"hp\":["); b.hp.forEachIndexed { i, h -> if (i > 0) q.append(','); q.append((h * 100).toInt()) }; q.append("],\"seen\":["); b.memory.seen.forEachIndexed { i, c -> if (i > 0) q.append(','); q.append("\"${book.cards[c].key}\"") }; q.append("],\"units\":["); var n = 0
        for (t in b.tracks.list) { if (!t.firm || t.unit < 0 || t.side == 0 && !t.own && Brain.ALIBI) continue; if (n++ > 0) q.append(','); q.append("[${t.side},${"%.1f".format(java.util.Locale.US, t.x)},${"%.1f".format(java.util.Locale.US, t.y)},\"${b.title(t.unit)}\"]") }
        // Номера классов тех же войск из общей таблицы: по ним запись боя складывается с чужими наборами разметки, см. [Classes].
        classes?.let { k -> q.append("],\"cls\":["); var c = 0; for (t in b.tracks.list) { if (!t.firm || t.unit < 0 || t.side == 0 && !t.own && Brain.ALIBI) continue; if (c++ > 0) q.append(','); q.append(k.id(Names.UNITS[t.unit])) } }
        q.append("],\"skill\":$skill"); q.append(",\"ghost\":${b.tracks.list.count { it.firm && it.unit >= 0 && it.side == 0 && !it.own }}"); return q.append(",\"eyes\":$eyesMs,\"net\":$netMs,\"think\":$thinkMs,\"why\":\"${b.why.replace('"', '\'')}\"}").toString() }
}
