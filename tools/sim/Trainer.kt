import com.mergetacticsai.map.*
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * Поиск сильных составов: составы соревнуются друг с другом (коэволюция), а не с случайными командами.
 * Каждый бой идёт со своими случайными допущениями ([Rules.random]).
 * Запуск: tools/sim/run.sh [млн боёв]. Результат — meta_s12.json и отчёт.
 */
class Stage(val name: String, val size: Int, val budget: Int, val maxStar: Int, val rounds: String, val ban: Set<String> = emptySet()) {
    val shop = S12.troops.indices.filter { !S12.troops[it].quest && S12.troops[it].id !in ban }
}

/** Бюджеты и размер команды по стадиям — допущения: официальной таблицы нет. */
val STAGES = listOf(
    Stage("early", 4, 16, 2, "1-3"),
    Stage("mid", 5, 32, 3, "4-6"),
    Stage("late", 6, 58, 3, "7+"),
    // Без войск, чьих карточек нет среди эталонов распознавания: бот их пока не узнаёт.
    Stage("late_known", 6, 58, 3, "7+", setOf("dark_prince", "goblins")),
    // Запасной вариант: урон П.Е.К.К.А. в источниках ненадёжен.
    Stage("late_no_pekka", 6, 58, 3, "7+", setOf("dark_prince", "goblins", "pekka")),
)
val battles = AtomicLong()
val threads = Runtime.getRuntime().availableProcessors()
val pool = Executors.newFixedThreadPool(threads)
val shop = S12.troops.indices.filter { !S12.troops[it].quest }

/** Сколько эликсира стоит войско со звёздами: копии минус +1 за каждое слияние. */
fun price(u: Int, star: Int): Int { val c = 1 shl (star - 1); return S12.troops[u].cost * c - (c - 1) }
fun price(t: Team) = t.unit.indices.sumOf { price(t.unit[it], t.star[it]) }

fun fits(t: Team, s: Stage) = price(t) <= s.budget && t.star.all { it <= s.maxStar }

/** Тратим остаток бюджета на звёзды в случайном порядке. */
fun spend(t: Team, s: Stage, r: Rng) {
    repeat(24) {
        val k = r.int(t.size)
        if (t.star[k] < s.maxStar) { t.star[k]++; if (price(t) > s.budget) t.star[k]-- }
    }
}

fun randomTeam(s: Stage, r: Rng): Team {
    while (true) {
        val u = LinkedHashSet<Int>(); while (u.size < s.size) u.add(s.shop[r.int(s.shop.size)])
        val c = LinkedHashSet<Int>()
        for (x in u) while (true) {
            val row = if (S12.troops[x].range > 1) 2 + r.int(2) else r.int(2)
            if (c.add(row * 5 + r.int(5))) break
        }
        val t = Team(u.toIntArray(), IntArray(s.size) { 1 }, c.toIntArray())
        if (fits(t, s)) { spend(t, s, r); return t }
    }
}

fun mutate(p: Team, s: Stage, r: Rng): Team {
    repeat(50) {
        val t = p.copy()
        repeat(1 + r.int(2)) {
            val k = r.int(t.size)
            when (r.int(5)) {
                0, 1 -> { val x = s.shop[r.int(s.shop.size)]; if (x !in t.unit) { t.unit[k] = x; t.star[k] = 1 } }
                2, 3 -> { val c = r.int(20); val o = t.cell.indexOf(c); if (o >= 0) t.cell[o] = t.cell[k]; t.cell[k] = c }
                else -> if (t.star[k] > 1) t.star[k]--
            }
        }
        if (fits(t, s)) { spend(t, s, r); return t }
    }
    return p.copy()
}

fun <A> par(items: List<A>, f: (A, Battle, Rng, Int) -> Float, seed: Long): FloatArray {
    val out = FloatArray(items.size)
    pool.invokeAll((0 until threads).map { w -> Callable {
        for (i in w until items.size step threads) out[i] = f(items[i], Battle(seed + i * 7919L), Rng(seed xor (i * 104729L)), i)
    } }).forEach { it.get() }
    return out
}

/** Средний результат против каждого из [foes]; место (верх/низ) в бою не важно — поле симметрично. */
fun score(ts: List<Team>, foes: List<Team>, reps: Int, seed: Long): FloatArray = par(ts, { t, b, _, _ ->
    var x = 0f; val rules = Rules()
    // Одинаковые допущения для всех сравниваемых составов: меньше шума.
    val rr = Rng(seed)
    for (f in foes) repeat(reps) { x += b.fight(t, f, rules.random(rr)) }
    battles.addAndGet(foes.size.toLong() * reps); x / (foes.size * reps)
}, seed)

