package de.irondrax.terminaler.mobile.ui.terminal

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import androidx.compose.ui.graphics.toArgb
import de.irondrax.terminaler.mobile.session.FlowGate
import de.irondrax.terminaler.mobile.session.SessionManager
import de.irondrax.terminaler.mobile.session.TerminalSink
import de.irondrax.terminaler.mobile.ui.theme.Themes
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean

/** Zustand der aktuellen Terminalzeile, wie ihn das Terminal erkennt. */
@Serializable
data class PromptState(
    /** Ein Vollbildprogramm wie nano, htop oder less läuft. */
    val alt: Boolean = false,
    /** Die Shell wartet auf einen Befehl. */
    val atPrompt: Boolean = false,
    /** Hinter dem Prompt steht schon Text (z. B. nach Tab-Vervollständigung). */
    val typed: Boolean = false,
    /** Der Server fragt nach einem Passwort (z. B. sudo). */
    val password: Boolean = false,
    /** Die Abfrage gilt einem anderen Rechner oder Dienst (z. B. "Password for 'https://…':"). */
    val foreign: Boolean = false,
    /** Pfeiltasten im "Application Cursor"-Modus senden (z. B. in vim). */
    val app: Boolean = false,
)

interface TerminalListener {
    fun onTap()
    fun onLongPress()
    fun onPromptState(state: PromptState)
    fun onFontSizeChanged(size: Int)
    fun onCommand(cmd: String)
    /** Android hat den Darstellungsprozess beendet: Es wird ein neues Terminal gebraucht. */
    fun onGone()
}

/**
 * Steuert das Terminal (xterm.js in einer WebView) und verbindet es mit der SSH-Sitzung.
 */
