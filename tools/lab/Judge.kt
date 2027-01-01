import com.mergetacticsai.duel.*
import com.mergetacticsai.lab.*
import java.io.*
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Связь с судьёй (tools/judge): бой идёт в симуляторе crsim, который повторяет настоящую игру шаг в шаг, а решают за игроков наши программы.
 * Поле каждая сторона видит сама: своя половина внизу, y растёт от себя, расстояния в тысячных клетки, время в тиках по 50 мс.
 */
class Judge(exe: String, tables: String) : Closeable {
    private val p = ProcessBuilder(exe, tables).redirectError(ProcessBuilder.Redirect.INHERIT).start()
    private val o = BufferedOutputStream(p.outputStream); private val i = DataInputStream(BufferedInputStream(p.inputStream, 1 shl 17))
    val version: String; /** Имена карт, войск и снарядов по номерам судьи. */ val names: List<String>; val buffs: List<String>
    val obs = Array(2) { IntArray(Smash.OBS) }; val open = Array(2) { ByteArray(Smash.ACTS) }
    var done = true; private set; /** Чем кончилось для нижней стороны: 1 — победа, −1 — поражение, 0 — ничья. */ var reward = 0f; private set; var tick = 0; private set
    /** Почему судья отказался вести бой. */ var why = ""; private set

    init { val t = text().split("\n\n"); version = t[0]; names = t[1].split('\n'); buffs = t[2].split('\n') }
    private fun int() = Integer.reverseBytes(i.readInt())
    private fun text() = ByteArray(int()).let { i.readFully(it); String(it) }
    private fun put(v: Int) { o.write(v); o.write(v ushr 8); o.write(v ushr 16); o.write(v ushr 24) }

    /** Новый бой; false — судья не умеет играть такой колодой. */
    fun start(seed: Int, a: List<String>, b: List<String>): Boolean { o.write('R'.code); put(seed); for (n in a + b) { val z = n.toByteArray(); o.write(z.size); o.write(z) }; return read() }
    /** Облики (0 — обычная, 1 — эволюция, 2 — герой) и уровни карт, короля и башен для всех следующих боёв. */
    fun forms(f: Array<IntArray>, lv: Array<IntArray>, king: IntArray, towers: IntArray) { o.write('F'.code); for (s in 0..1) { f[s].forEach(::put); lv[s].forEach(::put); put(king[s]); put(towers[s]) } }
    /** Запомнить бой в месте [k] и вернуться к нему: так один миг можно продолжить по-разному. */ fun keep(k: Int) { o.write('K'.code); o.write(k) }
    fun back(k: Int): Boolean { o.write('B'.code); o.write(k); return read() }
    /** Оба ждут [n] решений подряд. */ fun idle(n: Int): Boolean { o.write('W'.code); put(n); return read() }
    /** Одно решение обеих сторон: четверть секунды боя. */
    fun step(a: Int, b: Int): Boolean { o.write('S'.code); put(a); put(b); return read() }
    private fun read(): Boolean { o.flush(); val s = i.read(); if (s < 0) throw EOFException("судья остановился"); if (s == 2) { why = text(); done = true; return false }
        done = s == 1; reward = Float.fromBits(int()); tick = int()
        for (k in 0..1) { val n = int(); val z = ByteArray(n * 4); i.readFully(z); obs[k].fill(0); ByteBuffer.wrap(z).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(obs[k], 0, n); i.readFully(open[k]) }
        return true }
    override fun close() { runCatching { o.close() }; p.destroy() }
}

