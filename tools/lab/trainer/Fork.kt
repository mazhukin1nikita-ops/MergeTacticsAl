import com.mergetacticsai.duel.*
import com.mergetacticsai.lab.*
import com.mergetacticsai.live.*
import java.io.File
import java.lang.reflect.*
import java.util.*
import java.util.concurrent.atomic.*
/** Полная копия игрока вместе с памятью: нужна, чтобы один и тот же миг продолжить по-разному. Книга карт и сети общие. */
object Twin { private val un = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe").also { it.isAccessible = true }.get(null) as sun.misc.Unsafe
 private val fs = java.util.concurrent.ConcurrentHashMap<Class<*>, List<Field>>()
 private fun fields(c: Class<*>) = fs.getOrPut(c) { val l = ArrayList<Field>(); var k: Class<*>? = c; while (k != null && k != Any::class.java) { for (f in k.declaredFields) if (!Modifier.isStatic(f.modifiers)) { f.isAccessible = true; l += f }; k = k.superclass }; l }
 private fun same(x: Any) = x is String || x is Number && x !is AtomicLong && x !is AtomicInteger || x is Boolean || x is Char || x is Enum<*> || x is Class<*> || x is CardBook || x is UnitDef || x is CardDef || x is Squad || x is Words || x is Judge || x is SmashNet || x is Function<*> || x is Decks || x is Regex || x.javaClass.isHidden || x.javaClass.isSynthetic || x.javaClass.name.startsWith("kotlin.U") || x is Places || x is Champ || x is Heroes || x is Thread || x is ClassLoader
 @Suppress("UNCHECKED_CAST") fun <T : Any> of(x: T): T = go(x, IdentityHashMap()) as T
 private fun go(x: Any?, m: IdentityHashMap<Any, Any>): Any? { if (x == null || same(x)) return x; m[x]?.let { return it }; val c = x.javaClass
  if (c.isArray) { if (c.componentType.isPrimitive) { val n = java.lang.reflect.Array.getLength(x); val y = java.lang.reflect.Array.newInstance(c.componentType, n); System.arraycopy(x, 0, y, 0, n); m[x] = y; return y }; val a = x as kotlin.Array<Any?>; val y = java.lang.reflect.Array.newInstance(c.componentType, a.size) as kotlin.Array<Any?>; m[x] = y; for (i in a.indices) y[i] = go(a[i], m); return y }
  if (x is HashMap<*, *>) { val y = if (x is LinkedHashMap<*, *>) LinkedHashMap<Any?, Any?>() else HashMap<Any?, Any?>(); m[x] = y; for ((k, v) in x) y[go(k, m)] = go(v, m); return y }
  if (x is HashSet<*>) { val y = if (x is LinkedHashSet<*>) LinkedHashSet<Any?>() else HashSet<Any?>(); m[x] = y; for (k in x) y += go(k, m); return y }
  val y = un.allocateInstance(c); m[x] = y
  for (f in fields(c)) { val o = un.objectFieldOffset(f); when (f.type) { java.lang.Integer.TYPE -> un.putInt(y, o, un.getInt(x, o)); java.lang.Float.TYPE -> un.putFloat(y, o, un.getFloat(x, o)); java.lang.Boolean.TYPE -> un.putBoolean(y, o, un.getBoolean(x, o)); java.lang.Long.TYPE -> un.putLong(y, o, un.getLong(x, o)); java.lang.Double.TYPE -> un.putDouble(y, o, un.getDouble(x, o)); java.lang.Byte.TYPE -> un.putByte(y, o, un.getByte(x, o)); java.lang.Short.TYPE -> un.putShort(y, o, un.getShort(x, o)); java.lang.Character.TYPE -> un.putChar(y, o, un.getChar(x, o)); else -> un.putObject(y, o, go(un.getObject(x, o), m)) } }
  return y } }
