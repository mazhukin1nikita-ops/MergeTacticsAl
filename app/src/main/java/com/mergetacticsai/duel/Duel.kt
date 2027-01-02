package com.mergetacticsai.duel

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Симулятор боя 1 на 1. Поле 18 × 32 клетки, y растёт вниз, сторона 0 — внизу. Шаг — 0,1 с.
 *
 * Числа карт настоящие (см. [CardBook]), а правила движения и выбора цели восстановлены по описаниям игры и упрощены: столкновения — кругами,
 * обход зданий — скольжением, эволюций, героев и чемпионов нет. С настоящей игрой покадрово не сверен.
 *
 * Всё состояние лежит в массивах, поэтому [copyFrom] дешёвый: тренер и соперник проигрывают тысячи продолжений.
 */
class Duel(@JvmField val book: CardBook) {
    companion object {
        const val W = 18f; const val H = 32f; const val DT = 0.1f; const val MAX = 128; const val PMAX = 96; const val ZMAX = 12
        const val RIVER_TOP = 15f; const val RIVER_BOT = 17f; const val BRIDGE_L = 3.5f; const val BRIDGE_R = 14.5f; const val BRIDGE_W = 1.4f
        /** Предел взгляда вбок у охотников за зданиями, см. hunt; выключается только для сравнений. */ @JvmField var SIDES = true
        /** Обычный бой — 3 минуты, добавочное время — 2. */
        /** Насколько в стороне от середины моста войска идут по своей дороге. */ const val LANE = .8f
        /** Скорость под землёй, клеток в секунду. */ const val DIG = 6f
        /** Как далеко вперёд войско смотрит, нет ли помехи, и насколько круто сворачивает. */ const val AHEAD = .256f; const val VEER = .78f
        const val NORMAL = 180f; const val TOTAL = 300f
        const val START_ELIXIR = 6f
        /** Вместо номера карты у снаряда: бомба, оставшаяся после смерти войска. */
        const val BOMB = -2
        /** Палач ждёт, пока вернётся топор: бросок раз в 2,45 с, а не в 0,9 с из таблицы. */
        const val AXE = 2.45f
        /** Войско, которое стоит и бьёт, соседи почти не сдвигают: они обходят его. */
        const val HOLD = 1f
    }
    // Войска, здания и башни.
    @JvmField var n = 0
    @JvmField val def = IntArray(MAX); private val ud = arrayOfNulls<UnitDef>(MAX); private val rd = FloatArray(MAX); private val air = BooleanArray(MAX); private val bl = BooleanArray(MAX)
    @JvmField val ti = IntArray(MAX); @JvmField val side = IntArray(MAX); @JvmField val x = FloatArray(MAX); @JvmField val y = FloatArray(MAX)
    /** Свой [SIDES] у каждого поля: так две настройки можно сравнить на одном бою. */ @JvmField var sides = SIDES
    @JvmField val hp = FloatArray(MAX); @JvmField val shield = FloatArray(MAX); @JvmField val uid = IntArray(MAX); @JvmField val target = IntArray(MAX)
    @JvmField val deploy = FloatArray(MAX); @JvmField val cd = FloatArray(MAX); @JvmField val stun = FloatArray(MAX); @JvmField val slowT = FloatArray(MAX); @JvmField val slowV = FloatArray(MAX)
    @JvmField val rage = FloatArray(MAX); @JvmField val run = FloatArray(MAX); @JvmField val focus = FloatArray(MAX); @JvmField val spawnT = FloatArray(MAX); @JvmField val quiet = FloatArray(MAX)
    @JvmField val dashT = FloatArray(MAX); @JvmField val fuse = FloatArray(MAX); @JvmField val card = IntArray(MAX); @JvmField val busy = BooleanArray(MAX)
    /** Счёт ударов Монаха: каждый третий сильнее. */
    private val hits = IntArray(MAX); private val wave = IntArray(MAX)
    /** Куда войско шло на прошлом шаге и насколько сворачивает, обходя другое: + и − — стороны, 0 — прямо. */
    private val hx = FloatArray(MAX); private val hy = FloatArray(MAX); private val veer = FloatArray(MAX)
    /** Проклятие Матери ведьм: пока оно не прошло, погибший превращается в кабана. */
    private val hexT = FloatArray(MAX)
    /** Башни: 0–1 — левая и правая стороны 0, 2 — король стороны 0; 3–5 — то же у стороны 1. Номера не меняются, упавшая башня остаётся с нулём здоровья. */
    @JvmField val awake = BooleanArray(2)
    /** Сколько войско упирается в здание. Больше полусекунды — обходит с другой стороны. */
    private val jam = FloatArray(MAX)
    // Снаряды.
    @JvmField var pn = 0
    @JvmField val px = FloatArray(PMAX); @JvmField val py = FloatArray(PMAX); @JvmField val pt = IntArray(PMAX); @JvmField val tx = FloatArray(PMAX); @JvmField val ty = FloatArray(PMAX)
    @JvmField val pv = FloatArray(PMAX); @JvmField val pu = IntArray(PMAX); @JvmField val pc = IntArray(PMAX); @JvmField val ps = IntArray(PMAX); @JvmField val pd = FloatArray(PMAX); @JvmField val pw = FloatArray(PMAX)
    /** Кто выстрелил: номер войска или −1. */ private val pb = IntArray(PMAX); private var who = -1
    /** Кого бревно уже задело: отбросило вперёд, но второй раз того же оно не бьёт. */ private val pm = LongArray(PMAX)
    // Зоны заклинаний.
    @JvmField var zn = 0
    @JvmField val zc = IntArray(ZMAX); @JvmField val zs = IntArray(ZMAX); @JvmField val zx = FloatArray(ZMAX); @JvmField val zy = FloatArray(ZMAX); @JvmField val zt = FloatArray(ZMAX); @JvmField val zk = FloatArray(ZMAX); @JvmField val zh = IntArray(ZMAX)
    // Игроки: колода — первые четыре карты в руке, остальные в очереди.
    @JvmField val deck = Array(2) { IntArray(8) }
    @JvmField val elixir = FloatArray(2); @JvmField val crowns = IntArray(2)
    /** Места руки стороны 0, которыми сейчас ходить нельзя (по биту на место): карта ещё не приехала или боту незнакома. */
    @JvmField var shut = 0
    /** Сколько эликсира пролилось зря (полная шкала) и сколько всего потрачено. */
    @JvmField val leaked = FloatArray(2); @JvmField val spent = FloatArray(2)
    @JvmField var time = 0f; @JvmField var over = false; @JvmField var winner = -1
    private var nextUid = 1; private var tick = 0; private var rng = 88172645463325252L
    /** События для экрана: вид, x, y, радиус. Пишутся, только если список задан. */
    @JvmField var events: ArrayList<FloatArray>? = null

