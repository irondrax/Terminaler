package de.irondrax.terminaler.mobile.ui

import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import de.irondrax.terminaler.mobile.data.HistoryEntry
import de.irondrax.terminaler.mobile.data.SecretCipher
import de.irondrax.terminaler.mobile.data.Server
import de.irondrax.terminaler.mobile.data.Settings
import de.irondrax.terminaler.mobile.data.Store
import de.irondrax.terminaler.mobile.session.SessionManager
import de.irondrax.terminaler.mobile.session.SessionState
import de.irondrax.terminaler.mobile.ui.terminal.SessionActions
import de.irondrax.terminaler.mobile.ui.terminal.SessionScreen
import de.irondrax.terminaler.mobile.ui.theme.TerminalerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import de.irondrax.terminaler.mobile.widget.LaunchRequest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Bedienung des Terminal-Bildschirms (die WebView selbst ist unter Robolectric nur ein Platzhalter). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class SessionScreenTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    @get:Rule val tmp = TemporaryFolder()

    private val server = Server("1", "Mint", "192.168.178.20", 22, "gg", secret = "x")

    private fun show(request: LaunchRequest? = null, onDone: () -> Unit = {}) {
        val cipher = object : SecretCipher {
            override fun encrypt(plain: String) = plain
            override fun decrypt(encrypted: String) = encrypted
        }
        val sessions = SessionManager(Store(File(tmp.root, "d.json"), cipher))
        compose.setContent {
            TerminalerTheme("nachtblau") {
                SessionScreen(
                    sessions, SessionState.Connected(server), null,
                    listOf(HistoryEntry("systemctl status ssh", 1)), Settings(suggestions = false), NoActions, request, onDone,
                )
            }
        }
        compose.waitForIdle()
    }

    private fun webView(): WebView? {
        fun find(v: View): WebView? = v as? WebView
            ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it)) } }
        return find(compose.activity.window.decorView)
    }

    @Test fun `Befehl aus dem Verlauf bleibt erhalten, wenn die Direkteingabe an war`() {
        show()
        compose.onNodeWithContentDescription("Direkteingabe einschalten").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Verlauf").performClick()
        compose.waitForIdle()
        compose.onNode(hasText("systemctl status ssh") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).assertTextEquals("systemctl status ssh")
    }

    @Test fun `Befehl aus dem Widget steht in der Befehlszeile und wird nicht ausgefuehrt`() {
        var done = 0
        show(LaunchRequest("1", command = "sudo reboot")) { done++ }
        compose.onNode(hasSetTextAction()).assertTextEquals("sudo reboot")
        assertEquals(1, done)
    }

    @Test fun `Wunsch fuer einen anderen Server wird nicht erfuellt`() {
        var done = 0
        show(LaunchRequest("2", command = "sudo reboot")) { done++ }
        compose.onNode(hasSetTextAction() and hasText("sudo reboot")).assertDoesNotExist()
        assertEquals(0, done)
    }

    @Test fun `beendet Android den Darstellungsprozess, wird das Terminal neu aufgebaut statt abzustuerzen`() {
        show()
        val old = webView()
        assertNotNull(old)
        var handled = false
        compose.runOnUiThread { handled = old!!.webViewClient.onRenderProcessGone(old, null) }
        assertTrue("unbehandelt beendet Android die ganze App", handled)
        compose.waitForIdle()
        assertNotNull(webView())
        assertNotSame(old, webView())
    }

    private object NoActions : SessionActions {
        override fun reconnect(server: Server, password: String?, remember: Boolean) = Unit
        override fun leave() = Unit
        override fun editServer(server: Server) = Unit
        override fun recordCommand(cmd: String) = Unit
        override fun togglePin(cmd: String) = Unit
        override fun removeHistory(cmd: String) = Unit
        override fun setFontSize(size: Int) = Unit
        override fun setKeyBar(visible: Boolean) = Unit
        override fun message(text: String) = Unit
        override fun savedPassword(server: Server): String? = null
        override fun setDesktopUnits(units: Int) = Unit
        override fun moveDesktopButton(x: Float, y: Float) = Unit
        override fun desktopHelpSeen() = Unit
    }
}
