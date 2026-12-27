package com.mergetacticsai.live

import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.Rival
import kotlin.math.max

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
    private val deck: List<String>, private val foe: List<String>?, private val rival: Rival,
    private var geo: Geo?, private val keep: (Geo) -> Unit, private val log: (String) -> Unit,
) {
    private val hud = Hud(nets, names, vecs); private val fit = Fit(hud); private val hand = Hand(deck)
    private val ids = deck.map { book.cardIx.getValue(it) }.toIntArray(); private val foeIds = foe?.map { book.cardIx.getValue(it) }?.toIntArray()
    var brain: Brain? = null; private set
    val playing get() = brain != null
    /** Сколько боёв сыграно, выиграно и проиграно с запуска. */
    val score = IntArray(3)
    private var nextLook = 0f; private var gone = 0f; private var nextMove = 0f; private var free = 0f; private var seed = 1L; private var weak = 0; private var refit = 0f; private var fits = 0; private var said = 0; private var told = ""
    private class Wait(val m: Move, val at: Float, val elixir: Int, val again: Boolean)
    private var wait: Wait? = null; private var retry: Move? = null
    private val view = ByteArray(Geo.VW * Geo.VH * 3)
    @Volatile var last: Shot? = null; private set
    /** Сколько миллисекунд занял последний кадр: зрение и решение. */
    var eyesMs = 0; private set
    var thinkMs = 0; private set

    /** [now] — время в секундах по часам телефона, [lag] — сколько обычно проходит от кадра до карты на поле. */
    fun frame(f: Frame, now: Float, lag: Float): Move? {
        val b = brain
        if (b == null) { if (now < nextLook) return null; nextLook = now + .7f; look(f, now); return null }
        val t0 = System.nanoTime(); val g = geo!!
        val (txt, conf) = hud.clockText(f, g); val ck = if (conf >= Hud.SURE) Hud.clock(txt) else -1f; val el = hud.elixir(f, g)
        if (el < 0) { if (gone == 0f) gone = now; if (now - gone > 4f) finish(); return null }
        gone = 0f
        val (hp, bars) = hud.towers(f, g); val (sim, color) = hud.hand(f, g, deck); hand.update(sim, color)
        val s = nets.units(g.view(f, view)); val r = Reading(Look.spots(s, Tracker.KEEP, BooleanArray(6) { b.hp[it] > 0f }), ck, el, hp, bars, hand.slot.copyOf(), hand.next, hand.ready.copyOf())
        b.see(r, now); eyesMs = ((System.nanoTime() - t0) / 1_000_000).toInt()
        while (said < b.log.size) log(b.log[said++])
        val like = (1..4).map { sim[it].max() }.average(); if (like < .45) { if (++weak == 25) say("Карты в руке не похожи на выбранную колоду. Проверь, что в игре стоит та же колода") } else weak = max(0, weak - 1)
        // Подгонку, сделанную в спешке, уточняем в первые секунды боя: тогда целы все башни.
        if (fits in 1..4 && now > refit && b.time < 60f) { refit = now + 2.5f; fits++; val q = fit.run(f, deck); if (q != null && fit.score >= 5.4f) { geo = q; keep(q); fits = 0; log("Экран подогнан точнее: ${fit.note}") } }
        confirm(r, now)
        val again = retry; retry = null
        val t1 = System.nanoTime(); var m: Move? = null
        if (again != null && now < free + 2f) { m = again; wait = Wait(again, now, el, true) }
        else if (wait == null && now >= free && now >= nextMove) { nextMove = now + rival.lv.every * .5f
            val o = b.decide(r, lag); if (o != null) { val c = g.slot(o.slot); m = Move(c[0] / f.w, c[1] / f.h, g.sx(o.x) / f.w, g.sy(o.y) / f.h, o, false); b.played(o, lag); wait = Wait(m, now, el, false); log("Ставлю «${o.card.name}» в клетку ${o.x.toInt()}, ${o.y.toInt()} (эликсир $el)") } }
        thinkMs = ((System.nanoTime() - t1) / 1_000_000).toInt()
        last = Shot(view.copyOf(), json(b, r)); return m
    }

    /** Сработало ли нажатие: карта ушла из руки или эликсир упал. */
    private fun confirm(r: Reading, now: Float) { val w = wait ?: return; val i = w.m.order.slot; val still = r.hand[i] >= 0 && ids[r.hand[i]] == w.m.order.card.id
        if (!still || r.elixir <= w.elixir - w.m.order.card.cost + 1 && w.m.order.card.cost > 1) { wait = null; free = now + .15f; return }
        if (now - w.at < 1.3f) return
        wait = null; free = now
        if (!w.again) { log("Карта не ушла из руки, перетаскиваю"); retry = Move(w.m.cx, w.m.cy, w.m.x, w.m.y, w.m.order, true) } else { log("«${w.m.order.card.name}» не ставится, думаю заново"); free = now + .6f } }

    private fun say(s: String) { if (s != told) { told = s; log(s) } }
    private fun look(f: Frame, now: Float) {
        val g = geo; if (g != null && g.w == f.w && g.h == f.h) { val (t, c) = hud.clockText(f, g); if (c >= .9f && Hud.clock(t) >= 0f && hud.elixir(f, g) >= 0) { fits = 0; begin(); return } }
        val q = fit.run(f, deck); if (q == null) { if (fit.note != "не вижу часов") say("Похоже на бой, но ${fit.note}"); return }
        geo = q; fits = if (fit.score >= 5.4f) 0 else 1; refit = now + 1.5f; if (fits == 0) keep(q); log("Экран подогнан: ${fit.note}"); begin()
    }
    private fun begin() { brain = Brain(book, net, ids, foeIds, rival.lv, ++seed); hand.reset(); wait = null; retry = null; free = 0f; nextMove = 0f; gone = 0f; said = 0; weak = 0; told = ""; log("Бой начался") }
    private fun finish() { val b = brain ?: return; brain = null; val my = (3..4).count { b.hp[it] <= 0f }; val his = (0..1).count { b.hp[it] <= 0f }; score[0]++
        log("Бой окончен. Боковых башен сбито: бот $my, соперник $his"); if (my > his) score[1]++ else if (his > my) score[2]++; last?.let { last = Shot(it.view, it.json) } }

    private fun json(b: Brain, r: Reading): String { val q = StringBuilder("{\"time\":${b.time.toInt()},\"el\":${r.elixir},\"foe\":${b.rival.toInt()},\"hand\":["); r.hand.forEachIndexed { i, h -> if (i > 0) q.append(','); q.append(if (h < 0) "\"\"" else "\"${deck[h]}\"") }
        q.append("],\"next\":\"${if (r.next < 0) "" else deck[r.next]}\",\"hp\":["); b.hp.forEachIndexed { i, h -> if (i > 0) q.append(','); q.append((h * 100).toInt()) }; q.append("],\"seen\":["); b.memory.seen.forEachIndexed { i, c -> if (i > 0) q.append(','); q.append("\"${book.cards[c].key}\"") }; q.append("],\"units\":["); var n = 0
        for (t in b.tracks.list) { if (!t.firm || t.unit < 0) continue; if (n++ > 0) q.append(','); q.append("[${t.side},${"%.1f".format(java.util.Locale.US, t.x)},${"%.1f".format(java.util.Locale.US, t.y)},\"${b.title(t.unit)}\"]") }
        return q.append("],\"eyes\":$eyesMs,\"think\":$thinkMs}").toString() }
}
