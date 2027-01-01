package com.mergetacticsai

import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.Host
import com.mergetacticsai.live.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** Бот в обычном бою: чтение экрана, слежение, решения. Сами нейросети здесь не запускаются, их ответы подставные. */
class LiveTest {
    private fun asset(n: String) = listOf("src/main/assets/$n", "app/src/main/assets/$n").map { File(it) }.first { it.exists() }
    private val book = CardBook(asset("duel/cards.txt").readText() + "\n" + asset("live/cards_extra.txt").readText())
    private fun ids(name: String) = Host.DECKS.getValue(name).split(' ').map { book.cardIx.getValue(it) }.toIntArray()
    private fun spot(side: Int, x: Float, y: Float, unit: String, p: Float = .8f) = Spot(side, x, y, p, FloatArray(Names.N) { -6f }.also { it[Names.UNITS.indexOf(unit)] = 3f })
    private fun read(spots: List<Spot>, clock: Float = -1f, el: Int = 5, hp: IntArray = IntArray(6) { -1 }, bars: BooleanArray = BooleanArray(6) { true }) = Reading(spots, clock, el, hp, bars, me.copyOf(4), me[4])
    private val me = ids("Мегарыцарь")
    private fun brain(foe: IntArray? = ids("Хог 2.6")) = Brain(book, asset("duel/net.txt").readText(), me, foe, Host.RIVALS[3].lv, 3)