    fun copyFrom(o: Duel): Duel {
        sides = o.sides
        n = o.n; shut = o.shut; val k = n
        System.arraycopy(o.def, 0, def, 0, k); System.arraycopy(o.ud, 0, ud, 0, k); System.arraycopy(o.rd, 0, rd, 0, k); System.arraycopy(o.air, 0, air, 0, k); System.arraycopy(o.bl, 0, bl, 0, k); System.arraycopy(o.ti, 0, ti, 0, k); System.arraycopy(o.jam, 0, jam, 0, k); System.arraycopy(o.side, 0, side, 0, k); System.arraycopy(o.x, 0, x, 0, k); System.arraycopy(o.y, 0, y, 0, k)
        System.arraycopy(o.hp, 0, hp, 0, k); System.arraycopy(o.shield, 0, shield, 0, k); System.arraycopy(o.uid, 0, uid, 0, k); System.arraycopy(o.target, 0, target, 0, k)
        System.arraycopy(o.deploy, 0, deploy, 0, k); System.arraycopy(o.cd, 0, cd, 0, k); System.arraycopy(o.stun, 0, stun, 0, k); System.arraycopy(o.slowT, 0, slowT, 0, k); System.arraycopy(o.slowV, 0, slowV, 0, k)
        System.arraycopy(o.rage, 0, rage, 0, k); System.arraycopy(o.run, 0, run, 0, k); System.arraycopy(o.focus, 0, focus, 0, k); System.arraycopy(o.spawnT, 0, spawnT, 0, k); System.arraycopy(o.quiet, 0, quiet, 0, k)
        System.arraycopy(o.dashT, 0, dashT, 0, k); System.arraycopy(o.wave, 0, wave, 0, k); System.arraycopy(o.hx, 0, hx, 0, k); System.arraycopy(o.hy, 0, hy, 0, k); System.arraycopy(o.veer, 0, veer, 0, k); System.arraycopy(o.hexT, 0, hexT, 0, k); System.arraycopy(o.fuse, 0, fuse, 0, k); System.arraycopy(o.card, 0, card, 0, k); System.arraycopy(o.busy, 0, busy, 0, k); System.arraycopy(o.hits, 0, hits, 0, k)
        awake[0] = o.awake[0]; awake[1] = o.awake[1]
        pn = o.pn; val q = pn
        System.arraycopy(o.px, 0, px, 0, q); System.arraycopy(o.py, 0, py, 0, q); System.arraycopy(o.pt, 0, pt, 0, q); System.arraycopy(o.tx, 0, tx, 0, q); System.arraycopy(o.ty, 0, ty, 0, q)
        System.arraycopy(o.pv, 0, pv, 0, q); System.arraycopy(o.pu, 0, pu, 0, q); System.arraycopy(o.pc, 0, pc, 0, q); System.arraycopy(o.ps, 0, ps, 0, q); System.arraycopy(o.pd, 0, pd, 0, q); System.arraycopy(o.pw, 0, pw, 0, q); System.arraycopy(o.pb, 0, pb, 0, q); System.arraycopy(o.pm, 0, pm, 0, q)
        zn = o.zn; for (i in 0 until zn) { zc[i] = o.zc[i]; zs[i] = o.zs[i]; zx[i] = o.zx[i]; zy[i] = o.zy[i]; zt[i] = o.zt[i]; zk[i] = o.zk[i]; zh[i] = o.zh[i] }
        for (s in 0..1) { System.arraycopy(o.deck[s], 0, deck[s], 0, 8); elixir[s] = o.elixir[s]; crowns[s] = o.crowns[s]; leaked[s] = o.leaked[s]; spent[s] = o.spent[s] }
        time = o.time; over = o.over; winner = o.winner; nextUid = o.nextUid; tick = o.tick; rng = o.rng
        return this
    }

    fun start(a: IntArray, b: IntArray, seed: Long) {
        n = 0; pn = 0; zn = 0; time = 0f; over = false; winner = -1; nextUid = 1; tick = 0; rng = seed * 2862933555777941757L + 3037000493L; if (rng == 0L) rng = 1L
        for (s in 0..1) {
            elixir[s] = START_ELIXIR; crowns[s] = 0; leaked[s] = 0f; spent[s] = 0f; awake[s] = false
            val yy = if (s == 0) 25.5f else 6.5f
            put(book.princess, s, BRIDGE_L, yy, 0f); put(book.princess, s, BRIDGE_R, yy, 0f); put(book.king, s, 9f, if (s == 0) 29f else 3f, 0f)
        }
        a.copyInto(deck[0]); b.copyInto(deck[1])
    }
    fun shuffle(s: Int) { val d = deck[s]; for (i in 7 downTo 1) { val j = rnd(i + 1); val t = d[i]; d[i] = d[j]; d[j] = t } }

    fun reseed(s: Long) { rng = s * 2862933555777941757L + 3037000493L; if (rng == 0L) rng = 1L }
    private fun next(): Long { rng = rng xor (rng shl 13); rng = rng xor (rng ushr 7); rng = rng xor (rng shl 17); return rng }
    private fun rnd(k: Int) = ((next() ushr 33) % k).toInt()

    fun alive(i: Int) = hp[i] > 0f
    fun isTower(i: Int) = i < 6
    fun u(i: Int): UnitDef = ud[i]!!
    fun princess(s: Int, right: Boolean) = s * 3 + (if (right) 1 else 0)
    fun kingOf(s: Int) = s * 3 + 2
    /** Секунд на одну каплю сейчас. */
    fun rate(t: Float = time) = if (t < 120f) 2.8f else if (t < 240f) 1.4f else 0.933f

    private fun put(d: Int, s: Int, xx: Float, yy: Float, dep: Float): Int {
        if (n >= MAX) return -1
        val u = book.units[d]; val i = n++
        def[i] = d; ud[i] = u; rd[i] = u.rad; air[i] = u.fly; bl[i] = u.building; ti[i] = -1; jam[i] = 0f; side[i] = s; x[i] = xx.coerceIn(u.rad, W - u.rad); y[i] = yy.coerceIn(u.rad, H - u.rad); hp[i] = u.hp; shield[i] = u.shield; uid[i] = nextUid++; target[i] = -1
        deploy[i] = dep; cd[i] = u.hit - u.load; stun[i] = 0f; slowT[i] = 0f; slowV[i] = 0f; rage[i] = 0f; run[i] = 0f; focus[i] = 0f; spawnT[i] = u.spawnFirst; quiet[i] = 0f
        dashT[i] = 0f; fuse[i] = if (u.mana > 0f) u.mana else u.hatch; card[i] = -1; busy[i] = false; hits[i] = 0; wave[i] = 0; hx[i] = 0f; hy[i] = 0f; veer[i] = 0f; hexT[i] = 0f
        return i
    }

    /** Здоровье башни, увиденное со стороны. Упавшую помечаем сразу: иначе первый же шаг засчитал бы её падение ещё раз и в добавочное время закончил бой. */
    fun tower(k: Int, h: Float) { hp[k] = h; if (h <= 0f) target[k] = -9 }

    /** Ставит войско, замеченное на экране: [q] — доля здоровья, [dep] — сколько ещё появляется. */
    fun seen(unit: Int, s: Int, xx: Float, yy: Float, q: Float, dep: Float): Int { val i = put(unit, s, xx, yy, dep); if (i >= 0) hp[i] *= q; return i }

    /** Здание стоит уже [age] секунд: когда выйдет следующее войско. Для войск без срока жизни берём середину промежутка. */
    fun phase(i: Int, age: Float) {
        val a = u(i); if (a.spawn < 0 || a.hatch > 0f) return; val n = if (a.spawnGap > 0f) a.spawnN else 1; val cycle = a.spawnEvery + a.spawnGap * (n - 1)
        if (a.life <= 0f || cycle <= 0f) { spawnT[i] = a.spawnEvery * .5f; return }
        if (age < a.spawnFirst) { spawnT[i] = a.spawnFirst - age; return }
        val t = (age - a.spawnFirst) % cycle; val k = if (a.spawnGap > 0f) (t / a.spawnGap).toInt() + 1 else n
        if (k < n) { wave[i] = k; spawnT[i] = k * a.spawnGap - t } else { wave[i] = 0; spawnT[i] = cycle - t }
    }

    /** Где стоит вода и мосты: наземным войскам через реку можно только по мосту. */
    private fun overRiver(yy: Float) = yy > RIVER_TOP && yy < RIVER_BOT
    private fun onBridge(xx: Float) = abs(xx - BRIDGE_L) <= BRIDGE_W || abs(xx - BRIDGE_R) <= BRIDGE_W

    // ───────── Розыгрыш карт ─────────

    fun affordable(s: Int, slot: Int) = (s != 0 || shut == 0 || shut shr slot and 1 == 0) && elixir[s] + 1e-3f >= book.cards[deck[s][slot]].cost

    /** Можно ли поставить карту [c] стороне [s] в точку. */
    fun canPlace(s: Int, c: CardDef, xx: Float, yy: Float): Boolean {
        if (xx < 0f || xx > W || yy < 0f || yy > H) return false
        if (c.spell && c.anywhere) return true
        val fy = if (s == 0) yy else H - yy
        if (!c.anywhere) {
            // Своя половина; упала башня соперника — открывается кусок за рекой на её стороне.
            val open = !alive(princess(1 - s, xx > W / 2)) && fy >= 11f
            if (fy < RIVER_BOT && !open) return false
        }
        if (c.spell) return true
        if (overRiver(yy) && !c.squads.all { book.units[it.unit].fly }) return false
        val rad = if (c.kind == CardDef.Kind.BUILDING) 1f else .3f
        for (i in 0 until n) if (alive(i) && u(i).building && dist(xx, yy, x[i], y[i]) < u(i).rad + rad) return false
        return true
    }

