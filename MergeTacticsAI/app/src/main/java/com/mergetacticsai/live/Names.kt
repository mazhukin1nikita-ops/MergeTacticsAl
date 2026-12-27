package com.mergetacticsai.live

/** Одно и то же войско зовётся по-разному у сети и у симулятора. */
object Names {
    /** Войска в порядке каналов сети. */
    val UNITS = "archer archer_queen balloon bandit barbarian barbarian_hut bat battle_healer battle_ram bomb_tower bomber bowler brawler cannon cannon_cart dark_prince dart_goblin electro_dragon electro_giant electro_spirit electro_wizard elite_barbarian elixir_collector elixir_golem_large elixir_golem_medium elixir_golem_small executioner fire_spirit firecracker fisherman flying_machine furnace giant giant_skeleton giant_snowball goblin goblin_cage goblin_drill goblin_hut golden_knight golem golemite guard heal_spirit hog hog_rider baby_dragon hunter ice_golem ice_spirit ice_wizard inferno_dragon inferno_tower knight lava_hound lava_pup little_prince lumberjack magic_archer mega_knight mega_minion mighty_miner miner minion minipekka monk mortar mother_witch musketeer night_witch pekka phoenix_egg phoenix_large phoenix_small prince princess ram_rider rascal_boy rascal_girl royal_ghost royal_giant royal_guardian royal_hog royal_recruit skeleton skeleton_dragon skeleton_king sparky spear_goblin tesla tombstone valkyrie wall_breaker witch wizard x_bow zappy berserker boss_bandit goblin_demolisher goblin_giant goblin_machine goblinstein goblinstein_doctor rune_giant skeleton_barrel spirit_empress spirit_empress_mounted suspicious_bush bomb".split(' ')

    /** Имя у сети → войско симулятора. Для кого точного нет — самое похожее, чтобы бот не считал клетку пустой. */
    private val SIM = ("archer Archer archer_queen Musketeer balloon Balloon bandit Assassin barbarian Barbarian barbarian_hut BarbarianHut bat Bat battle_healer Valkyrie battle_ram BattleRam bomb_tower BombTower bomber Bomber bowler Bowler brawler GoblinBrawler " +
        "cannon Cannon cannon_cart MovingCannon dark_prince DarkPrince dart_goblin BlowdartGoblin electro_dragon ElectroDragon electro_giant ElectroGiant electro_spirit ElectroSpirit electro_wizard ElectroWizard elite_barbarian AngryBarbarian elixir_collector ElixirCollector " +
        "elixir_golem_large ElixirGolem1 elixir_golem_medium ElixirGolem2 elixir_golem_small ElixirGolem4 executioner AxeMan fire_spirit FireSpirits firecracker Firecracker fisherman Fisherman flying_machine DartBarrell furnace Furnace_rework giant Giant giant_skeleton GiantSkeleton " +
        "goblin Goblin_Stab goblin_cage GoblinCage goblin_drill GoblinDrill goblin_hut GoblinHut_Rework golden_knight Knight golem Golem golemite Golemite guard SkeletonWarrior heal_spirit IceSpirits hog RoyalHog hog_rider HogRider baby_dragon BabyDragon hunter Hunter " +
        "ice_golem IceGolemite ice_spirit IceSpirits ice_wizard IceWizard inferno_dragon InfernoDragon inferno_tower InfernoTower knight Knight lava_hound LavaHound lava_pup LavaPups little_prince Archer lumberjack RageBarbarian magic_archer EliteArcher mega_knight MegaKnight " +
        "mega_minion MegaMinion mighty_miner Miner miner Miner minion Minion minipekka MiniPekka monk Knight mortar Mortar mother_witch Musketeer musketeer Musketeer night_witch DarkWitch pekka Pekka phoenix_large MegaMinion phoenix_small MegaMinion prince Prince princess Princess " +
        "ram_rider Ram rascal_boy RascalBoy rascal_girl RascalGirl royal_ghost Ghost royal_giant RoyalGiant royal_guardian Knight royal_hog RoyalHog royal_recruit Recruit skeleton Skeleton skeleton_dragon SkeletonDragon skeleton_king Valkyrie sparky ZapMachine spear_goblin SpearGoblin " +
        "tesla Tesla tombstone Tombstone valkyrie Valkyrie wall_breaker Wallbreaker witch Witch wizard Wizard x_bow Xbow zappy MiniZapMachine berserker Berserker boss_bandit Assassin goblin_demolisher GoblinDemolisher goblin_giant GoblinGiant goblin_machine Bowler " +
        "goblinstein Bowler goblinstein_doctor Wizard rune_giant Giant skeleton_barrel SkeletonBalloon spirit_empress MiniPekka spirit_empress_mounted BabyDragon suspicious_bush Goblin_Stab").split(' ').chunked(2).associate { it[0] to it[1] }
    /** Точные соответствия: только они говорят, что карта действительно сыграна. */
    private val ROUGH = setOf("archer_queen", "battle_healer", "golden_knight", "heal_spirit", "little_prince", "mighty_miner", "monk", "mother_witch", "phoenix_large", "phoenix_small", "royal_guardian", "skeleton_king", "boss_bandit", "goblin_machine", "goblinstein", "goblinstein_doctor", "rune_giant", "spirit_empress", "spirit_empress_mounted", "suspicious_bush", "hog", "phoenix_egg", "giant_snowball", "bomb")
    fun sim(net: String): String? = SIM[net]
    fun exact(net: String) = net !in ROUGH
    /** Не войска: снежок, бомба, яйцо. */
    val IGNORE = setOf("giant_snowball", "bomb", "phoenix_egg")

    /** Карта симулятора → имя её картинки у сети карт. */
    private val ART = mapOf("hog" to "hog_rider", "mini_pekka" to "minipekka", "collector" to "elixir_collector", "xbow" to "x_bow", "log" to "the_log", "barb_barrel" to "barbarian_barrel", "snowball" to "giant_snowball")
    fun art(card: String) = ART[card] ?: card
}