/** Переводит номера судьи в наши и в номера модели GolemSmash: она училась на прошлой версии таблиц, и там всё пронумеровано иначе. */
class Words(val book: CardBook, smashNames: String, onnx: ByteArray, j: Judge) {
    private val old: List<String>; private val oldBuffs: List<String>
    /** Имя карты в таблицах игры по нашему номеру. */ val card = arrayOfNulls<String>(book.cards.size)
    /** Наша карта, наше войско, заклинание по номеру судьи; −1 — у нас такого нет. */ val cards = IntArray(j.names.size) { -1 }; val units = IntArray(j.names.size) { -1 }; val spells = IntArray(j.names.size) { -1 }; private val arrows = IntArray(j.names.size) { -1 }
    private val to = IntArray(j.names.size); private val toBuff = IntArray(j.buffs.size); val buffs = j.buffs
    init {
        // Словарь модели лежит в её же файле, в поле crforge.metadata.
        val key = "crforge.metadata".toByteArray(); var at = 0; while (!key.indices.all { onnx[at + it] == key[it] }) at++; at += key.size + 1
        var n = 0; var sh = 0; while (true) { val b = onnx[at++].toInt(); n = n or ((b and 127) shl sh); sh += 7; if (b >= 0) break }
        val v = org.json.JSONObject(String(onnx, at, n)).getJSONObject("vocabulary"); fun list(k: String) = v.getJSONArray(k).let { a -> List(a.length()) { a.getString(it) } }
        old = list("names"); oldBuffs = list("buff_names"); val ix = j.names.withIndex().associate { it.value to it.index }
        for (l in smashNames.lineSequence()) { val z = l.trim().split(' '); if (z.size < 3) continue; val name = old.getOrNull(z[2].toInt()) ?: continue; val id = ix[name] ?: continue
            when (z[0]) { "C" -> book.cardIx[z[1]]?.let { card[it] = name; if (cards[id] < 0) cards[id] = it }; "U" -> book.unitIx[z[1]]?.let { if (units[id] < 0) units[id] = it }; "S" -> book.cardIx[z[1]]?.let { spells[id] = it } } }
        // Эволюция и герой — то же войско под другим именем.
        for ((n, id) in ix) { if (units[id] >= 0) continue; val s = n.replace(Regex("(_EV1|Hero(_Base)?|_hero)$"), ""); if (s != n) { val u = when (s) { "SkeletonArmy" -> "Skeleton"; "MiniPekka" -> "MiniPekka"; else -> s }; (book.unitIx[u] ?: book.unitIx[u + "s"])?.let { units[id] = it } } }
        // Модель не знает Короля варваров и считает его Мегарыцарем, а судья знает.
        ix["BarbarianKing"]?.let { id -> book.cardIx["barbarian_king"]?.let { card[it] = "BarbarianKing"; cards[id] = it }; book.unitIx["BarbarianKing"]?.let { units[id] = it } }
        // Войска, которых нет среди карт: части составных карт и вторые обличья.
        for ((n, u) in mapOf("ThreeMusketeer_Rework_Character_2" to "ThreeMusk", "ThreeMusketeer_Rework_Character_3" to "ThreeMusk", "Graveyard_rework_Skeleton" to "Skeleton", "MergeMaiden_Mounted" to "SpiritEmpress", "BushGoblin" to "BushGoblin", "PhoenixEgg" to "PhoenixEgg", "SpearGoblin_Dummy" to "SpearGoblin", "VoodooHog" to "VoodooHog", "BrokenCannon" to "BrokenCannon", "GoblinDrillDig" to "GoblinDrill", "GoblinDemolisher_kamikaze_form" to "GoblinDemolisherRun")) { val i = ix[n] ?: continue; units[i] = book.unitIx[u] ?: continue }
        // Стрелы в полёте: чьи они.
        for (l in "TowerPrincessProjectile Princess_tower KingProjectile King_tower MusketeerProjectile Musketeer SpearGoblinProjectile SpearGoblin ArcherArrow Archer BabyDragonProjectile BabyDragon xbow_projectile Xbow SkeletonDragonProjectile SkeletonDragon BlowdartGoblinProjectile BlowdartGoblin LittlePrinceProjectile LittlePrince DartBarrellProjectile DartBarrell ice_wizardProjectile IceWizard TowerCannonball Cannon RascalGirlProjectile RascalGirl WitchProjectile Witch MovingCannonProjectile MovingCannon BombSkeletonProjectile Bomber chr_wizardProjectile Wizard LavaHoundProjectile LavaHound MinionSpit Minion ArcherQueenArrow ArcherQueen RoyalGiantProjectile RoyalGiant VoodooProjectile MotherWitch MegaMinionSpit MegaMinion MortarProjectile Mortar BombTowerProjectile BombTower Furnace_Rework_Projectile Furnace_rework".split(' ').chunked(2)) { val i = ix[l[0]] ?: continue; arrows[i] = if (l[1] == "Princess_tower") book.princess else if (l[1] == "King_tower") book.king else book.unitIx[l[1]] ?: continue }
        val back = old.withIndex().associate { it.value to it.index }; for (i in to.indices) to[i] = back[j.names[i]] ?: back[j.names[i].replace(Regex("(_EV1|Hero(_Base)?|_hero)$"), "")] ?: -1
        val bb = oldBuffs.withIndex().associate { it.value to it.index }; for (i in toBuff.indices) toBuff[i] = bb[j.buffs[i]] ?: -1 }

