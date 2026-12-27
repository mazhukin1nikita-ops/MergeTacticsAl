package com.mergetacticsai.ui

import android.annotation.SuppressLint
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
import com.mergetacticsai.live.LiveHost
import com.mergetacticsai.live.Phone
import com.mergetacticsai.util.Logger

/** Мост между страницей и ботом: каждый вызов сразу возвращает ответ. */
class LiveBridge(cards: String, private val dark: Boolean, phone: Phone, private val ui: (() -> Unit) -> Unit, private val onExit: () -> Unit) {
    private val host = LiveHost(cards, phone); private var view: WebView? = null
    fun attach(v: WebView) { view = v }
    fun close() { view = null }
    fun back() { val v = view; if (v == null) onExit() else v.evaluateJavascript("window.back()", null) }
    @JavascriptInterface fun send(cmd: String): String = runCatching { host.receive(cmd) }.getOrElse { Logger.log("Экран бота: ${it.message}"); "{}" }
    @JavascriptInterface fun dark(): Boolean = dark
    @JavascriptInterface fun exit() { ui { onExit() } }
}

/** Окно «Бот играет обычный бой»: бот сам играет в настоящей игре, а игрок заходит против него с другого телефона. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LiveScreen(phone: Phone, ui: (() -> Unit) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val bridge = remember { runCatching { LiveBridge(listOf("duel/cards.txt", "live/cards_extra.txt").joinToString("\n") { n -> context.assets.open(n).bufferedReader().use { it.readText() } }, dark, phone, ui, onBack) }.onFailure { Logger.log("Окно бота не открылось: ${it.message}") }.getOrNull() }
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
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true
                }
                setBackgroundColor(if (dark) 0xFF141218.toInt() else 0xFFFEF7FF.toInt())
                addJavascriptInterface(bridge, "Android")
                bridge.attach(this)
                loadUrl("file:///android_asset/live/index.html")
            }
        },
        onRelease = { it.destroy() },
    )
    DisposableEffect(bridge) { onDispose { bridge.close() } }
}
