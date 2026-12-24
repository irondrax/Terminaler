package de.irondrax.terminaler.mobile.ui

import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.lifecycle.Lifecycle
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import de.irondrax.terminaler.mobile.data.SecretCipher
import de.irondrax.terminaler.mobile.data.Server
import de.irondrax.terminaler.mobile.data.Settings
import de.irondrax.terminaler.mobile.data.Store
import de.irondrax.terminaler.mobile.session.SessionManager
import de.irondrax.terminaler.mobile.ui.desktop.DesktopActions
import de.irondrax.terminaler.mobile.ui.desktop.DesktopController
import de.irondrax.terminaler.mobile.ui.desktop.DesktopScreen
import de.irondrax.terminaler.mobile.ui.desktop.ScreenCorners
import de.irondrax.terminaler.mobile.ui.theme.TerminalerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Desktop-Bildschirm der App. Die Seite in der WebView wird hier durch Aufrufe der Brücke ersetzt. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w852dp-h393dp-land-xxhdpi")
class DesktopScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val tmp = TemporaryFolder()

    private var closed = 0
    private var helpSeen = 0
    private var moved: Pair<Float, Float>? = null
    private var settings by mutableStateOf(Settings())

    private fun show() {
        val cipher = object : SecretCipher {
            override fun encrypt(plain: String) = plain
            override fun decrypt(encrypted: String) = encrypted
        }
        val sessions = SessionManager(Store(File(tmp.root, "d.json"), cipher))
        compose.setContent {
            TerminalerTheme("nachtblau") {
                DesktopScreen(sessions, Server("1", "Mint", "192.168.178.20", 22, "gg"), settings, object : DesktopActions {
                    override fun close() { closed++ }
                    override fun install() = Unit
                    override fun setUnits(units: Int) = Unit
                    override fun moveButton(x: Float, y: Float) {
                        moved = x to y
                        settings = settings.copy(desktopButtonX = x, desktopButtonY = y) // wie in der App: gespeichert und wieder herein
                    }
                    override fun helpSeen() { helpSeen++ }
                    override fun message(text: String) = Unit
                })
            }
        }
        compose.waitForIdle()
    }

    private fun webView(): WebView {
        fun find(v: View): WebView? = v as? WebView
            ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it)) } }
        return find(compose.activity.window.decorView)!!
    }

    /** Ruft die Brücke so auf wie die Seite in der WebView. */
    private fun bridge(name: String, vararg args: Any) {
        val b = shadowOf(webView()).getJavascriptInterface("Android")
        val m = b.javaClass.methods.first { it.name == name && it.parameterCount == args.size }
        m.isAccessible = true
        m.invoke(b, *args)
        compose.waitForIdle()
    }

    private fun lastJs() = shadowOf(webView()).lastEvaluatedJavascript

    @Test fun `oeffnen, Anleitung beim ersten Mal, tippen und Sondertasten`() {
        show()
        compose.onNodeWithText("Desktop wird geöffnet …").assertExists()
        compose.onNodeWithContentDescription("Menü des Desktops").assertDoesNotExist()
        bridge("ready")
        assertEquals("D.open(540)", lastJs())
        bridge("state", "connected")
        compose.onNodeWithText("Verstanden").performClick()
        compose.waitForIdle()
        assertEquals(1, helpSeen)
        compose.onNodeWithContentDescription("Menü des Desktops").assertExists()

        // Jede Taste geht genau einmal hinaus, auch wenn das Feld intern immer gleich aussieht.
        val field = compose.onNodeWithContentDescription("Tastatureingabe für den Desktop")
        field.performTextInput("ä")
        compose.waitForIdle()
        assertEquals("D.type(\"ä\",false,false)", lastJs())
        field.performTextInput("\"'")
        compose.waitForIdle()
        assertEquals("D.type(\"\\\"'\",false,false)", lastJs())

        // Die Sondertasten erscheinen nur zusammen mit der Tastatur.
        compose.onNodeWithText("Strg").assertDoesNotExist()
        compose.runOnUiThread {
            val ime = androidx.core.view.WindowInsetsCompat.Builder()
                .setInsets(androidx.core.view.WindowInsetsCompat.Type.ime(), androidx.core.graphics.Insets.of(0, 0, 0, 300))
                .setVisible(androidx.core.view.WindowInsetsCompat.Type.ime(), true).build()
            androidx.core.view.ViewCompat.dispatchApplyWindowInsets(compose.activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0), ime)
        }
        compose.waitForIdle()
        // Strg gilt für genau eine Taste.
        compose.onNodeWithText("Strg").performClick()
        compose.waitForIdle()
        field.performTextInput("s")
        compose.waitForIdle()
        assertEquals("D.type(\"s\",true,false)", lastJs())
        compose.onNodeWithText("←").performClick()
        compose.waitForIdle()
        assertEquals("D.key(\"Left\",false,false)", lastJs())
    }

    @Test fun `immer quer und ohne Leisten, der Knopf laesst sich verschieben und oeffnet das Menue`() {
        show()
        assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, compose.activity.requestedOrientation)
        bridge("ready")
        bridge("state", "connected")
        compose.onNodeWithText("Verstanden").performClick()
        compose.waitForIdle()
        captureScreenRoboImage("build/screenshots/desktop-rahmen.png")
        val button = compose.onNodeWithContentDescription("Menü des Desktops")
        button.performTouchInput { swipe(center, center + androidx.compose.ui.geometry.Offset(-600f, 200f), 300) }
        compose.waitForIdle()
        assertTrue("verschoben: $moved", moved!!.first in 0.5f..0.9f && moved!!.second in 0.5f..0.8f)
        // Auch ein zweites und drittes Mal
        val first = moved!!
        button.performTouchInput { swipe(center, center + androidx.compose.ui.geometry.Offset(-600f, -200f), 300) }
        compose.waitForIdle()
        assertTrue("zweites Mal: $first -> $moved", moved!!.first < first.first - 0.1f && moved!!.second < first.second - 0.1f)
        val second = moved!!
        val left = button.fetchSemanticsNode().positionInRoot.x
        button.performTouchInput { swipe(center, center + androidx.compose.ui.geometry.Offset(500f, 0f), 300) }
        compose.waitForIdle()
        assertTrue("drittes Mal: $second -> $moved", moved!!.first > second.first + 0.1f)
        assertTrue("der Knopf selbst muss sich bewegen", button.fetchSemanticsNode().positionInRoot.x > left + 300)
        button.performClick()
        compose.waitForIdle()
        captureScreenRoboImage("build/screenshots/desktop-menue.png")
        for (label in listOf("Ziehen", "Tastatur", "Einfügen", "Größer", "Kleiner", "Hilfe")) compose.onNodeWithText(label).assertExists()
        // Die Anzeige füllt den Bildschirm bis auf den schmalen Rand für die abgerundeten Ecken
        // (die WebView-Attrappe selbst misst sich unter Robolectric nicht aus).
        val root = compose.activity.findViewById<ViewGroup>(android.R.id.content)
        val space = webView().parent as View
        val edge = ScreenCorners.inset(ScreenCorners.radius(root), root.width, root.height)
        assertEquals((root.width - 2 * edge.horizontal).toDouble(), space.width.toDouble(), 3.0)
        assertEquals((root.height - 2 * edge.vertical).toDouble(), space.height.toDouble(), 3.0)
        // „Ziehen“ schaltet das Wischen um und wieder zurück.
        for (on in listOf(true, false)) {
            compose.onNodeWithText("Ziehen").performClick()
            compose.waitForIdle()
            assertEquals("D.drag($on)", lastJs())
            if (on) captureScreenRoboImage("build/screenshots/desktop-ziehen.png")
            compose.onNodeWithContentDescription("Menü des Desktops").performClick()
            compose.waitForIdle()
            if (on) captureScreenRoboImage("build/screenshots/desktop-ziehen-menue.png")
        }
        compose.onNodeWithText("Terminal").performClick()
        assertEquals(1, closed)
    }

    @Test fun `Fehler wird angezeigt, danach geht es zum Terminal zurueck`() {
        show()
        bridge("ready")
        bridge("open", 1080, 1924, 2.0)
        compose.onNodeWithText("Du bist nicht mit dem Server verbunden.").assertExists()
        compose.onNodeWithText("Erneut versuchen").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Desktop wird geöffnet …").assertExists()
        bridge("state", "closed")
        compose.onNodeWithText("Desktop wurde geschlossen").assertExists()
        compose.onNodeWithText("Zum Terminal").performClick()
        assertEquals(1, closed)
    }

    @Test fun `im Hintergrund wird nichts uebertragen, danach geht es weiter`() {
        show()
        bridge("ready")
        bridge("state", "connected")
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        assertEquals("D.stop()", lastJs())
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
        assertEquals("D.open(540)", lastJs())
        compose.onNodeWithText("Desktop wird geöffnet …").assertExists()
    }

    @Test fun `die Seite kommt aus der App, sonst nichts`() {
        show()
        val client = webView().webViewClient
        fun status(url: String): Int {
            val request = object : android.webkit.WebResourceRequest {
                override fun getUrl() = android.net.Uri.parse(url)
                override fun isForMainFrame() = false
                override fun isRedirect() = false
                override fun hasGesture() = false
                override fun getMethod() = "GET"
                override fun getRequestHeaders() = emptyMap<String, String>()
            }
            val r = client.shouldInterceptRequest(webView(), request)!!
            return if (r.statusCode == 404) 404 else r.data.use { it.readBytes().size }.also { assertTrue(url, it > 100) }.let { 200 }
        }
        for (f in DesktopController.FILES.keys) assertEquals(f, 200, status(DesktopController.ORIGIN + f))
        assertEquals(404, status("https://example.com/index.html"))
        assertEquals(404, status(DesktopController.ORIGIN + "desktop-start.sh"))
        assertTrue(compose.activity.assets.open("desktop/desktop-start.sh").bufferedReader().readText().contains("Xtigervnc"))
    }
}
