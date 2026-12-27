import com.mergetacticsai.live.*
import java.io.File
object FitT { @JvmStatic fun main(a: Array<String>) { val n = PyNets(); val (nm, v) = vecs("cards_vec.txt"); val hud = Hud(n, nm, v); val fit = Fit(hud); val deck = "archers cannon goblin_barrel knight mini_pekka musketeer witch ice_spirit".split(' ')
 var okF = 0; var okE = 0; var okC = 0; var okH = 0; var tp = 0; var fp = 0; var fn = 0; var t = 0L; var all = 0; var worst = 0f
 for (l in File("ph/info.txt").readLines()) { val z = l.split('|'); all++; val f = raw("ph/${z[0]}.raw"); val t0 = System.nanoTime(); val g = fit.run(f, deck); t += System.nanoTime() - t0
  if (g == null) { println("${z[0]} НЕТ: ${fit.note}"); continue }
  val (tw, ay) = z[7].split(' ').map { it.toFloat() }; val e = maxOf(Math.abs(g.sx(0f) / f.w - (.5f - 9 * tw)) * f.w / g.tw, Math.abs(g.ay / f.h - ay) * f.h / g.th); worst = maxOf(worst, e); val okg = e < .7f; if (okg) okF++
  val el = hud.elixir(f, g); if (el == z[2].toInt()) okE++; val ck = Hud.clock(hud.clockText(f, g).first); val want = mapOf("timer_1_01" to 119f, "timer_2_29" to 31f, "timer_overtime_1_59" to 181f)[z[3]]; if (ck == want) okC++
  val h = Hand(deck); val (s, c) = hud.hand(f, g, deck); h.update(s, c); val got = (listOf(h.next) + h.slot.toList()).map { if (it < 0) "-" else Names.art(deck[it]) }; if (got == z[1].split(' ')) okH++ else println("${z[0]} рука ${got} надо ${z[1]}")
  if (!okg) println("${z[0]} мимо %.2f клетки: ${fit.note} надо %.4f %.4f".format(e, tw, ay))
  val sp = Look.spots(n.units(g.view(f)), .33f, BooleanArray(6) { true }).toMutableList(); val lab = z[6].split(' ').map { val q = it.split(':'); floatArrayOf(q[1].toFloat(), q[2].toFloat(), q[3].toFloat() - .65f) }
  for (q in lab) { val b = sp.filter { it.side == q[0].toInt() }.minByOrNull { Math.hypot((it.x - q[1]).toDouble(), (it.y - q[2]).toDouble()) }; if (b != null && Math.hypot((b.x - q[1]).toDouble(), (b.y - q[2]).toDouble()) < 1.6) { tp++; sp.remove(b) } else fn++ }; fp += sp.size }
 println("подгонка $okF/$all (худшая %.2f клетки), эликсир $okE, часы $okC, рука $okH; войска: найдено %.2f верно %.2f; %.0f мс на подгонку".format(worst, tp.toFloat() / (tp + fn), tp.toFloat() / (tp + fp), t / 1e6 / all)) } }
