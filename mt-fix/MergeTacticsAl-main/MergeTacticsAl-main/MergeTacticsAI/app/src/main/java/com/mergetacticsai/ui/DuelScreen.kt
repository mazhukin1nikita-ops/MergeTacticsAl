package com.mergetacticsai.ui

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.mergetacticsai.duel.Host
import com.mergetacticsai.live.OrtSmash
import com.mergetacticsai.util.Logger
import org.json.JSONObject

/** Мост между страницей и движком: страница зовёт [send], движок отвечает через window.onHost. Интернет не нужен: всё лежит в приложении. */
class DuelBridge(context: Context, private val dark: Boolean, private val onExit: () -> Unit) {
    private val ui = Handler(Looper.getMainLooper())
    private val prefs = context.getSharedPreferences("duel", Context.MODE_PRIVATE)
    private var view: WebView? = null
    /** Версия, которую игрок поставил из лаборатории. */ private val lab = Lab.applied(context)
    private val net = if (lab != null) lab.net else runCatching { context.assets.open("duel/net.txt").bufferedReader().use { it.readText() } }.getOrNull()
    private val host = Host(
        context.assets.open("duel/cards.txt").bufferedReader().use { it.readText() }, net,
        load = { prefs.getString(it, "") ?: "" },
        save = { k, v -> prefs.edit().putString(k, v).apply() },
        send = { json -> ui.post { view?.evaluateJavascript("window.onHost(" + JSONObject.quote(json) + ")", null) } },
        smash = { OrtSmash(context.assets.open("live/smash.onnx").use { it.readBytes() }) to context.assets.open("live/smash_names.txt").bufferedReader().use { it.readText() } },
        weights = lab?.weights,
    )

    fun attach(v: WebView) { view = v }
    fun close() { view = null; host.close() }
    fun back() { val v = view; if (v == null) onExit() else v.evaluateJavascript("window.back()", null) }

    @JavascriptInterface fun send(cmd: String) = host.receive(cmd)
    @JavascriptInterface fun dark(): Boolean = dark
    @JavascriptInterface fun exit() { ui.post { onExit() } }
}

/** Окно «Тренировка 1 на 1»: обычный режим с башнями, играет сам игрок. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun DuelScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val bridge = remember { runCatching { DuelBridge(context.applicationContext, dark, onBack) }.onFailure { Logger.log("Тренировка не открылась: ${it.message}") }.getOrNull() }
    if (bridge == null) { DisposableEffect(Unit) { onBack(); onDispose { } }; return }
    BackHandler { bridge.back() }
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
                addJavascriptInterface(bridge, "Android")
                bridge.attach(this)
                loadUrl("file:///android_asset/duel/index.html")
            }
        },
        onRelease = { it.destroy() },
    )
    DisposableEffect(bridge) { onDispose { bridge.close() } }
}
