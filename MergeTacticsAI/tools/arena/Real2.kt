import com.mergetacticsai.map.*
/** Настоящие бои 0.17.0: записи m7–m10 и два видео топ-игроков. Число после двоеточия — уровень карты. Итог: W или L и сколько здоровья сняли. */
val REAL2 = """
firecracker1.30:15,spear_goblin1.34:14|goblins1.02:10,royal_ghost1.01:10|W
mega_knight1.00:15,pekka2.04:11,bomber2.30:12|mega_knight1.13:13,witch2.32:12,golden_knight1.12:12|W
dark_prince2.00:12,pekka1.04:11,spear_goblin1.30:14,firecracker2.34:15|archer2.34,dart_goblin2.31,valkyrie1.02,giant1.01|L2
mega_knight2.00:15,pekka3.04:11,musketeer2.30:14,bomber2.31:12,firecracker3.34:15|mega_knight2.13:13,witch2.32:12,golden_knight2.12:12,royal_ghost2.11:14,bandit1.01:10|W
mega_knight3.00:15,pekka2.01:11,golden_knight2.03:14,pekka3.04:11,bomber3.30:12,firecracker3.34:15|archer3.34,dart_goblin3.32,archer_queen1.31,knight3.03,valkyrie1.02,giant2.01|W
pekka2.00:11,mega_knight3.01:15,pekka3.04:11,bomber3.30:12,musketeer2.31:14,magic_archer3.33:12,firecracker3.34:15|archer3.33,dart_goblin3.32,princess3.30,knight3.03,valkyrie1.02,giant2.00|W
pekka2.00:11,boss_bandit2.01:13,pekka3.04:11,bomber3.30:12,musketeer1.32:14,magic_archer3.33:12,firecracker3.34:15|archer3.33,dart_goblin3.32,princess3.30,knight3.04,giant3.01,valkyrie2.02|L5
spear_goblin2.30:14,bomber1.34:12|spear_goblin2.32:10,dart_goblin1.31:9|W
mega_knight1.30:15,spear_goblin2.31:14,firecracker2.33:15,musketeer1.34:14|spear_goblin2.32:10,spear_goblin1.22:10,goblins2.02:9,dark_prince2.01:10|W
pekka3.00:11,mega_knight3.01:15,giant2.03:13,dart_goblin3.04:12,musketeer2.30:14,archer2.34:15|dart_goblin4.34,goblins4.04:12,archer_queen2.32,archer2.31,spear_goblin3.30:13,goblin_machine3.01:12|W
bomber1.30:12,bomber2.34:12|pekka1.22:15,spear_goblin2.31:14|L2
mega_knight1.00:15,pekka2.04:11,bomber1.30:12|archer2.34,musketeer1.32,dart_goblin1.30,valkyrie1.02|L3
mega_knight2.00:15,pekka2.04:11,bomber2.30:12,firecracker1.34:15|archer1.22:8,dark_prince2.03:9,knight1.02:10,valkyrie1.01:10,giant1.00:10|W
golden_knight1.00:14,pekka2.04:11,bomber2.30:12,mega_knight2.33:15,firecracker3.34:15|dark_prince2.24,archer2.34,musketeer2.33,magic_archer2.31,dart_goblin2.30,valkyrie2.02|L4
golden_knight3.00:14,giant2.01:13,mega_knight2.03:15,pekka2.04:11,archer2.30:15,musketeer1.34:14|archer1.22:8,dark_prince2.03:9,knight1.02:10,valkyrie1.01:10,giant1.00:10|W
skeleton_king2.00:12,giant1.01:13,skeleton_king2.02:12,mega_knight3.03:15,pekka2.04:11,golden_knight1.10:14|musketeer3.33,archer3.32,magic_archer2.31,dart_goblin3.30,valkyrie2.04,goblins3.02,dark_prince3.01|L
archer2.30:15,musketeer1.34:14|spear_goblin1.32:11,musketeer1.31:8|W
mega_knight1.00:15,pekka1.04:11,bomber1.30:12|spear_goblin2.32,dart_goblin1.13,goblins2.12:14|W
mega_knight2.00:15,mega_knight1.01:15,pekka1.03:11,pekka2.04:11|boss_bandit1.22:13,knight2.03,mega_knight1.01,giant2.00:13|L2
mega_knight2.00:15,pekka2.01:11,golden_knight2.03:14,pekka3.04:11,bomber3.30:12,firecracker2.34:15|firecracker3.34:15,princess2.32,knight3.03,boss_bandit3.02:13,giant3.01:13,mega_knight1.00|L6
mega_knight2.00:15,pekka2.01:11,goblin_machine2.02:11,golden_knight3.03:14,pekka3.04:11,bomber4.30:12,firecracker2.34:15|firecracker4.34:15,princess3.32,knight4.03,boss_bandit3.02:13,giant3.01:13,mega_knight2.00|W
knight2.02,firecracker2.32|archer1.34,giant1.21|L2
knight2.02,firecracker3.30,musketeer2.22|firecracker1.34,princess1.30:14,knight1.02|W
mega_knight1.02,firecracker3.30,musketeer3.22,princess2.34|archer2.34,golden_knight2.13,barbarian1.11,giant1.12,witch1.30|W
knight2.01,mega_knight1.02,musketeer3.12,firecracker3.30,executioner4.24|musketeer1.30,mini_pekka1.03:12,knight1.02:12,golden_knight2.01:12|W
goblins2.02,spear_goblin2.30|knight1.02,boss_bandit1.01:13|L2
knight3.01,mega_knight2.02,magic_archer2.30,musketeer2.13|boss_bandit2.30:13,mega_knight1.04,knight1.02,giant2.01|W
knight3.01,mega_knight2.02,giant1.03,musketeer3.13,boss_bandit1.30|musketeer2.33,bandit3.22,boss_bandit2.30:15,mega_knight1.01|W
knight4.01,mega_knight3.02,giant3.03,mini_pekka1.04,musketeer3.13,boss_bandit2.30|archer_queen3.04,valkyrie2.03,pekka3.01,golden_knight2.00:14,firecracker3.32,magic_archer3.33:14|W
knight4.01,mega_knight3.02,giant3.03,musketeer3.13,boss_bandit2.30,archer2.34|archer_queen3.04,dark_prince2.03,valkyrie3.02,pekka3.01,magic_archer3.33:14,firecracker4.32|W
knight4.01,mega_knight3.02,giant3.03,musketeer3.14,boss_bandit3.30,archer4.34|archer_queen3.04,valkyrie3.02,dark_prince3.00,pekka3.01,firecracker4.32,magic_archer3.21:14|W
dart_goblin1.30,goblins1.32|spear_goblin1.32:13,dart_goblin1.31|L3
knight2.01,mega_knight2.02,musketeer1.21|archer1.34,magic_archer2.30:15,mega_knight1.02|W
knight2.01,mega_knight2.02,giant2.03,boss_bandit2.30:14|magic_archer1.32:15,firecracker2.31,dark_prince2.04,pekka2.02|W
mega_knight2.02,knight2.01,giant2.03:15,boss_bandit2.30:14,musketeer1.22|magic_archer3.30:15,musketeer3.33:15,boss_bandit1.32:13,knight3.02,mega_knight2.01|L3
knight3.00,mega_knight3.02,giant2.04:15,boss_bandit2.30:14,firecracker3.32,princess2.34:15|golden_knight3.34,pekka3.33,princess1.32,pekka2.30,giant_skeleton1.02,giant_skeleton2.01|W
knight3.00,mega_knight3.02,giant2.04:15,boss_bandit2.30:14,firecracker3.32,princess3.34:15|musketeer3.33:15,boss_bandit1.32:13,magic_archer3.30:15,giant1.04:15,knight3.02,mega_knight3.01|W
giant3.00,mega_knight3.02,knight4.04,princess3.30,boss_bandit1.34|archer2.34,archer_queen2.32,magic_archer1.31:15,archer_queen1.30,mega_knight2.02|W
giant3.00,mega_knight3.02,knight3.04,princess2.30,boss_bandit1.32,firecracker1.34|archer1.34,spear_goblin1.32:13,dart_goblin1.30,dark_prince1.03,valkyrie3.02,pekka3.01|W
giant3.00,mega_knight3.02,knight4.04,princess3.30,boss_bandit3.32,firecracker2.34|archer1.34,musketeer3.32,magic_archer1.30:15,dark_prince1.03,valkyrie3.02,pekka3.01|W
bomber1.30,pekka1.11|archer1.33,bandit1.22:15|W
princess1.30,knight1.02,firecracker1.34|firecracker3.34:14,spear_goblin2.32:15,bomber1.30|L2
boss_bandit1.00,spear_goblin1.30,musketeer1.22,princess2.34|firecracker2.34,dark_prince1.32:13,valkyrie2.12:15|W
boss_bandit2.00,giant2.03,princess1.30,musketeer2.22,firecracker3.34|firecracker3.34:14,magic_archer2.32:14,bomber3.30,giant_skeleton1.22:15,dark_prince2.21:12|W
boss_bandit2.00,giant3.02,knight2.04,princess2.30,firecracker3.34|pekka2.04:14,valkyrie1.03:15,goblins3.02,dark_prince2.01:13,giant1.00:14|L4
archer1.30:15,dart_goblin1.34:12|archer2.32,firecracker1.21|W
pekka1.00:11,bomber2.30:12,firecracker1.34:15|goblins2.03:14,pekka1.02:15,mega_knight1.01|L5
pekka2.00:11,mega_knight2.01:15,boss_bandit1.03:13,giant2.04:13|goblin_machine2.03:11,giant2.02:13,pekka1.01:13,mega_knight1.00:15|L3
pekka2.00:11,mega_knight2.01:15,goblin_machine1.03:11,giant2.04:13,princess1.30:15,firecracker3.34:15|musketeer2.34:15,dart_goblin2.31,goblins3.03:14,pekka2.02:15,mega_knight1.01,valkyrie1.00|W
golden_knight1.00:14,mega_knight2.01:15,archer_queen1.03:13,giant2.04:13,princess1.30:15,firecracker3.34:15|dark_prince3.04:13,goblin_machine2.03:11,pekka1.02:13,mega_knight1.01:15,witch3.11:11,giant2.00:13|L3
spear_goblin2.30,valkyrie1.00|archer2.34,bomber1.23,knight1.04|L2
goblins2.02,bomber1.30,spear_goblin2.34|archer2.32:15,knight2.03:14,giant1.01:14|L4
mega_knight1.00,mega_knight2.04,bomber2.30,princess1.34|firecracker3.30,dart_goblin1.32,archer2.24,knight1.03,giant1.01|W
dark_prince2.00,pekka2.01,mega_knight2.04,bomber2.30,princess2.34|boss_bandit1.32:13,firecracker2.34,dart_goblin1.30,giant1.03:15,knight2.01|W
mega_knight1.00,pekka3.01,pekka2.03,mega_knight2.04,bomber3.30,spear_goblin2.34|archer3.34:15,musketeer2.32:14,boss_bandit2.30:14,knight3.04:14,giant_skeleton1.02:14,giant2.01:14|L4
mega_knight1.00,archer1.30|dark_prince1.22,musketeer1.23|W
mega_knight2.00,knight1.01,pekka1.04|dark_prince1.01:14,boss_bandit1.02:13,valkyrie1.03:15|W
pekka2.04,firecracker3.30,bomber2.31,firecracker2.34|royal_giant1.34,musketeer2.32,princess1.30,dark_prince3.14,knight2.12|L6
pekka2.00,valkyrie3.04,firecracker3.30,archer1.31,musketeer2.34|dark_prince1.00,giant1.04,mega_knight1.02,valkyrie1.01,knight1.03|W
mega_knight2.00,pekka2.02,golden_knight2.04,firecracker3.30,magic_archer2.31:15,musketeer3.34|giant2.34,princess1.33:13,firecracker2.32:12,boss_bandit3.31,mega_knight2.30,giant_skeleton3.12:14|L4
""".trim().lines()
fun team2(s: String): Team { val m = s.split(",").map { Regex("([a-z_]+)(\\d)\\.(\\d)(\\d)(?::(\\d+))?").matchEntire(it)!!.groupValues }
 return Team(m.map { S12.index.getValue(it[1]) }.toIntArray(), m.map { it[2].toInt() }.toIntArray(), m.map { it[3].toInt() * 5 + it[4].toInt() }.toIntArray(), m.map { Math.pow(.985, (16 - (it[5].ifEmpty { "16" }).toInt()).toDouble()).toFloat() }.toFloatArray()) }
val ALL2: List<Triple<Team, Team, Int>> = REAL2.map { val p = it.split("|"); Triple(team2(p[0]), team2(p[1]), if (p[2] == "W") 0 else p[2].drop(1).ifEmpty { "2" }.toInt()) }
