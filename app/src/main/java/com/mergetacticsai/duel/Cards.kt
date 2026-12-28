package com.mergetacticsai.duel

/** Скорость в таблицах игры — клеток за 50 секунд, а не за минуту: Рыцарь со скоростью 60 проходит 1,2 клетки в секунду. Сверено с RoyaleSim и записями боёв с телефона (tools/lab). */
internal const val PACE = 50f

/**
 * Карты обычного режима 1 на 1. Числа лежат в assets/duel/cards.txt: здоровье, урон, скорость и дальность 11-го уровня.
 * Время в файле в миллисекундах, расстояние — в тысячных клетки; здесь всё переведено в секунды и клетки.
 */
class UnitDef(val id: Int, val name: String, private val p: Map<String, String>) {
    private fun f(k: String, d: Float = 0f) = p[k]?.toFloat() ?: d
    private fun t(k: String, d: Float = 0f) = p[k]?.let { it.toFloat() / 1000f } ?: d
    private fun b(k: String) = p[k] != null
    val hp = f("hp", 1f); val shield = f("sh"); val dmg = f("dmg")
    val hit = t("hit", 1f); val load = t("load"); val range = t("rng", .5f); val sight = t("sight", 5.5f)
    val speed = f("spd") / PACE; val rad = t("rad", .5f); val mass = f("mass", 5f); val deploy = t("depl")
    val fly = b("fly"); val air = b("air"); val bldOnly = b("bld"); val building = b("isb"); val jump = b("jump"); val kamikaze = b("kam"); val noPush = b("nopush")
    val aoe = t("aoe"); val aoeGround = b("aoeg"); val selfAoe = b("self"); val proj = f("psp") / PACE
    val charge = t("chg"); val combo = f("combo"); val chargeDmg = f("dsp"); val life = t("life"); val minRange = t("minr")
    val v2 = f("v2"); val v3 = f("v3"); val towerPct = f("ct", 100f) / 100f
    val line = t("line"); val lineW = t("lw"); val push = t("push"); val cone = f("cone").toInt(); val boom = b("boom"); val shrap = t("shrap")
    val chain = f("chain").toInt(); val chainR = t("chr"); val stun = t("stun"); val slow = t("slow"); val multi = f("multi", 1f).toInt()
    val spawnN = f("spn").toInt(); val spawnEvery = t("spt"); val spawnFirst = t("sps", 1f); /** Пауза между порождёнными одной волны и время их появления. */ val hex = t("hex"); val spawnGap = t("spg"); val spawnDep = t("spd0"); val spawnNear = t("near"); /** На каком расстоянии вокруг себя ставит порождённых; 0 — перед собой. */ val spawnR = t("spr"); /** Яйцо: через сколько из него выйдет войско. */ val hatch = t("hatch")
    val deathN = f("dsn").toInt(); val deathR = t("dsr", .5f); val deathDmg = f("dd"); val deathDmgR = t("ddr"); val deathDelay = t("ddt"); val deathPush = t("dpush"); val deathSlow = t("dslow"); val deathRage = t("drage")
    val dash = f("dash"); val dashMin = t("dmin"); val dashMax = t("dmax"); val dashCd = t("dcd"); val dashSpeed = f("dspd") / 200f; val dashR = t("drad")
    val recoil = t("recoil"); val hides = b("hide"); val invis = t("invis"); val gift = t("gift"); val mana = t("mana"); val reflect = f("refl"); /** Ответный удар по башне. */ val reflectT = f("reflt"); val hook = t("hook"); val bola = f("bola"); val rider = f("rider")
    val spawnName = p["sp"]; val deathName = p["ds"]; val halfName = p["half"]
    var spawn = -1; var death = -1; /** В кого превращается, потеряв половину здоровья. */ var half = -1
    /** Сколько эликсира стоит одно такое войско: нужно для оценки поля. */
    var worth = 0f
    val ranged get() = range > 2f
}

/** Группа войск карты: кто, сколько и в каком радиусе; отрицательный радиус — в ряд на такую ширину. */
class Squad(val unit: Int, val n: Int, val r: Float)