    /** Разыгрывает карту из слота руки. false — нельзя. */
    fun play(s: Int, slot: Int, xx: Float, yy: Float): Boolean {
        val c = book.cards[deck[s][slot]]
        if (over || !affordable(s, slot) || !canPlace(s, c, xx, yy)) return false
        elixir[s] -= c.cost; spent[s] += c.cost.toFloat()
        val d = deck[s]; val used = d[slot]; d[slot] = d[4]; for (i in 4 until 7) d[i] = d[i + 1]; d[7] = used
        cast(s, c, xx, yy); return true
    }

    /** Карта срабатывает без руки и эликсира: так ставит войска тренировка на защиту. */
    fun cast(s: Int, c: CardDef, xx: Float, yy: Float) {
        val f = if (s == 0) -1f else 1f
        // Шахтёр и бур идут под землёй от королевской башни.
        val dig = if (c.anywhere && !c.spell) dist(9f, if (s == 0) 29f else 3f, xx, yy) / DIG else 0f; var o = 0
        for (q in c.squads) for (k in 0 until q.n) {
            var ox = 0f; var oy = 0f; val at = c.form; val no = o++
            if (at != null && no < at.size) { ox = -f * at[no][0]; oy = -f * at[no][1] }
            else if (q.n > 1) {
                if (q.r < 0f) { ox = (k - (q.n - 1) / 2f) * (-2f * q.r / q.n); if (c.squads.size > 1) oy = -f * 1.5f }
                else { val a = 6.2831855f * k / q.n + .5f; val rr = if (q.n > 6) q.r * (if (k % 2 == 0) 1f else .5f) else q.r; ox = rr * Math.cos(a.toDouble()).toFloat(); oy = rr * Math.sin(a.toDouble()).toFloat() }
            }
            val bx = if (c.key == "royal_recruits") xx.coerceIn(6.5f, 11.5f) else xx
            val i = put(q.unit, s, bx + ox, yy + oy, book.units[q.unit].deploy + no * c.lag + dig); if (i >= 0) { card[i] = c.id }
        }
        if (c.enterDmg > 0f) shot(s, -1, c.id, xx, yy, xx, yy, 0f, -1, c.enterDmg, if (dig > 0f) dig else 1f)
        if (!c.spell) return
        when (c.type) {
            "hit", "barrel" -> for (w in 0 until c.waves) {
                val k = kingOf(s); val sy = if (c.proj > 0f) y[k] else yy; val sx = if (c.proj > 0f) x[k] else xx
                shot(s, -1, c.id, sx, sy, xx, yy, c.proj, -1, c.dmg, c.waveAt + (if (c.proj > 0f) w * .2f else .1f + w * c.waveGap))
            }
            "deliv" -> shot(s, -1, c.id, xx, yy, xx, yy, 0f, -1, c.dmg, 2.05f)
            "log" -> shot(s, -1, c.id, xx, yy, xx, yy + f * c.len, c.proj, -1, c.dmg, c.waveAt)
            else -> if (zn < ZMAX) { val z = zn++; zc[z] = c.id; zs[z] = s; zx[z] = xx; zy[z] = yy; zt[z] = 0f; zk[z] = 0f; zh[z] = 0 }
        }
    }

    // ───────── Снаряды и урон ─────────

    /** [unit] — войско-стрелок (или −1), [c] — карта-заклинание (или −1), [t] — цель (или −1: летим в точку), [delay] — пауза до вылета. */
    private fun shot(s: Int, unit: Int, c: Int, sx: Float, sy: Float, ex: Float, ey: Float, v: Float, t: Int, d: Float, delay: Float) {
        if (pn >= PMAX) return
        val i = pn++; px[i] = sx; py[i] = sy; tx[i] = ex; ty[i] = ey; pv[i] = v; pt[i] = if (t >= 0) uid[t] else -1; pu[i] = unit; pc[i] = c; ps[i] = s; pd[i] = d; pw[i] = delay; pb[i] = who; pm[i] = 0L
    }

    /** Даёт войску номер извне, чтобы узнавать его от кадра к кадру. */
    fun rename(i: Int, id: Int) { uid[i] = id; if (nextUid <= id) nextUid = id + 1 }

    /** Стрела войска [unit], уже летящая в [j]. */
    fun arrow(unit: Int, s: Int, xx: Float, yy: Float, j: Int) { val a = book.units[unit]; who = -1; if (a.proj > 0f && a.dmg > 0f) shot(s, unit, -1, xx, yy, x[j], y[j], a.proj, j, a.dmg, 0f) }

    /** Цель войска [i]: номер помним, а сдвинулся — ищем заново. */
    private fun aim(i: Int): Int { val id = target[i]; if (id < 0) return -1; val k = ti[i]; if (k in 0 until n && uid[k] == id) return if (hp[k] > 0f) k else -1; val z = byUid(id); ti[i] = z; return z }
    private fun byUid(id: Int): Int { for (i in 0 until n) if (uid[i] == id) return if (alive(i)) i else -1; return -1 }

    fun hurt(j: Int, d: Float, by: Int = -1) {
        if (d <= 0f || !alive(j)) return
        if (shield[j] > 0f) { shield[j] = max(0f, shield[j] - d); if (j == 2 || j == 5) awake[side[j]] = true; return }
        hp[j] -= d; quietReset(j)
        if (isTower(j) && j % 3 == 2) awake[side[j]] = true
        // Электрогигант бьёт в ответ всякого, кто задел его вблизи, даже стрелка и башню.
        if (by >= 0 && u(j).reflect > 0f && alive(by) && dist(x[by], y[by], x[j], y[j]) <= 2f + u(by).rad + u(j).rad) { val k = if (isTower(by)) u(j).reflectT else u(j).reflect; if (shield[by] > 0f) shield[by] = max(0f, shield[by] - k) else hp[by] -= k; if (hp[by] <= 0f) hp[by] = 0f; if (isTower(by) && by % 3 == 2) awake[side[by]] = true; zap(by, .5f) }
        if (hp[j] <= 0f) hp[j] = 0f else if (u(j).half >= 0 && hp[j] <= u(j).hp * .5f) turn(j, u(j).half)
    }
    /** Войско превращается в другое и сохраняет здоровье: раненый гоблин-подрывник бежит к зданиям с бомбой. */
    private fun turn(j: Int, d: Int) { val u = book.units[d]; def[j] = d; ud[j] = u; rd[j] = u.rad; air[j] = u.fly; bl[j] = u.building; target[j] = -1; ti[j] = -1; busy[j] = false; cd[j] = u.hit - u.load }
    private fun quietReset(j: Int) { if (u(j).invis <= 0f) quiet[j] = 0f }
    private fun zap(j: Int, t: Float) { if (t <= 0f) return; if (stun[j] < t) stun[j] = t; if (isTower(j)) return; cd[j] = max(cd[j], if (u(j).hit > 3f) u(j).hit else u(j).hit - u(j).load); focus[j] = 0f; run[j] = 0f }
    private fun chill(j: Int, t: Float, v: Float) { if (t <= 0f) return; if (slowT[j] <= 0f || v >= slowV[j]) { slowV[j] = v; slowT[j] = max(slowT[j], t) } }
    private fun shove(j: Int, fx: Float, fy: Float, d: Float) {
        if (d <= 0f || u(j).noPush || u(j).building || isTower(j)) return
        var dx = x[j] - fx; var dy = y[j] - fy; val l = sqrt(dx * dx + dy * dy); if (l < .01f) { dx = 0f; dy = if (side[j] == 0) 1f else -1f } else { dx /= l; dy /= l }
        move(j, dx * d, dy * d); run[j] = 0f; cd[j] = max(cd[j], u(j).hit - u(j).load)
    }
    private fun dist(ax: Float, ay: Float, bx: Float, by: Float): Float { val dx = ax - bx; val dy = ay - by; return sqrt(dx * dx + dy * dy) }