/** Раздача против тренера по записям с обликами, как на телефоне. */
class Table(val j: Judge, val w: Words, val gn: SmashNet, val names: String, val my: IntArray) { val book = w.book
 fun start(k: Int, base: Long, way: String, coach: String): Triple<PhoneSeat, Seat, Int>? { val db = J47.VS!![(k / 2) % J47.VS.size]; val s = k % 2; val sd = base * 1000 + k * 2 + 1; val y = H.Way(way); val q = coach.split(':')
  val me = PhoneSeat(book, w, { x -> Brain(book, y.text, my, null, y.lv, x, Smash(book, gn, names, x).also { it.heat = .25f }).also { it.trust = y.k("tr", 0f); y.tune(it) } }, sd, y.k("rec", .87f), y.k("false", .02f), y.k("name", .92f), y.k("jit", .3f), y.k("fps", 5.5f), y.k("lag", .27f), y.k("told", 1.5f), y.k("wait", 0f), y.k("bar", .8f), y.k("from", 4f), y.k("gap", 0f), SwapNet(gn), 0, y.k("air", 0f))
  val he = Coach2Seat(book, w, sd + 1, q.getOrElse(1) { "1" }.toFloat(), q.getOrElse(2) { ".88" }.toFloat(), q.getOrElse(3) { ".4" }.toFloat())
  val fa = IntArray(8) { when (book.cards[my[it]].key) { "skeletons", "cannon", "knight" -> 1; "musketeer" -> 2; else -> 0 } }; val fb = if (System.getProperty("mirror") != null) fa else IntArray(8) { val n = book.cards[db[it]].key; if (n == "royal_hogs") 1 else if (n == "valkyrie" && db.any { z -> book.cards[z].key == "royal_giant" }) 2 else 0 }
  val la = IntArray(8) { if (book.cards[my[it]].key == "cannon") 9 else 11 }; val lb = IntArray(8) { 11 }
  j.forms(if (s == 0) arrayOf(fa, fb) else arrayOf(fb, fa), if (s == 0) arrayOf(la, lb) else arrayOf(lb, la), intArrayOf(11, 11), intArrayOf(11, 11))
  if (!j.start((base + k).toInt(), (if (s == 0) my else db).map { w.card[it]!! }, (if (s == 0) db else my).map { w.card[it]!! })) return null
  me.reset(); he.reset(); return Triple(me, he, s) }
 fun hp(s: Int): FloatArray { val o = j.obs[s]
  return FloatArray(6) { i -> o[36 + i * 2].toFloat() / maxOf(1, o[37 + i * 2]) } }
 /** Насколько бой лучше для меня: башни, за упавшую боковую ещё полбашни. */
 fun score(s: Int): Float { val h = hp(s)
  fun side(a: Int): Float = h[a] * 1.5f + h[a + 1] + h[a + 2] + .5f * ((if (h[a + 1] > 0f) 1 else 0) + (if (h[a + 2] > 0f) 1 else 0))
  return side(0) - side(3) } }
