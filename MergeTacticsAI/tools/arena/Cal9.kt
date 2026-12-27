import com.mergetacticsai.map.*
/** Недооценивает ли симулятор танков: 212 боёв с телефона (60 переписаны вручную, 152 из пачек 0.27.0 и 0.28.0). Печатает прогноз, исход и состав обеих сторон. */
object Cal9 { fun all(): List<Pair<Fact, String>> { val first = setOf("201946", "202515", "203548", "204325", "204842", "205620", "211002")
  val B = bats(java.io.File(".").list()!!.filter { it.startsWith("p_") || it.startsWith("p3_") || it.startsWith("p4_") }.sorted()).filter { it.own.size > 0 && it.foe.size > 0 }; val last = B.groupBy { it.m }.mapValues { it.value.maxOf { x -> x.rd } }
  return B.map { b -> Fact("m" + b.m.substringAfter("_") + "_" + b.rd, b.win || (b.m.substringAfter('_') in first && b.rd == last[b.m]), b.own, b.foe, IntArray(b.own.size) { 15 }, IntArray(b.foe.size) { 15 }) to b.mod } + facts().map { it to "" } }
 @JvmStatic fun main(a: Array<String>) { val L = all(); val out = java.io.File("cal9.csv").printWriter()
  for ((f, mod) in L) { val p = run3(f, 500, if (mod == "" ) .025f else 0f, 5) { u, _ -> if (mod == "Зелье роста") u.potion = true; if (mod == "Последний герой") u.lastHero = true }
   fun t(x: Team) = (0 until x.size).joinToString(" ") { S12.troops[x.unit[it]].id + x.star[it] }
   out.println("${f.key};${if (f.win) 1 else 0};$p;${t(f.own)};${t(f.foe)};$mod") }; out.close(); println("боёв ${L.size}") } }
