import com.mergetacticsai.live.*
/** Что читается над башнями и королями по кадрам. args: запись от до */
object Hp { @JvmStatic fun main(a: Array<String>) { val n = PyNets(); val (nm, v) = vecs("cards_vec.txt"); val hud = Hud(n, nm, v); val R = "/home/claude/w/${a[0]}/raw/"; val g = Geo.guess(540, 1200)
  for (i in a[1].toInt()..a[2].toInt()) { val f = raw(R + "%04d.raw".format(i)); val (hp, bars) = hud.towers(f, g); val (part, up) = hud.bars(f, g); println("f$i числа ${hp.joinToString(" ")} слабые ${hud.weak.joinToString(" ")} | полосы ${part.joinToString(" ") { "%.2f".format(it) }} видно ${up.joinToString("") { if (it) "1" else "0" }} ${bars.joinToString("") { if (it) "1" else "0" }}") }; System.exit(0) } }
