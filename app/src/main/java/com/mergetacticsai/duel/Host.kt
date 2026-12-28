package com.mergetacticsai.duel

import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

/** Соперник на выбор: имя, глубина и задержка реакции в секундах. */
class Rival(val key: String, val title: String, val note: String, val lv: Ai.Level, val lag: Float)

/**
 * Связывает экран с движком. Экран — страница assets/duel/index.html; сюда она шлёт строки «команда|аргументы», обратно получает JSON.
 * Android здесь не нужен, поэтому всё это гоняется и на компьютере.
 *
 * [load] и [save] — хранилище прогресса, [send] — отправка на экран.
 */
class Host(text: String, net: String?, private val load: (String) -> String, private val save: (String, String) -> Unit, private val send: (String) -> Unit, private val seed: () -> Long = { System.nanoTime() },
    /** Модель GolemSmash и номера её карт: грузится, только когда игрок её выбрал. */ private val smash: (() -> Pair<SmashNet, String>)? = null,
    /** Веса из лаборатории; null — заводские. */ private val weights: FloatArray? = null) {
    companion object {
        val RIVALS = listOf(
            Rival("easy", "Новичок", "Ходит редко и часто мимо", Ai.Level(3.5f, 0, 1, 5f, 2.4f), 1.6f),
            Rival("mid", "Любитель", "Защищается, но ошибается", Ai.Level(4f, 0, 1, 2.4f, 1.4f), 1.2f),
            Rival("good", "Опытный", "Бьёт в слабое место", Ai.Level(5.5f, 0, 1, 1.3f, 1.1f), 1f),
            Rival("hard", "Сильный", "Быстро отвечает и почти не ошибается", Ai.Level(5.5f, 0, 1, .3f, .6f), .7f),
            Rival("master", "Мастер", "Просчитывает твой ответ", Ai.Level(5.5f, 12, 4, 0f, .4f), .4f),
        )
        val DECKS = linkedMapOf(
            "Хог 2.6" to "hog musketeer ice_golem ice_spirit skeletons cannon fireball log",
            "Арбалет" to "xbow tesla archers knight ice_spirit skeletons fireball log",
            "Гигант и Ночная ведьма" to "giant night_witch mini_pekka musketeer minions zap fireball skeletons",
            "П.Е.К.К.А. у моста" to "pekka battle_ram bandit royal_ghost electro_wizard magic_archer fireball zap",
            "Бочка гоблинов" to "goblin_barrel princess goblin_gang knight inferno_tower ice_spirit rocket log",
            "Голем" to "golem night_witch baby_dragon lumberjack mega_minion skeletons lightning barb_barrel",
            "Гончая и Шар" to "lava_hound balloon mega_minion skeleton_dragons tombstone guards fireball arrows",
            "Мегарыцарь" to "mega_knight wall_breakers bats goblin_gang bandit miner zap inferno_dragon",
            "Кладбище" to "graveyard poison knight ice_wizard tombstone baby_dragon barb_barrel tornado",
            "Королевский гигант" to "royal_giant fisherman hunter electro_spirit skeletons fireball log royal_ghost",
            "Королевские кабаны" to "royal_hogs royal_recruits firecracker flying_machine zappies earthquake barb_barrel goblin_cage",
            "Шахтёр и Яд" to "miner poison valkyrie musketeer cannon skeletons ice_spirit log",
        )
        /** Соперник, за которого ходит модель GolemSmash. Уровень нужен только для разбора и подсказок. */
        val SMASH = Rival("smash", "GolemSmash", "Нейросеть, первая в рейтинге ИИ для Clash Royale", Ai.Level(5.5f, 0, 1, 0f, .25f), .25f)
        const val TICK = 100L
    }

    val book = CardBook(text)
    private val rivals = if (smash == null) RIVALS else RIVALS + SMASH
    /** Ходит за соперника, когда выбран [SMASH]; карты кладёт на поле через секунду, как в настоящей игре. */
    private val big by lazy { smash?.invoke()?.let { Smash(book, it.first, it.second, seed() or 1L) } }
    private class Cast(val card: Int, val x: Float, val y: Float, val at: Float)
    private val casts = ArrayList<Cast>(); private val yours = ArrayList<Shown>(); private var guess = 5f
    private val nets = net
    /** Сеть хранит рабочие массивы, поэтому у каждого потока своя. */
    private fun mind(seed: Long) = Ai(book, Weights(weights?.clone() ?: Weights.DEFAULT.clone()), if (seed == 0L) 1L else seed, net = nets?.let { Net(it) })
    private val loop = Executors.newSingleThreadScheduledExecutor { Thread(it, "duel").apply { isDaemon = true } }
    private val brain = Executors.newSingleThreadExecutor { Thread(it, "duel-ai").apply { isDaemon = true } }
    private var timer: ScheduledFuture<*>? = null
    private val progress = Progress(load, save)

    fun close() { po.close(); timer?.cancel(false); loop.shutdownNow(); brain.shutdownNow() }

    /** Команда с экрана. Всё исполняется по очереди в одном потоке. */
    fun receive(cmd: String) { runCatching { loop.execute { runCatching { run(cmd) }.onFailure { send("{\"k\":\"error\",\"text\":${q(it.toString())}}") } } } }

    private fun run(cmd: String) {
        val z = cmd.split('|')
        when (z[0]) {
            "init" -> init()
            "deck" -> { progress.deck = z[1]; progress.store() }
            "game" -> game(deckOf(z[1]), if (z[2] == "") randomDeck() else deckOf(z[2]), rivals.first { it.key == z[3] })
            "play" -> play(z[1].toInt(), z[2].toFloat(), z[3].toFloat())
            "pause" -> { paused = true; frame() }
            "resume" -> { paused = false }
            "speed" -> speed = z[1].toInt().coerceIn(1, 4)
            "hint" -> hint()
            "quit" -> { mode = Mode.IDLE; stop() }
            "surrender" -> if (mode == Mode.GAME && !d.over) { d.over = true; d.winner = 1; finish() }
            "review" -> review()
            "show" -> show(z[1].toInt())
            "drill" -> drill(deckOf(z[1]), z.getOrElse(2) { "" })
            "again" -> drillAgain()
            "coach" -> drillCoach()
            "count" -> count(z.getOrElse(1) { "1" }.toInt())
            "answer" -> answer(z[1].toInt())
            "progress" -> send(progress.json())
            "reset" -> { progress.clear(); send(progress.json()) }
        }
    }

    private fun q(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ") + "\""
    private fun f1(v: Float) = (Math.round(v * 100) / 100.0).toString()
    private fun deckOf(s: String) = s.split(' ', ',').filter { it.isNotBlank() }.map { book.cardIx.getValue(it) }.toIntArray().also { require(it.size == 8 && it.toSet().size == 8) { "В колоде должно быть 8 разных карт" } }
    private fun randomDeck(): IntArray { val l = DECKS.values.toList(); return deckOf(l[((seed() ushr 5) % l.size).toInt()]) }

    private fun init() {
        val b = StringBuilder("{\"k\":\"init\",\"cards\":[")
        book.cards.forEachIndexed { i, c -> if (i > 0) b.append(','); val u = c.squads.firstOrNull()?.let { book.units[it.unit] }
            b.append("{\"id\":$i,\"key\":${q(c.key)},\"name\":${q(c.name)},\"icon\":${q(c.icon)},\"cost\":${c.cost},\"kind\":\"${c.kind.name.lowercase()}\",\"any\":${c.anywhere},\"r\":${if (c.spell) (if (c.type == "log") c.lineW else c.r) else 0f},\"log\":${if (c.type == "log") c.len else 0f},\"range\":${u?.range ?: 0f},\"hp\":${u?.hp?.toInt() ?: 0},\"dmg\":${(if (c.spell) (if (c.dps > 0) c.dps else c.dmg) else u?.dmg ?: 0f).toInt()},\"n\":${c.squads.sumOf { it.n }},\"fly\":${u?.fly ?: false}}") }
        b.append("],\"units\":[")
        book.units.forEachIndexed { i, u -> if (i > 0) b.append(','); val c = book.cards.firstOrNull { k -> k.squads.any { it.unit == i } || k.unit == i }; b.append("{\"n\":${q(u.name)},\"i\":${q(c?.icon ?: icon(u.name))},\"r\":${u.rad},\"f\":${u.fly},\"b\":${u.building},\"rng\":${u.range},\"c\":${c?.id ?: -1}}") }
        b.append("],\"rivals\":["); rivals.forEachIndexed { i, r -> if (i > 0) b.append(','); b.append("{\"key\":${q(r.key)},\"title\":${q(r.title)},\"note\":${q(r.note)}}") }
        b.append("],\"decks\":["); DECKS.entries.forEachIndexed { i, e -> if (i > 0) b.append(','); b.append("{\"name\":${q(e.key)},\"cards\":${q(e.value)}}") }
        b.append("],\"deck\":${q(progress.deck.ifBlank { DECKS.values.first() })}}"); send(b.toString()); send(progress.json())
    }
    private fun icon(n: String) = when (n) { "PrincessTower" -> "🏯"; "KingTower" -> "👑"; "Golemite" -> "🪨"; "LavaPups" -> "🔥"; "GoblinBrawler" -> "👹"; "ElixirGolem2", "ElixirGolem4" -> "🫧"; "Bat" -> "🦇"; else -> "•" }

    // ───────── Бой ─────────

    private enum class Mode { IDLE, GAME, DRILL, COUNT }
    private var mode = Mode.IDLE
    private var d = Duel(book); private var foe = RIVALS[0]; private var paused = false; private var speed = 1; private var left = 0
    private var ai = mind(3); private val eye = mind(4); private val po = Playout(book, { mind(it) }); private var mine = Memory(book); private var his = Memory(book)
    private var nextAi = 0f; private var thinking = false; private var gen = 0
    private val moments = ArrayList<Moment>(); private val graph = ArrayList<Float>(); private var lastPlay = 0f; private var lastWatch = 0f
    private val lagged = ArrayDeque<Duel>(); private var last: Review? = null; private var idle = 0f

    private fun stop() { timer?.cancel(false); timer = null; gen++; thinking = false }
    private fun startLoop() { timer?.cancel(false); timer = loop.scheduleAtFixedRate({ runCatching { beat() }.onFailure { send("{\"k\":\"error\",\"text\":${q(it.toString())}}") } }, TICK, TICK, TimeUnit.MILLISECONDS) }

    private fun game(my: IntArray, other: IntArray, r: Rival) {
        stop(); mode = Mode.GAME; foe = r; d = Duel(book); d.start(my, other, seed()); d.shuffle(0); d.shuffle(1); d.events = ArrayList(); ai = mind(seed())
        mine = Memory(book); his = Memory(book); moments.clear(); graph.clear(); lagged.clear(); nextAi = 1.5f; casts.clear(); yours.clear(); guess = 5f; big?.takeIf { r === SMASH }?.reset(); paused = false; speed = 1; lastPlay = 0f; lastWatch = 0f; last = null; idle = 0f
        send("{\"k\":\"start\",\"mode\":\"game\",\"rival\":${q(r.title)}}"); frame(); startLoop()
    }

    private fun beat() {
        if (mode == Mode.IDLE || paused) return
        repeat(speed) { if (!d.over && !(mode == Mode.DRILL && drillDone)) tick() }
        frame()
        if (mode == Mode.GAME && d.over) finish()
    }

    private fun tick() {
        d.step()
        if (mode == Mode.GAME) {
            lagged.addLast(Duel(book).copyFrom(d)); while (lagged.size > 20) lagged.removeFirst()
            if (d.time - graph.size >= 1f) graph += eye.chance(d)
            guess = min(10f, guess + Duel.DT / d.rate()); if (foe === SMASH) strong() else think()
            // Раз в полторы секунды запоминаем паузу игрока: вдруг он не ответил на атаку.
            if (d.time - lastPlay >= 1.6f && d.time - lastWatch >= 1.5f && (d.elixir[0] >= 9.8f || danger())) { lastWatch = d.time; moments += Moment(Duel(book).copyFrom(d), -1, 0f, 0f, his.hand()) }
        } else if (mode == Mode.DRILL) drillTick()
        else if (mode == Mode.COUNT) countTick()
    }
    private fun danger(): Boolean { var w = 0f; for (i in 6 until d.n) if (d.side[i] == 1 && d.y[i] > 14f) w += d.u(i).worth; return w >= 1.5f }

    /** Соперник думает в своём потоке и видит поле с задержкой: у живого игрока тоже есть реакция. */
    private fun think() {
        if (thinking || d.time < nextAi) return
        thinking = true; val g = gen; val r = foe; val known = mine.hand()
        val view = Duel(book).copyFrom(d)
        // Войска, которых не было в поле зрения [lag] секунд назад, соперник ещё не заметил.
        val old = lagged.getOrNull(lagged.size - 1 - (r.lag / Duel.DT).toInt())
        if (old != null) { val ids = HashSet<Int>(); for (i in 0 until old.n) ids += old.uid[i]; view.hide(0) { it !in ids } }
        brain.execute {
            val p = runCatching { ai.decide(view, 1, r.lv, known) }.getOrNull()
            runCatching { loop.execute { if (g == gen) { thinking = false; nextAi = d.time + r.lv.every * (.7f + .6f * ai.rnd()); if (p != null && mode == Mode.GAME && !d.over) { val c = d.deck[1][p.slot]; if (d.play(1, p.slot, p.x, p.y)) { his.played(c); send("{\"k\":\"foe\",\"card\":$c}") } } } } }
        }
    }

    private fun strong() {
        val q = casts.iterator(); while (q.hasNext()) { val c = q.next(); if (d.time < c.at) continue; q.remove(); val i = (0..3).firstOrNull { d.deck[1][it] == c.card } ?: continue
            if (d.play(1, i, c.x, c.y)) { his.played(c.card); send("{\"k\":\"foe\",\"card\":${c.card}}") } }
        if (thinking || d.time < nextAi) return
        val m = big ?: return; thinking = true; val g = gen; val v = Duel(book).copyFrom(d); val w = casts.mapNotNull { c -> val i = (0..3).firstOrNull { d.deck[1][it] == c.card }; if (i == null) null else Smash.Wait(i, c.card, c.x, c.y, c.at - d.time) }; val y = ArrayList(yours); val e = guess
        brain.execute { val p = runCatching { m.view(v, 1, v.elixir[1], e, y, w); m.decide(1) }.getOrNull()
            runCatching { loop.execute { if (g == gen) { thinking = false; nextAi = v.time + .25f; if (p != null && mode == Mode.GAME && !d.over) casts += Cast(v.deck[1][p.slot], p.x, p.y, v.time + Smash.DELAY) } } } }
    }

    private fun play(slot: Int, x: Float, y: Float) {
        if (mode == Mode.IDLE || mode == Mode.COUNT || d.over || slot !in 0..3) return
        val before = Duel(book).copyFrom(d); val c = d.deck[0][slot]
        val px = snap(book.cards[c], x); val py = snap(book.cards[c], y)
        if (!d.play(0, slot, px, py)) { send("{\"k\":\"no\",\"text\":${q(if (d.elixir[0] < book.cards[c].cost) "Не хватает эликсира" else "Сюда нельзя")}}"); return }
        mine.played(c); lastPlay = d.time; yours += Shown(c, d.time, px, py); guess = max(0f, guess - book.cards[c].cost)
        if (mode == Mode.GAME) moments += Moment(before, slot, px, py, his.hand()) else drillPlayed(before, slot, px, py)
        frame()
    }
    private fun snap(c: CardDef, v: Float) = if (c.spell) v else Math.floor(v.toDouble()).toFloat() + .5f

    /** Подсказка: бой замирает, пока тренер доигрывает варианты. */
    private fun hint() {
        if (mode != Mode.GAME && mode != Mode.DRILL || d.over || asking) return
        val was = paused; paused = true; asking = true; val g = gen; val m = Moment(Duel(book).copyFrom(d), -1, 0f, 0f, his.hand())
        brain.execute { val v = runCatching { Coach(book, mind(6), po).let { it.judge(m, 5, 6) to it } }.getOrNull()
            runCatching { loop.execute { asking = false; if (g == gen) { paused = was
                val b = v?.first?.takeIf { it.loss > .3f }?.best
                if (b == null) send("{\"k\":\"hint\",\"slot\":-1,\"text\":${q("Подожди: копи эликсир")}}")
                else { val x = v!!.first; val t = book.cards[m.state.deck[0][b.slot]].name + " " + v.second.place(b.x, b.y) + (if (x.yours.mine - x.top.mine >= 120) ": сбережёт около ${Math.round((x.yours.mine - x.top.mine) / 10) * 10} здоровья башен" else "")
                    send("{\"k\":\"hint\",\"slot\":${b.slot},\"x\":${f1(b.x)},\"y\":${f1(b.y)},\"text\":${q(t)}}") } } } } }
    }
    private var asking = false

    private fun finish() {
        timer?.cancel(false); timer = null; gen++; thinking = false; mode = Mode.IDLE; graph += eye.chance(d)
        val w = if (d.winner == 0) 1 else if (d.winner == 1) -1 else 0
        send("{\"k\":\"end\",\"win\":$w,\"crowns\":[${d.crowns[0]},${d.crowns[1]}],\"spent\":[${d.spent[0].toInt()},${d.spent[1].toInt()}],\"leaked\":${f1(d.leaked[0])},\"time\":${d.time.toInt()},\"rival\":${q(foe.title)}}")
        progress.match(foe.key, w)
    }

    // ───────── Разбор ─────────

    private fun review() {
        if (moments.isEmpty()) { send("{\"k\":\"review\",\"empty\":true}"); return }
        val l = ArrayList(moments); val g = graph.toFloatArray()
        brain.execute { runCatching {
            var shown = 0
            val r = Coach(book, mind(5), po).review(l, g) { val p = (it * 100).toInt(); if (p >= shown + 5) { shown = p; send("{\"k\":\"work\",\"p\":$p}") } }
            loop.execute { last = r; progress.review(r); sendReview(r) }
        }.onFailure { send("{\"k\":\"error\",\"text\":${q(it.toString())}}") } }
    }
    private fun sendReview(r: Review) {
        val b = StringBuilder("{\"k\":\"review\",\"acc\":${r.accuracy},\"plays\":${r.plays},\"good\":${r.good},\"graph\":[${r.graph.joinToString(",") { f1(it) }}],\"list\":[")
        r.mistakes.take(12).forEachIndexed { i, m -> if (i > 0) b.append(','); b.append("{\"i\":$i,\"t\":${m.at.toInt()},\"kind\":${q(m.fault.title)},\"loss\":${f1(m.loss)},\"yours\":${q(m.yours)},\"better\":${q(m.better)},\"why\":${q(m.why)},\"foe\":${m.foe}}") }
        b.append("]}"); send(b.toString()); send(progress.json())
    }
    /** Два коротких ролика: как было и как лучше. */
    private fun show(i: Int) { val m = last?.mistakes?.getOrNull(i) ?: return
        val mine = if (m.moment.slot >= 0) Play(m.moment.slot, m.moment.x, m.moment.y) else null
        send("{\"k\":\"clips\",\"i\":$i,\"a\":${clip(m.moment.state, mine)},\"b\":${clip(m.moment.state, m.best)}}") }
    /** Одно из продолжений: дальше за обоих играет ИИ. */
    private fun clip(s: Duel, p: Play?): String { val b = StringBuilder("["); b.append(state(s)); var k = 0; po.run(s, p, 42, 12f) { if (++k % 2 == 0) { b.append(','); b.append(state(it)) } }; return b.append(']').toString() }

    // ───────── Задачи на защиту ─────────

    private var drillStart: Duel? = null; private var drillDone = false; private var drillT = 0f; private var drillSpent = 0f; private val drillMoves = ArrayList<Moment>(); private var drillName = ""; private var bestClip: String? = null; private var bestV = 0f; private var bestDmg = 0; private var bestSpent = 0; private var quietT = 0f

    /** Соперник уже поставил атаку, у игрока четыре карты и немного эликсира. */
    private fun drill(my: IntArray, only: String) {
        val r = java.util.Random(seed()); val pool = if (only.isNotBlank() && only in book.cardIx) listOf(only) else ATTACK
        for (attempt in 0 until 14) {
            val e = Duel(book); e.start(my, randomDeck(), r.nextLong()); e.shuffle(0)
            val key = pool[r.nextInt(pool.size)]; val c = book.cards[book.cardIx.getValue(key)]; val lane = if (r.nextBoolean()) 3.5f else 14.5f
            e.time = 60f; e.elixir[0] = (c.cost + r.nextInt(3)).toFloat().coerceIn(3f, 9f); e.elixir[1] = 2f
            val sup = SUPPORT[r.nextInt(SUPPORT.size)].let { book.cards[book.cardIx.getValue(it)] }; val two = r.nextInt(3) > 0 && c.cost <= 6 && c.id != sup.id
            if (c.key == "goblin_barrel" || c.key == "graveyard" || c.key == "miner") e.cast(1, c, lane, 25.5f + (if (c.key == "miner") 2f else 0f))
            else if (c.cost >= 6) { e.cast(1, c, lane, 9.5f) } else e.cast(1, c, lane, 14.5f)
            if (two) e.cast(1, sup, lane + (if (lane < 9) .8f else -.8f), if (c.cost >= 6) 6.5f else 11.5f)
            repeat(6) { e.step() }
            val sol = solve(e, 1); val idle = Duel(book).copyFrom(e); var k = 0; while (k++ < 170 && !idle.over) idle.step()
            val dmg = (hpOf(e) - hpOf(idle)).toInt(); val got = (hpOf(e) - hpOf(sol.second)).toInt()
            // Задача нужна такая, где без ответа больно, а ответ есть.
            if (attempt < 13 && (dmg < 500 || got > dmg * .45f)) continue
            val fin = solve(e, 8).let { if (worth(it.second, e) >= worth(sol.second, e)) it else sol }
            stop(); mode = Mode.DRILL; drillStart = e; drillName = c.name + (if (two) " и " + sup.name else ""); bestClip = fin.first; bestDmg = (hpOf(e) - hpOf(fin.second)).toInt(); bestSpent = (fin.second.spent[0] - e.spent[0]).toInt(); bestV = worth(fin.second, e); setDrill(); return
        }
    }
    private fun hpOf(e: Duel) = e.hp[0] + e.hp[1] + e.hp[2]
    /** Итог защиты в каплях: сколько стоят потери башен, поле и эликсир. */
    private fun worth(e: Duel, from: Duel) = ai.value(e, 0) - ai.value(from, 0)
    /** Решение тренера: несколько попыток, берём лучшую. */
    private fun solve(s: Duel, tries: Int): Pair<String, Duel> { var top: Pair<String, Duel>? = null; var tv = 0f; val a = mind(5)
        for (t in 0 until tries) { val e = Duel(book).copyFrom(s); val b = StringBuilder("["); b.append(state(e)); val lv = Ai.Level(if (t % 2 == 0) 5.5f else 8f, 0, 1, if (t < 2) 0f else 1.2f, .4f)
            for (k in 1..DRILL_TICKS) { if (e.over) break; if (k % 4 == 1) a.decide(e, 0, lv, null)?.let { e.play(0, it.slot, it.x, it.y) }; e.step(); if (k % 2 == 0) { b.append(','); b.append(state(e)) } }
            val v = worth(e, s); if (top == null || v > tv) { tv = v; top = b.append(']').toString() to e } }
        return top!! }
    private fun setDrill() { d = Duel(book).copyFrom(drillStart!!); d.events = ArrayList(); mine = Memory(book); his = Memory(book); drillDone = false; drillT = 0f; drillSpent = 0f; quietT = 0f; drillMoves.clear(); paused = true; speed = 1; mode = Mode.DRILL
        send("{\"k\":\"start\",\"mode\":\"drill\",\"name\":${q(drillName)}}"); frame(); startLoop() }
    private fun drillAgain() { if (drillStart != null) setDrill() }
    private fun drillCoach() { bestClip?.let { send("{\"k\":\"clip\",\"a\":$it}") } }
    private fun drillPlayed(b: Duel, slot: Int, x: Float, y: Float) { drillSpent += book.cards[b.deck[0][slot]].cost; drillMoves += Moment(b, slot, x, y, IntArray(0)); paused = false }
    private fun drillTick() {
        drillT += Duel.DT; var foes = 0; for (i in 6 until d.n) if (d.side[i] == 1) foes++
        quietT = if (foes == 0 && d.pn == 0 && d.zn == 0) quietT + Duel.DT else 0f
        if (drillT * 10 >= DRILL_TICKS || d.over || quietT > 1.2f) {
            drillDone = true; timer?.cancel(false); timer = null; val s = drillStart!!; val dmg = (hpOf(s) - hpOf(d)).toInt()
            val e = Duel(book).copyFrom(d); while (drillT * 10 < DRILL_TICKS && !e.over) { e.step(); drillT += Duel.DT }
            val v = worth(e, s); val gap = bestV - v; var stars = if (gap < 1.2f) 3 else if (gap < 3f) 2 else if (gap < 6f) 1 else 0
            // Башни целы — значит, отбился: дорогая защита хуже дешёвой, но это не провал.
            if (dmg <= bestDmg + 150) stars = max(stars, if (drillSpent <= bestSpent + 1f) 3 else 2) else if (dmg <= bestDmg + 500) stars = max(stars, 1)
            progress.drill(stars)
            send("{\"k\":\"drill\",\"stars\":$stars,\"dmg\":$dmg,\"best\":$bestDmg,\"spent\":${drillSpent.toInt()},\"bs\":$bestSpent}"); send(progress.json())
        }
    }

    // ───────── Счёт эликсира ─────────

    private var countLen = 0f; private var countStep = 1; private var truth = 0; private var countDeck = IntArray(8)
    private fun count(level: Int) {
        stop(); mode = Mode.COUNT; val r = java.util.Random(seed()); countStep = level.coerceIn(1, 3); d = Duel(book); d.start(randomDeck(), randomDeck(), r.nextLong()); d.shuffle(0); d.shuffle(1); d.events = ArrayList(); d.time = 30f
        d.elixir[1] = 5f; d.elixir[0] = 5f; countLen = 30f + 12f * countStep + r.nextInt(6); ai = mind(r.nextLong()); mine = Memory(book); his = Memory(book); nextAi = 31f; paused = false; speed = 1
        send("{\"k\":\"start\",\"mode\":\"count\",\"e\":5}"); frame(); startLoop()
    }
    private fun countTick() {
        if (d.time >= nextAi) { nextAi = d.time + .8f + 1.6f * ai.rnd()
            for (s in 0..1) ai.decide(d, s, Ai.Level(4f, 0, 1, 1.5f, 1f), null)?.let { val c = d.deck[s][it.slot]; if (d.play(s, it.slot, it.x, it.y) && s == 1) { his.played(c); send("{\"k\":\"foe\",\"card\":$c}") } } }
        if (d.time >= countLen) { truth = d.elixir[1].toInt(); timer?.cancel(false); timer = null; send("{\"k\":\"ask\"}") }
    }
    private fun answer(v: Int) { val e = kotlin.math.abs(v - truth); progress.count(e); send("{\"k\":\"count\",\"truth\":$truth,\"yours\":$v}"); send(progress.json()); mode = Mode.IDLE }

    // ───────── Кадр ─────────

    private fun frame() = send("{\"k\":\"f\",\"s\":${state(d)},\"pause\":$paused}")

    /** Снимок поля. Эликсир соперника не отдаём: в настоящей игре его не видно. */
    private fun state(e: Duel) = frameJson(book, e)
}
/** Поле одного мгновения для рисования на странице. */
internal fun frameJson(book: CardBook, e: Duel): String {
    fun f1(v: Float) = (Math.round(v * 100) / 100.0).toString()
    val b = StringBuilder(1200); b.append("{\"t\":").append(f1(e.time)).append(",\"e\":").append(f1(e.elixir[0])).append(",\"h\":[")
    for (i in 0..4) { if (i > 0) b.append(','); b.append(e.deck[0][i]) }
    b.append("],\"c\":[${e.crowns[0]},${e.crowns[1]}],\"w\":[${if (e.awake[0]) 1 else 0},${if (e.awake[1]) 1 else 0}],\"u\":[")
    for (i in 0 until e.n) { if (i > 0) b.append(','); val u = e.u(i); val fl = (if (e.deploy[i] > 0f) 1 else 0) or (if (e.stun[i] > 0f) 2 else 0) or (if (e.slowT[i] > 0f) 4 else 0) or (if (e.rage[i] > 0f) 8 else 0) or (if (e.busy[i]) 16 else 0) or (if (u.invis > 0f && e.quiet[i] >= u.invis) 32 else 0) or (if (u.charge > 0f && e.run[i] >= u.charge) 64 else 0)
        b.append('[').append(e.uid[i]).append(',').append(e.def[i]).append(',').append(e.side[i]).append(',').append(f1(e.x[i])).append(',').append(f1(e.y[i])).append(',').append(e.hp[i].toInt()).append(',').append(u.hp.toInt()).append(',').append(e.shield[i].toInt()).append(',').append(fl).append(']') }
    b.append("],\"p\":["); var k = 0
    for (i in 0 until e.pn) if (e.pw[i] <= 0f && e.pv[i] > 0f || e.pc[i] == Duel.BOMB) { if (k++ > 0) b.append(','); b.append('[').append(f1(e.px[i])).append(',').append(f1(e.py[i])).append(',').append(e.ps[i]).append(',').append(e.pc[i]).append(',').append(f1(e.tx[i])).append(',').append(f1(e.ty[i])).append(']') }
    b.append("],\"z\":["); for (i in 0 until e.zn) { if (i > 0) b.append(','); val c = book.cards[e.zc[i]]; b.append('[').append(e.zc[i]).append(',').append(e.zs[i]).append(',').append(f1(e.zx[i])).append(',').append(f1(e.zy[i])).append(',').append(f1(c.r)).append(']') }
    b.append("],\"v\":["); e.events?.let { l -> l.forEachIndexed { i, v -> if (i > 0) b.append(','); b.append("[${v[0].toInt()},${f1(v[1])},${f1(v[2])},${f1(v[3])}]") }; l.clear() }
    return b.append("]}").toString()
}

private val ATTACK = listOf("hog", "giant", "balloon", "battle_ram", "royal_giant", "golem", "prince", "mini_pekka", "elite_barbarians", "royal_hogs", "wall_breakers", "goblin_barrel", "ram_rider", "pekka", "mega_knight", "lumberjack", "miner", "goblin_giant", "minion_horde", "barbarians", "skeleton_barrel", "lava_hound", "bandit", "dark_prince")
private val SUPPORT = listOf("musketeer", "wizard", "baby_dragon", "witch", "archers", "mega_minion", "minions", "goblins", "electro_wizard", "firecracker", "valkyrie", "night_witch", "dart_goblin", "spear_goblins")
private const val DRILL_TICKS = 170

/** Прогресс игрока: хранится строкой «ключ=значение;…». */
class Progress(private val load: (String) -> String, private val save: (String, String) -> Unit) {
    var deck = ""; private val m = HashMap<String, Int>(); private val acc = ArrayList<Int>()
    init { runCatching { for (e in load("duel").split(';')) { val k = e.substringBefore('='); val v = e.substringAfter('=', ""); when (k) { "deck" -> deck = v; "acc" -> acc += v.split(',').filter { it.isNotBlank() }.map { it.toInt() }; "" -> {}; else -> m[k] = v.toInt() } } } }
    private fun up(k: String, v: Int = 1) { m[k] = (m[k] ?: 0) + v }
    private fun of(k: String) = m[k] ?: 0
    fun store() = save("duel", "deck=$deck;acc=${acc.joinToString(",")};" + m.entries.joinToString(";") { "${it.key}=${it.value}" })
    fun clear() { m.clear(); acc.clear(); store() }
    fun match(rival: String, w: Int) { up("g_$rival"); if (w > 0) up("w_$rival"); store() }
    fun review(r: Review) { if (r.accuracy >= 0 && r.plays >= 5) acc += r.accuracy; while (acc.size > 40) acc.removeAt(0); for (x in r.mistakes) { up("f_" + x.fault.name); up("l_" + x.fault.name, (x.loss * 10).toInt()) }; store() }
    fun drill(stars: Int) { up("d_n"); up("d_s", stars); if (stars == 3) up("d_3"); store() }
    fun count(err: Int) { up("c_n"); up("c_e", err); if (err <= 1) up("c_ok"); store() }
    fun json(): String { val b = StringBuilder("{\"k\":\"progress\",\"acc\":[${acc.joinToString(",")}],\"rivals\":["); (Host.RIVALS + Host.SMASH).forEachIndexed { i, r -> if (i > 0) b.append(','); b.append("[\"${r.title}\",${of("g_" + r.key)},${of("w_" + r.key)}]") }
        b.append("],\"faults\":["); Fault.values().filter { of("f_" + it.name) > 0 }.sortedByDescending { of("l_" + it.name) }.forEachIndexed { i, f -> if (i > 0) b.append(','); b.append("[\"${f.title}\",${of("f_" + f.name)},${of("l_" + f.name) / 10}]") }
        return b.append("],\"drill\":[${of("d_n")},${of("d_s")},${of("d_3")}],\"count\":[${of("c_n")},${of("c_ok")},${of("c_e")}]}").toString() }
}