/** Проверка копии и ветвления у кнопки: нажать сейчас или не нажимать. */
object J55 { val REAL = System.getProperty("aim") == "2"; val AIM = REAL || System.getProperty("aim") == "1"; private val rule by lazy { Heroes(H.book) }; private val all by lazy { IntArray(H.book.cards.size) { it } }; fun worthy(d: Duel, q: Int): Boolean { if (REAL) return rule.want(d, all) != null; val x = d.x[q]; val y = d.y[q] - 2.5f; fun to(i: Int, a: Float, b: Float) = if (d.hp[i] > 0f) Math.hypot((x - a).toDouble(), (y - b).toDouble()) else 99.0
  val m = minOf(to(3, 3.5f, 6.5f), to(4, 14.5f, 6.5f), to(5, 9f, 3f)); val e = (6 until d.n).filter { d.side[it] == 1 && d.hp[it] > 0f && !d.u(it).building && Math.hypot((d.x[it] - x).toDouble(), (d.y[it] - y).toDouble()) < 4.5 }.sumOf { (d.u(it).worth * (.3f + .7f * d.hp[it] / d.u(it).hp)).toDouble() }; return m < 6.5 || e >= 3.0 }
  @JvmStatic fun main(z: kotlin.Array<String>) { val n = z[0].toInt(); val base = z[1].toLong(); val way = z[2]; val coach = z[3]; val W = z[4].toFloat(); val rate = z[5].toFloat(); Brain.STRICT = false; Brain.DIAL = false
  val names = File(J3.A + "live/smash_names.txt").readText(); val onnx = File(J3.A + "live/smash.onnx").readBytes(); val book = H.book; val j = Judge(J3.EXE, J3.TAB); val w = Words(book, names, onnx, j); val gn = OrtSmash(onnx, 1); val my = J47.my; val t = Table(j, w, gn, names, my); val out = File(z[6]).printWriter(); val test = z.getOrNull(7) == "test"; val r = Random(base)
  for (k in 0 until n) { val (me, he, s) = t.start(k, base, way, coach) ?: continue; var wait = 0f
   while (!j.done) { val o = j.obs[s]; val now = o[55] / 1000f
    if (test && Math.abs(now - 60f) < .1f || !test && j.open[s][2305] != 0.toByte() && now >= wait && r.nextFloat() < rate) { j.keep(0); val m0 = Twin.of(me); val h0 = Twin.of(he); val el = o[2] / 10000f; val s0 = t.score(s); val d = Duel(book); w.fill(d, o, emptyList(), emptyList(), 5L); val q = (6 until d.n).firstOrNull { d.side[it] == 0 && d.hp[it] > 0f && d.u(it).name == "Musketeer" }; if (!test && AIM && (q == null || !worthy(d, q))) { wait = now; val x = me.act(j, s); val y = he.act(j, 1 - s); if (!(if (s == 0) j.step(x, y) else j.step(y, x))) break; continue }
     fun run(press: Boolean): FloatArray { val a = Twin.of(m0); val b = Twin.of(h0); if (!j.back(0)) return floatArrayOf(0f, 0f); var first = press; val end = now + W; var mid = Float.NaN; while (!j.done && j.obs[s][55] / 1000f < end) { var x = a.act(j, s); if (first) { x = 2305; first = false }; val y = b.act(j, 1 - s); if (!(if (s == 0) j.step(x, y) else j.step(y, x))) break; if (mid.isNaN() && j.obs[s][55] / 1000f >= now + 12f) mid = t.score(s) }; return floatArrayOf(t.score(s), if (mid.isNaN()) t.score(s) else mid, j.obs[s][2] / 10000f) }
     val no = run(false); if (test) { val no2 = run(false); println("бой $k копия: ${no.toList()} ${no2.toList()}") } else { val yes = run(true); if (q != null) { val tx = d.x[q]; val ty = d.y[q] - 2.5f; fun near(R: Float, f: (Int) -> Boolean = { true }) = (6 until d.n).filter { d.side[it] == 1 && d.hp[it] > 0f && !d.u(it).building && Math.hypot((d.x[it] - tx).toDouble(), (d.y[it] - ty).toDouble()) < R && f(it) }
        fun worth(l: List<Int>) =
         l.sumOf { (d.u(it).worth * (.3f + .7f * d.hp[it] / d.u(it).hp)).toDouble() }
        out.println("%d %.2f %.1f %.1f %.1f %.2f %.2f %.2f %.2f %.2f %d %.2f %.2f %.3f %.3f %.3f %.3f %.2f %.2f %.2f %.2f".format(Locale.US, k, now, el, tx, ty, d.hp[q] / d.u(q).hp, worth(near(4f)), worth(near(6f)), worth(near(9f)), worth(near(6f) { d.u(it).fly }), near(6f).size, worth(near(6f) { d.u(it).hp < 600f }), (6 until d.n).filter { d.side[it] == 0 && d.hp[it] > 0f && it != q }.sumOf { d.u(it).worth.toDouble() }, no[0] - s0, yes[0] - s0, no[1] - s0, yes[1] - s0, no[2], yes[2], t.hp(s)[1], minOf(if (d.hp[3] > 0f) Math.hypot(tx - 3.5, ty - 6.5) else 99.0, if (d.hp[4] > 0f) Math.hypot(tx - 14.5, ty - 6.5) else 99.0, Math.hypot(tx - 9.0, ty - 3.0)))); out.flush() } }
     j.back(0); wait = now + (if (REAL) 14f else 1.5f) }
    val x = me.act(j, s); val y = he.act(j, 1 - s); if (!(if (s == 0) j.step(x, y) else j.step(y, x))) break }
   if (test) println("бой $k конец: ${t.score(s)}") }
  out.close(); System.exit(0) } }
