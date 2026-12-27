import com.mergetacticsai.duel.*
import com.sun.net.httpserver.HttpServer
import java.util.concurrent.*
/** Страница и движок на компьютере: то же, что в приложении, только вместо WebView — браузер. */
object Serve { @JvmStatic fun main(a: Array<String>) { val R = "app/src/main/assets/duel/"; val box = LinkedBlockingQueue<String>(); val mem = ConcurrentHashMap<String, String>(); val sd = a.getOrNull(1)?.toLong()
 var k = sd ?: 0L; val h = Host(java.io.File(R + "cards.txt").readText(), java.io.File(R + "net.txt").let { if (it.exists()) it.readText() else null }, { mem[it] ?: "" }, { x, y -> mem[x] = y }, { box.add(it) }, { if (sd == null) System.nanoTime() else (++k * 7919) })
 val s = HttpServer.create(java.net.InetSocketAddress("127.0.0.1", a[0].toInt()), 0); s.executor = Executors.newCachedThreadPool()
 fun out(x: com.sun.net.httpserver.HttpExchange, b: ByteArray, t: String) { x.responseHeaders.add("Content-Type", t); x.sendResponseHeaders(200, b.size.toLong().let { if (it == 0L) -1 else it }); if (b.isNotEmpty()) x.responseBody.write(b); x.close() }
 s.createContext("/cmd") { x -> h.receive(String(x.requestBody.readBytes())); out(x, ByteArray(0), "text/plain") }
 s.createContext("/poll") { x -> val l = ArrayList<String>(); box.poll(2, TimeUnit.SECONDS)?.let { l += it }; box.drainTo(l); out(x, (l.joinToString("\n") + "\n").toByteArray(), "text/plain; charset=utf-8") }
 s.createContext("/") { x -> out(x, java.io.File(R + "index.html").readBytes(), "text/html; charset=utf-8") }
 s.start(); println("готово") } }
