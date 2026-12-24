package de.irondrax.terminaler.mobile.ui.desktop

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import de.irondrax.terminaler.mobile.session.FlowGate
import de.irondrax.terminaler.mobile.session.SessionManager
import de.irondrax.terminaler.mobile.ssh.DesktopStart
import de.irondrax.terminaler.mobile.ssh.DesktopStatus
import de.irondrax.terminaler.mobile.ssh.SshSocket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean

/** Was der Desktop-Bildschirm gerade zeigt. */
sealed interface DesktopView {
    data object Starting : DesktopView
    data object Connected : DesktopView
    data object MissingVnc : DesktopView
    data object MissingDesktop : DesktopView
    /** Im Desktop abgemeldet oder auf dem Server beendet. */
    data object Closed : DesktopView
    data class Failed(val detail: String) : DesktopView
}

interface DesktopListener {
    fun onView(next: DesktopView)
    /** Im Desktop wurde Text kopiert. */
    fun onClipboard(text: String)
    /** Android hat den Darstellungsprozess beendet: Es wird eine neue Anzeige gebraucht. */
    fun onGone()
}

/**
 * Zeigt den grafischen Desktop des Servers (noVNC in einer WebView, siehe assets/desktop/desktop.js).
 * Die Bilddaten kommen durch die bestehende SSH-Verbindung; die WebView selbst hat keinen Netzwerkzugriff.
 */