    /** Урон по площади. [tower] — доля урона по башням. */
    private fun blast(s: Int, cx: Float, cy: Float, r: Float, d: Float, tower: Float, ground: Boolean, push: Float, st: Float, sl: Float, by: Int = -1) {
        events?.add(floatArrayOf(1f, cx, cy, r))
        val m = n
        for (j in 0 until m) if (side[j] != s && alive(j) && dist(cx, cy, x[j], y[j]) <= r + u(j).rad && !(ground && u(j).fly) && dashT[j] >= 0f && !under(j)) {
            hurt(j, if (isTower(j)) d * tower else d, by); if (alive(j)) { zap(j, st); chill(j, sl, .3f); shove(j, cx, cy, push) }
        }
    }
    /** Тесла под землёй. */
    /** Под землёй или ещё не вышел: шахтёр в пути, последние из отряда. Бить такого нельзя. */
    private fun under(j: Int) = deploy[j] > ud[j]!!.deploy + .01f || u(j).hides && !busy[j] && deploy[j] <= 0f && stun[j] <= 0f
    private fun unseen(j: Int) = under(j) || (u(j).invis > 0f && quiet[j] >= u(j).invis)

    private fun arrive(i: Int) {
        val c = if (pc[i] >= 0) book.cards[pc[i]] else null
        if (c != null) {
            if (!c.spell) { blast(ps[i], tx[i], ty[i], c.enterR, c.enterDmg, 0f, false, c.enterPush, c.enterStun, c.enterSlow); return }
            when (c.type) {
                // Гоблины встают треугольником, вершиной вперёд. Упали на башню — она их расталкивает: стоят вокруг неё, и дух или малое заклинание достаёт одного.
                "barrel" -> { val f = if (ps[i] == 0) -1f else 1f; val on = (0..5).any { alive(it) && dist(x[it], y[it], tx[i], ty[i]) < .8f }; val rr = if (on) 1.6f else 1f
                    for (k in 0 until c.n) { val a = 6.2831855f * k / c.n; put(c.unit, ps[i], tx[i] + rr * Math.sin(a.toDouble()).toFloat(), ty[i] + f * rr * Math.cos(a.toDouble()).toFloat(), c.deployT) } }
                "deliv" -> { blast(ps[i], tx[i], ty[i], c.r, c.dmg, 1f, false, 0f, 0f, 0f); put(c.unit, ps[i], tx[i], ty[i], .3f) }
                "log" -> if (c.unit >= 0) put(c.unit, ps[i], tx[i], ty[i], .8f)
                else -> blast(ps[i], tx[i], ty[i], c.r, c.dmg, c.towerPct, false, c.push, c.stun, c.slowT)
            }
            return
        }
        val d = book.units[pu[i]]; val src = if (pb[i] >= 0) byUid(pb[i]) else -1
        if (pc[i] == BOMB) { blast(ps[i], tx[i], ty[i], d.deathDmgR, pd[i], 1f, false, d.deathPush, 0f, 0f); return }
        val j = if (pt[i] >= 0) byUid(pt[i]) else -1
        if (d.aoe > 0f) blast(ps[i], tx[i], ty[i], d.aoe, pd[i], d.towerPct, d.aoeGround, 0f, d.stun, d.slow, src)
        else if (j >= 0) { if (d.hex > 0f && !bl[j]) hexT[j] = d.hex; hurt(j, if (isTower(j)) pd[i] * d.towerPct else pd[i], src); if (alive(j)) { zap(j, d.stun); chill(j, d.slow, .3f); shove(j, px[i], py[i], d.push) } }
    }

    private fun projectiles() {
        var i = 0
        while (i < pn) {
            if (pw[i] > 0f) { pw[i] -= DT; if (pw[i] > 0f || pv[i] > 0f) { i++; continue } }
            var done = false
            val c = if (pc[i] >= 0) book.cards[pc[i]] else null
            if (c != null && c.type == "log") {
                // Бревно катится и задевает каждого один раз: урон копит полоса, пройденная за этот шаг.
                val f = if (ty[i] > py[i]) 1f else -1f; val y0 = py[i]; py[i] += f * c.proj * DT; val m = n
                for (j in 0 until m) if (side[j] != ps[i] && alive(j) && !u(j).fly && !under(j) && pm[i] ushr (uid[j] and 63) and 1L == 0L && abs(x[j] - px[i]) <= c.lineW + u(j).rad) {
                    val a = (y[j] - y0) * f - .6f - u(j).rad * .5f; if (a <= c.proj * DT + 1e-4f && a > -1.5f) { pm[i] = pm[i] or (1L shl (uid[j] and 63)); hurt(j, if (isTower(j)) c.dmg * c.towerPct else c.dmg); if (alive(j) && c.push > 0f && !u(j).noPush && !u(j).building) { move(j, 0f, f * c.push); cd[j] = max(cd[j], u(j).hit - u(j).load); run[j] = 0f } }
                }
                if ((ty[i] - py[i]) * f <= 0f) { arrive(i); done = true }
            } else {
                if (pt[i] >= 0) { val j = byUid(pt[i]); if (j >= 0) { tx[i] = x[j]; ty[i] = y[j] } }
                val dx = tx[i] - px[i]; val dy = ty[i] - py[i]; val l = sqrt(dx * dx + dy * dy); val st = pv[i] * DT
                if (pv[i] <= 0f || l <= st + .05f) { arrive(i); done = true } else { px[i] += dx / l * st; py[i] += dy / l * st }
            }
            if (done) { pn--; val z = pn; px[i] = px[z]; py[i] = py[z]; tx[i] = tx[z]; ty[i] = ty[z]; pv[i] = pv[z]; pt[i] = pt[z]; pu[i] = pu[z]; pc[i] = pc[z]; ps[i] = ps[z]; pd[i] = pd[z]; pw[i] = pw[z]; pb[i] = pb[z]; pm[i] = pm[z] } else i++
        }
    }

    private fun zones() {
        var i = 0
        while (i < zn) {
            val c = book.cards[zc[i]]; val s = zs[i]; val first = zt[i] == 0f; zt[i] += DT; zk[i] += DT; var end = zt[i] >= c.life
            when (c.type) {
                "zone" -> {
                    if (c.rage) { if (first) blast(s, zx[i], zy[i], c.r, c.dmg, c.towerPct, false, 0f, 0f, 0f); for (j in 0 until n) if (side[j] == s && alive(j) && dist(zx[i], zy[i], x[j], y[j]) <= c.r + u(j).rad) rage[j] = max(rage[j], 1f) }
                    else for (j in 0 until n) if (side[j] != s && alive(j)) { val d = dist(zx[i], zy[i], x[j], y[j]); if (d > c.r + u(j).rad) continue
                        if (c.bldPct != 1f && u(j).fly) continue
                        val b = u(j).building
                        hurt(j, c.dps * DT * (if (isTower(j)) c.towerPct else if (b) c.bldPct else 1f)); if (!alive(j)) continue
                        if (c.slowPct > 0f && !b) chill(j, .3f, c.slowPct)
                        if (c.pull && !b && d > .15f) { val k = min(d, 3.4f * DT * (if (u(j).mass >= 15f) .55f else 1f)); val dx = (zx[i] - x[j]) / d; val dy = (zy[i] - y[j]) / d; move(j, dx * k, dy * k, true) }
                    }
                }
                // Пустота бьёт три раза, и тем больнее, чем меньше целей в круге.
                "void" -> { if (zk[i] >= (if (zh[i] == 0) 1.3f else 1.05f)) { zk[i] = 0f; zh[i]++; var k = 0; for (j in 0 until n) if (side[j] != s && alive(j) && !under(j) && dist(zx[i], zy[i], x[j], y[j]) <= c.r + u(j).rad) k++
                    val h = if (k == 1) c.dmg else if (k <= 4) c.dmg * .481f else c.dmg * .241f; val t = if (k == 1) 97f else if (k <= 4) 51f else 35f
                    events?.add(floatArrayOf(1f, zx[i], zy[i], c.r)); for (j in 0 until n) if (side[j] != s && alive(j) && !under(j) && dist(zx[i], zy[i], x[j], y[j]) <= c.r + u(j).rad) hurt(j, if (isTower(j)) t else h) }; end = zh[i] >= 3 }
                "light" -> { if (zk[i] >= .5f) { zk[i] = 0f; var b = -1; for (j in 0 until n) if (side[j] != s && alive(j) && zh[i] and (1 shl (uid[j] and 31)) == 0 && dist(zx[i], zy[i], x[j], y[j]) <= c.r + u(j).rad && (b < 0 || hp[j] + shield[j] > hp[b] + shield[b])) b = j
                    if (b >= 0) { zh[i] = zh[i] or (1 shl (uid[b] and 31)); events?.add(floatArrayOf(2f, x[b], y[b], 1f)); hurt(b, if (isTower(b)) c.dmg * c.towerPct else c.dmg); if (alive(b)) zap(b, c.stun) } }; end = zt[i] >= 1.6f }
                "grave" -> if (zt[i] >= 2.2f && zk[i] >= .545f) { zk[i] = if (zh[i] == 0) 0f else zk[i] - .545f; val a = GRAVE[zh[i] % GRAVE.size]; zh[i]++; val m = if (zx[i] > W / 2) -1f else 1f; val f = if (s == 0) -1f else 1f; put(c.unit, s, zx[i] + a[0] * m, zy[i] + a[1] * f, .5f); if (zh[i] >= 12) end = true }
            }
            if (end) { zn--; val z = zn; zc[i] = zc[z]; zs[i] = zs[z]; zx[i] = zx[z]; zy[i] = zy[z]; zt[i] = zt[z]; zk[i] = zk[z]; zh[i] = zh[z] } else i++
        }
    }
    private val GRAVE = arrayOf(floatArrayOf(-3.5f, 0f), floatArrayOf(-2.5f, 2.5f), floatArrayOf(0f, -3.5f), floatArrayOf(3.5f, 0f), floatArrayOf(2.5f, -2.5f), floatArrayOf(-3.5f, 0f), floatArrayOf(0f, -3.5f), floatArrayOf(-2.5f, -2.5f), floatArrayOf(3.5f, 0f), floatArrayOf(0f, 3.5f), floatArrayOf(2.5f, 2.5f), floatArrayOf(-2.5f, 2.5f))