    @Test fun `имена сети и симулятора совпадают`() {
        assertEquals(Names.N, Names.UNITS.size)
        for (u in Names.UNITS) Names.sim(u)?.let { assertTrue("$u → $it", it in book.unitIx) }
        assertEquals(setOf("giant_snowball", "phoenix_egg", "bomb"), Names.UNITS.filter { Names.sim(it) == null }.toSet())
    }
    @Test fun `у каждой карты есть картинка`() { val art = asset("live/cards_vec.txt").readLines().map { it.substringBefore(' ') }.toSet(); val no = book.cards.map { it.key }.filter { Names.art(it) !in art }; assertEquals(emptyList<String>(), no); assertTrue("blank" in art)
        val odd = art.mapNotNull { Names.card(it) }.toSet() - book.cardIx.keys; assertEquals(setOf("blank", "clone", "mirror", "goblin_curse"), odd)
        for (l in asset("live/cards_vec.txt").readLines().filter { it.isNotBlank() }) assertEquals(129, l.split(' ').size) }
    @Test fun `каждое войско колод бот может узнать`() { for (n in Host.DECKS.keys) { val b = brain(ids(n)); for (c in ids(n)) for (q in book.cards[c].squads) { val name = book.units[q.unit].name; assertTrue("$n: $name", Names.UNITS.indices.any { b.tracks.allowed[1]!![it] && Names.sim(Names.UNITS[it]).let { s -> s == name || (s == "Musketeer" && name == "ThreeMusk") || (s == "Goblin_Stab" && name == "Goblin") } }) } } }
    @Test fun `часы читаются в обе стороны`() { assertEquals(31f, Hud.clock("2:29"), 0f); assertEquals(180f, Hud.clock("0:00"), 0f); assertEquals(181f, Hud.clock("+1:59"), 0f); assertEquals(-1f, Hud.clock("9:59"), 0f); assertEquals(-1f, Hud.clock("12"), 0f) }
    @Test fun `цифры склеиваются без повторов`() {
        fun col(c: Int, p: Float = .99f) = FloatArray(11) { if (it == c) p else (1 - p) / 10 }
        val (s, c) = Ctc.read(floatArrayOf(*col(4), *col(4), *col(0), *col(1), *col(0), *col(6, .7f), *col(6, .9f), *col(3)), "0123456789"); assertEquals("3052", s); assertEquals(.9f, c, .001f) }
    @Test fun `клетки переводятся в точки экрана`() { val g = Geo.guess(540, 1200); assertEquals(270f, g.sx(9f), .5f); assertTrue(g.sx(0f) > 0f && g.sx(18f) < 540f); assertTrue(g.sy(0f) in 100f..180f && g.sy(32f) in 820f..920f)
        val s = g.slot(0); assertTrue(s[0] in 130f..220f && s[1] in 1000f..1190f); val a = Geo.guess(1080, 1920); assertEquals(1080 * 33.5f / 368, a.sx(0f), 12f); assertEquals(1920 * 79.4f / 652, a.sy(0f), 6f) }
    @Test fun `вырезка берёт нужное место и не выходит за край`() { val f = Frame(40, 40, IntArray(1600) { if (it % 40 < 20) 0xFFFF0000.toInt() else 0xFF0000FF.toInt() }); val b = f.grab(-10f, -10f, 50f, 50f, 6, 6); assertEquals(255, b[0].toInt() and 255); assertEquals(255, b[5 * 3 + 2].toInt() and 255) }
    /** Подставная сеть карт: каждая «картинка» — цвет, и вектор карты равен этому цвету. */
    private class Paint(val order: List<String>) : Nets {
        override fun units(view: ByteArray) = throw IllegalStateException(); override fun digits(kind: Digits, n: Int, img: ByteArray) = throw IllegalStateException()
        override fun cards(n: Int, img: ByteArray) = Array(n) { i -> val c = img[(i * 72 + 36) * 56 * 3 + 28 * 3].toInt() and 255; FloatArray(order.size) { if (it == c) .95f else .1f } } }
    private fun hand(vararg looks: List<String>): Hand { val l = asset("live/cards_vec.txt").readLines().filter { it.isNotBlank() }.map { it.substringBefore(' ') }; val hud = Hud(Paint(l), l, Array(l.size) { i -> FloatArray(l.size) { if (it == i) 1f else 0f } }); val h = Hand(hud); val g = Geo.guess(540, 1200)
        for (look in looks) { val px = IntArray(540 * 1200); for (i in 0..4) { val b = if (i == 4) g.next() else g.card(i); val c = l.indexOf(look[i]); for (y in b[1].toInt() - 2..minOf(1199, b[3].toInt() + 2)) for (x in b[0].toInt() - 2..b[2].toInt() + 2) px[y * 540 + x] = c shl 16 }; repeat(4) { h.look(Frame(540, 1200, px), g) } }; return h }
    @Test fun `колода читается с экрана сама`() {
        val h = hand("goblin_drill spear_goblins arrows magic_archer goblin_hut".split(' ')); assertEquals("goblin_drill", h.name(0)); assertEquals("goblin_hut", h.nextName); assertEquals(5, h.deck.size)
        val g = hand("goblin_drill spear_goblins arrows magic_archer goblin_hut".split(' '), "blank spear_goblins arrows magic_archer bomber".split(' '), "goblin_hut spear_goblins skeletons knight bomber".split(' ')); assertEquals("goblin_hut", g.name(0))
        assertEquals("goblin_drill spear_goblins arrows magic_archer goblin_hut bomber skeletons knight".split(' ').toSet(), g.deck.toSet()) }
    @Test fun `пустое место и эволюция`() { val h = hand("skeletons_ev1 the_log minipekka x_bow void".split(' '), "blank the_log minipekka x_bow void".split(' ')); assertNull(h.name(0)); assertEquals(listOf("log", "mini_pekka", "xbow"), (1..3).map { h.name(it) }); assertEquals("void", h.nextName); assertTrue("skeletons" in h.deck) }
    @Test fun `закрытым местом бот не ходит`() { val b = brain(); val r0 = read(listOf(spot(1, 3.5f, 18f, "hog_rider")), 30f, 10); for (i in 0..14) { val r = Reading(r0.spots, 30f + (i * .3f).toInt(), 10, r0.towers, r0.bars, intArrayOf(Reading.NONE, Reading.ODD, me[2], me[3]), me[4]); b.see(r, i * .3f); b.decide(r)?.let { assertTrue(it.slot >= 2); assertTrue(it.card.id == me[it.slot]) } } }
    @Test fun `пустота бьёт одну цель сильнее, чем толпу`() { fun hit(n: Int): Float { val d = com.mergetacticsai.duel.Duel(book); d.start(me, me, 1); for (i in 0 until n) d.seen(book.unitIx.getValue("Giant"), 1, 8.6f + i * .4f, 11f, 1f, 0f).let { d.stun[it] = 9f }; val h = d.hp[6]; d.cast(0, book.cards[book.cardIx.getValue("void")], 9f, 11f); repeat(40) { d.step() }; return h - d.hp[6] }
        assertEquals(696f * 3, hit(1), 5f); assertEquals(696f * .481f * 3, hit(3), 5f) }
    @Test fun `бур профи ставят вплотную к башне`() { val d = com.mergetacticsai.duel.Duel(book); d.start(me, me, 1); val c = book.cards[book.cardIx.getValue("goblin_drill")]; for ((x, y) in listOf(6f to 7f, 1f to 7f, 3f to 9f, 12f to 7f, 17f to 7f)) assertTrue("$x $y", d.canPlace(0, c, x, y)) }
    @Test fun `одно войско — один след, пропуск кадра не страшен`() { val t = Tracker { false }; for (i in 0..12) t.update(if (i % 4 == 3) emptyList() else listOf(spot(1, 5f, 8f + i * .3f, "knight")), i * .3f)
        assertEquals(1, t.list.size); assertEquals("knight", Names.UNITS[t.list[0].unit]); assertEquals(11.6f, t.list[0].y, .6f); for (i in 13..18) t.update(emptyList(), i * .3f); assertTrue(t.list.isEmpty()) }
    @Test fun `одиночная ошибка имени не переименовывает войско`() { val t = Tracker { false }; for (i in 0..8) t.update(listOf(spot(1, 5f, 9f, if (i == 5) "giant" else "knight")), i * .3f); assertEquals("knight", Names.UNITS[t.list[0].unit]) }
    @Test fun `карта соперника списывает эликсир один раз`() { val b = brain(); for (i in 0..20) b.see(read(if (i < 5) emptyList() else listOf(spot(1, 4f, 12f, "hog_rider")), 10f + (i * .3f).toInt()), i * .3f)
        assertEquals(1, b.memory.order.size); assertEquals("hog", book.cards[b.memory.order[0]].key); // 6 капель в начале, +1 за 2,8 с, −4 за Хога на 11-й секунде: к 16-й остаётся 7,7.
        assertEquals(7.7f, b.rival, .3f) }
    @Test fun `войска попадают в просчёт и исчезают из него`() { val b = brain(); fun go(a: Int, z: Int, l: List<Spot>) { for (i in a..z) { b.see(read(l, 20f + (i * .3f).toInt()), i * .3f); b.world(me.copyOf(4), me[4]) } }
        go(0, 6, listOf(spot(1, 14f, 20f, "musketeer"))); val d = b.world(me.copyOf(4), me[4]); assertEquals(1, (6 until d.n).count { d.side[it] == 1 }); val i = (6 until d.n).first { d.side[it] == 1 }; assertTrue(abs(d.x[i] - 14f) + abs(d.y[i] - 20f) < 2f)
        go(7, 18, emptyList()); assertEquals(0, b.world(me.copyOf(4), me[4]).let { e -> (6 until e.n).count { e.side[it] == 1 } }) }
    @Test fun `башня падает только когда пропала полоса`() { val b = brain(); val hp = intArrayOf(3052, 3052, -1, 3052, 3052, -1); for (i in 0..5) b.see(read(emptyList(), 5f + i, hp = hp), i.toFloat()); val no = intArrayOf(3052, 3052, -1, -1, 3052, -1)
        for (i in 6..9) b.see(read(emptyList(), 5f + i, hp = no), i.toFloat()); assertEquals(1f, b.hp[3], 0f); for (i in 10..14) b.see(read(emptyList(), 5f + i, hp = no, bars = booleanArrayOf(true, true, true, false, true, true)), i.toFloat()); assertEquals(0f, b.hp[3], 0f) }
    @Test fun `бот защищается от всадника и ставит карту на своей половине`() { val b = brain(); var o: Order? = null; for (i in 0..12) { val r = read(listOf(spot(1, 3.5f, 13f + i * .25f, "hog_rider")), 30f + (i * .3f).toInt(), 9, intArrayOf(3052, 3052, -1, 3052, 3052, -1)); b.see(r, i * .3f); if (o == null) o = b.decide(r) }
        assertNotNull("бот должен ответить", o); assertTrue(o!!.y > 15f || o!!.card.anywhere); assertTrue(o!!.card.cost <= 9) }
    @Test fun `не хватает эликсира — не ходит`() { val b = brain(); for (i in 0..8) { val r = read(listOf(spot(1, 3.5f, 14f, "hog_rider")), 30f + (i * .3f).toInt(), 0); b.see(r, i * .3f); assertNull(b.decide(r)) } }
    // 30 декабря игрок дважды переключил уровень на GolemSmash, не останавливая бота, и оба боя доиграл прежний «Мастер · Хог».
    @Test fun `сменили уровень на ходу — бот запускается заново с новым`() { var on = false; val runs = ArrayList<String>()
        val ph = object : Phone { override val capture get() = true; override val access get() = true; override val running get() = on; override val state get() = "off"; override fun askCapture() {}; override fun askAccess() {}; override fun openGame() {}; override fun share() {}; override fun start(own: List<String>?, foe: List<String>?, level: String) { on = true; runs += level + " " + (own?.size ?: 0) }; override fun stop() { on = false }; override fun forgetScreen() {}; override fun log() = listOf<String>(); override fun sight(): Pair<String, String>? = null; override fun score() = IntArray(3); override fun load(k: String) = ""; override fun save(k: String, v: String) {} }
        val h = LiveHost(asset("duel/cards.txt").readText() + "\n" + asset("live/cards_extra.txt").readText(), ph); h.receive("level|" + LiveHost.HOG); assertTrue("не запущен — и не надо", runs.isEmpty())
        h.receive("start"); h.receive("level|" + LiveHost.HOG); assertEquals(listOf("hog 0"), runs); h.receive("level|" + LiveHost.SMASH); assertEquals(listOf("hog 0", "smash 0"), runs); h.receive("own|" + LiveHost.TIPS[0].cards); assertEquals("smash 8", runs.last())
        h.receive("stop"); h.receive("level|" + LiveHost.HOG); assertEquals(3, runs.size); assertTrue(h.panel); h.receive("panel|0"); assertFalse(h.panel); assertEquals("{\"img\":\"\",\"n\":0}", h.receive("who")); assertTrue("\"pics\":0" in h.receive("trust|1")) }
    @Test fun `экран бота хранит колоды и не запускается без разрешений`() { val mem = HashMap<String, String>(); var started: List<String>? = null; var ok = false; var on = false
        val ph = object : Phone { override val capture get() = ok; override val access get() = true; override val running get() = on; override val state get() = "off"; override fun askCapture() {}; override fun askAccess() {}; override fun openGame() {}; override fun share() {}; override fun start(own: List<String>?, foe: List<String>?, level: String) { on = true; started = foe }; override fun stop() { on = false }; override fun forgetScreen() {}; override fun log() = listOf("a \"b\""); override fun sight(): Pair<String, String>? = null; override fun score() = IntArray(3); override fun load(k: String) = mem[k] ?: ""; override fun save(k: String, v: String) { mem[k] = v } }
        val all = asset("duel/cards.txt").readText() + "\n" + asset("live/cards_extra.txt").readText(); val h = LiveHost(all, ph); val o = org.json.JSONObject(h.receive("init")); assertNotNull(o)
        for (t in LiveHost.TIPS) { val k = t.cards.split(' '); assertEquals(8, k.toSet().size); for (c in k) assertTrue(c, c in book.cardIx) }
        h.receive("start|game"); assertFalse(on); ok = true; h.receive("start"); assertTrue(on); assertNull(started); h.receive("foe|hog hog"); assertNull(h.foe); h.receive("foe|" + Host.DECKS["Голем"]); h.receive("start"); assertEquals("golem", started!![0])
        val g = LiveHost(all, ph); assertEquals(h.foe, g.foe); g.receive("foe|"); assertNull(g.foe)
        g.receive("own|" + Host.DECKS["Мегарыцарь"]); assertNull(g.foe); val q = LiveHost(all, ph); assertEquals(me.map { book.cards[it].key }, q.own); assertTrue(q.receive("init").contains("\"own\":\"mega_knight")); q.receive("own|hog"); assertNull(q.own) }
    // Бой 27 декабря: надпись «Ледяной дух» закрыла число, падение башни бот не заметил, а колода соперника была вписана чужая.
    private fun hp(b: Brain, t: Float, v: Int, bar: Boolean = true, looked: Boolean = true) = b.see(Reading(emptyList(), 20f + t, 5, IntArray(6) { if (it == 1) v else 4032 }, BooleanArray(6) { it != 1 || bar }, me.copyOf(4), me[4], BooleanArray(6) { it != 1 || looked }), t)
    @Test fun `закрытое надписью число не роняет башню`() { val b = brain(); for (i in 0..5) hp(b, i * .3f, 4032); for (i in 6..10) hp(b, i * .3f, 35); assertTrue("${b.hp[1]}", b.hp[1] > .95f); for (i in 11..13) hp(b, i * .3f, 3588); assertEquals(3588f / 4032, b.hp[1], .01f) }
    @Test fun `настоящий сильный удар башня запоминает`() { val b = brain(); for (i in 0..5) hp(b, i * .3f, 4032); for (i in 6..8) hp(b, i * .3f, 2105); assertEquals(2105f / 4032, b.hp[1], .01f); for (i in 9..22) hp(b, i * .3f, 48); assertEquals(48f / 4032, b.hp[1], .01f) }
    @Test fun `ошибочное число исправляется вверх`() { val b = brain(); for (i in 0..5) hp(b, i * .3f, 4032); for (i in 6..20) hp(b, i * .3f, 358); assertTrue(b.hp[1] < .1f); for (i in 21..23) hp(b, i * .3f, 3588); assertEquals(3588f / 4032, b.hp[1], .01f) }
    @Test fun `падение башни видно, даже если на неё смотрят через два кадра`() { val b = brain(); for (i in 0..5) hp(b, i * .3f, 4032); for (i in 6..24) hp(b, i * .3f, -1, bar = i % 3 != 0, looked = i % 3 == 0); assertEquals(0f, b.hp[1], 0f); assertTrue(b.log.any { "упала башня бота" in it }) }
    private fun raid(b: Brain, a: String, z: String) { for (i in 0..12) b.see(read(listOf(spot(1, 3.5f, 6f + i * .2f, a), spot(1, 14.5f, 7f + i * .2f, z)), 20f + (i * .3f).toInt()), i * .3f) }
    @Test fun `неверная колода соперника отбрасывается`() { val b = brain(); raid(b, "sparky", "prince"); assertTrue(b.log.any { "другая колода" in it }); val n = b.tracks.list.filter { it.side == 1 }.map { Names.UNITS[it.unit] }.toSet(); assertEquals(setOf("sparky", "prince"), n); assertEquals(setOf("sparky", "prince"), b.memory.seen.map { book.cards[it].key }.toSet()) }
    @Test fun `верная колода остаётся`() { val b = brain(); raid(b, "hog_rider", "musketeer"); assertFalse(b.log.any { "другая колода" in it }) }

