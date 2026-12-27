import com.mergetacticsai.live.*
import java.io.*
import java.net.Socket
class PyNets : Nets { private val eye = PyLink(); private val hud = PyLink()
 private fun call(k: Int, n: Int, b: ByteArray) = (if (k == 0) eye else hud).call(k, n, b)
 private fun split(f: FloatArray, n: Int) = Array(n) { f.copyOfRange(it * f.size / n, (it + 1) * f.size / n) }
 override fun units(view: ByteArray): Seen { val f = call(0, 1, view); return Seen(f.copyOfRange(0, 1152), f.copyOfRange(1152, 1152 + 220 * 576), f.copyOfRange(1152 + 220 * 576, f.size)) }
 override fun cards(n: Int, img: ByteArray) = split(call(1, n, img), n)
 override fun digits(kind: Digits, n: Int, img: ByteArray) = split(call(2 + kind.ordinal, n, img), n) }
fun raw(f: String): Frame { val d = DataInputStream(BufferedInputStream(FileInputStream(f), 1 shl 20)); val w = d.readInt(); val h = d.readInt(); val b = ByteArray(w * h * 4); d.readFully(b); val p = IntArray(w * h); java.nio.ByteBuffer.wrap(b).asIntBuffer().get(p); return Frame(w, h, p) }
fun vecs(f: String): Pair<List<String>, Array<FloatArray>> { val l = File(f).readLines().filter { it.isNotBlank() }; return l.map { it.substringBefore(' ') } to l.map { x -> x.split(' ').drop(1).map { it.toFloat() }.toFloatArray() }.toTypedArray() }
class PyLink { private val s = Socket("127.0.0.1", 9911); private val o = DataOutputStream(BufferedOutputStream(s.getOutputStream(), 1 shl 20)); private val i = DataInputStream(BufferedInputStream(s.getInputStream(), 1 shl 20))
 fun call(k: Int, n: Int, b: ByteArray): FloatArray { o.writeInt(k); o.writeInt(n); o.write(b); o.flush(); val m = i.readInt(); val q = ByteArray(m * 4); i.readFully(q); val f = FloatArray(m); java.nio.ByteBuffer.wrap(q).asFloatBuffer().get(f); return f }
}