    fun aimedAtTower(i: Int): Boolean { val j = aim(i); return j in 0..5 }
    /** Убирает войска стороны [s], для которых [f] верно: их соперник ещё не успел заметить. */
    /** Кладбище, которое увидели по кругу на земле: середина ([x], [y]), брошено [age] секунд назад. */
    fun yard(c: CardDef, s: Int, x: Float, y: Float, age: Float) { if (zn >= ZMAX || age >= c.life) return; val z = zn++; zc[z] = c.id; zs[z] = s; zx[z] = x; zy[z] = y; zt[z] = max(.01f, age); val k = max(0f, age - 2.2f); zh[z] = if (age < 2.2f) 0 else 1 + (k / .545f).toInt(); zk[z] = if (age < 2.2f) age else k % .545f }
    /** Кладбище, которое узнали по первому скелету: он вышел в точке ([x0], [y0]) [age] секунд назад. Скелеты всегда выходят в одном и том же порядке, поэтому по первому видно середину. */
    fun grave(c: CardDef, s: Int, x0: Float, y0: Float, age: Float) {
        if (zn >= ZMAX) return; val a = GRAVE[0]; val f = if (s == 0) -1f else 1f; val left = x0 - a[0]; val xx = if (left <= W / 2) left else x0 + a[0]
        val z = zn++; zc[z] = c.id; zs[z] = s; zx[z] = xx.coerceIn(.5f, W - .5f); zy[z] = (y0 - a[1] * f).coerceIn(.5f, H - .5f); zt[z] = 2.2f + age; zh[z] = 1 + (age / .545f).toInt(); zk[z] = age % .545f
    }
    fun hide(s: Int, f: (Int) -> Boolean) { var c = false; for (i in 6 until n) if (side[i] == s && f(uid[i])) { hp[i] = 0f; target[i] = -9; c = true }; if (c) compact() }

    // ───────── Войска ─────────

    private fun can(i: Int, j: Int): Boolean { val a = u(i); val b = u(j); return side[i] != side[j] && alive(j) && (!b.fly || a.air) && (!a.bldOnly || b.building) && !unseen(j) }
    private fun gap(i: Int, j: Int) = dist(x[i], y[i], x[j], y[j]) - u(i).rad - u(j).rad

    /**
     * Войско, которое бьёт только здания, вбок видит хуже, чем вперёд: Всадник не дальше 6,7 клетки, Гигант и Голем — 6,8. Поэтому Всадник, который перепрыгнул реку
     * у края, здание у дальней от него стороны центра просто не замечает. Проверено на 4800 пробегах точного симулятора: без этого правила наш просчёт
     * ошибался как раз на здании в середине поля, куда его обычно и ставят.
     */
    private fun hunt(i: Int, a: UnitDef): Int { val side = if (a.sight > 9f) 4f else 2f; var b = -1; var best = Float.MAX_VALUE
        for (q in 0 until bn) { val j = bi[q]; if (j == i || this.side[j] == this.side[i] || hp[j] <= 0f) continue; val far = a.sight + a.rad + rd[j] + (if (j < 6) 2f else 0f); val dx = x[j] - x[i]; val dy = y[j] - y[i]; val d = dx * dx + dy * dy
            if (d >= best || d > far * far || j >= 6 && abs(dx) > far - side || !can(i, j)) continue; best = d; b = j }
        return b }
    private fun look(i: Int): Int {
        val a = u(i); if (sides && a.bldOnly && !a.building && a.minRange <= 0f) return hunt(i, a)
        var b = -1; var bd = a.sight; val xi = x[i]; val yi = y[i]; val si = side[i]
        for (j in 0 until n) if (side[j] != si && hp[j] > 0f) {
            val lim = bd + a.rad + rd[j]; val dy = y[j] - yi; if (dy > lim || dy < -lim) continue
            val dx = x[j] - xi; val q = dx * dx + dy * dy; if (q >= lim * lim) continue
            val d = sqrt(q) - a.rad - rd[j]; if ((a.minRange <= 0f || d >= a.minRange) && can(i, j)) { bd = d; b = j }
        }
        return b
    }
    /** Башня, к которой войско идёт, когда рядом никого. */
    private fun goal(i: Int): Int { val e = 1 - side[i]; val p = princess(e, x[i] > W / 2); if (alive(p)) return p; return kingOf(e) }

