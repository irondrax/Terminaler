package de.irondrax.terminaler.mobile

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.irondrax.terminaler.mobile.data.Server
import de.irondrax.terminaler.mobile.session.SessionState
import de.irondrax.terminaler.mobile.session.server
import de.irondrax.terminaler.mobile.ui.AppViewModel
import de.irondrax.terminaler.mobile.ui.Screen
import de.irondrax.terminaler.mobile.ui.home.HomeScreen
import de.irondrax.terminaler.mobile.ui.server.ServerEditScreen
import de.irondrax.terminaler.mobile.ui.settings.SettingsScreen
import de.irondrax.terminaler.mobile.ui.terminal.SessionActions
import de.irondrax.terminaler.mobile.ui.terminal.SessionScreen
import de.irondrax.terminaler.mobile.ui.theme.Themes
import de.irondrax.terminaler.mobile.ui.theme.TerminalerTheme

// FragmentActivity statt ComponentActivity: wird für die Abfrage per Fingerabdruck (BiometricPrompt) gebraucht.
class MainActivity : FragmentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val data by vm.data.collectAsStateWithLifecycle()
            val dark = Themes.appTheme(data.settings.appTheme).dark
            LaunchedEffect(dark) {
                val style = if (dark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            TerminalerTheme(data.settings.appTheme) {
                App(vm)
            }
        }
    }
}

@Composable
private fun App(vm: AppViewModel) {
    val data by vm.data.collectAsStateWithLifecycle()
    val screen by vm.screen.collectAsStateWithLifecycle()
    val session by vm.sessions.state.collectAsStateWithLifecycle()
    val hostKey by vm.sessions.hostKeyPrompt.collectAsStateWithLifecycle()
    val update by vm.updater.state.collectAsStateWithLifecycle()
    val scan by vm.scan.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        vm.messages.collect { snackbar.showSnackbar(it) }
    }
    AskForNotifications(vm, session)

    // Tipp auf ein Widget
    val app = LocalContext.current.applicationContext as TerminalerApp
    val launch by app.launchRequest.collectAsStateWithLifecycle()
    LaunchedEffect(launch) {
        launch?.let {
            app.launchRequest.value = null
            vm.launch(it)
        }
    }
    val sessionRequest by vm.sessionRequest.collectAsStateWithLifecycle()
    val switchRequest by vm.switchRequest.collectAsStateWithLifecycle()

    Box(Modifier.fillMaxSize()) {
        when (val s = screen) {
            Screen.Home -> HomeScreen(
                servers = data.servers,
                activeServerId = (session as? SessionState.Connected)?.server?.id,
                update = update,
                onConnect = { server -> openServer(vm, server, session) },
                onAdd = { vm.navigate(Screen.EditServer(null)) },
                onEdit = { vm.navigate(Screen.EditServer(it.id)) },
                onDelete = { vm.deleteServer(it.id) },
                onSettings = { vm.navigate(Screen.Settings) },
                onUpdateDownload = vm.updater::download,
                onUpdateInstall = vm.updater::install,
                onUpdateDismiss = vm.updater::dismiss,
                onCopied = { vm.message("Befehl kopiert") },
            )

            is Screen.EditServer -> {
                BackHandler { vm.navigate(Screen.Home) }
                ServerEditScreen(
                    server = s.serverId?.let { id -> data.servers.firstOrNull { it.id == id } },
                    scan = scan,
                    onStartScan = vm::startScan,
                    onSave = vm::saveServer,
                    onDelete = { vm.deleteServer(it.id) },
                    onBack = { vm.navigate(Screen.Home) },
                )
            }

            Screen.Settings -> {
                BackHandler { vm.navigate(Screen.Home) }
                SettingsScreen(
                    settings = data.settings,
                    version = vm.updater.currentVersion,
                    update = update,
                    onChange = vm::updateSettings,
                    onClearHistory = {
                        vm.store.clearHistory()
                        vm.message("Verlauf gelöscht")
                    },
                    onCheckUpdate = { vm.updater.check(manual = true) },
                    onDownloadUpdate = vm.updater::download,
                    onInstallUpdate = vm.updater::install,
                    onBack = { vm.navigate(Screen.Home) },
                )
            }

            Screen.Session -> {
                if (session is SessionState.Idle) {
                    // z. B. über die Benachrichtigung getrennt
                    LaunchedEffect(Unit) { vm.navigate(Screen.Home) }
                } else {
                    val serverId = session.server?.id
                    SessionScreen(
                        sessions = vm.sessions,
                        state = session,
                        hostKeyPrompt = hostKey,
                        history = serverId?.let { data.history[it] }.orEmpty(),
                        settings = data.settings,
                        actions = remember(vm) { sessionActions(vm) },
                        request = sessionRequest,
                        onRequestDone = vm::sessionRequestDone,
                    )
                }
            }
        }

        switchRequest?.let { request ->
            val next = data.servers.firstOrNull { it.id == request.serverId }?.name.orEmpty()
            AlertDialog(
                onDismissRequest = { vm.answerSwitch(false) },
                title = { Text("Zu „$next“ wechseln?") },
                text = { Text("Du bist gerade mit „${session.server?.name.orEmpty()}“ verbunden. Diese Verbindung wird dabei getrennt.") },
                confirmButton = { TextButton(onClick = { vm.answerSwitch(true) }) { Text("Wechseln") } },
                dismissButton = { TextButton(onClick = { vm.answerSwitch(false) }) { Text("Abbrechen") } },
            )
        }

        SnackbarHost(
            snackbar,
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = if (screen == Screen.Session) 150.dp else 80.dp),
        )
    }
}

