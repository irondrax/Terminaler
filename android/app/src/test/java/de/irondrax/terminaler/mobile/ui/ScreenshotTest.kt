package de.irondrax.terminaler.mobile.ui

import androidx.compose.runtime.Composable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import de.irondrax.terminaler.mobile.ui.terminal.CommandBar
import de.irondrax.terminaler.mobile.ui.terminal.InputMode
import de.irondrax.terminaler.mobile.ui.terminal.KeyBar
import de.irondrax.terminaler.mobile.ui.terminal.PasswordAssist
import de.irondrax.terminaler.mobile.ui.theme.Themes
import androidx.compose.ui.test.junit4.createComposeRule
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import de.irondrax.terminaler.mobile.data.HistoryEntry
import de.irondrax.terminaler.mobile.data.SecretCipher
import de.irondrax.terminaler.mobile.data.Server
import de.irondrax.terminaler.mobile.data.Settings
import de.irondrax.terminaler.mobile.data.Store
import de.irondrax.terminaler.mobile.session.SessionManager
import de.irondrax.terminaler.mobile.session.SessionState
import de.irondrax.terminaler.mobile.ssh.FoundDevice
import de.irondrax.terminaler.mobile.ssh.FriendlyError
import de.irondrax.terminaler.mobile.ui.desktop.DesktopActions
import de.irondrax.terminaler.mobile.ui.desktop.DesktopScreen
import de.irondrax.terminaler.mobile.ui.home.HomeScreen
import de.irondrax.terminaler.mobile.ui.server.ServerEditScreen
import de.irondrax.terminaler.mobile.ui.settings.SettingsScreen
import de.irondrax.terminaler.mobile.ui.terminal.HistorySheet
import de.irondrax.terminaler.mobile.ui.terminal.SessionActions
import de.irondrax.terminaler.mobile.ui.terminal.SessionScreen
import de.irondrax.terminaler.mobile.ui.theme.TerminalerTheme
import de.irondrax.terminaler.mobile.update.UpdateState
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Rendert die Bildschirme ohne Emulator. Bilder erzeugen:
 *   ./gradlew recordRoborazziDebug --tests '*ScreenshotTest*'
 * Sie landen in docs/android/ (für die Anleitung).
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val tmp = TemporaryFolder()

    private val now = System.currentTimeMillis()
    private val servers = listOf(
        Server("1", "Mint-Server", "192.168.178.20", 22, "matthias", secret = "x", lastUsed = now - 5 * 60_000),
        Server("2", "Raspberry Pi", "192.168.178.31", 22, "pi", lastUsed = now - 26 * 3600_000),
        Server("3", "NAS", "nas.fritz.box", 2222, "admin", lastUsed = null),
    )
    private val history = listOf(
        HistoryEntry("df -h /", now - 60_000, 4, pinned = true),
        HistoryEntry("sudo apt update && sudo apt upgrade", now - 3 * 60_000, 2, pinned = true),
        HistoryEntry("ls -la /etc", now - 10 * 60_000),
        HistoryEntry("htop", now - 50 * 60_000, 3),
        HistoryEntry("systemctl status ssh", now - 3 * 3600_000),
        HistoryEntry("cat /var/log/syslog | tail -20", now - 26 * 3600_000),
    )

    private fun shot(name: String, theme: String = "nachtblau", dir: File = DOCS, content: @Composable () -> Unit) {
        compose.setContent { TerminalerTheme(theme) { content() } }
        compose.waitForIdle()
        captureScreenRoboImage(File(dir, "$name.png").path)
    }

    @Test fun home() = shot("home") {
        HomeScreen(
            servers = servers, activeServerId = null, update = UpdateState.Idle,
            onConnect = {}, onAdd = {}, onEdit = {}, onDelete = {}, onSettings = {},
            onUpdateDownload = {}, onUpdateInstall = {}, onUpdateDismiss = {}, onCopied = {},
        )
    }

    @Test fun homeDay() = shot("home-tag", theme = "tag") {
        HomeScreen(
            servers = servers, activeServerId = "1", update = UpdateState.Idle,
            onConnect = {}, onAdd = {}, onEdit = {}, onDelete = {}, onSettings = {},
            onUpdateDownload = {}, onUpdateInstall = {}, onUpdateDismiss = {}, onCopied = {},
        )
    }

    @Test fun welcome() = shot("willkommen", theme = "polarlicht") {
        HomeScreen(
            servers = emptyList(), activeServerId = null, update = UpdateState.Idle,
            onConnect = {}, onAdd = {}, onEdit = {}, onDelete = {}, onSettings = {},
            onUpdateDownload = {}, onUpdateInstall = {}, onUpdateDismiss = {}, onCopied = {},
        )
    }

    @Test fun editServer() = shot("server") {
        ServerEditScreen(
            server = null,
            scan = ScanState.Done(
                listOf(
                    FoundDevice("192.168.178.20", "mint-pc.fritz.box", "SSH-2.0-OpenSSH_9.6p1 Ubuntu-3ubuntu13", "Linux (Ubuntu/Mint/Debian)", false),
                    FoundDevice("192.168.178.31", "raspberrypi", "SSH-2.0-OpenSSH_9.2p1 Raspbian-2", "Raspberry Pi", false),
                ),
            ),
            onStartScan = {}, onSave = { _, _ -> null }, onDelete = {}, onBack = {},
        )
    }

    @Test fun settings() = shot("einstellungen") {
        SettingsScreen(
            settings = Settings(), version = "1.0.0", update = UpdateState.UpToDate,
            onChange = {}, onClearHistory = {}, onCheckUpdate = {}, onDownloadUpdate = {}, onInstallUpdate = {}, onBack = {},
        )
    }

    // Die WebView (xterm.js) zeichnet unter Robolectric nichts. Für docs/android/terminal.png wird
    // der Terminalinhalt separat im Browser gerendert und in dieses Bild eingesetzt.
    @Test fun session() = shot("terminal-rahmen", dir = File("build/screenshots")) {
        SessionScreen(
            sessions = sessions(),
            state = SessionState.Connected(servers[0]),
            hostKeyPrompt = null,
            history = history,
            settings = Settings(),
            actions = noActions,
        )
    }

    // Wie beim Terminal: Das Bild des Desktops wird für docs/android/desktop.png separat eingesetzt.
    @Test fun desktop() = shot("desktop-rahmen", dir = File("build/screenshots")) { DesktopFrame() }

    @Test
    @Config(qualifiers = "w852dp-h393dp-land-xxhdpi")
    fun desktopLandscape() = shot("desktop-quer-rahmen", dir = File("build/screenshots")) { DesktopFrame() }

    @Composable
    private fun DesktopFrame() = DesktopScreen(
        sessions(), servers[0], Settings(desktopHelpSeen = true),
        object : DesktopActions {
            override fun close() = Unit
            override fun install() = Unit
            override fun setUnits(units: Int) = Unit
            override fun helpSeen() = Unit
            override fun message(text: String) = Unit
        },
    )

    @Test fun sessionError() = shot("fehler") {
        SessionScreen(
            sessions = sessions(),
            state = SessionState.Failed(
                servers[0],
                FriendlyError(
                    "Server lehnt die Verbindung ab",
                    "Der Rechner 192.168.178.20 ist erreichbar, aber dort läuft kein SSH-Dienst.\nÖffne auf dem Linux-Mint-Server ein Terminal und gib ein:",
                    "sudo apt install openssh-server",
                ),
            ),
            hostKeyPrompt = null,
            history = history,
            settings = Settings(),
            actions = noActions,
        )
    }

    @Test fun passwordPrompt() = shot("passwort") {
        // Unterer Bereich bei einer sudo-Passwortabfrage (das Terminal selbst zeichnet unter Robolectric nicht).
        Column(
            Modifier.fillMaxSize().background(Themes.app[0].terminal.background),
            verticalArrangement = Arrangement.Bottom,
        ) {
            Column(Modifier.background(Themes.app[0].bgElev).padding(top = 6.dp)) {
                PasswordAssist {}
                KeyBar(ctrlArmed = false) {}
                CommandBar(
                    mode = InputMode.PASSWORD,
                    value = TextFieldValue(""),
                    onValueChange = {}, onSend = {}, onToggleDirect = {},
                    focusRequester = FocusRequester(),
                    enabled = true,
                )
            }
        }
    }

    @Test fun historySheet() = shot("verlauf") {
        HistorySheet(history = history, onDismiss = {}, onInsert = {}, onRun = {}, onTogglePin = {}, onRemove = {})
    }

    private fun sessions() = SessionManager(
        Store(
            File(tmp.root, "d.json"),
            object : SecretCipher {
                override fun encrypt(plain: String) = plain
                override fun decrypt(encrypted: String) = encrypted
            },
        ),
    )

    private val noActions = object : SessionActions {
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
        override fun desktopHelpSeen() = Unit
    }

    companion object {
        /** docs/android im Hauptprojekt (Tests laufen im Ordner android/app). */
        private val DOCS = File("../../docs/android")
    }
}
