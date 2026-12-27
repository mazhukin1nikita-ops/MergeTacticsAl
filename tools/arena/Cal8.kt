import com.mergetacticsai.map.*
/** Прогноз на 10 каток с телефона (0.27.0), которые ни в одной настройке не участвовали. */
object Cal8 { @JvmStatic fun main(a: Array<String>) { val first = setOf("201946", "202515", "203548", "204325", "204842", "205620", "211002"); val B = bats(java.io.File("tools/arena/phone27").list()!!.sorted().map { "tools/arena/phone27/$it" }); val last = B.groupBy { it.m }.mapValues { it.value.maxOf { x -> x.rd } }
 val F = B.map { b -> val w = b.win || (b.m.takeLast(6) in first && b.rd == last[b.m]); Fact("m1_${b.rd}", w, b.own, b.foe, IntArray(b.own.size) { 15 }, IntArray(b.foe.size) { 15 }) }
 val P = F.mapIndexed { i, f -> run3(f, 500, 0f, 5) { u, _ -> if (B[i].mod == "Зелье роста") u.potion = true; if (B[i].mod == "Последний герой") u.lastHero = true } }
 println("все: " + score(F, P)); for (r in 1..8) { val ix = F.indices.filter { F[it].rd == r }; println("р$r: ждали %.0f%%, выиграли %d из %d".format(100 * ix.map { P[it] }.average(), ix.count { F[it].win }, ix.size)) } 
 val L = facts(); println("прежние 60: " + score(L, L.map { run3(it, 400, .025f) })) } }
