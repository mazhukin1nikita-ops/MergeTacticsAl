package com.mergetacticsai.live

import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.Rival
import com.mergetacticsai.duel.Smash
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/** Куда нажать: карта и клетка, в долях экрана. [drag] — перетащить, а не нажать дважды. */
class Move(val cx: Float, val cy: Float, val x: Float, val y: Float, val order: Order, val drag: Boolean)

/** Всё, что нужно страниц и записи: последнее, что бот видел и сделал. */
class Shot(val view: ByteArray, val json: String)

/**
 * Один бой от начала до конца, без Android: на вход кадры экрана и время, на выход — нажатия. Меню и поиск боя не трогает:
 * начинает играть, когда на экране появились часы и полоса эликсира, и останавливается, когда они пропали.
 */
class LiveCore(
    private val book: CardBook, private val net: String?, private val nets: Nets, names: List<String>, vecs: Array<FloatArray>,
    private val foe: List<String>?, private val rival: Rival,
    private var geo: Geo?, private val keep: (Geo) -> Unit, private val log: (String) -> Unit,
    /** Делает модель GolemSmash для нового боя; null — играет наш ИИ. */ private val smash: ((Long) -> Smash)? = null,
    /** Колода бота, если её вписали: тогда карты в руке узнаются надёжнее. */ private val own: List<String>? = null,
) {
    private val hud = Hud(nets, names, vecs); private val proof = Proof(); private val fit = Fit(hud); private val hand = Hand(hud)
    private val foeIds = foe?.map { book.cardIx.getValue(it) }?.toIntArray()
    var brain: Brain? = null; private set
    val playing get() = brain != null
    /** Сколько боёв сыграно, выиграно и проиграно с запуска. */
    val score = IntArray(3)
    private var nextLook = 0f; private var gone = 0f; private var nextMove = 0f; private var free = 0f; private var seed = 1L; private var refit = 0f; private var fits = 0; private var said = 0; private val told = HashSet<String>(); private var turn = 0; private var ck = -1f
    /** Нейросеть войск считается в своём потоке, пока остальное читает панель и башни. */
    private val pool = Executors.newSingleThreadExecutor { Thread(it, "live-eyes").apply { isDaemon = true } }
    fun close() { pool.shutdownNow() }
    /** Колода, которую бот прочитал с экрана. */
    var deck: List<String> = emptyList(); private set
    private class Wait(val m: Move, val at: Float, val elixir: Int, val again: Boolean)
    private var wait: Wait? = null; private var retry: Move? = null
    private val view = ByteArray(Geo.VW * Geo.VH * 3)
    @Volatile var last: Shot? = null; private set
    /** Сколько миллисекунд занял последний кадр: зрение и решение. */
    var eyesMs = 0; private set
    var thinkMs = 0; private set
    @Volatile private var netMs = 0

    /** [now] — время в секундах по часам телефона, [lag] — сколько обычно проходит от кадра до карты на поле. */
    fun frame(f: Frame, now: Float, lag: Float): Move? {
        val b = brain
        if (b == null) { if (now < nextLook) return null; nextLook = now + .7f; look(f, now); return null }
        val t0 = System.nanoTime(); val g = geo!!
        turn++; val el = hud.elixir(f, g)
        if (el < 0) { if (gone == 0f) gone = now; if (now - gone > 4f) finish() else { val (h, bars) = hud.towers(f, g); val (_, up) = hud.bars(f, g); for (i in 0 until 6) if (i % 3 != 2) bars[i] = up[i]; b.ending(h, bars) }; return null }
        if (gone != 0f) { gone = 0f; b.resume() }
        val see = pool.submit(Callable { val z = System.nanoTime(); nets.units(g.view(f, view)).also { netMs = ((System.nanoTime() - z) / 1_000_000).toInt() } })
        // Часы и башни меняются редко: часы смотрим через кадр, башни — по две.
        ck = -1f; if (turn % 2 == 0 || turn == 1) { val (txt, conf) = hud.clockText(f, g); if (conf >= Hud.SURE) ck = Hud.clock(txt); if (ck in 60f..180f && hud.extra(f, g)) ck += 120f }
        val fast = if (turn % 5 == 0) hud.boost(f, g) else 0
        val two = turn % 3; val which = if (b.time < 4f || turn < 6) Hud.ALL else intArrayOf(two, two + 3); val (hp, bars) = hud.towers(f, g, which); val (part, up) = hud.bars(f, g); for (i in which) if (i % 3 != 2) bars[i] = up[i] || hp[i] > 0; hand.hot = wait?.m?.order?.slot ?: -1; hand.look(f, g)
        if (hand.wrong) say("Вписанная колода бота не совпала с картами на экране: читаю их сам")
        if (hand.deck.size != deck.size || !deck.containsAll(hand.deck)) { deck = hand.deck; b.learn(deck.mapNotNull { book.cardIx[it] }.toIntArray()); if (deck.size == 8) say("Колоду прочитал: " + deck.joinToString(", ") { title(it) }) }
        for (c in deck) if (c !in book.cardIx) say("Карту «$c» я играть не умею, пропускаю её")
        fun id(n: String?) = if (n == null) Reading.NONE else book.cardIx[n] ?: Reading.ODD
        val s = see.get(); val alive = BooleanArray(6) { b.hp[it] > 0f }; val spots = proof.check(view, Look.spots(s, Tracker.KEEP, alive), if (ck >= 0f) ck else if (turn < 3) 99f else b.time, now, alive)
        val r = Reading(spots, ck, el, hp, bars, IntArray(4) { id(hand.name(it)) }, id(hand.nextName), BooleanArray(6) { it in which }, part, fast)
        b.see(r, now); eyesMs = ((System.nanoTime() - t0) / 1_000_000).toInt()
        while (said < b.log.size) log(b.log[said++])
        // Подгонку, сделанную в спешке, уточняем в первые секунды боя: тогда целы все башни.
        if (fits in 1..4 && now > refit && b.time < 60f) { refit = now + 2.5f; fits++; val q = fit.run(f, g); if (q != null && fit.score >= 5.4f) { if (q != g) proof.reset(); geo = q; keep(q); fits = 0; log("Экран подогнан точнее: ${fit.note}") } }
        confirm(r, now)
        val again = retry; retry = null
        val t1 = System.nanoTime(); var m: Move? = null
        if (again != null && now < free + 2f) { m = again; b.failed(again.order); b.played(again.order, lag); wait = Wait(again, now, el, true) }
        else if (wait == null && now >= free && now >= nextMove) { nextMove = now + if (smash != null) .2f else rival.lv.every * .5f
            val o = b.decide(r, lag); if (o != null) { val c = g.slot(o.slot); m = Move(c[0] / f.w, c[1] / f.h, g.sx(o.x) / f.w, g.sy(o.y) / f.h, o, false); b.played(o, lag); wait = Wait(m, now, el, false); log("Ставлю «${o.card.name}» в клетку ${o.x.toInt()}, ${o.y.toInt()} (эликсир $el)") } }
        thinkMs = ((System.nanoTime() - t1) / 1_000_000).toInt()
        last = Shot(view.copyOf(), json(b, r)); return m
    }

    /** Сработало ли нажатие: карта ушла из руки или эликсир упал. */
    private fun confirm(r: Reading, now: Float) { val w = wait ?: return; val i = w.m.order.slot; val still = r.hand[i] == w.m.order.card.id
        if (!still || r.elixir <= w.elixir - w.m.order.card.cost + 1 && w.m.order.card.cost > 1) { wait = null; free = now + .15f; return }
        if (now - w.at < 1.3f) return
        wait = null; free = now
        if (!w.again) { log("Карта не ушла из руки, перетаскиваю"); retry = Move(w.m.cx, w.m.cy, w.m.x, w.m.y, w.m.order, true) } else { log("«${w.m.order.card.name}» не ставится, думаю заново"); brain?.failed(w.m.order); free = now + .6f } }

    private fun say(s: String) { if (told.add(s)) log(s) }
    private fun look(f: Frame, now: Float) {
        // Сначала готовая разметка: своя с прошлого боя, потом типовая для такого экрана. Полный перебор — только если обе не подошли.
        val ready = listOfNotNull(geo?.takeIf { it.w == f.w && it.h == f.h }, Geo.guess(f.w, f.h))
        for (g in ready) if (fit.fits(f, g)) { if (geo != g) { geo = g; keep(g) }
            // Прочитаны не все башни — играем сразу, а разметку уточняем в первые секунды: у праздничных арен поле лежит чуть иначе.
            fits = if (fit.score >= 5.4f) 0 else 1; refit = now + 1f; begin(); return }
        // В начале боя башни ещё закрыты надписями: пару раз подождём, прежде чем перебирать.
        val (t, c) = hud.clocks(f, ready).maxByOrNull { it.second }!!; if (c >= .9f && Hud.clock(t) >= 0f && waits++ < 3) return
        waits = 0; val q = fit.run(f, ready[0]); if (q == null) { if (fit.note != "не вижу часов") say("Похоже на бой, но ${fit.note}"); return }
        geo = q; fits = if (fit.score >= 5.4f) 0 else 1; refit = now + 1.5f; if (fits == 0) keep(q); log("Экран подогнан: ${fit.note}"); begin()
    }
    private var waits = 0
    private fun title(k: String) = book.cardIx[k]?.let { book.cards[it].name } ?: k
    private fun begin() { deck = emptyList(); turn = 0; waits = 0; brain = Brain(book, net, IntArray(0), foeIds, rival.lv, ++seed, smash?.invoke(System.nanoTime() or 1L)); hand.reset(own); proof.reset(); last = null; wait = null; retry = null; free = 0f; nextMove = 0f; gone = 0f; said = 0; told.clear(); log("Бой начался") }
    private fun finish() { val b = brain ?: return; brain = null; val (my, his) = b.crowns(); score[0]++
        log("Бой окончен. Короны: бот $my, соперник $his. ${if (my > his) "Победа" else if (his > my) "Поражение" else "Ничья"}. Время ${b.time.toInt()} с. Убрано ложных отметок: ${proof.dropped}, своих принято за чужих и исправлено: ${b.tracks.turned}"); if (my > his) score[1]++ else if (his > my) score[2]++; last?.let { last = Shot(it.view, it.json) } }

    private fun json(b: Brain, r: Reading): String { val q = StringBuilder("{\"time\":${b.time.toInt()},\"el\":${r.elixir},\"foe\":${b.rival.toInt()},\"hand\":["); r.hand.forEachIndexed { i, h -> if (i > 0) q.append(','); q.append(if (h < 0) "\"\"" else "\"${book.cards[h].key}\"") }
        q.append("],\"next\":\"${if (r.next < 0) "" else book.cards[r.next].key}\",\"deck\":\"${deck.joinToString(" ")}\",\"hp\":["); b.hp.forEachIndexed { i, h -> if (i > 0) q.append(','); q.append((h * 100).toInt()) }; q.append("],\"seen\":["); b.memory.seen.forEachIndexed { i, c -> if (i > 0) q.append(','); q.append("\"${book.cards[c].key}\"") }; q.append("],\"units\":["); var n = 0
        for (t in b.tracks.list) { if (!t.firm || t.unit < 0) continue; if (n++ > 0) q.append(','); q.append("[${t.side},${"%.1f".format(java.util.Locale.US, t.x)},${"%.1f".format(java.util.Locale.US, t.y)},\"${b.title(t.unit)}\"]") }
        return q.append("],\"eyes\":$eyesMs,\"net\":$netMs,\"think\":$thinkMs}").toString() }
}
