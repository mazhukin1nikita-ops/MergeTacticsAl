package com.mergetacticsai.strategy

/** Войско для расстановки перед боем. ref — номер клетки или слота скамейки, score — сила (цена, звёзды, сборка). */
data class LineUnit(val ref: Int, val onField: Boolean, val id: String?, val stars: Int, val score: Int, val goblin: Boolean)

/** Кого поставить: [bench] — слот скамейки, [victim] — клетка поля, которую надо освободить (null — место есть). */
data class LineSwap(val bench: Int, val victim: Int?)

/** Кто выходит в бой: самые сильные, а в первых раундах — обязательно [goblins] разных гоблина ради их свойства. */
object LineUp {
    fun next(units: List<LineUnit>, cap: Int, goblins: Int): LineSwap? {
        if (cap <= 0) return null
        val order = units.sortedWith(compareBy({ -it.score }, { !it.onField }))
        val best = order.take(cap).toMutableList()
        fun kinds() = best.filter { it.goblin }.mapNotNull { it.id }.distinct()
        while (kinds().size < goblins) {
            val add = order.firstOrNull { it.goblin && it.id != null && it.id !in kinds() && it !in best } ?: break
            // 2★ и выше ради свойства не снимаем.
            val out = best.lastOrNull { it.stars < 2 && (!it.goblin || best.count { b -> b.id == it.id } > 1) } ?: break
            best.remove(out); best.add(add)
        }
        val put = best.filter { !it.onField }.maxByOrNull { it.score } ?: return null
        if (units.count { it.onField } < cap) return LineSwap(put.ref, null)
        val out = units.filter { it.onField && it !in best && it.stars < 3 }.minByOrNull { it.score } ?: return null
        return LineSwap(put.ref, out.ref)
    }
}