    private val rolls = mapOf("LogProjectileRolling" to "log", "LogProjectile" to "log", "BarbLogProjectileRolling" to "barb_barrel", "BarbLogProjectile" to "barb_barrel").mapNotNull { (n, c) -> j.names.indexOf(n).takeIf { it >= 0 }?.let { it to (book.cardIx[c] ?: -1) } }.toMap()
    /** Заклинание по номеру судьи: и то, что летит, и то, что катится. */ fun spell(i: Int) = rolls[i] ?: spells[i]
    /** Поле судьи в номерах модели. */
    fun smash(o: IntArray, z: IntArray) { o.copyInto(z); fun f(i: Int) { if (z[i] >= 0) z[i] = to[z[i]] }
        for (i in 7..10) f(i); f(19); for (i in 20..35) f(i); for (k in 0..3) f(65 + k * 4); f(101); f(107); for (k in 0..7) { f(116 + k * 9); f(117 + k * 9) }; for (i in 188..191) f(i)
        for (r in 0 until o[48].coerceIn(0, Smash.ROWS)) { val a = Smash.HEAD + r * Smash.ROW; f(a + 3); for (b in 0..2) { val q = a + 23 + b * 2; if (z[q] >= 0) z[q] = toBuff[z[q]] } } }

    /** Войско уже бьёт. [t] — сколько длится атака вместе с начальным зарядом, [load] — сколько осталось заряжать: по ним видно, когда следующий удар. */
    private fun swing(d: Duel, i: Int, t: Int, load: Int) { val m = d.u(i); d.busy[i] = true; val first = m.hit - m.load; val e = t / 1000f - m.load; d.focus[i] = maxOf(0f, e)
        d.cd[i] = (if (load > 0) load / 1000f + first else if (e < first) first - e else m.hit - (e - first) % m.hit).coerceIn(0f, m.hit) }

