package com.mergetacticsai.lab

import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.duel.Net
import java.util.Random
import java.util.concurrent.ThreadLocalRandom
import kotlin.math.sqrt

/** Размер одного круга эволюции. */
class Plan(val collect: Int, val pick: Int, val gate: Int, val kids: Int) { companion object { val PHONE = Plan(100, 20, 150, 4) } }

/** Чем кончился круг. */
class Round(val no: Int, val kid: Version?, val taken: Boolean, val why: String, val pick: Report?, val gate: Report?, val check: Report?)

/**
 * Круг эволюции: главная версия играет сама с собой и с простыми соперниками, на этих боях доучивается сеть и пробуются другие веса, лучший потомок
 * проходит ворота. Главную версию меняет только потомок, который дважды, на разных новых раскладах, обыграл её больше погрешности и ни одной колодой не стал играть заметно хуже.
 */
class Evolution(private val book: CardBook, private val store: Versions, private val plan: Plan = Plan.PHONE, private val threads: Int = 1, private val now: () -> Long = { 0L }, memory: Int = 60_000,
    /** Где меряются версии, если не в нашем симуляторе: в облаке это судья crsim. */ private val ring: (() -> Ring)? = null) {
    private val bank = Bank(memory); @Volatile private var stop = false; @Volatile private var live: Series? = null; private var games = 0
    /** Что делается сейчас: для экрана. */ @Volatile var stage = ""; private set; @Volatile var total = 0; private set
    val done get() = live?.done?.get() ?: 0; private var past = 0; /** Сколько боёв сыграно за всё время. */ val played get() = past + done
    fun cancel() { stop = true; live?.cancel() }

    fun fighter(v: Version): Fighter { val pool = ThreadLocal<Net?>(); return Fighter("v${v.id}", v.name) { seed -> VersionPlayer(book, v, pool.get() ?: v.brain().also { pool.set(it) }, seed) } }
    /** Та же версия, но думает то глубже, то мельче и иногда ошибается: на ровных боях двух одинаковых игроков сеть почти не учится. */
    private fun explorer(v: Version): Fighter { val pool = ThreadLocal<Net?>(); return Fighter("x${v.id}", v.name) { seed -> val r = Random(seed * 48271 + 11); r.nextInt()
        VersionPlayer(book, v, pool.get() ?: v.brain().also { pool.set(it) }, seed, com.mergetacticsai.duel.Ai.Level(3f + 2.5f * r.nextFloat(), 0, 1, (if (r.nextInt(3) == 0) 3f else 1f) * r.nextFloat(), .5f + .6f * r.nextFloat())) } }

    private fun play(what: String, a: Fighter, b: Fighter, pairs: Int, base: Long, mix: Boolean = false, see: Boolean = false): Report {
        past += done; live = null; stage = what; total = pairs * 2; val s = Series(book, a, b, pairs, base, mix = mix, threads = threads, wild = see, ring = ring?.takeIf { !see } ?: { Bout(book) }); live = s; if (stop) s.cancel()
        if (!see) return s.run()
        val got = Array(pairs * 2) { ArrayList<FloatArray>() }; val off = games; games += pairs * 2
        return s.run { d, g -> if (ThreadLocalRandom.current().nextInt(2) == 0) for (k in 0..1) got[g] += FloatArray(Net.N).also { Net.features(d, k, it) } }.also { s.each { g, t -> val w = t.result.winner; got[g].forEachIndexed { i, f -> bank.add(f, if (w < 0) .5f else if (w == i % 2) 1f else 0f, off + g) } } }
    }

    private fun mutate(p: Version, r: Random, k: Int): FloatArray { val w = p.weights.clone(); val s = floatArrayOf(.12f, .2f, .3f)[k % 3]
        for (i in w.indices) if (r.nextInt(3) == 0) w[i] = when (i) { 8 -> w[i]; 9 -> (w[i] + r.nextGaussian().toFloat() * .15f).coerceIn(0f, .9f); else -> (w[i] * (1f + r.nextGaussian().toFloat() * s)).coerceIn(.02f, 60f) }; return w }

    /** Один круг. Зёрна [seed] у каждого круга свои: на раскладах, где потомка выбирали, его не проверяем. */
    fun round(no: Int, seed: Long): Round {
        val top = store.best; val r = Random(seed); val a = fighter(top); fun out(why: String, k: Version? = null, p: Report? = null) = Round(no, k, false, why, p, null, null)
        val x = explorer(top); play("Собираю бои для учёбы", x, x, plan.collect / 2, seed + 1_000_000, mix = true, see = true); if (stop) return out("Остановлено")
        val kids = ArrayList<Version>(); val id = store.free()
        val net = top.net?.let { t -> stage = "Доучиваю сеть"; total = 0; val q = Trainer(t); val e = q.fit(bank, 3, .0004f, seed) { stop }; if (e[1] < e[0]) q.text() else null }
        for (k in 0 until plan.kids) { val w = if (k == 0 && net != null) top.weights.clone() else mutate(top, r, k); kids += Version(id, "Версия $id", top.id, now(), w, if (net != null && k % 2 == 0) net else top.net, top.horizon, top.replies, top.every, if (net != null && k % 2 == 0) (if (k == 0) "Доучена сеть" else "Доучена сеть, новые веса") else "Новые веса") }
        var best: Version? = null; var pick: Report? = null
        kids.forEachIndexed { k, v -> if (stop) return out("Остановлено"); val e = play("Отбор: потомок ${k + 1} из ${kids.size}", fighter(v), a, plan.pick, seed + 2_000_000); if (pick == null || e.score > pick!!.score) { best = v; pick = e } }
        val v = best!!; if (stop) return out("Остановлено"); if (pick!!.score <= 50f) return out("Ни один потомок не обыграл главную версию", v, pick)
        return judge(no, v, seed, pick)
    }

    /** Ворота: дважды на новых раскладах против главной и один раз против заводской. Только отсюда версия становится главной. */
    fun judge(no: Int, v: Version, seed: Long, pick: Report? = null): Round {
        val a = fighter(store.best); fun out(why: String, g: Report? = null, c: Report? = null, ok: Boolean = false) = Round(no, v, ok, why, pick, g, c)
        val g = play("Ворота: новые расклады", fighter(v), a, plan.gate, seed + 3_000_000); if (stop) return out("Остановлено", g)
        if (!g.better) return out(if (g.worse) "Слабее главной версии" else "Разница не больше погрешности", g)
        weak(g)?.let { return out("Хуже играет колодой «$it»", g) }
        val c = play("Повторная проверка на других раскладах", fighter(v), a, plan.gate, seed + 4_000_000); if (stop) return out("Остановлено", g, c)
        if (!c.better) return out("Повторная проверка не подтвердила", g, c)
        val f = play("Сравниваю с заводской", fighter(v), fighter(store.factory), plan.gate, FACTORY_SEED); if (stop) return out("Остановлено", g, c)
        v.score = f.score; v.error = f.error; v.bouts = f.games; if (f.worse) return out("Хуже заводской версии", g, c)
        if (store.get(v.id) == null) store.add(v) else store.update(v); store.promote(v.id); return out("Стала главной", g, c, true)
    }
    /** Колода, которой версия играет хуже главной больше чем на погрешность. Колод двенадцать, поэтому порог строже обычного: иначе каждая четвёртая хорошая версия вылетала бы из-за одной невезучей колоды. */
    private fun weak(r: Report): String? { for ((n, q) in r.byDeck) if (q[1] >= 12f) { val p = q[0] / q[1]; if (.5f - p > ONE_OF_12 * sqrt(.25f / q[1])) return n }; return null }
    companion object { private const val ONE_OF_12 = 2.87f; /** На этих раскладах все версии меряются с заводской, чтобы график силы был честным. */ const val FACTORY_SEED = 900_000_000L }
}