@SuppressLint("SetJavaScriptEnabled")
class DesktopController(
    context: Context,
    private val sessions: SessionManager,
    private var units: Int,
    private val listener: DesktopListener,
) {
    private val assets = context.applicationContext.assets
    private val script by lazy { assets.open("desktop/desktop-start.sh").bufferedReader().use { it.readText() } }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val main = Handler(Looper.getMainLooper())
    private val json = Json
    private val pending = ByteArrayOutputStream()
    private val flushScheduled = AtomicBoolean(false)
    private val gate = FlowGate(MAX_IN_FLIGHT)
    private var job: Job? = null
    private var ready = false
    private var paused = false
    private var destroyed = false
    @Volatile private var socket: SshSocket? = null

    val webView: WebView = WebView(context).apply {
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        setBackgroundColor(Color.BLACK)
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        // Getippt wird über das Eingabefeld der App
        isFocusable = false
        isFocusableInTouchMode = false
        settings.apply {
            javaScriptEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            setSupportZoom(false)
            textZoom = 100
        }
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?) = true

            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?) = serve(request?.url?.toString().orEmpty())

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
        loadUrl(ORIGIN + "index.html")
    }

    /** Liefert die Seite aus der App. Alles andere gibt es nicht – nichts geht ins Internet. */
    private fun serve(url: String): WebResourceResponse {
        val name = url.removePrefix(ORIGIN)
        val type = FILES[name]
        if (type == null || !url.startsWith(ORIGIN)) {
            return WebResourceResponse("text/plain", "utf-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
        }
        return WebResourceResponse(type, "utf-8", assets.open("desktop/$name"))
    }

    // ---------- Verbindung ----------

    /** Öffnet den Desktop (neu). */
    fun open() {
        closeSocket()
        listener.onView(DesktopView.Starting)
        js("D.open($units)")
    }

    /** App nicht zu sehen: nichts mehr empfangen und zeichnen. Der Desktop läuft auf dem Server weiter. */
    fun pause() {
        paused = true
        closeSocket()
        js("D.stop()")
    }

    fun resume() {
        if (!paused) return
        paused = false
        if (ready) open()
    }

    private fun connect(width: Int, height: Int, ratio: Double) {
        if (paused) return
        closeSocket()
        job = scope.launch {
            val result = sessions.openDesktop(script, width, height, ratio)
            val s = result.socket
            if (s == null) {
                listener.onView(
                    when (result.status) {
                        DesktopStatus.MISSING_VNC -> DesktopView.MissingVnc
                        DesktopStatus.MISSING_DESKTOP -> DesktopView.MissingDesktop
                        else -> DesktopView.Failed(result.detail)
                    },
                )
                return@launch
            }
            socket = s
            js("D.start()") // erst die Anzeige, dann die Daten
            s.start(
                onData = { buf, n -> if (s === socket) receive(buf, n) },
                onClosed = { main.post { if (s === socket) js("D.closed()") } },
            )
        }
    }

    private fun receive(buf: ByteArray, n: Int) {
        gate.added(n)
        synchronized(pending) { pending.write(buf, 0, n) }
        if (flushScheduled.compareAndSet(false, true)) main.post(::flush)
        gate.await()
    }

    private fun flush() {
        flushScheduled.set(false)
        val bytes = synchronized(pending) { pending.toByteArray().also { pending.reset() } }
        var i = 0
        while (i < bytes.size) {
            val end = minOf(bytes.size, i + CHUNK)
            js("D.data('${Base64.encodeToString(bytes, i, end - i, Base64.NO_WRAP)}')")
            i = end
        }
    }

    /** Trennt nur die Anzeige; der Desktop läuft auf dem Server weiter. */
    private fun closeSocket() {
        job?.cancel()
        job = null
        val s = socket
        socket = null
        s?.close()
        synchronized(pending) { pending.reset() }
        gate.reset()
    }

    // ---------- Bedienung ----------

    fun type(text: String, ctrl: Boolean = false, alt: Boolean = false) = js("D.type(${json.encodeToString(text)},$ctrl,$alt)")

    /** Sondertaste mit ihrem X11-Namen, z. B. "Left" oder "Delete". */
    fun key(name: String, ctrl: Boolean = false, alt: Boolean = false) = js("D.key(${json.encodeToString(name)},$ctrl,$alt)")

    /** Wischen mit einem Finger zieht (true) oder scrollt (false). */
    fun setDrag(on: Boolean) = js("D.drag($on)")

    fun paste(text: String) = js("D.paste(${json.encodeToString(text)})")

    /** Darstellung größer oder kleiner (siehe `units` in desktop.js). */
    fun setUnits(value: Int) {
        if (value == units) return
        units = value
        js("D.resize($value)")
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        closeSocket()
        scope.cancel()
        main.removeCallbacksAndMessages(null)
        webView.removeJavascriptInterface("Android")
        webView.destroy()
    }

    private fun js(code: String) {
        if (ready && !destroyed) webView.evaluateJavascript(code, null)
    }

    /** Wird aus JavaScript aufgerufen (in einem Hintergrund-Thread der WebView). */
    private inner class Bridge {
        @JavascriptInterface
        fun ready() = post {
            ready = true
            if (!paused) open()
        }

        @JavascriptInterface
        fun open(width: Int, height: Int, ratio: Double) = post { connect(width, height, ratio) }

        @JavascriptInterface
        fun rescale(width: Int, height: Int, ratio: Double) = post {
            scope.launch { sessions.rescaleDesktop(script, width, height, ratio) }
        }

        @JavascriptInterface
        fun write(b64: String) {
            socket?.write(Base64.decode(b64, Base64.DEFAULT))
        }

        @JavascriptInterface
        fun ack(bytes: Int) = gate.consumed(bytes)

        @JavascriptInterface
        fun state(name: String) = post {
            if (name == "connected") {
                listener.onView(DesktopView.Connected)
            } else {
                closeSocket()
                listener.onView(DesktopView.Closed)
            }
        }

        @JavascriptInterface
        fun clipboard(text: String) = post { listener.onClipboard(text) }

        @JavascriptInterface
        fun haptic() = post { webView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }

        private fun post(action: () -> Unit) {
            main.post { if (!destroyed) action() }
        }
    }

    companion object {
        /** ".invalid" gibt es im Internet garantiert nicht; die Seite kommt immer aus der App. */
        const val ORIGIN = "https://terminaler.invalid/"
        val FILES = mapOf(
            "index.html" to "text/html",
            "desktop.css" to "text/css",
            "desktop.js" to "text/javascript",
            "novnc.js" to "text/javascript",
        )
        private const val CHUNK = 96 * 1024
        private const val MAX_IN_FLIGHT = 1024 * 1024
    }
}