    /**
     * Переносит поле судьи в наш симулятор. Наш игрок всегда внизу, как и в глазах судьи. [foe] — карты соперника, которые уже видели; чего не видели — неизвестно.
     * [other] — поле глазами соперника: по нему узнаём его колоду целиком, это нужно только для сверки симуляторов.
     */
    fun fill(d: Duel, o: IntArray, seen: List<Int>, order: List<Int>, seed: Long, other: IntArray? = null) {
        val my = IntArray(8) { -1 }; var shut = 0
        for (i in 0..3) { val c = if (o[7 + i] >= 0) cards[o[7 + i]] else -1; if (c < 0) shut = shut or (1 shl i) else my[i] = c }
        if (o[19] >= 0) my[4] = cards[o[19]]; for (i in 0..2) if (o[189 + i] >= 0 && my[5 + i] < 0) my[5 + i] = cards[o[189 + i]]
        val rest = ArrayDeque((20..27).map { if (o[it] >= 0) cards[o[it]] else -1 }.filter { it >= 0 && it !in my }); for (i in intArrayOf(4, 5, 6, 7, 0, 1, 2, 3)) if (my[i] < 0) my[i] = rest.removeFirstOrNull() ?: 0
        val his: IntArray = if (other != null) IntArray(8).also { h -> val t = (listOf(7, 8, 9, 10, 19, 189, 190, 191).map { if (other[it] >= 0) cards[other[it]] else -1 }.filter { it >= 0 } + (20..27).map { if (other[it] >= 0) cards[other[it]] else -1 }.filter { it >= 0 }).distinct(); for (i in 0..7) h[i] = t.getOrElse(i) { 0 } }
        else { val back = order.takeLast(4); val t = (seen.filter { it !in back } + back).distinct().toMutableList(); var z = 0; while (t.size < 8) { if (z !in t) t += z; z++ }; IntArray(8) { t[it] } }
        d.start(my, his, seed); d.shut = shut; d.time = o[55] / 1000f; d.elixir[0] = o[2] / 10000f; d.elixir[1] = (if (other != null) other[2] else o[115]).coerceAtLeast(0) / 10000f; d.crowns[0] = o[4]; d.crowns[1] = o[5]
        for (q in 0..1) { val a = 36 + q * 6; fun t(k: Int, at: Int) { d.tower(q * 3 + k, if (o[at + 1] <= 0) 0f else d.u(q * 3 + k).hp * o[at] / o[at + 1]) }; t(2, a); t(0, a + 2); t(1, a + 4); d.awake[q] = d.hp[q * 3] <= 0f || d.hp[q * 3 + 1] <= 0f || d.hp[q * 3 + 2] < d.u(q * 3 + 2).hp }
        var late = 0; val at = HashMap<Int, Int>(); val rows = o[48].coerceIn(0, Smash.ROWS)
        for (r in 0 until rows) { val a = Smash.HEAD + r * Smash.ROW; val s = o[a + 2]; val x = o[a + 4] / 1000f; val y = 32f - o[a + 5] / 1000f
            if (o[a + 1] == 2) { val k = s * 3 + (if (o[a + 10] and 64 != 0) 2 else if (x < 9f) 0 else 1); at[o[a]] = k; if (o[a + 9] == 2) swing(d, k, o[a + 18], o[a + 19]) else d.cd[k] = o[a + 19] / 1000f + (d.u(k).hit - d.u(k).load); if (o[a + 10] and 256 != 0 && k % 3 == 2) d.awake[s] = true; continue }
            if (o[a + 1] != 1 || o[a + 6] == 0 || o[a + 3] < 0) continue; val u = units[o[a + 3]]; if (u < 0) continue
            // Куда идёт бур, судья не говорит — ждём, пока вылезет.
            if (o[a + 10] and 8 != 0 && o[a + 29] <= 0 && o[a + 30] <= 0) continue
            // Шахтёр под землёй: он уже решил, где выйдет.
            val deep = o[a + 10] and 8 != 0 && o[a + 29] >= 0; val ux = if (deep) o[a + 29] / 1000f else x; val uy = if (deep) 32f - o[a + 30] / 1000f else y; val dig = if (deep) kotlin.math.hypot(ux - x, uy - y) / 6f else 0f
            val i = d.seen(u, s, ux, uy, 1f, if (deep) dig + book.units[u].deploy else o[a + 17] / 1000f); if (i < 0) break; at[o[a]] = i; val m = d.u(i)
            // Пока щит соперника цел, судья скрывает здоровье под ним и ставит −1: значит, оно полное.
            d.hp[i] = if (o[a + 6] < 0) m.hp else o[a + 6].toFloat() * (if (o[a + 7] > 0) m.hp / o[a + 7] else 1f); d.shield[i] = if (o[a + 8] < 0) m.shield else o[a + 8].toFloat()
            if (o[a + 9] == 11) d.deploy[i] = m.deploy + .1f * ++late // ещё не вышел: судья выпускает отряд по одному
            if (m.spawn >= 0 && d.deploy[i] <= 0f) d.phase(i, m.life * (1f - d.hp[i] / m.hp))
            if (o[a + 9] == 2) swing(d, i, o[a + 18], o[a + 19]) else d.cd[i] = o[a + 19] / 1000f + (m.hit - m.load)
            if (o[a + 10] and 2048 != 0) d.run[i] = m.charge + .1f; if (o[a + 10] and 4 != 0) d.quiet[i] = m.invis + .1f
            d.rename(i, 1000 + o[a])
            for (b in 0..2) { val k = o[a + 23 + b * 2]; if (k < 0) continue; val left = o[a + 24 + b * 2].let { if (it < 0) 1f else it / 1000f }; val n = buffs[k].lowercase(); when { "stun" in n || "freeze" in n || "zap" in n -> d.stun[i] = left; "poison" in n -> { d.slowT[i] = left; d.slowV[i] = .15f }; "slow" in n || "ice" in n -> { d.slowT[i] = left; d.slowV[i] = .3f }; "rage" in n -> d.rage[i] = left } } }
        for (r in 0 until rows) { val a = Smash.HEAD + r * Smash.ROW; val i = at[o[a]] ?: continue; if (o[a + 1] in 1..2) at[o[a + 14]]?.let { d.target[i] = d.uid[it] } }
        for (r in 0 until rows) { val a = Smash.HEAD + r * Smash.ROW; if (o[a + 1] != 3 || o[a + 3] < 0) continue; val u = arrows[o[a + 3]]; if (u >= 0) at[o[a + 14]]?.let { d.arrow(u, o[a + 2], o[a + 4] / 1000f, 32f - o[a + 5] / 1000f, it) } }
        // Области: яд, ярость и прочее.
        for (r in 0 until rows) { val a = Smash.HEAD + r * Smash.ROW; if (o[a + 1] != 4 || o[a + 3] < 0) continue; val c = spells[o[a + 3]]; if (c < 0 || book.cards[c].life <= 0f) continue; val n = d.zn; d.cast(o[a + 2], book.cards[c], o[a + 4] / 1000f, 32f - o[a + 5] / 1000f); if (d.zn == n + 1) d.zt[n] = (book.cards[c].life - o[a + 31] / 1000f).coerceAtLeast(0f) }
        // Заклинания в полёте.
        for (r in 0 until rows) { val a = Smash.HEAD + r * Smash.ROW; if (o[a + 1] != 3 || o[a + 3] < 0 || o[a + 29] < 0) continue; val c = spells[o[a + 3]]; if (c < 0) continue; val n = d.pn; d.cast(o[a + 2], book.cards[c], o[a + 29] / 1000f, 32f - o[a + 30] / 1000f); if (d.pn == n + 1) { d.px[n] = o[a + 4] / 1000f; d.py[n] = 32f - o[a + 5] / 1000f } }
    }
}