/** Сравнение двух настроек по одному решению: как только они расходятся, бой ветвится, и дальше обе ветви играет прежняя настройка. */
object J56 { @JvmStatic fun main(z: kotlin.Array<String>) { val n = z[0].toInt(); val base = z[1].toLong(); val way = z[2]; val coach = z[3]; val W = z[4].toFloat(); val rate = z[5].toFloat(); val alts = z.drop(7); Brain.STRICT = false; Brain.DIAL = false
  val names = File(J3.A + "live/smash_names.txt").readText(); val onnx = File(J3.A + "live/smash.onnx").readBytes(); val book = H.book; val j = Judge(J3.EXE, J3.TAB); val w = Words(book, names, onnx, j); val gn = OrtSmash(onnx, 1); val t = Table(j, w, gn, names, J47.my); val out = File(z[6]).printWriter(); val r = Random(base); val y0 = H.Way(way); val ya = alts.map { H.Way(way + it) }
  for (k in 0 until n) { val (me, he, s) = t.start(k, base, way, coach) ?: continue; val wait = FloatArray(alts.size); val seen = IntArray(alts.size); var steps = 0
   while (!j.done) { val now = j.obs[s][55] / 1000f; steps++; val a = alts.indices.map { q -> if (now < wait[q] || me.plan != null) null else Twin.of(me).also { ya[q].tune(it.brain) } }; val xa = a.map { it?.act(j, s) ?: 0 }; val before = me.plan; val x = me.act(j, s); val y = he.act(j, 1 - s); val mine = me.plan
    val fork = ArrayList<Int>(); if (before == null && x == 0) for (q in a.indices) { val p = a[q]?.plan; if (a[q] == null || xa[q] != 0) continue; val same = p == null && mine == null || p != null && mine != null && p.card.id == mine.card.id && Math.hypot((p.x - mine.x).toDouble(), (p.y - mine.y).toDouble()) < .7; if (!same) { seen[q]++; if (r.nextFloat() < rate) fork += q } }
    val h0 = if (fork.isNotEmpty()) Twin.of(he) else null; val m0 = if (fork.isNotEmpty()) Twin.of(me) else null
    if (!(if (s == 0) j.step(x, y) else j.step(y, x))) break
    if (fork.isNotEmpty() && !j.done) { j.keep(0); val s0 = t.score(s)
     fun run(p: PhoneSeat, h: Seat): FloatArray { if (!j.back(0)) return floatArrayOf(0f, 0f); val end = now + W; var mid = Float.NaN; while (!j.done && j.obs[s][55] / 1000f < end) { val c = p.act(j, s); val e = h.act(j, 1 - s); if (!(if (s == 0) j.step(c, e) else j.step(e, c))) break; if (mid.isNaN() && j.obs[s][55] / 1000f >= now + 12f) mid = t.score(s) }; return floatArrayOf(t.score(s), if (mid.isNaN()) t.score(s) else mid) }
     val no = run(Twin.of(m0!!), Twin.of(h0!!)); for (q in fork) { val p = a[q]!!; val pl = p.plan; y0.tune(p.brain); val yes = run(p, Twin.of(h0)); wait[q] = now + 2f
       out.println("%d %d %.1f %s %s %.3f %.3f".format(Locale.US, q, k, now, pl?.let { "${it.card.key}@${it.x.toInt()},${it.y.toInt()}" } ?: "-", mine?.let { "${it.card.key}@${it.x.toInt()},${it.y.toInt()}" } ?: "-", yes[0] - no[0], yes[1] - no[1])) }; out.flush(); j.back(0) } }
   out.println("# $k ${seen.joinToString(" ")} $steps"); out.flush() }
  out.close(); System.exit(0) } }