@SuppressLint("SetJavaScriptEnabled")
class TerminalController(
    context: Context,
    private val sessions: SessionManager,
    fontSize: Int,
    appTheme: String,
    terminalTheme: String,
    private val listener: TerminalListener,
) : TerminalSink {
    private val main = Handler(Looper.getMainLooper())
    private val pending = ByteArrayOutputStream()
    private val flushScheduled = AtomicBoolean(false)
    private val gate = FlowGate(MAX_IN_FLIGHT)
    private var ready = false
    private var destroyed = false
    private val json = Json { ignoreUnknownKeys = true }

    val webView: WebView = WebView(context).apply {
        // Wichtig: Ohne feste Layout-Parameter gilt "wrap_content". Dann meldet Android der Seite die Höhe 0
        // und das Terminal hätte nur eine einzige Zeile.
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        // Größe geändert (z. B. Tastatur geöffnet, Handy gedreht): Terminal neu einpassen.
        addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) js("T.fit()")
        }
        setBackgroundColor(Themes.resolveTerminal(appTheme, terminalTheme).background.toArgb())
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        isFocusable = false
        isFocusableInTouchMode = false
        settings.apply {
            javaScriptEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
            textZoom = 100
        }
        webViewClient = object : WebViewClient() {
            // Keine fremden Seiten im Terminal öffnen.
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?) = true

            // Bei Speichermangel beendet Android den Darstellungsprozess, gern im Hintergrund.
            // Ohne diese Behandlung würde die ganze App samt SSH-Verbindung beendet.
            override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                if (!destroyed) {
                    (webView.parent as? ViewGroup)?.removeView(webView)
                    destroy()
                    listener.onGone()
                }
                return true
            }
        }
        addJavascriptInterface(Bridge(), "Android")
        loadUrl("file:///android_asset/terminal/index.html?fontSize=$fontSize&appTheme=$appTheme&termTheme=$terminalTheme")
    }

    // ---------- Ausgabe vom Server ----------

    override fun write(data: ByteArray, length: Int) {
        gate.added(length)
        synchronized(pending) { pending.write(data, 0, length) }
        if (flushScheduled.compareAndSet(false, true)) main.postDelayed(::flush, 12)
    }

    override fun awaitCapacity() = gate.await()

    override fun reset() {
        synchronized(pending) { pending.reset() }
        gate.reset()
        if (Looper.myLooper() == Looper.getMainLooper()) js("T.reset()") else main.post { js("T.reset()") }
    }

    private fun flush() {
        flushScheduled.set(false)
        if (!ready || destroyed) return
        val bytes = synchronized(pending) {
            val b = pending.toByteArray()
            pending.reset()
            b
        }
        writeChunks("write", bytes)
    }

    private fun writeChunks(function: String, bytes: ByteArray) {
        var i = 0
        while (i < bytes.size) {
            val end = minOf(bytes.size, i + CHUNK)
            js("T.$function('${Base64.encodeToString(bytes, i, end - i, Base64.NO_WRAP)}')")
            i = end
        }
    }

    // ---------- Steuerung ----------

    fun setTheme(appTheme: String, terminalTheme: String) {
        webView.setBackgroundColor(Themes.resolveTerminal(appTheme, terminalTheme).background.toArgb())
        js("T.setTheme('${appTheme.jsSafe()}','${terminalTheme.jsSafe()}')")
    }

    fun setFontSize(size: Int) = js("T.setFontSize($size)")

    /** Vor dem Senden von Enter: Befehl für den Verlauf aus der Terminalzeile lesen. */
    fun captureEnter() = js("T.captureEnter()")

    /** Vor dem Senden eines Befehls: in den Verlauf, aber nur wenn er sichtbar ist (keine verdeckten Eingaben). */
    fun captureText(text: String) = js("T.captureText(${json.encodeToString(text)})")

    fun scrollToBottom() = js("T.scrollToBottom()")

    /** Liefert den Text des Terminals (für "Text kopieren"). */
    fun requestText(callback: (String) -> Unit) {
        if (!ready) return callback("")
        webView.evaluateJavascript("T.text(3000)") { result ->
            callback(runCatching { json.decodeFromString<String>(result) }.getOrDefault(""))
        }
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        sessions.detach(this)
        gate.reset()
        main.removeCallbacksAndMessages(null)
        webView.removeJavascriptInterface("Android")
        webView.destroy()
    }

    private fun js(code: String) {
        if (!destroyed && ready) webView.evaluateJavascript(code, null)
    }

    private fun String.jsSafe() = filter { it.isLetterOrDigit() || it == '-' || it == '_' }

    /** Wird aus JavaScript aufgerufen (in einem Hintergrund-Thread der WebView). */
    private inner class Bridge {
        @JavascriptInterface
        fun ready(cols: Int, rows: Int) = main.post {
            if (destroyed) return@post
            sessions.resize(cols, rows)
            val replay = sessions.attach(this@TerminalController)
            synchronized(pending) {
                val rest = pending.toByteArray()
                pending.reset()
                pending.write(replay.unseen)
                pending.write(rest)
            }
            ready = true
            writeChunks("replay", replay.shown)
            flush()
        }

        @JavascriptInterface
        fun send(data: String) {
            sessions.write(data)
        }

        @JavascriptInterface
        fun ack(bytes: Int) = gate.consumed(bytes)

        @JavascriptInterface
        fun sendBinary(b64: String) {
            sessions.write(Base64.decode(b64, Base64.DEFAULT))
        }

        @JavascriptInterface
        fun resize(cols: Int, rows: Int) = main.post { sessions.resize(cols, rows) }

        @JavascriptInterface
        fun tap() = main.post { listener.onTap() }

        @JavascriptInterface
        fun longPress() = main.post { listener.onLongPress() }

        @JavascriptInterface
        fun command(cmd: String) = main.post { listener.onCommand(cmd) }

        @JavascriptInterface
        fun promptState(stateJson: String) = main.post {
            runCatching { json.decodeFromString<PromptState>(stateJson) }.getOrNull()?.let(listener::onPromptState)
        }

        @JavascriptInterface
        fun fontSize(size: Int) = main.post { listener.onFontSizeChanged(size) }
    }

    companion object {
        private const val CHUNK = 48 * 1024
        private const val MAX_IN_FLIGHT = 512 * 1024
    }
}