    // GolemSmash: описание поля и разбор ответа. Саму модель здесь заменяет подставная.
    private val names = asset("live/smash_names.txt").readText()
    private class Say(val f: (IntArray, ByteArray) -> FloatArray) : com.mergetacticsai.duel.SmashNet { override fun run(obs: IntArray, open: ByteArray) = f(obs, open) }
    private fun field() = com.mergetacticsai.duel.Duel(book).also { it.start(me, me, 1); it.elixir[0] = 10f; it.elixir[1] = 10f; it.time = 30f }
    @Test fun `модель знает все карты и войска`() { val m = com.mergetacticsai.duel.Smash(book, Say { _, _ -> FloatArray(2311) }, names); assertEquals(emptyList<String>(), book.cards.filter { !m.knows(it.id) }.map { it.key }); for (u in book.units) assertTrue(u.name, Regex("(?m)^U ${u.name} \\d+$").containsMatchIn(names)) }
    @Test fun `обе стороны видят поле одинаково`() { val d = field(); val u = book.unitIx.getValue("Knight"); d.seen(u, 0, 4f, 20f, 1f, 0f); val a = com.mergetacticsai.duel.Smash(book, Say { _, _ -> FloatArray(2311) }, names); a.view(d, 0, 10f, 5f, emptyList()); val x = a.obs.copyOf(); val k = a.open.copyOf()
        val e = field(); e.seen(u, 1, 14f, 12f, 1f, 0f); val b = com.mergetacticsai.duel.Smash(book, Say { _, _ -> FloatArray(2311) }, names); b.view(e, 1, 10f, 5f, emptyList())
        val at = 224 + 6 * 34; assertEquals(listOf(4000, 12000), listOf(x[at + 4], x[at + 5])); assertEquals(0, x[at + 2]); assertEquals(listOf(4000, 12000), listOf(b.obs[at + 4], b.obs[at + 5])); assertEquals(0, b.obs[at + 2]); assertArrayEquals(k, b.open); assertEquals(7, x[48]) }
    @Test fun `клетка модели попадает на свою половину и карта в пути не ставится дважды`() { val d = field(); val m = com.mergetacticsai.duel.Smash(book, Say { _, o -> FloatArray(2311) { i -> if (i == 0) -30f else if (i < 7) (if (i == 2) 0f else -40f) else -50f }.also { z -> for (c in 0 until 576) if (o[1 + 576 + c] != 0.toByte()) z[7 + 576 + c] = -c.toFloat() } }, names)
        m.view(d, 0, 10f, 5f, emptyList()); val p = m.decide(0)!!; assertEquals(1, p.slot); assertTrue("${p.y}", p.y > 17f); assertTrue(d.canPlace(0, book.cards[d.deck[0][1]], p.x, p.y))
        m.view(d, 0, 10f, 5f, emptyList(), listOf(com.mergetacticsai.duel.Smash.Wait(1, d.deck[0][1], 4f, 20f, .8f))); assertTrue((0 until 576).none { m.open[1 + 576 + it] != 0.toByte() }); assertEquals(1, m.obs[16]) }
    @Test fun `без эликсира модель только ждёт`() { val m = com.mergetacticsai.duel.Smash(book, Say { _, _ -> throw IllegalStateException() }, names); m.view(field(), 0, 0f, 5f, emptyList()); assertNull(m.decide(0)) }

