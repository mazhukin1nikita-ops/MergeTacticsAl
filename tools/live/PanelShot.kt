import com.mergetacticsai.duel.CardBook
import com.mergetacticsai.live.*
import java.awt.*
import java.awt.geom.*
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** Рисует полоску тем же кодом, что и телефон, поверх кадра записи: посмотреть глазами и проверить, что боту она не мешает. args: кадр выход [шрифт] */
class Draw(val g: Graphics2D) : Pen {
    init { g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC) }
    private val bold = Font("DejaVu Sans", Font.BOLD, 20); private val emoji = File("/usr/share/fonts/truetype/noto/NotoColorEmoji.ttf").let { null as Font? }
    override fun box(x: Float, y: Float, w: Float, h: Float, color: Int, round: Float) { g.color = Color(color, true); g.fill(RoundRectangle2D.Float(x, y, w, h, round * 2, round * 2)) }
    override fun drop(x: Float, y: Float, w: Float, h: Float, color: Int) { val p = Path2D.Float(); p.moveTo(x + w * .62f, y); p.curveTo(x + w * .72f, y + h * .28f, x + w, y + h * .4f, x + w, y + h * .64f); p.curveTo(x + w, y + h * .88f, x + w * .78f, y + h, x + w * .5f, y + h); p.curveTo(x + w * .22f, y + h, x, y + h * .88f, x, y + h * .62f); p.curveTo(x, y + h * .32f, x + w * .4f, y + h * .25f, x + w * .62f, y); p.closePath(); g.color = Color(color, true); g.fill(p) }
    override fun text(s: String, x: Float, y: Float, size: Float, color: Int, edge: Int) { val f = (if (bold.canDisplayUpTo(s) < 0) bold else emoji ?: bold).deriveFont(size); val v = f.createGlyphVector(g.fontRenderContext, s); val o = v.getOutline(x - v.logicalBounds.width.toFloat() / 2, y); if (edge != 0) { g.color = Color(edge, true); g.stroke = BasicStroke(size * .16f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND); g.draw(o) }; g.color = Color(color, true); g.fill(o) }
    override fun pic(rgb: ByteArray, x: Float, y: Float, w: Float, h: Float, dim: Boolean) { val n = Zoom.S; val b = BufferedImage(n, n, BufferedImage.TYPE_INT_RGB); for (i in 0 until n * n) { var r = rgb[i * 3].toInt() and 255; var q = rgb[i * 3 + 1].toInt() and 255; var c = rgb[i * 3 + 2].toInt() and 255; if (dim) { val m = (r * 3 + q * 6 + c) / 10; r = m; q = m; c = m }; b.setRGB(i % n, i / n, (r shl 16) or (q shl 8) or c) }
        val cut = (n * w / h).toInt().coerceIn(8, n); g.drawImage(b, x.toInt(), y.toInt(), (x + w).toInt(), (y + h).toInt(), (n - cut) / 2, 0, (n + cut) / 2, n, null) }
}
object PanelShot { fun put(im: BufferedImage, b: Board) { val g = im.createGraphics(); val k = im.width / 1080.0; g.scale(k, k); Panel.draw(Draw(g), b); g.dispose() } }
