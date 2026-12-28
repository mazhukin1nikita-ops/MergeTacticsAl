import com.mergetacticsai.lab.*
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Лаборатория на компьютере: страница та же, что в приложении, открывается в браузере. Аргументы: папка assets, папка для версий, порт. */
object LabServer { @JvmStatic fun main(z: Array<String>) {
    val a = File(z[0]); val dir = File(z[1]).apply { mkdirs() }; val out = LinkedBlockingQueue<String>()
    val box = object : Box { override fun load(name: String) = File(dir, name).takeIf { it.exists() }?.readText(); override fun save(name: String, text: String) { File(dir, name).writeText(text) }; override fun drop(name: String) { File(dir, name).delete() } }
    val h = LabHost(File(a, "duel/cards.txt").readText(), File(a, "duel/net.txt").readText(), box); h.send = { out += it }; h.share = { n, t -> File(dir, n).writeText(t); println("Сохранено: $n") }
    val s = HttpServer.create(InetSocketAddress("127.0.0.1", z[2].toInt()), 0); s.executor = Executors.newCachedThreadPool()
    fun on(p: String, type: String, f: (String) -> String) = s.createContext(p) { x -> val b = f(x.requestBody.readBytes().decodeToString()).encodeToByteArray(); x.responseHeaders.add("Content-Type", "$type; charset=utf-8"); x.sendResponseHeaders(200, if (b.isEmpty()) -1 else b.size.toLong()); x.responseBody.use { if (b.isNotEmpty()) it.write(b) } }
    on("/", "text/html") { File(a, "lab/index.html").readText() }; on("/cmd", "text/plain") { h.receive(it); "" }; on("/import", "text/plain") { h.import(it); "" }
    on("/poll", "text/plain") { val l = ArrayList<String>(); out.poll(20, TimeUnit.SECONDS)?.let { l += it }; out.drainTo(l); l.joinToString("\n") }
    s.start(); println("http://127.0.0.1:${z[2]}/")
} }