    private fun step(i: Int, ex: Float, ey: Float, v: Float) {
        val a = u(i); var gx = ex; var gy = ey
        // Кто прыгает через реку, идёт к башне не напрямик, а наискосок к своей дороге: с края поля — к дальнему углу моста, из середины — под 45°. За рекой с краю сперва бежит прямо.
        // Клетки пути взяты из точного симулятора; от них зависит, заметит ли Всадник здание.
        if (sides && a.jump && !a.fly && abs(ex - (if (ex > W / 2) BRIDGE_R else BRIDGE_L)) < .6f) { val b = if (ex > W / 2) BRIDGE_R else BRIDGE_L; val off = x[i] - b; val more = abs(off) - .3f; val f = if (ey < y[i]) -1f else 1f
            if (more > .03f && abs(ey - y[i]) > 3f) { val out = (b > W / 2) == (off > 0f); val past = if (f < 0f) RIVER_TOP - y[i] else y[i] - RIVER_BOT; val k = if (past < -.05f) (if (out) ((abs(off) - .8f) / -past).coerceIn(.48f, 1f) else 1f) else if (out && past < 2.4f) 0f else .35f
                if (k == 0f) { gx = x[i]; gy = y[i] + f } else { val m = min(more, k); gx = x[i] - (if (off > 0f) m else -m); gy = y[i] + f * m / k } } }
        if (!a.fly && !a.jump) {
            val up = y[i] < RIVER_TOP + .01f; val eUp = ey < RIVER_TOP + 1f
            if (overRiver(y[i])) { gx = if (abs(x[i] - BRIDGE_L) < abs(x[i] - BRIDGE_R)) x[i].coerceIn(BRIDGE_L - 1f, BRIDGE_L + 1f) else x[i].coerceIn(BRIDGE_R - 1f, BRIDGE_R + 1f); gy = if (eUp) RIVER_TOP - .5f else RIVER_BOT + .5f }
            else if (up != eUp) {
                val l = abs(x[i] - BRIDGE_L) + abs(ex - BRIDGE_L); val r = abs(x[i] - BRIDGE_R) + abs(ex - BRIDGE_R); val b = if (l <= r) BRIDGE_L else BRIDGE_R
                // Сначала наискосок к своей дороге, потом прямо по ней и только у моста — к его середине: так войска обходят башни.
                val edge = if (up) RIVER_TOP else RIVER_BOT; val far = abs(y[i] - edge); val off = x[i] - b; val f = if (up) 1f else -1f
                // Башня или здание прямо по дороге: обходим с той стороны, к которой ближе.
                var wall = 0f; for (q in 0 until bn) { val j = bi[q]; if (j == i || hp[j] <= 0f) continue; val t = f * (y[j] - y[i]); val c = x[i] - x[j]; val need = a.rad + u(j).rad; if (t > -need * .7f && t < need + .8f && abs(c) < need + .1f) { wall = if (t < .2f || abs(c) >= need - .02f) 9f else if (abs(c) < .1f) (if (x[j] > W / 2) 1f else -1f) else if (c > 0f) 1f else -1f; break } }
                if (wall != 0f) { gx = if (wall == 9f) x[i] else x[i] + wall; gy = y[i] + f }
                else if (abs(off) > LANE + .05f) { val side = if (off < 0f) 1f else -1f; if (far > abs(off) - LANE) { gx = x[i] + side; gy = y[i] + f } else { gx = b - side * LANE; gy = edge } }
                else { gx = if (far > 2.5f) x[i] else b + off.coerceIn(-.3f, .3f); gy = if (far > 2.5f) y[i] + f else edge + f * .8f }
            }
        }
        val dx = gx - x[i]; val dy = gy - y[i]; val l = sqrt(dx * dx + dy * dy); if (l < 1e-3f) return
        val k = min(l, v); val ox = x[i]; val oy = y[i]; var ax = dx / l; var ay = dy / l; dodge(i, a); hx[i] = ax; hy[i] = ay
        val b = veer[i]; if (b != 0f && k >= v) { val c = 1f - abs(b); val wx = c * ax + b * ay; val wy = c * ay - b * ax; val z = sqrt(wx * wx + wy * wy); if (z > 1e-3f) { ax = wx / z; ay = wy / z } }
        move(i, ax * k, ay * k); if (a.fly) return
        around(i, dx / l, dy / l, k); val mx = x[i] - ox; val my = y[i] - oy
        if (mx * mx + my * my < k * k * .12f) jam[i] = min(2.2f, jam[i] + DT) else if (jam[i] > 0f) jam[i] = if (jam[i] > .6f) jam[i] - DT * .5f else 0f
    }
    /** Впереди кто-то стоит или идёт навстречу — войско сворачивает вбок и обходит, а не упирается. Разогнавшийся тяжёлый идёт сквозь лёгких. */
    private fun dodge(i: Int, a: UnitDef) {
        val dx = hx[i]; val dy = hy[i]
        if (dx != 0f || dy != 0f) {
            val px = x[i] + dx * AHEAD; val py = y[i] + dy * AHEAD; val r = min(rd[i], .5f)
            for (j in 6 until n) {
                if (j == i || bl[j] || hp[j] <= 0f || air[j] != air[i]) continue
                val need = r + rd[j]; val qy = y[j] - py; if (qy > need || qy < -need) continue; val qx = x[j] - px; if (qx > need || qx < -need || qx * qx + qy * qy > need * need) continue
                if (!busy[j] && deploy[j] <= 0f && hx[j] * dx + hy[j] * dy > 0f) continue
                if (a.chargeDmg > 0f && run[i] >= a.charge && a.mass > u(j).mass) continue
                if (veer[i] == 0f) veer[i] = if (veer[j] != 0f) (if (veer[j] > 0f) VEER else -VEER) else if (dx * (y[j] - y[i]) - dy * (x[j] - x[i]) >= 0f) VEER else -VEER
                break
            }
        }
        if (veer[i] > 0f) veer[i] = max(0f, veer[i] - .078f) else if (veer[i] < 0f) veer[i] = min(0f, veer[i] + .078f)
    }
    /** Обход зданий: из круга здания выталкивает, а вдоль него — скользим. */
    private fun around(i: Int, dx: Float, dy: Float, v: Float) {
        for (q in 0 until bn) { val j = bi[q]; if (j == i || hp[j] <= 0f || y[j] - y[i] > 2.6f || y[i] - y[j] > 2.6f) continue
            val need = u(i).rad + u(j).rad; val ox = x[i] - x[j]; val oy = y[i] - y[j]; val d = sqrt(ox * ox + oy * oy)
            if (d < need && d > 1e-3f) {
                val nx = ox / d; val ny = oy / d; x[i] = (x[j] + nx * need).coerceIn(u(i).rad, W - u(i).rad); y[i] = (y[j] + ny * need).coerceIn(u(i).rad, H - u(i).rad)
                val dot = dx * nx + dy * ny; if (dot < 0f) { var sx = -ny; var sy = nx; val q = dx * sx + dy * sy; if ((q < 0f || (abs(q) < .02f && x[i] > W / 2)) != (jam[i] > .6f)) { sx = -sx; sy = -sy }; move(i, sx * v, sy * v) }
            }
        }
    }
    /** Здания на поле: обходить надо только их. */
    private val bi = IntArray(MAX); private var bn = 0
    private fun move(i: Int, dx: Float, dy: Float, drag: Boolean = false) {
        val a = u(i); var nx = (x[i] + dx).coerceIn(a.rad, W - a.rad); var ny = (y[i] + dy).coerceIn(a.rad, H - a.rad)
        if (!a.fly && !a.jump && !drag && overRiver(ny) && !onBridge(nx)) { if (!overRiver(y[i])) ny = if (y[i] <= RIVER_TOP) RIVER_TOP else RIVER_BOT else nx = if (abs(nx - BRIDGE_L) < abs(nx - BRIDGE_R)) nx.coerceIn(BRIDGE_L - BRIDGE_W, BRIDGE_L + BRIDGE_W) else nx.coerceIn(BRIDGE_R - BRIDGE_W, BRIDGE_R + BRIDGE_W) }
        x[i] = nx; y[i] = ny
    }

