import com.mergetacticsai.duel.*
object Decks { val L = linkedMapOf(
 "Хог 2.6" to "hog musketeer ice_golem ice_spirit skeletons cannon fireball log",
 "Арбалет 3.0" to "xbow tesla archers knight ice_spirit skeletons fireball log",
 "Гигант + Ведьма" to "giant night_witch mini_pekka musketeer minions zap fireball skeletons",
 "ПЕККА у моста" to "pekka battle_ram bandit royal_ghost electro_wizard magic_archer fireball zap",
 "Бочка гоблинов" to "goblin_barrel princess goblin_gang knight inferno_tower ice_spirit rocket log",
 "Голем" to "golem night_witch baby_dragon lumberjack mega_minion skeletons lightning barb_barrel",
 "Гончая + Шар" to "lava_hound balloon mega_minion skeleton_dragons tombstone guards fireball arrows",
 "Мегарыцарь + Стенобои" to "mega_knight wall_breakers bats goblin_gang bandit miner zap inferno_dragon",
 "Кладбище + Яд" to "graveyard poison knight ice_wizard tombstone baby_dragon barb_barrel tornado",
 "Королевский гигант" to "royal_giant fisherman hunter electro_spirit skeletons fireball log royal_ghost",
 "Королевские кабаны" to "royal_hogs royal_recruits firecracker flying_machine zappies earthquake barb_barrel goblin_cage",
 "Шахтёр + Яд" to "miner poison valkyrie musketeer cannon skeletons ice_spirit log")
 fun of(b: CardBook, s: String) = s.split(" ").map { b.cardIx.getValue(it) }.toIntArray() }
object Bench { @JvmStatic fun main(a: Array<String>) { val b = CardBook(java.io.File("app/src/main/assets/duel/cards.txt").readText()); val dk = Decks.L.values.map { Decks.of(b, it) }
 val lv = Ai.Level(8f, 12, 4, 0f, .5f); val ai = Ai(b); var t = 0L; var k = 0; var sims = 0L; val res = ArrayList<String>()
 for (g in 0 until 6) { val d = Duel(b); d.start(dk[g], dk[(g + 5) % 12], g + 1L); d.shuffle(0); d.shuffle(1); val m = Array(2) { Memory(b) }; var next = floatArrayOf(1f, 1.2f); val log = StringBuilder(); var mx = 0
  while (!d.over) { d.step(); if (d.n > mx) mx = d.n; for (s in 0..1) if (d.time >= next[s]) { next[s] = d.time + .5f; val t0 = System.nanoTime(); val p = ai.decide(d, s, lv, m[1 - s].hand()); t += System.nanoTime() - t0; k++; sims += ai.sims; if (p != null) { val c = d.deck[s][p.slot]; if (d.play(s, p.slot, p.x, p.y)) { m[s].played(c); if (g == 0) log.append("%.0f %s%s(%.0f,%.0f) ".format(d.time, if (s == 0) "↑" else "↓", b.cards[c].name, p.x, p.y)) } } } }
  println("бой $g: победил ${d.winner}, короны ${d.crowns.toList()}, время %.0f, потрачено %.0f/%.0f, пролито %.1f/%.1f, больше всего войск $mx".format(d.time, d.spent[0], d.spent[1], d.leaked[0], d.leaked[1])); if (g == 0) println(log) }
 println("решение %.1f мс, продолжений %.0f, на одно %.1f мкс".format(t / 1e6 / k, sims.toDouble() / k, t / 1e3 / sims)) } }