class CardDef(val id: Int, val key: String, val name: String, val icon: String, val cost: Int, val kind: Kind, val squads: List<Squad>, private val p: Map<String, String>) {
    enum class Kind { TROOP, BUILDING, SPELL }
    private fun f(k: String, d: Float = 0f) = p[k]?.toFloat() ?: d
    private fun t(k: String, d: Float = 0f) = p[k]?.let { it.toFloat() / 1000f } ?: d
    val spell get() = kind == Kind.SPELL
    val type = p["t"] ?: ""
    val dmg = f("dmg"); val r = t("r"); val towerPct = f("ct", 100f) / 100f; val push = t("push"); val proj = f("psp") / PACE; val waves = f("waves", 1f).toInt(); /** Через сколько после розыгрыша первая волна и промежуток до следующей. */ val waveAt = t("wat"); val waveGap = t("wgap")
    val stun = t("stun"); val slowT = t("slow3"); val slowPct = f("slow") / 100f; val life = t("life"); val dps = f("dps"); val bldPct = f("bldp", 100f) / 100f
    val rage = p["rage"] != null; val pull = p["pull"] != null; val n = f("n", 1f).toInt(); val lineW = t("lw"); val len = t("len"); val deployT = t("dt", 1f)
    /** Строй отряда относительно точки, как у судьи, и пауза между появлением соседей. */
    val form = p["at"]?.split(';')?.map { z -> z.split(':').let { floatArrayOf(it[0].toFloat(), it[1].toFloat()) } }?.toTypedArray(); val lag = t("lag")
    /** Можно ставить на чужой половине. */
    val anywhere = p["any"] != null || (kind == Kind.SPELL && p["own"] == null)
    val unitName = p["u"]; var unit = -1
    /** Удар при появлении. */
    val enterDmg = f("ed"); val enterR = t("er"); val enterStun = t("estun"); val enterSlow = t("eslow"); val enterPush = t("epush")
}

class CardBook(text: String) {
    val units: Array<UnitDef>; val cards: Array<CardDef>
    val unitIx: Map<String, Int>; val cardIx: Map<String, Int>
    val princess: Int; val king: Int

    init {
        val us = ArrayList<UnitDef>(); val raw = ArrayList<String>()
        for (l in text.lineSequence()) if (l.startsWith("U ")) { val z = l.trim().split(' '); us += UnitDef(us.size, z[1], kv(z.drop(2))) } else if (l.startsWith("C ")) raw += l.drop(2)
        units = us.toTypedArray(); unitIx = units.associate { it.name to it.id }
        cards = raw.mapIndexed { i, l ->
            val z = l.split('|')
            val sq = z[5].split(';').filter { it.isNotBlank() }.map { q -> val a = q.split(','); Squad(unitIx.getValue(a[0]), a[1].toInt(), a[2].toFloat() / 1000f) }
            CardDef(i, z[0], z[1], z[2], z[3].toInt(), CardDef.Kind.valueOf(z[4].uppercase()), sq, kv(z[6].split(' ')))
        }.toTypedArray()
        cardIx = cards.associate { it.key to it.id }
        for (u in units) { u.spawn = u.spawnName?.let { unitIx.getValue(it) } ?: -1; u.death = u.deathName?.let { unitIx.getValue(it) } ?: -1; u.half = u.halfName?.let { unitIx.getValue(it) } ?: -1 }
        for (c in cards) { c.unit = c.unitName?.let { unitIx.getValue(it) } ?: -1; val all = c.squads.sumOf { (it.n * power(units[it.unit])).toDouble() }.toFloat(); for (q in c.squads) { val w = c.cost * power(units[q.unit]) / all; if (units[q.unit].worth == 0f || w < units[q.unit].worth) units[q.unit].worth = w } }
        // Тех, кого карта не ставит сама (щенки гончей, голиаф из клетки), меряем по силе относительно рыцаря.
        val k = units[unitIx.getValue("Knight")]; for (u in units) if (u.worth == 0f) u.worth = 3f * power(u) / power(k)
        princess = unitIx.getValue("PrincessTower"); king = unitIx.getValue("KingTower")
    }

    private fun power(u: UnitDef) = Math.sqrt(((u.hp + u.shield) * (u.dmg / u.hit + 20f)).toDouble()).toFloat()
    private fun kv(l: List<String>) = l.filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
}
