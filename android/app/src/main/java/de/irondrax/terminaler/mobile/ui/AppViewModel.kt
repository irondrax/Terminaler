package de.irondrax.terminaler.mobile.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.irondrax.terminaler.mobile.TerminalerApp
import de.irondrax.terminaler.mobile.data.Server
import de.irondrax.terminaler.mobile.data.ServerInput
import de.irondrax.terminaler.mobile.data.Settings
import de.irondrax.terminaler.mobile.data.StoreException
import de.irondrax.terminaler.mobile.session.SessionState
import de.irondrax.terminaler.mobile.ssh.FoundDevice
import de.irondrax.terminaler.mobile.ssh.NetworkScanner
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Home : Screen
    data class EditServer(val serverId: String?) : Screen
    data object Session : Screen
    data object Settings : Screen
}

sealed interface ScanState {
    data object Idle : ScanState
    data class Running(val done: Int, val total: Int) : ScanState
    data class Done(val devices: List<FoundDevice>, val noNetwork: Boolean = false) : ScanState
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val container = app as TerminalerApp
    val store = container.store
    val sessions = container.sessions
    val updater = container.updater

    val data = store.data

    private val _screen = MutableStateFlow<Screen>(
        if (sessions.state.value is SessionState.Idle) Screen.Home else Screen.Session,
    )
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    private val _scan = MutableStateFlow<ScanState>(ScanState.Idle)
    val scan: StateFlow<ScanState> = _scan.asStateFlow()
    private var scanJob: Job? = null

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    init {
        if (store.settings.autoUpdate) updater.check()
    }

    fun message(text: String) {
        _messages.trySend(text)
    }

    fun navigate(to: Screen) {
        if (to !is Screen.EditServer) cancelScan()
        _screen.value = to
    }

    // ---------- Server ----------

    fun connect(server: Server, password: String? = null, remember: Boolean = false) {
        sessions.connect(server, password, remember)
        _screen.value = Screen.Session
    }

    /** Speichert den Server. Liefert eine Fehlermeldung oder null. */
    fun saveServer(input: ServerInput, connectAfter: Boolean): String? = try {
        val server = store.saveServer(input)
        cancelScan()
        if (connectAfter) {
            // Ohne "Passwort merken" das eingegebene Passwort nur für diese Verbindung verwenden.
            if (!input.rememberPassword && !input.password.isNullOrEmpty()) {
                connect(server, input.password, remember = false)
            } else {
                connect(server)
            }
        } else {
            _screen.value = Screen.Home
        }
        null
    } catch (e: StoreException) {
        e.message
    }

    fun deleteServer(id: String) {
        if (sessions.currentServer?.id == id) sessions.disconnect()
        store.deleteServer(id)
        _screen.value = Screen.Home
    }

    fun leaveSession() {
        sessions.disconnect()
        _screen.value = Screen.Home
    }

    // ---------- Einstellungen ----------

    fun updateSettings(transform: (Settings) -> Settings) {
        store.updateSettings(transform)
    }

    // ---------- Netzwerksuche ----------

    fun startScan() {
        if (scanJob?.isActive == true) return
        scanJob = viewModelScope.launch {
            val addresses = NetworkScanner.localAddresses()
            if (addresses.isEmpty()) {
                _scan.value = ScanState.Done(emptyList(), noNetwork = true)
                return@launch
            }
            _scan.value = ScanState.Running(0, 254 * addresses.map { it.substringBeforeLast('.') }.distinct().size)
            val found = NetworkScanner.scan(addresses = addresses) { done, total ->
                _scan.value = ScanState.Running(done, total)
            }
            _scan.value = ScanState.Done(found)
        }
    }

    fun cancelScan() {
        scanJob?.cancel()
        scanJob = null
        _scan.value = ScanState.Idle
    }
}