/** Составы игроков и справочников (12-й сезон) для независимой проверки. */
val HUMAN = listOf(
    "Explosive Valk (mergetacticsbuild)" to listOf("mega_knight", "giant", "valkyrie", "archer_queen", "dark_prince", "archer"),
    "Dagger'S (mergetacticsbuild)" to listOf("golden_knight", "knight", "boss_bandit", "firecracker", "musketeer", "princess"),
    "Script v2.3 (mergetacticsbuild)" to listOf("mini_pekka", "knight", "mega_knight", "goblins", "musketeer", "magic_archer"),
    "Clanes (mergetacticsbuild)" to listOf("dark_prince", "valkyrie", "giant", "musketeer", "mega_knight", "archer"),
    "Empress 1 (mergetacticsbuild)" to listOf("valkyrie", "giant", "mega_knight", "firecracker", "mini_pekka", "boss_bandit"),
    "Empress 2 (mergetacticsbuild)" to listOf("mega_knight", "mini_pekka", "goblins", "boss_bandit", "firecracker", "spear_goblin"),
    "Seemeta #1" to listOf("archer", "giant", "musketeer", "golden_knight", "mega_knight", "dark_prince"),
    "Seemeta #2" to listOf("archer", "musketeer", "pekka", "archer_queen", "golden_knight", "dark_prince"),
    "Seemeta #3" to listOf("giant", "witch", "archer_queen", "mega_knight", "skeleton_king", "dark_prince"),
)

/** Ставит состав игрока честно: звёзды на тот же бюджет и лучшая из многих расстановок. */
fun tune(ids: List<String>, s: Stage, foes: List<Team>, seed: Long): Team {
    val r = Rng(seed); val u = ids.map { S12.index.getValue(it) }.toIntArray()
    val c = List(500) {
        val used = LinkedHashSet<Int>()
        for (x in u) while (true) { val row = if (S12.troops[x].range > 1) 2 + r.int(2) else r.int(2); if (used.add(row * 5 + r.int(5))) break }
        Team(u.clone(), IntArray(u.size) { 1 }, used.toIntArray()).also { spend(it, s, r) }
    }
    val sc = score(c, foes, 1, seed); return c[sc.indices.maxByOrNull { sc[it] }!!]
}

/** Равновесие (фиктивная игра): какая смесь составов устойчива, если соперники тоже подстраиваются. */
fun nash(m: Array<FloatArray>): FloatArray {
    val n = m.size; val cnt = FloatArray(n); val pay = FloatArray(n); var k = 0
    repeat(20000) { cnt[k]++; for (i in 0 until n) pay[i] += m[i][k]; k = pay.indices.maxByOrNull { pay[it] }!! }
    return FloatArray(n) { cnt[it] / 20000 }
}

fun label(t: Team) = t.unit.indices.sortedBy { t.cell[it] }.joinToString(", ") {
    "${S12.troops[t.unit[it]].id}${"*".repeat(t.star[it])}@${HexMap.label(HexCell(4 + t.cell[it] / 5, t.cell[it] % 5))}"
}

class Found(val stage: Stage, val teams: List<Team>, val win: FloatArray, val field: FloatArray, val share: FloatArray, val humans: List<Triple<String, Team, Float>>)

fun train(s: Stage, goal: Long, seed: Long): Found {
    val r = Rng(seed); val start = battles.get(); val runs = 4
    val finalists = ArrayList<Team>(); val hall = ArrayList<Team>()
    // Несколько независимых забегов: если разные старты приходят к одному, это не случайность.
    for (run in 0 until runs) {
        var popu = List(90) { randomTeam(s, r) }; val mine = ArrayList<Team>(); var g = 0
        while (battles.get() - start < goal * (run + 1) / runs * 8 / 10) {
            val foes = List(14) { popu[r.int(popu.size)] } + List(4) { randomTeam(s, r) } +
                List(minOf(22, hall.size)) { hall[r.int(hall.size)] }
            val sc = score(popu, foes, 1, seed + g * 31L + run * 100003L)
            // Не больше трёх вариантов одного набора войск: иначе население вырождается в копии.
            val per = HashMap<String, Int>()
            val best = popu.indices.sortedByDescending { sc[it] }.map { popu[it] }.filter { per.merge(it.key(), 1, Int::plus)!! <= 3 }.take(24)
            hall.add(best[0]); hall.add(best[1 + r.int(3)]); if (hall.size > 400) hall.subList(0, 100).clear()
            mine.addAll(best.take(3)); if (mine.size > 90) mine.subList(0, 30).clear()
            popu = best + List(56) { mutate(best[minOf(r.int(24), r.int(24))], s, r) } + List(10) { randomTeam(s, r) }
            g++
        }
        finalists.addAll(mine.takeLast(45)); finalists.addAll(popu.take(15))
        println("  ${s.name}, забег ${run + 1}: поколений $g")
    }
    val foes = hall.takeLast(80)
    val sc = score(finalists, foes, 2, seed + 5)
    val top = finalists.indices.sortedByDescending { sc[it] }.map { finalists[it] }.distinctBy { it.key() }
        // Отличие хотя бы на два войска, чтобы боту было из чего выбирать.
        .fold(ArrayList<Team>()) { acc, t -> if (acc.size < 16 && acc.all { a -> a.unit.count { it in t.unit } <= s.size - 2 }) acc.add(t); acc }
    val reps = 120
    val m = Array(top.size) { i -> score(listOf(top[i]), top, reps, seed + 900) }.map { it[0] }
    val matrix = Array(top.size) { FloatArray(top.size) { 0.5f } }
    par(top.indices.toList(), { i, b, rr, _ ->
        val rules = Rules()
        for (j in top.indices) if (j != i) { var x = 0f; repeat(reps) { x += b.fight(top[i], top[j], rules.random(rr)) }; matrix[i][j] = x / reps }
        battles.addAndGet(reps.toLong() * (top.size - 1)); 0f
    }, seed + 77)
    val sym = Array(top.size) { i -> FloatArray(top.size) { j -> if (i == j) .5f else (matrix[i][j] + 1 - matrix[j][i]) / 2 } }
    val hs = if (s.size == 6) HUMAN.map { (n, ids) -> val t = tune(ids, s, foes, seed + n.hashCode()); Triple(n, t, 0f) } else emptyList()
    // Честная проверка: против составов игроков, на которых ИИ не учился.
    val exam = if (hs.isNotEmpty()) hs.map { it.second } else List(200) { randomTeam(s, r) }
    val win = score(top, exam, if (hs.isNotEmpty()) 150 else 5, seed + 4242)
    val hw = if (hs.isNotEmpty()) score(hs.map { it.second }, top + exam, 40, seed + 999) else FloatArray(0)
    return Found(s, top, win, FloatArray(top.size) { i -> sym[i].average().toFloat() }, nash(sym), hs.mapIndexed { i, h -> Triple(h.first, h.second, hw[i]) }).also {
        println("  проверка поля: среднее ${"%.2f".format(m.average())} (против самих себя)")
    }
}