    private fun strike(i: Int, j: Int, d0: Float) {
        val a = u(i); var d = d0; who = uid[i]
        if (a.v2 > 0f) d = if (focus[i] < 2f) a.dmg else if (focus[i] < 4f) a.v2 else a.v3
        if (isTower(j)) d *= a.towerPct
        when {
            a.shrap > 0f -> { // Огненная лучница: ракета взрывается у цели, пять осколков летят дальше.
                val l = max(.1f, dist(x[i], y[i], x[j], y[j])); val ux = (x[j] - x[i]) / l; val uy = (y[j] - y[i]) / l; val dl = l / a.proj
                val m = n; for (k in 0 until m) if (side[k] != side[i] && alive(k) && !under(k)) { val ox = x[k] - x[j]; val oy = y[k] - y[j]; val t = ox * ux + oy * uy; val w = abs(ox * uy - oy * ux)
                    if (k == j) shot(side[i], def[i], -1, x[i], y[i], x[k], y[k], a.proj, k, a.dmg * 5f, 0f) else if (t > 0f && t <= a.shrap && w <= u(k).rad + .4f + t * .35f) shot(side[i], def[i], -1, x[j], y[j], x[k], y[k], a.proj, k, a.dmg * (if (t < 1.5f) 2f else 1f), dl) }
                shove(i, x[j], y[j], a.recoil)
            }
            a.line > 0f -> {
                val l = max(.1f, dist(x[i], y[i], x[j], y[j])); val ux = (x[j] - x[i]) / l; val uy = (y[j] - y[i]) / l; val m = n
                for (k in 0 until m) if (side[k] != side[i] && alive(k) && !under(k) && (a.air || !u(k).fly)) { val ox = x[k] - x[i]; val oy = y[k] - y[i]; val t = ox * ux + oy * uy; val w = abs(ox * uy - oy * ux)
                    if (t < 0f || t > a.line + u(k).rad) continue
                    var h = a.dmg
                    if (a.cone > 0) { // Дробь охотника: чем ближе и шире цель, тем больше дробин в неё попадает.
                        val half = max(.3f, t * .45f); if (w > half + u(k).rad) continue; h = a.dmg * (a.cone * min(1f, (u(k).rad + .25f) / half)).coerceIn(1f, a.cone.toFloat()); if (k != j) h *= .5f
                    } else if (w > a.lineW + u(k).rad) continue
                    if (isTower(k)) h *= a.towerPct
                    shot(side[i], def[i], -1, x[i], y[i], x[k], y[k], a.proj, k, h, 0f); if (a.boom) shot(side[i], def[i], -1, x[i], y[i], x[k], y[k], a.proj, k, h, max(.1f, (2f * a.line - 2f * t) / a.proj))
                }
            }
            a.chain > 0 -> { var c = j; var sx = x[i]; var sy = y[i]; val seen = LongArray(2); for (q in 0 until a.chain) { seen[c shr 6] = seen[c shr 6] or (1L shl (c and 63)); shot(side[i], def[i], -1, sx, sy, x[c], y[c], a.proj, c, if (isTower(c)) a.dmg * a.towerPct else a.dmg, q * .1f); sx = x[c]; sy = y[c]
                var b = -1; var bd = a.chainR; for (k in 0 until n) if (side[k] != side[i] && alive(k) && !unseen(k) && seen[k shr 6] shr (k and 63) and 1L == 0L) { val z = dist(x[c], y[c], x[k], y[k]) - u(k).rad; if (z < bd) { bd = z; b = k } }; if (b < 0) break; c = b } }
            a.multi > 1 -> { hurt(j, d, i); if (alive(j)) zap(j, a.stun); var b = -1; var bd = a.range; for (k in 0 until n) if (k != j && can(i, k)) { val z = gap(i, k); if (z < bd) { bd = z; b = k } }; val k = if (b >= 0) b else j; if (alive(k)) { hurt(k, d, i); if (alive(k)) zap(k, a.stun) }; events?.add(floatArrayOf(2f, x[j], y[j], .6f)) }
            a.proj > 0f && a.speed >= 0f && (a.ranged || a.kamikaze) || a.building && a.proj > 0f -> shot(side[i], def[i], -1, x[i], y[i], x[j], y[j], a.proj, if (a.aoeGround && a.building) -1 else j, d, 0f)
            a.aoe > 0f -> if (a.selfAoe) { blast(side[i], x[i], y[i], a.aoe, d, 1f, !a.air, 0f, a.stun, 0f, i); // Ту, по кому замахивались, удар достаёт, даже если круг до неё чуть не дотянулся.
                if (alive(j) && dist(x[i], y[i], x[j], y[j]) > a.aoe + u(j).rad) { hurt(j, d, i); if (alive(j)) zap(j, a.stun) } } else blast(side[i], x[j], y[j], a.aoe * .6f, d, 1f, !a.air, 0f, a.stun, 0f, i)
            else -> { hurt(j, d, i); if (alive(j)) zap(j, a.stun) }
        }
        if (a.recoil > 0f && a.shrap <= 0f) shove(i, x[j], y[j], a.recoil)
        if (a.kamikaze) hp[i] = 0f
        who = -1
    }

    private fun die(i: Int) {
        val a = u(i)
        if (isTower(i)) {
            val e = 1 - side[i]; events?.add(floatArrayOf(3f, x[i], y[i], 2f))
            if (i % 3 == 2) { crowns[e] = 3; over = true; winner = if (winner == -1) e else -2 } else { crowns[e]++; awake[side[i]] = true; if (time > NORMAL) { over = true; winner = e } }
            return
        }
        if (hexT[i] > 0f && !a.building) { val h = book.unitIx["VoodooHog"]; if (h != null && def[i] != h) put(h, 1 - side[i], x[i], y[i], 0f) }
        if (a.gift > 0f) elixir[1 - side[i]] = min(10f, elixir[1 - side[i]] + a.gift)
        if (a.mana > 0f) elixir[side[i]] = min(10f, elixir[side[i]] + 1f)
        if (a.deathDmg > 0f && a.deathDelay <= 0f) blast(side[i], x[i], y[i], a.deathDmgR, a.deathDmg, 1f, false, a.deathPush, 0f, a.deathSlow)
        if (a.deathDmg > 0f && a.deathDelay > 0f) shot(side[i], def[i], BOMB, x[i], y[i], x[i], y[i], 0f, -1, a.deathDmg, a.deathDelay)
        if (a.deathRage > 0f) { val c = book.cardIx["rage"]; if (c != null && zn < ZMAX) { val z = zn++; zc[z] = c; zs[z] = side[i]; zx[z] = x[i]; zy[z] = y[i]; zt[z] = .01f; zk[z] = 0f; zh[z] = 0 } }
        if (a.death >= 0) for (k in 0 until a.deathN) { val q = 6.2831855f * k / a.deathN + .3f; put(a.death, side[i], x[i] + a.deathR * Math.cos(q.toDouble()).toFloat(), y[i] + a.deathR * Math.sin(q.toDouble()).toFloat(), .5f) }
    }