/**
 * Ab Android 13 zeigt das Handy die Verbindungs-Benachrichtigung mit "Trennen" nur mit Erlaubnis.
 * Einmal fragen, sobald die erste Verbindung steht; ohne Erlaubnis funktioniert alles andere weiter.
 */
@Composable
private fun AskForNotifications(vm: AppViewModel, session: SessionState) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val app = LocalContext.current.applicationContext as TerminalerApp
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Die Benachrichtigung wurde ohne Erlaubnis verschluckt: jetzt noch einmal anzeigen.
        val connected = vm.sessions.state.value as? SessionState.Connected
        if (granted && connected != null) app.showConnection(connected.server)
    }
    val connected = session is SessionState.Connected
    LaunchedEffect(connected) {
        if (!connected || vm.store.settings.notificationsAsked) return@LaunchedEffect
        vm.updateSettings { it.copy(notificationsAsked = true) }
        if (ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

private fun openServer(vm: AppViewModel, server: Server, session: SessionState) {
    val active = session as? SessionState.Connected
    if (active != null && active.server.id == server.id) {
        vm.navigate(Screen.Session) // Verbindung besteht noch
    } else {
        vm.connect(server)
    }
}

private fun sessionActions(vm: AppViewModel) = object : SessionActions {
    override fun reconnect(server: Server, password: String?, remember: Boolean) = vm.connect(server, password, remember)
    override fun leave() = vm.leaveSession()
    override fun editServer(server: Server) {
        vm.sessions.disconnect()
        vm.navigate(Screen.EditServer(server.id))
    }
    override fun recordCommand(cmd: String) = vm.sessions.recordCommand(cmd)
    override fun togglePin(cmd: String) {
        vm.sessions.currentServer?.let { vm.store.togglePin(it.id, cmd) }
    }
    override fun removeHistory(cmd: String) {
        vm.sessions.currentServer?.let { vm.store.removeHistory(it.id, cmd) }
    }
    override fun setFontSize(size: Int) = vm.updateSettings { it.copy(fontSize = size) }
    override fun setKeyBar(visible: Boolean) = vm.updateSettings { it.copy(keyBar = visible) }
    override fun message(text: String) = vm.message(text)
    override fun savedPassword(server: Server): String? = vm.store.getServerSecret(server.id)
    override fun setDesktopUnits(units: Int) = vm.updateSettings { it.copy(desktopUnits = units) }
    override fun moveDesktopButton(x: Float, y: Float) = vm.updateSettings { it.copy(desktopButtonX = x, desktopButtonY = y) }
    override fun desktopHelpSeen() = vm.updateSettings { it.copy(desktopHelpSeen = true) }
}
