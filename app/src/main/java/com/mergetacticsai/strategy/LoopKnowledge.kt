package com.mergetacticsai.strategy

import com.mergetacticsai.data.CatalogItem
import com.mergetacticsai.data.KnownCards
import com.mergetacticsai.data.Troop

/** Что бот знает: войска, правила выбора пользователя (TroopPolicy), изученные карточки и свойства. */
class LoopKnowledge(
    val troops: Map<String, Troop>,
    val policy: TroopPolicy,
    val known: KnownCards,
    val traits: List<CatalogItem>,
    val matcher: com.mergetacticsai.vision.CardMatcher? = null,
    val placeSel: Set<String> = emptySet(),
    /** Сильные составы сезона, найденные на симуляторе: бот берёт их, если игрок сам ничего не выбрал. */
    val meta: List<MetaTeam> = emptyList(),
    /** Узнаёт войска по фигуркам на поле и скамейке. null — файла нет, бот работает по памяти и окнам войск. */
    val eyes: com.mergetacticsai.vision.UnitEyes? = null,
    /** То же для войск соперника: они стоят лицом к нам, и глаза, обученные на своих, ошибались в каждом третьем. */
    val foeEyes: com.mergetacticsai.vision.UnitEyes? = null,
) {
    companion object {
        val EMPTY = LoopKnowledge(emptyMap(), TroopPolicy(emptySet(), emptySet(), false), KnownCards(), emptyList())
    }
}
