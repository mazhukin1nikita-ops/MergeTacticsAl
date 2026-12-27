import com.mergetacticsai.map.*
/** Настоящие бои с записей: свои | соперник | итог. Клетки: свои — глазами игрока (ряд, колонка), соперник — его собственная половина. */
val REAL = listOf(
 "knight1.02,giant1.03,princess1.31|spear_goblin1.32,goblins2.02,goblins1.03|W",
 "knight1.02,giant1.03,princess1.31,firecracker1.23|bomber2.22,valkyrie1.02,giant_skeleton1.01,giant2.03|W",
 "knight2.02,giant2.03,goblins2.01,firecracker3.23,princess2.31|firecracker1.22,spear_goblin1.32,goblins3.02,goblins2.01|W",
 "knight3.02,giant2.03,boss_bandit1.01,firecracker3.23,princess2.31,princess1.32|spear_goblin1.32,firecracker1.22,goblins3.02,goblins2.01|W",
 "archer1.10,spear_goblin1.11|archer_queen1.11,archer1.13|L",
 "giant1.02,archer2.31,spear_goblin2.32|dark_prince2.03,valkyrie1.02,musketeer1.30|W",
 "mega_knight1.02,giant2.03,archer3.21,spear_goblin2.22,firecracker2.23|spear_goblin2.23,princess2.22,bomber2.21,archer1.32,dart_goblin3.31|W",
 "mega_knight1.02,giant2.03,archer3.31,bandit1.22,spear_goblin2.32,firecracker3.23|dark_prince2.03,mega_knight2.02,knight2.01,valkyrie1.00,firecracker2.32,musketeer3.30|L",
 "knight2.02,magic_archer1.31,archer2.32|princess1.33,spear_goblin2.32,spear_goblin1.31,knight2.02|L",
 "dart_goblin1.32,firecracker1.33|archer1.12,mega_knight1.02,goblins2.03|L",
 "knight1.02,princess1.23,firecracker2.32|archer2.32,musketeer1.31,royal_ghost2.02|W",
 "mega_knight1.13,spear_goblin2.22,firecracker1.33|knight2.02,valkyrie1.01,archer2.31|L",
 "firecracker1.22,mega_knight1.13,spear_goblin2.32,firecracker2.33|golden_knight1.03,knight1.02,valkyrie2.01,pekka1.00|L",
 "knight1.02,dart_goblin1.32|dark_prince1.22,goblins1.30|L",
 "firecracker1.31,dart_goblin1.32,musketeer1.33|goblin_machine1.04,pekka1.02,dark_prince2.12|L",
 "royal_ghost1.00,knight2.04|archer1.22,goblins1.02|L",
 "pekka2.00,knight2.04,dart_goblin2.30|spear_goblin2.22,pekka1.03,goblin_machine2.01|L",
 "knight2.00,witch2.30,pekka3.31,bomber2.34|mini_pekka2.00,mega_knight2.02,knight2.03,barbarian1.22|W",
 "pekka1.00,knight2.31,spear_goblin2.33,pekka3.34,bomber3.30|magic_archer2.33,archer3.32,dart_goblin1.31,goblins3.03,spear_goblin2.01|W",
 "pekka1.31,bomber3.30,firecracker2.32,bomber2.33,pekka3.34,knight3.04|giant2.04,mega_knight3.02,musketeer2.12,knight2.03,mini_pekka2.01,giant1.00|L",
 "firecracker1.30,dart_goblin1.34|bomber1.22,dark_prince1.03|L",
 "pekka1.01,goblins2.02,royal_ghost2.03|princess1.30,mega_knight1.02,pekka2.01|L",
 "goblins3.01,royal_ghost2.03,dark_prince2.00,valkyrie2.02|firecracker1.32,bomber2.33,spear_goblin1.31,knight2.02|W",
 "dark_prince1.01,pekka1.02,royal_ghost2.03,witch1.34|princess1.34,firecracker1.33,archer_queen1.30,knight2.02,mega_knight2.01|L",
 "witch2.00,dark_prince3.02,goblins3.04,bomber3.12,dart_goblin2.14,firecracker3.34|dart_goblin1.33,firecracker2.32,spear_goblin2.31,goblins2.02|W",
 "giant2.00,archer_queen2.02,bomber2.11,dark_prince3.04,firecracker4.22,firecracker3.34|princess1.34,firecracker1.33,archer_queen2.30,knight2.03,mega_knight2.02,barbarian1.01|W",
 "giant2.00,dark_prince3.01,archer_queen2.02,goblins3.04,bomber3.12,bomber2.22,firecracker4.34|mega_knight2.04,pekka3.03,valkyrie2.02,golden_knight3.01,giant2.00,princess2.30|W",
 "giant2.00,dark_prince3.01,dark_prince2.12,archer_queen3.02,goblins3.04,bomber4.21,firecracker4.34|mega_knight2.04,pekka3.03,valkyrie2.02,golden_knight2.01,giant2.00,princess3.30|W",
 "knight1.11,bomber2.10|archer1.34,goblins1.14|W",
 "pekka3.04,pekka2.02,knight2.03,archer3.30,magic_archer2.31,princess1.32|dart_goblin1.33,musketeer1.32,musketeer2.31,goblins3.02,knight2.01,mega_knight2.03|W",
 "dark_prince2.02,pekka2.03,firecracker2.30,dart_goblin1.34|archer1.32,goblins1.02|W")
fun team(s:String):Team{ val u=s.split(","); val m=u.map{Regex("([a-z_]+)(\\d)\\.(\\d)(\\d)").matchEntire(it)!!.groupValues}; return Team(m.map{S12.index.getValue(it[1])}.toIntArray(),m.map{it[2].toInt()}.toIntArray(),m.map{it[3].toInt()*5+it[4].toInt()}.toIntArray()) }
object RealFights{ val T1:List<Triple<Team,Team,Boolean>> =REAL.map{ val p=it.split("|"); Triple(team(p[0]),team(p[1]),p[2]=="W") }
 fun score(n:Int):Pair<Int,Double>{ val b=Battle(3); val r=Rules(); val g=Rng(7); var ok=0; var ll=0.0; for((x,y,won) in T1){ var w=0f; repeat(n){ w+=b.fight(x,y,r.random(g)) }; w/=n; if((w>.5f)==won) ok++; val q=w.coerceIn(.03f,.97f); ll -= Math.log((if(won) q else 1-q).toDouble()) }; return ok to ll/T1.size }
 fun pw(t:Team):Int=t.unit.indices.sumOf{ k -> S12.troops[t.unit[k]].cost * (1 shl (2 * (t.star[k] - 1))) }
 @JvmStatic fun main(a:Array<String>){
  var st=0; for((x,y,w) in T1) if((x.star.sum()>=y.star.sum())==w) st++
  var v=0
  for((x,y,w) in T1) { if((pw(x)>=pw(y))==w) v++ }
  println("по сумме звёзд $st, по силе $v из ${T1.size}")
  println("сейчас "+score(300)); val base=0
 
 } }
