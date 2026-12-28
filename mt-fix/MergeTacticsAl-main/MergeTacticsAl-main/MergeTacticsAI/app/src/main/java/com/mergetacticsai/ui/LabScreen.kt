package com.mergetacticsai.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.mergetacticsai.lab.Box
import com.mergetacticsai.lab.LabHost
import com.mergetacticsai.lab.Versions
import com.mergetacticsai.util.Logger
import org.json.JSONObject
import java.io.File

/** Файлы лаборатории: своя папка приложения. Пишем через временный файл, чтобы обрыв не испортил версию. */
class LabFiles(context: Context) : Box {
    private val dir = File(context.filesDir, "lab").apply { mkdirs() }
    override fun load(name: String) = File(dir, name).takeIf { it.exists() }?.readText()
    override fun save(name: String, text: String) { val t = File(dir, "$name.tmp"); t.writeText(text); if (!t.renameTo(File(dir, name))) { File(dir, name).delete(); t.renameTo(File(dir, name)) } }
    override fun drop(name: String) { File(dir, name).delete() }
}

/** Лаборатория одна на приложение: серия идёт дальше, когда игрок ушёл с её экрана. */
object Lab {
    private var host: LabHost? = null
    /** Идёт ли настоящий бой: тогда лаборатория молчит. */ @Volatile var busy: () -> Boolean = { false }
    private fun asset(c: Context, n: String) = c.assets.open(n).bufferedReader().use { it.readText() }
    @Synchronized fun host(c: Context): LabHost = host ?: LabHost(asset(c, "duel/cards.txt"), runCatching { asset(c, "duel/net.txt") }.getOrNull(), LabFiles(c.applicationContext), busy = { busy() }).also { host = it }
    /** Веса и сеть, которые игрок поставил в «Тренировку 1 на 1»; null — заводские. */
    fun applied(c: Context) = runCatching { Versions(LabFiles(c.applicationContext), null).let { s -> if (s.applied == 0) null else s.get(s.applied) } }.getOrNull()
}

class LabBridge(private val context: Context, private val dark: Boolean, private val onPick: () -> Unit, private val onExit: () -> Unit) {
    private val ui = Handler(Looper.getMainLooper()); private var view: WebView? = null; val host = Lab.host(context)
    fun attach(v: WebView) { view = v; host.send = { json -> ui.post { view?.evaluateJavascript("window.onHost(" + JSONObject.quote(json) + ")", null) } }; host.share = { n, t -> ui.post { send(n, t) } } }
    fun close() { view = null; host.send = {}; host.share = { _, _ -> } }
    fun back() { val v = view; if (v == null) onExit() else v.evaluateJavascript("window.back()", null) }
    private fun send(name: String, text: String) { runCatching {
        val f = File(File(context.cacheDir, "share").apply { mkdirs() }, name); f.writeText(text); val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", f)
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "application/json"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }, "Отправить модель"))
    }.onFailure { Logger.log("Модель не отправилась: ${it.message}") } }
    fun picked(uri: Uri?) { if (uri == null) return; Thread { val t = runCatching { context.contentResolver.openInputStream(uri)!!.use { s -> val b = s.readBytes(); require(b.size <= MAX) { "Файл слишком большой" }; String(b) } }; t.onSuccess { host.import(it) }.onFailure { host.import("") } }.start() }
    @JavascriptInterface fun send(cmd: String) = host.receive(cmd)
    @JavascriptInterface fun pick() { ui.post { onPick() } }
    @JavascriptInterface fun dark(): Boolean = dark
    @JavascriptInterface fun exit() { ui.post { onExit() } }
    private companion object { const val MAX = 2_000_000 }
}

/** Окно «Лаборатория»: виртуальные бои, версии ИИ и эволюция. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LabScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    var bridge: LabBridge? = null
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { bridge?.picked(it) }
    bridge = remember { runCatching { LabBridge(context, dark, { picker.launch("*/*") }, onBack) }.onFailure { Logger.log("Лаборатория не открылась: ${it.message}") }.getOrNull() }
    val b = bridge
    if (b == null) { DisposableEffect(Unit) { onBack(); onDispose { } }; return }
    BackHandler { b.back() }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                settings.javaScriptEnabled = true
                settings.blockNetworkLoads = true
                settings.textZoom = 100
                isVerticalScrollBarEnabled = false
                keepScreenOn = true
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true
                }
                setBackgroundColor(if (dark) 0xFF141218.toInt() else 0xFFFEF7FF.toInt())
                addJavascriptInterface(b, "Android")
                b.attach(this)
                loadUrl("file:///android_asset/lab/index.html")
            }
        },
        onRelease = { it.destroy() },
    )
    DisposableEffect(b) { onDispose { b.close() } }
}
