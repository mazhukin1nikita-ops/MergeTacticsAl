package com.mergetacticsai.live

import com.mergetacticsai.duel.CardBook
import kotlin.math.hypot

/**
 * Товарищи по отряду. Четыре Королевских кабана у башни сбиваются в кучу, и сеть отмечала двух: просчёт ждал слабого удара и стоял с полным эликсиром,
 * а башня теряла половину здоровья (бой 01.01, 09:45). Значок уровня над каждым при этом виден. Лишний значок рядом с войском из отряда — его товарищ.
 * Больше, чем ставит карта, не добавляем. Мелкими толпами — скелетами, мышами, гоблинами — занят LiveCore.swarm.
 */
class Pack(book: CardBook, little: (Int) -> Boolean = { false }) {
    /** Войско, которое карта ставит отрядом от двух до шести, → сколько их. */
    val size: Map<Int, Int> = HashMap<Int, Int>().also { m -> for ((i, n) in Names.UNITS.withIndex()) { if (little(i) || n == "hog") continue; val u = Names.sim(n)?.let { book.unitIx[it] } ?: continue; val k = book.cards.flatMap { c -> c.squads }.filter { it.unit == u }.maxOfOrNull { it.n } ?: 0; if (k in 2..6) m[i] = k } }
    private fun top(n: FloatArray): Int { var b = 0; for (i in n.indices) if (n[i] > n[b]) b = i; return b }
    /** [l] — отметки глаз, [orphans] — значки соперника, которым не досталось войска: клетка и здоровье. [wide] — как далеко отряд тянется от одного к соседнему. */
    fun fill(l: List<Spot>, orphans: List<FloatArray>, wide: Float): List<Spot> { if (orphans.isEmpty()) return l
        var out: ArrayList<Spot>? = null; val free = ArrayList(orphans); val seen = l.filter { it.side == 1 && it.mark > 0 }
        for (u in seen.map { top(it.name) }.toSet()) { val most = size[u] ?: continue; val herd = seen.filter { top(it.name) == u }.toMutableList()
            while (herd.size < most) { var best = wide; var at: FloatArray? = null; var by: Spot? = null
                for (q in free) { if (l.any { hypot(q[0] - it.x, q[1] - it.y) < .3f }) continue; for (s in herd) { val d = hypot(q[0] - s.x, q[1] - s.y); if (d < best) { best = d; at = q; by = s } } }
                val q = at ?: break; free.remove(q); val n = Spot(1, q[0], q[1], .6f, by!!.name, 1, false, q[2], by.odd); (out ?: ArrayList(l).also { out = it }) += n; herd += n } }
        return out ?: l }
}
