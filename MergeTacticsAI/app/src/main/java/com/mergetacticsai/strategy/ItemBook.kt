package com.mergetacticsai.strategy

import com.mergetacticsai.map.S12

/** Кому полезен предмет: TANK — первому защитнику, HITTER — тому, кто бьёт сильнее всех, GUARD — стоящему рядом с союзниками. */
enum class ItemRole { TANK, HITTER, GUARD, TRAIT }

/** Предмет 12-го сезона. [look] — картинка 8x8 с записи; пусто — бот его ещё не видел и надевает по общему правилу. */
class GameItem(val id: String, val name: String, val role: ItemRole, val effect: String, val look: String = "")

/**
 * Предметы Merge Tactics, 12-й сезон (по справочникам trophycoach.com и mergetacticsbuild.com, декабрь 2026).
 * Одно войско носит один предмет.
 */
object ItemBook {
    val items = listOf(
        GameItem("shield", "Щит девы", ItemRole.TANK, "защита первому, кого бьют"),
        GameItem("hook", "Крюк рыбака", ItemRole.TANK, "притягивает дальнего врага", "b7cbc2b2c4c69cadb77a868c9ba1a06e71824544684c458ba7bfb0596c6e8495a06974813e41513e3f603c3a6b4b4b9496aca0576968697a848799aa51597a594ca15d4baf594cb295a18f3d396d5e51bf645fac79899e4b5d6e4b45a25f51e14747985e56cc6859f76a5bed545cac707b818c6d7057438f666bfa646df9646cfb6b69fc6267e84f51898358348b6b50657ffa697ef6697ef6697efa5d80fe6084ee4d4878855c42699ef0669ef7669ef76c9cf1719aec719aef7598e2556e95"),
        GameItem("lance", "Копьё принца", ItemRole.TANK, "отбрасывает врагов от стрелков", "57497d544d7f53557a5a80ce434c7f52477e5245815345814f447c424c833f65ab3b73c87296c94b46745543865543893940804b7ed1426bb7313974909ecb7685bb52448e5847a1413992414096584abc5f48c0554fa0aec0ea7276ba5648a2644edb664de2674ee3674fdf644ad46063a68988b99082b96a5eec6b5cf46e5bf56d5df46e5af56d65a28079866551526d77e66b76f26b75f46d75f47074f4575eb23f4870675858798fe1738ce7728be8738deb748ee8748ee4748ce8667abb"),
        GameItem("axe", "Топор валькирии", ItemRole.HITTER, "урон по области", "534384433a72736f887d83938e90a77989a24f608151457f473b745b5f857077948691a47b79937c7b944f63834d44854d457d7f89a57987a26871856d718035304c443c825947a74b3e936f768b747f935a5c6474554a8560606047be6146d16451d64947815c6177423b7e6b4bc8a97f6374517c6a4de76f5df26d60f55851c86657e46d5bf96851b9ac78536250847273f56e73f96c74f86c74fb6e74f86d76fa60588b73726b8297e77494ef7094f47194f27194f16f96ef6c8bd4495663"),
        GameItem("sword", "Меч П.Е.К.К.А.", ItemRole.HITTER, "+50 % урона и вампиризм"),
        GameItem("cape", "Плащ королевы лучниц", ItemRole.HITTER, "при половине здоровья — невидимость и скорость"),
        GameItem("jar", "Банка дровосека", ItemRole.GUARD, "ярость союзникам после гибели"),
        GameItem("blessing", "Благословение целительницы", ItemRole.GUARD, "лечит союзников при убийстве"),
        GameItem("emblem", "Метка свойства", ItemRole.TRAIT, "даёт войску ещё одно свойство"),
        GameItem("l_shield", "Легендарный щит", ItemRole.TANK, "усиленный щит"),
        GameItem("l_lance", "Легендарное копьё", ItemRole.TANK, "усиленное копьё"),
        GameItem("l_axe", "Легендарный топор", ItemRole.HITTER, "усиленный топор"),
        GameItem("dagger", "Кинжал герцогини", ItemRole.HITTER, "урон"),
    )

    /** Кому боевые предметы нужнее: по видео игроков 3000+ (Хлопушка, Принцесса, Мушкетёр). */
    private val CARRY = mapOf("firecracker" to 3f, "princess" to 2.4f, "musketeer" to 2.2f, "archer" to 1.6f)

    /** Узнаёт предмет по 64 цветам или возвращает null. */
    fun match(rgb: IntArray): GameItem? = items.filter { it.look.isNotEmpty() }
        .map { it to distance(rgb, it.look) }.minByOrNull { it.second }?.takeIf { it.second < 34 }?.first

    private fun distance(rgb: IntArray, look: String): Int {
        var s = 0
        for (i in 0 until 64) {
            val e = look.substring(i * 6, i * 6 + 6).toInt(16); val c = rgb[i]
            s += Math.abs(((c shr 16) and 255) - ((e shr 16) and 255)) + Math.abs(((c shr 8) and 255) - ((e shr 8) and 255)) + Math.abs((c and 255) - (e and 255))
        }
        return s / 192
    }

    /** Насколько войско подходит предмету: защитнику — здоровье и ближний бой, бойцу — урон в секунду, остальное — общая сила. */
    fun fit(item: GameItem?, id: String?, stars: Int, inBuild: Boolean): Float {
        val t = id?.let { S12.index[it] }?.let { S12.troops[it] } ?: return 1f * stars
        val z = stars.coerceIn(1, 4) - 1
        val hp = t.hp[z]; val dps = t.dmg[z] / t.hit
        val s = when (item?.role) {
            ItemRole.TANK -> hp * (if (t.range <= 1) 1f else 0.3f)
            // Топ-игроки вешают топор и меч на дальника сборки: он бьёт весь бой из-за спин танков. Первая — Хлопушка.
            ItemRole.HITTER -> dps * 12f * (CARRY[id] ?: if (t.range > 1) 1.2f else 1f)
            ItemRole.GUARD -> hp * 0.5f + dps * 4f
            else -> hp * 0.5f + dps * 6f
        }
        return s * (if (inBuild) 1.2f else 1f)
    }
}