    // Бой 27 декабря, второй: Голема и геройскую Бочку с варваром бот не узнал ни разу и играл двумя картами, а «2787» над башней читал как «27».
    private val golem = "baby_dragon lumberjack skeletons night_witch lightning mega_minion golem barb_barrel".split(' ')
    private fun palm(own: List<String>?): Pair<Hand, Hud> { val l = asset("live/cards_vec.txt").readLines().filter { it.isNotBlank() }.map { it.substringBefore(' ') }; val hud = Hud(Paint(l), l, Array(l.size) { FloatArray(l.size) }); return Hand(hud).also { it.reset(own) } to hud }
    private fun sim(hud: Hud, card: String, v: Float, other: Float = .45f) = FloatArray(hud.cards.size) { if (hud.cards[it] == card) v else if (it % 9 == 0 && hud.cards[it] != Names.BLANK) other else .2f }
    @Test fun `блёклую карту бот узнаёт, если она держится`() { val (h, hud) = palm(null); repeat(3) { h.put(3, sim(hud, "golem", .63f)) }; assertNull(h.name(3)); h.put(3, sim(hud, "golem", .63f)); assertEquals("golem", h.name(3)) }
    @Test fun `непохожую картинку бот не выдумывает`() { val (h, hud) = palm(null); repeat(20) { h.put(2, sim(hud, "furnace", .55f, .47f)) }; assertNull(h.name(2)) }
    @Test fun `карта в новом оформлении находится по вписанной колоде`() { val (h, hud) = palm(golem); for (c in golem.take(7)) repeat(3) { h.put(0, sim(hud, c, .9f)) }; repeat(6) { h.put(2, sim(hud, "furnace", .55f, .4f)) }; assertEquals("barb_barrel", h.name(2)); assertFalse(h.wrong) }
    @Test fun `неверная колода бота отбрасывается`() { val (h, hud) = palm(golem); repeat(3) { h.put(0, sim(hud, "hog", .95f)) }; assertFalse(h.wrong); repeat(3) { h.put(1, sim(hud, "musketeer", .95f)) }; assertTrue(h.wrong); repeat(2) { h.put(0, sim(hud, "hog", .95f)) }; assertEquals("hog", h.name(0)) }
    @Test fun `геройские карты — те же карты`() { assertEquals("barb_barrel", Names.card("barbarian_barrel_hero")); assertEquals("mini_pekka", Names.card("minipekka_hero")); assertEquals("knight", Names.card("knight_hero")) }
    private fun bar(b: Brain, t: Float, v: Int, part: Float) = b.see(Reading(emptyList(), 20f + t, 5, IntArray(6) { if (it == 3) v else 3052 }, BooleanArray(6) { true }, me.copyOf(4), me[4], null, FloatArray(6) { if (it == 3) part else if (it % 3 == 2) -1f else 1f }), t)
    @Test fun `число, которое спорит с полосой, не роняет башню`() { val b = brain(); for (i in 0..5) bar(b, i * .3f, 3052, 1f); for (i in 6..40) bar(b, i * .3f, 27, .91f); assertEquals(.91f, b.hp[3], .02f); for (i in 41..43) bar(b, i * .3f, 2522, .82f); assertEquals(2522f / 3052, b.hp[3], .01f) }
    @Test fun `без числа здоровье читается по полосе`() { val b = brain(); for (i in 0..5) bar(b, i * .3f, 3052, 1f); for (i in 6..9) bar(b, i * .3f, -1, .4f); assertEquals(.4f, b.hp[3], .02f) }
    @Test fun `полоса здоровья меряется по цвету`() { val g = Geo.guess(540, 1200); val px = IntArray(540 * 1200) { 0xFF556677.toInt() }; for (y in 208..219) for (x in 88 until 154) px[y * 540 + x] = if (x < 88 + 60) 0xFFE84C78.toInt() else 0xFF5A2A46.toInt()
        val l = asset("live/cards_vec.txt").readLines().filter { it.isNotBlank() }.map { it.substringBefore(' ') }; val f = Hud(Paint(l), l, Array(l.size) { FloatArray(l.size) }).bars(Frame(540, 1200, px), g).first; assertEquals(60f / 66, f[3], .03f); assertEquals(-1f, f[4], 0f); assertEquals(-1f, f[2], 0f) }
    @Test fun `запуск зрения меняется только ради заметной прибавки`() { assertEquals(listOf("4", "2", "6", "8", "4x"), Speed.variants(8)); assertEquals(listOf("4", "2", "4x"), Speed.variants(4)); assertEquals("4", Speed.best(listOf("4" to 200f, "6" to 190f))); assertEquals("6", Speed.best(listOf("4" to 200f, "6" to 150f, "8" to 260f))); assertNull(Speed.best(emptyList()))
        assertEquals(20f, Speed.typical(floatArrayOf(90f, 20f, 19f, 60f, 20f)), 0f); assertEquals("занятый телефон не мешает", 13f, Speed.fastest(floatArrayOf(5f, 191f, 180f, 13f, 205f)), 0f); assertTrue(Speed.same(floatArrayOf(.1f), floatArrayOf(.11f))); assertFalse(Speed.same(floatArrayOf(.1f), floatArrayOf(.5f))) }
}