/** Игрок за столом судьи: возвращает ход в его нумерации, 0 — ждать. */
interface Seat { fun act(j: Judge, s: Int): Int; fun reset() {} }
/** Номер хода: карта руки и точка нашего поля. Если клетка запрещена, берётся ближайшая разрешённая не дальше двух клеток. */
fun action(open: ByteArray, slot: Int, x: Float, y: Float): Int { val c = x.toInt().coerceIn(0, 17); val r = 31 - y.toInt().coerceIn(0, 31); var b = 0; var m = 9
    for (dr in -2..2) for (dc in -2..2) { if (c + dc !in 0..17 || r + dr !in 0..31) continue; val a = 1 + slot * 576 + (r + dr) * 18 + c + dc; val q = dr * dr + dc * dc; if (q < m && open[a] != 0.toByte()) { m = q; b = a } }; return b }

/** Модель GolemSmash: видит поле ровно таким, на каком училась. */
class SmashSeat(book: CardBook, private val w: Words, net: SmashNet, names: String, seed: Long) : Seat { private val m = Smash(book, net, names, seed)
    override fun act(j: Judge, s: Int): Int { w.smash(j.obs[s], m.obs); j.open[s].copyInto(m.open); val p = m.decide(0) ?: return 0; return action(j.open[s], p.slot, p.x, p.y) } }

/** Наш ИИ: поле судьи переносится в наш симулятор, в нём ИИ и просчитывает ходы, как на телефоне. */
class OurSeat(private val book: CardBook, private val w: Words, private val p: Player, private val seed: Long) : Seat {
    private val d = Duel(book); private var mem = Memory(book); private var count = 0; private var next = 0f; private var r = java.util.Random(seed)
    /** Сколько решений не удалось передать судье. */ var lost = 0; private set
    override fun reset() { mem = Memory(book); count = 0; next = 1f; r = java.util.Random(seed) }
    override fun act(j: Judge, s: Int): Int { val o = j.obs[s]
        while (count < o[114]) { val back = o[114] - count - 1; count++; if (back < 8) o[116 + back * 9].let { if (it >= 0) w.cards[it].let { c -> if (c >= 0) mem.played(c) } } }
        val t = o[55] / 1000f; if (t < next || o[53] > 0) return 0; next = t + p.every * (.7f + .6f * r.nextFloat())
        w.fill(d, o, mem.seen.toList(), mem.order, seed + o[0]); val el = d.elixir[0]; var k = (1f / Duel.DT).toInt(); while (k-- > 0 && !d.over) d.step(); if (d.over) return 0; d.elixir[0] = el
        val q = p.act(d, 0, mem.hand().takeIf { it.isNotEmpty() }) ?: return 0; if (q.slot < 0) return 0; val a = action(j.open[s], q.slot, q.x, q.y); if (a == 0) lost++; return a }
}
/** Ничего не делает: нужен для проверок. */
object Idle : Seat { override fun act(j: Judge, s: Int) = 0 }