    fun step() {
        if (over) return
        time += DT; tick++
        val r = DT / rate()
        for (s in 0..1) { val e = elixir[s] + r; if (e > 10f) leaked[s] += e - 10f; elixir[s] = min(10f, e) }
        zones(); projectiles()
        bn = 0; for (i in 0 until n) if (bl[i] && hp[i] > 0f) bi[bn++] = i
        val m = n
        for (i in 0 until m) {
            if (hp[i] <= 0f) continue
            val a = u(i)
            if (deploy[i] > 0f) { deploy[i] -= DT; continue }
            if (a.life > 0f) { hp[i] -= a.hp / a.life * DT; if (hp[i] <= 0f) { hp[i] = 0f; continue } }
            if (slowT[i] > 0f) slowT[i] -= DT
            if (hexT[i] > 0f) hexT[i] -= DT
            if (rage[i] > 0f) rage[i] -= DT
            if (stun[i] > 0f) { stun[i] -= DT; busy[i] = false; continue }
            if (a.mana > 0f) { fuse[i] -= DT; if (fuse[i] <= 0f) { fuse[i] = a.mana; elixir[side[i]] = min(10f, elixir[side[i]] + 1f) }; continue }
            if (a.hatch > 0f) { fuse[i] -= DT; if (fuse[i] <= 0f) { hp[i] = 0f; target[i] = -9; put(a.spawn, side[i], x[i], y[i], book.units[a.spawn].deploy); hatched = true }; continue }
            if (isTower(i) && i % 3 == 2 && !awake[side[i]]) continue
            val sp = (if (slowT[i] > 0f) 1f - slowV[i] else 1f) * (if (rage[i] > 0f) 1.3f else 1f); val dt = DT * sp
            if (a.spawn >= 0) {
                val near = a.spawnNear <= 0f || run { var f = false; for (j in 0 until n) if (side[j] != side[i] && alive(j) && !isTower(j) && gap(i, j) <= a.spawnNear) { f = true; break }; f }
                if (near) { spawnT[i] -= dt; if (spawnT[i] <= 0f) { val f = if (side[i] == 0) -1f else 1f
                    if (a.spawnGap > 0f) { // Здания выпускают войска по одному, друг за другом.
                        put(a.spawn, side[i], x[i], y[i] + f * (a.rad + .6f), a.spawnDep); wave[i]++; if (wave[i] < a.spawnN) spawnT[i] += a.spawnGap else { wave[i] = 0; spawnT[i] += a.spawnEvery } }
                    else { spawnT[i] = a.spawnEvery; for (k in 0 until a.spawnN) { if (a.spawnR > 0f) { val q = 6.2831855f * k / a.spawnN; put(a.spawn, side[i], x[i] + a.spawnR * Math.cos(q.toDouble()).toFloat(), y[i] + a.spawnR * Math.sin(q.toDouble()).toFloat(), a.spawnDep) }
                    else { val o = (k - (a.spawnN - 1) / 2f); put(a.spawn, side[i], x[i] + o * 1.1f, y[i] + f * (a.rad + .6f), a.spawnDep) } } } } }
            }
            if (a.dmg <= 0f && a.building) continue
            // Прыжок Мегарыцаря и рывок Бандитки: пока летит, урона не получает.
            if (dashT[i] < 0f) {
                val j = aim(i)
                if (j < 0) dashT[i] = 0f else { val dx = x[j] - x[i]; val dy = y[j] - y[i]; val l = sqrt(dx * dx + dy * dy); val st = a.dashSpeed * DT
                    if (l - a.rad - u(j).rad <= st + .1f) { dashT[i] = 0f; run[i] = 0f; if (a.dashR > 0f) blast(side[i], x[j], y[j], a.dashR, a.dash, 1f, true, 1f, 0f, 0f, i) else hurt(j, a.dash, i); cd[i] = a.hit } else { x[i] += dx / l * st; y[i] += dy / l * st } }
                continue
            }
            if (dashT[i] > 0f) dashT[i] -= DT
            var t = aim(i)
            val reach = a.range + (if (busy[i]) .3f else 0f)
            // Начал удар — достоит его до конца, даже если цель убежала: удар пройдёт мимо, и только потом войско пойдёт дальше.
            if (t >= 0 && busy[i] && !a.building && a.dash <= 0f && can(i, t) && gap(i, t) > reach) {
                cd[i] -= dt; quiet[i] = 0f; if (a.bola > 0f || a.rider > 0f) rider(i, a, dt); if (cd[i] > 1e-4f) continue
                busy[i] = false; cd[i] = max(0f, a.hit - a.load); run[i] = 0f; t = -1
            }
            if (t >= 0 && (!can(i, t) || gap(i, t) > reach)) { busy[i] = false; if ((tick + i) % 3 == 0 || !can(i, t)) t = -1 }
            if (t < 0) { val old = target[i]; t = look(i); target[i] = if (t >= 0) uid[t] else -1; ti[i] = t; if (target[i] != old) focus[i] = 0f }
            if (a.v2 > 0f && focus[i] > 0f && t < 0) focus[i] = 0f
            if (t >= 0) { val g = gap(i, t)
                if (g <= a.range + (if (busy[i]) .3f else 0f) && (a.minRange <= 0f || g >= a.minRange)) {
                    if (!busy[i]) { busy[i] = true }
                    quiet[i] = 0f; focus[i] += dt; cd[i] -= dt
                    if (a.bola > 0f || a.rider > 0f) rider(i, a, dt)
                    if (cd[i] <= 1e-4f) { cd[i] += if (a.boom) AXE else a.hit; val d = if (a.chargeDmg > 0f && run[i] >= a.charge) a.chargeDmg else if (a.combo > 0f && ++hits[i] % 3 == 0) a.combo else a.dmg; run[i] = 0f; strike(i, t, d) }
                    continue
                }
                // Перед рывком войско стоит и замахивается; оглушили — замах начинается заново.
                if (a.dash > 0f && g >= a.dashMin && g <= a.dashMax) { busy[i] = false; quiet[i] += DT; run[i] += dt; if (run[i] >= a.dashCd - 1e-4f) { run[i] = 0f; dashT[i] = -1f }; continue }
                if (a.hook > 0f && g > 3.5f && g <= a.hook && dashT[i] <= 0f) { run[i] += dt; if (run[i] < 1.3f) { busy[i] = false; continue }; run[i] = 0f // Крюк рыбака: подтягивает войско к себе, а к зданию — себя.
                    dashT[i] = 2.5f; if (u(t).building) { val l = dist(x[i], y[i], x[t], y[t]); val k = l - a.rad - u(t).rad - .2f; x[i] += (x[t] - x[i]) / l * k; y[i] += (y[t] - y[i]) / l * k } else { val l = dist(x[i], y[i], x[t], y[t]); val k = l - a.rad - u(t).rad - .2f; x[t] += (x[i] - x[t]) / l * k; y[t] += (y[i] - y[t]) / l * k; zap(t, .3f); chill(t, 1.5f, .3f) }; continue }
            }
            if (a.dash > 0f || a.hook > 0f) run[i] = 0f
            busy[i] = false; quiet[i] += DT; cd[i] = max(cd[i] - dt, a.hit - a.load); if (cd[i] < 0f) cd[i] = 0f
            if (a.bola > 0f || a.rider > 0f) rider(i, a, dt)
            if (a.speed <= 0f) continue
            val g = if (t >= 0) t else goal(i); val fast = a.chargeDmg > 0f && run[i] >= a.charge
            val v = a.speed * sp * DT * (if (fast) 2f else 1f); if (a.chargeDmg > 0f) { if (slowT[i] > 0f && slowV[i] > .4f) run[i] = 0f else run[i] += v }
            step(i, x[g], y[g], v)
        }
        collide()
        var dead = hatched; hatched = false; for (i in 0 until n) if (hp[i] <= 0f && target[i] != -9) { target[i] = -9; die(i); if (i >= 6) dead = true }
        if (dead) compact()
        if (!over) {
            if (time >= NORMAL && crowns[0] != crowns[1]) { over = true; winner = if (crowns[0] > crowns[1]) 0 else 1 }
            else if (time >= TOTAL) { over = true; val a = weakest(0); val b = weakest(1); winner = if (abs(a - b) < 1f) -2 else if (a > b) 0 else 1 }
        }
    }
    /** Конец добавочного времени: проигрывает тот, у кого самая слабая башня слабее. */
    private fun weakest(s: Int): Float { var w = 1e9f; for (k in s * 3 until s * 3 + 3) if (alive(k) && hp[k] < w) w = hp[k]; return w }

    /** Наездница бросает сеть, гоблины на спине гиганта кидают копья: стреляют отдельно от того, кого везут. */
    private fun rider(i: Int, a: UnitDef, dt: Float) {
        fuse[i] -= dt; if (fuse[i] > 0f) return
        var b = -1; var bd = 5.5f; for (j in 0 until n) if (side[j] != side[i] && alive(j) && !unseen(j) && (a.rider > 0f || !u(j).building)) { val g = gap(i, j); if (g < bd) { bd = g; b = j } }
        if (b < 0) return
        if (a.bola > 0f) { fuse[i] = 1.1f; hurt(b, a.bola); if (alive(b)) chill(b, 2f, .7f) } else { fuse[i] = 1.6f; hurt(b, a.rider * 2f) }
    }

    private var hatched = false
    private val mv = IntArray(MAX)
    private fun collide() {
        var m = 0; for (i in 6 until n) if (!bl[i] && hp[i] > 0f && deploy[i] <= 0f && dashT[i] >= 0f) mv[m++] = i
        for (p in 0 until m) { val i = mv[p]; val fi = air[i]; val ri = rd[i]
            for (q in p + 1 until m) { val j = mv[q]
                val need = (ri + rd[j]) * .9f; val dy = y[j] - y[i]; if (dy >= need || dy <= -need) continue
                val dx = x[j] - x[i]; if (dx >= need || dx <= -need || air[j] != fi) continue
                val z = dx * dx + dy * dy; if (z >= need * need) continue
                val d = sqrt(z); val ux: Float; val uy: Float; if (d < .01f) { ux = if (uid[i] and 1 == 0) 1f else -1f; uy = .3f } else { ux = dx / d; uy = dy / d }
                val o = min(need - d, .3f); val mi = ud[i]!!.mass * (if (busy[i]) HOLD else 1f); val mj = ud[j]!!.mass * (if (busy[j]) HOLD else 1f); val w = mj / (mi + mj); move(i, -ux * o * w, -uy * o * w); move(j, ux * o * (1f - w), uy * o * (1f - w))
            }
        }
    }

    private fun compact() {
        var w = 6
        for (i in 6 until n) if (hp[i] > 0f) { if (w != i) { hexT[w] = hexT[i]; hx[w] = hx[i]; hy[w] = hy[i]; veer[w] = veer[i]; wave[w] = wave[i]; def[w] = def[i]; ud[w] = ud[i]; rd[w] = rd[i]; air[w] = air[i]; bl[w] = bl[i]; ti[w] = -1; jam[w] = jam[i]; side[w] = side[i]; x[w] = x[i]; y[w] = y[i]; hp[w] = hp[i]; shield[w] = shield[i]; uid[w] = uid[i]; target[w] = target[i]; deploy[w] = deploy[i]; cd[w] = cd[i]; stun[w] = stun[i]; slowT[w] = slowT[i]; slowV[w] = slowV[i]; rage[w] = rage[i]; run[w] = run[i]; focus[w] = focus[i]; spawnT[w] = spawnT[i]; quiet[w] = quiet[i]; dashT[w] = dashT[i]; fuse[w] = fuse[i]; card[w] = card[i]; busy[w] = busy[i]; hits[w] = hits[i] }; w++ }
        n = w
    }
}
