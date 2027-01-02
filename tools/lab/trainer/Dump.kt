import com.mergetacticsai.duel.*
import com.mergetacticsai.lab.*
import com.mergetacticsai.live.*
import java.io.File
/** Войска и карты для эволюции на Rust: номер в симуляторе, имя, наши признаки. */
object J63 { @JvmStatic fun main(z: Array<String>) { val names = File(J3.A + "live/smash_names.txt").readText(); val onnx = File(J3.A + "live/smash.onnx").readBytes(); val book = H.book; val j = Judge(J3.EXE, J3.TAB); val w = Words(book, names, onnx, j)
  File(z[0]).printWriter().use { o -> for (i in j.names.indices) { val q = w.units[i]; if (q < 0) continue; val u = book.units[q]
      o.println("U ${j.names[i]} ${u.name} %.3f %.0f %.3f %.2f %d %d %d %d %.2f".format(java.util.Locale.US, u.worth, u.hp + u.shield, u.speed, u.range, if (u.fly) 1 else 0, if (u.air) 1 else 0, if (u.bldOnly) 1 else 0, if (u.building) 1 else 0, u.aoe)) }
    for (c in book.cards) { val n = w.card[c.id] ?: continue; o.println("C $n ${c.key} ${c.cost} ${if (c.spell) 2 else if (c.kind == CardDef.Kind.BUILDING) 1 else 0} ${c.squads.firstOrNull()?.let { book.units[it.unit].name } ?: "-"} ${c.squads.sumOf { it.n }} %.0f %.2f %d".format(java.util.Locale.US, c.dmg, c.r, if (c.anywhere) 1 else 0)) }
    for ((n, d) in Host.DECKS) o.println("D ${n.replace(' ', '_')} ${d.split(" ").joinToString(" ") { w.card[book.cardIx.getValue(it)] ?: "?" }}") } ; j.close() } }