/** Проводит бой до конца; 1 — победил нижний, 0 — верхний, 0,5 — ничья, −1 — судья отказался. */
fun bout(j: Judge, w: Words, seed: Int, a: IntArray, b: IntArray, pa: Seat, pb: Seat, see: ((Judge, Int, Int) -> Unit)? = null): Float {
    if (!j.start(seed, a.map { w.card[it]!! }, b.map { w.card[it]!! })) return -1f; pa.reset(); pb.reset()
    while (!j.done) { val x = pa.act(j, 0); val y = pb.act(j, 1); see?.invoke(j, x, y); if (!j.step(x, y)) return -1f }; return (j.reward + 1f) / 2f }

/** Поле судьи для серий и эволюции: версии играют в точном повторе игры, а не в нашем упрощённом. Случайных начальных условий у судьи нет, [mix] он не понимает. */
class JudgeRing(private val book: CardBook, exe: String, tables: String, names: String, onnx: ByteArray) : Ring {
    private val j = Judge(exe, tables); private val w = Words(book, names, onnx, j); private val d = Duel(book)
    override fun run(seed: Long, a: IntArray, b: IntArray, pa: Player, pb: Player, mix: Boolean, see: ((Duel) -> Unit)?): Result {
        val spent = FloatArray(2); val leaked = FloatArray(2); val killed = FloatArray(2); val acts = ArrayList<Act>(); var live = HashMap<Int, Int>(); var h = 17L; var sec = 1f
        val p = bout(j, w, ((seed xor (seed ushr 31)) and 0x7fffffff).toInt(), a, b, OurSeat(book, w, pa, seed * 2 + 1), OurSeat(book, w, pb, seed * 2 + 2)) { q, x, y ->
            for (s in 0..1) { val m = if (s == 0) x else y; if (q.obs[s][2] >= 100_000) leaked[s] += .25f / d.rate(q.obs[s][55] / 1000f)
                if (m in 1..2304) { val c = (m - 1) % 576; val k = w.cards[q.obs[s][7 + (m - 1) / 576].coerceAtLeast(0)]; if (k >= 0) { spent[s] += book.cards[k].cost; h = h * 31 + m + 131L * q.tick
                    var cx = c % 18 + .5f; var cy = 31.5f - c / 18; if (s == 1) { cx = 18f - cx; cy = 32f - cy }; acts += Act(q.tick / 2, s, k, cx, cy) } } }
            val o = q.obs[0]; val now = HashMap<Int, Int>(); for (r in 0 until o[48]) { val z = Smash.HEAD + r * Smash.ROW; if (o[z + 1] == 1 && o[z + 3] >= 0) { val u = w.units[o[z + 3]]; if (u >= 0) now[o[z]] = u * 2 + o[z + 2] } }
            for ((id, v) in live) if (id !in now) killed[1 - v % 2] += book.units[v / 2].worth; live = now
            if (see != null && o[55] / 1000f >= sec) { sec += 1f; w.fill(d, o, emptyList(), emptyList(), seed, q.obs[1]); see(d) } }
        check(p >= 0f) { "судья отказался: ${j.why.take(200)}" }
        val o = j.obs[0]; w.fill(d, o, emptyList(), emptyList(), seed, j.obs[1]); val res = Result(if (p > .5f) 0 else if (p < .5f) 1 else -2, o[55] / 1000f, h * 31 + j.tick); res.acts += acts
        for (s in 0..1) { res.crowns[s] = d.crowns[s]; res.spent[s] = spent[s]; res.leaked[s] = leaked[s]; res.killed[s] = killed[s]; var x = 0f; var f = 0f; for (i in 0..2) { f += d.u(s * 3 + i).hp; x += maxOf(0f, d.hp[s * 3 + i]) }; res.left[s] = x / f; res.damage[1 - s] = f - x }
        return res }
    override fun close() = j.close()
}