fun main(args: Array<String>) {
    val total = ((args.getOrNull(0)?.toDoubleOrNull() ?: 1.0) * 1_000_000).toLong()
    val t0 = System.currentTimeMillis()
    val found = STAGES.mapIndexed { i, s -> train(s, total * listOf(10, 10, 30, 25, 25)[i] / 100, 12345L + i * 1000 + (args.getOrNull(1)?.toLong() ?: 0L)) }
    val js = StringBuilder("{\n \"season\": 12,\n \"battles\": BATTLES,\n \"note\": \"Результат симулятора, с настоящей игрой не сверен\",\n \"teams\": [\n")
    val rows = ArrayList<String>()
    for (f in found) {
        println("\n== ${f.stage.name}: раунды ${f.stage.rounds}, ${f.stage.size} войск, ${f.stage.budget} эликсира")
        for (i in f.teams.indices.sortedByDescending { f.field[it] + f.share[it] }) {
            println("среди лучших ${"%.0f".format(f.field[i] * 100)}%, экзамен ${"%.0f".format(f.win[i] * 100)}%, мета ${"%.0f".format(f.share[i] * 100)}%  ${label(f.teams[i])}")
            val t = f.teams[i]
            rows += "  {\"stage\": \"${f.stage.name}\", \"win\": ${"%.3f".format(java.util.Locale.US, f.win[i])}, \"field\": ${"%.3f".format(java.util.Locale.US, f.field[i])}, \"meta\": ${"%.3f".format(java.util.Locale.US, f.share[i])}, \"units\": [" +
                t.unit.indices.joinToString(", ") { k -> "{\"id\": \"${S12.troops[t.unit[k]].id}\", \"stars\": ${t.star[k]}, \"row\": ${4 + t.cell[k] / 5}, \"col\": ${t.cell[k] % 5}}" } + "]}"
        }
        for (h in f.humans.sortedByDescending { it.third }) println("   игроки ${"%.0f".format(h.third * 100)}%  ${h.first}")
    }
    // Полезность каждого войска: как меняется результат финальных составов при его наличии.
    val late = found[2]; val r = Rng(99)
    val sample = List(6000) { randomTeam(late.stage, r) }; val sc = score(sample, late.teams, 1, 777); val avg = sc.average()
    println("\n== Войска (поздняя игра, случайные составы против лучших), отклонение от среднего")
    val val1 = shop.map { u -> val x = sample.indices.filter { u in sample[it].unit }.map { sc[it].toDouble() }.average() - avg; S12.troops[u].id to x }.sortedByDescending { it.second }
    println(val1.joinToString("\n") { "%+.1f  %s".format(it.second * 100, it.first) })
    println("== Свойства (от 2 разных войск)")
    println(S12.T.values().map { t ->
        t.name to sample.indices.filter { i -> sample[i].unit.count { S12.troops[it].a == t || S12.troops[it].b == t } >= 2 }.map { sc[it].toDouble() }.average() - avg
    }.sortedByDescending { it.second }.joinToString("\n") { "%+.1f  %s".format(it.second * 100, it.first) })
    js.append(rows.joinToString(",\n")).append("\n ],\n \"troops\": {")
        .append(val1.joinToString(", ") { "\"${it.first}\": ${"%.3f".format(java.util.Locale.US, it.second)}" }).append("}\n}\n")
    File(args.getOrNull(2) ?: "app/src/main/assets/meta_s12.json").writeText(js.toString().replace("BATTLES", battles.get().toString()))
    println("\nВсего боёв: ${battles.get()}, секунд: ${(System.currentTimeMillis() - t0) / 1000}")
    pool.shutdown()
}
