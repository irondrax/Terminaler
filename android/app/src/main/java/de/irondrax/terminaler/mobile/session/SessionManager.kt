package de.irondrax.terminaler.mobile.session

import de.irondrax.terminaler.mobile.data.Server
import de.irondrax.terminaler.mobile.data.Store
import de.irondrax.terminaler.mobile.ssh.CloseReason
import de.irondrax.terminaler.mobile.ssh.ConnectAbortedException
import de.irondrax.terminaler.mobile.ssh.ConnectParams
import de.irondrax.terminaler.mobile.ssh.DesktopResult
import de.irondrax.terminaler.mobile.ssh.DesktopStart
import de.irondrax.terminaler.mobile.ssh.DesktopStatus
import de.irondrax.terminaler.mobile.ssh.FriendlyError
import de.irondrax.terminaler.mobile.ssh.FriendlyErrors
import de.irondrax.terminaler.mobile.ssh.HostKeyInfo
import de.irondrax.terminaler.mobile.ssh.SshConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface SessionState {
    data object Idle : SessionState
    data class Connecting(val server: Server) : SessionState
    data class Connected(val server: Server) : SessionState
    /** Es ist kein Passwort gespeichert oder das gespeicherte Passwort war falsch. */
    data class NeedPassword(val server: Server, val wrongPassword: Boolean) : SessionState
    data class Failed(val server: Server, val error: FriendlyError) : SessionState
    /** Die Verbindung war aufgebaut und wurde beendet ([error] = null: regulär, z. B. mit "exit"). */
    data class Ended(val server: Server, val error: FriendlyError?) : SessionState
}

val SessionState.server: Server?
    get() = when (this) {
        SessionState.Idle -> null
        is SessionState.Connecting -> server
        is SessionState.Connected -> server
        is SessionState.NeedPassword -> server
        is SessionState.Failed -> server
        is SessionState.Ended -> server
    }

/** Rückfrage beim ersten Verbinden (oder wenn sich der Fingerabdruck des Servers geändert hat). */
data class HostKeyPrompt(
    val info: HostKeyInfo,
    val previousFingerprint: String?,
    val answer: CompletableDeferred<Boolean>,
) {
    val changed: Boolean get() = previousFingerprint != null
}

/** Empfänger für die Ausgabe des Servers (das Terminal auf dem Bildschirm). */
interface TerminalSink {
    /** Neue Ausgabe. [data] wird danach wiederverwendet: nur die ersten [length] Bytes gelten, bei Bedarf kopieren. */
    fun write(data: ByteArray, length: Int)
    fun reset()
    /** Wartet kurz, wenn das Terminal mit der Verarbeitung nicht nachkommt (wird im Lese-Thread aufgerufen). */
    fun awaitCapacity() = Unit
}

/** Bisherige Ausgabe: [shown] war schon in einem Terminal zu sehen, [unseen] noch nicht. */
class Replay(val shown: ByteArray, val unseen: ByteArray)

/**
 * Hält die aktive SSH-Sitzung – unabhängig vom Bildschirm, damit sie z. B. beim Drehen des Handys
 * oder beim kurzen Wechsel in eine andere App erhalten bleibt.
 */
class SessionManager(
    private val store: Store,
    private val onActiveChanged: (active: Boolean, server: Server?) -> Unit = { _, _ -> },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow<SessionState>(SessionState.Idle)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private val _hostKeyPrompt = MutableStateFlow<HostKeyPrompt?>(null)
    val hostKeyPrompt: StateFlow<HostKeyPrompt?> = _hostKeyPrompt.asStateFlow()

    private var connection: SshConnection? = null
    @Volatile private var generation = 0
    private var cols = 80
    private var rows = 24

    // Bisherige Ausgabe, damit ein neu aufgebautes Terminal (z. B. nach dem Zurückkehren in die App) sie wieder zeigt.
    private val replayLock = Any()
    private val replay = ReplayBuffer(REPLAY_LIMIT)
    private var sink: TerminalSink? = null
    /** So viele Bytes am Ende von [replay] hat noch kein Terminal bekommen. */
    private var unseen = 0

    val currentServer: Server? get() = _state.value.server

    fun connect(server: Server, password: String? = null, rememberPassword: Boolean = false) {
        val gen = ++generation
        connection?.disconnect()
        connection = null
        _hostKeyPrompt.value?.answer?.complete(false)
        _hostKeyPrompt.value = null

        val usedSaved = password == null
        val pw = password ?: store.getServerSecret(server.id)
        if (pw == null) {
            _state.value = SessionState.NeedPassword(server, wrongPassword = false)
            return
        }

        synchronized(replayLock) {
            replay.clear()
            unseen = 0
            sink?.reset()
        }
        _state.value = SessionState.Connecting(server)

        val conn = SshConnection(
            verifyHostKey = { info -> verifyHostKey(gen, info) },
            onData = { buf, n -> if (gen == generation) deliver(buf, n) },
            onClose = { reason -> scope.launch { handleClose(gen, server, reason) } },
        )
        connection = conn
        scope.launch {
            try {
                conn.connect(ConnectParams(server.host, server.port, server.username, pw, cols, rows))
                if (gen != generation) {
                    // Inzwischen abgebrochen oder neu verbunden: diese Verbindung nicht offen lassen.
                    conn.disconnect()
                    return@launch
                }
                if (!usedSaved && rememberPassword) store.setServerSecret(server.id, pw)
                store.touchServer(server.id)
                val updated = store.getServer(server.id) ?: server
                _state.value = SessionState.Connected(updated)
                conn.resize(cols, rows)
                onActiveChanged(true, updated)
            } catch (e: Exception) {
                if (gen != generation) return@launch
                conn.disconnect()
                if (e is ConnectAbortedException) return@launch
                val err = FriendlyErrors.from(e, server.host, server.port)
                _state.value = if (err.title == "Anmeldung fehlgeschlagen") {
                    SessionState.NeedPassword(server, wrongPassword = true)
                } else {
                    SessionState.Failed(server, err)
                }
            }
        }
    }

    private suspend fun verifyHostKey(gen: Int, info: HostKeyInfo): Boolean {
        val known = store.getKnownHost(info.host, info.port)
        if (known != null && known.fingerprint == info.fingerprint) return true
        if (gen != generation) return false
        val prompt = HostKeyPrompt(info, known?.fingerprint, CompletableDeferred())
        _hostKeyPrompt.value = prompt
        val ok = try {
            prompt.answer.await()
        } finally {
            if (_hostKeyPrompt.value === prompt) _hostKeyPrompt.value = null
        }
        if (ok && gen == generation) store.setKnownHost(info.host, info.port, info.fingerprint, info.keyType)
        return ok && gen == generation
    }

    fun answerHostKey(trust: Boolean) {
        val p = _hostKeyPrompt.value ?: return
        _hostKeyPrompt.value = null
        p.answer.complete(trust)
    }

    private fun handleClose(gen: Int, server: Server, reason: CloseReason) {
        if (gen != generation) return
        val wasConnected = _state.value is SessionState.Connected
        connection = null
        onActiveChanged(false, null)
        if (wasConnected) _state.value = SessionState.Ended(_state.value.server ?: server, reason.error)
    }

    private fun deliver(buf: ByteArray, n: Int) {
        synchronized(replayLock) {
            replay.append(buf, 0, n)
            sink?.write(buf, n) ?: run { unseen = minOf(unseen + n, replay.length) }
            sink
        }?.awaitCapacity() // außerhalb der Sperre warten
    }

    /** Verbindet ein Terminal mit der Sitzung und liefert die bisherige Ausgabe zum Nachzeichnen. */
    fun attach(newSink: TerminalSink): Replay = synchronized(replayLock) {
        sink = newSink
        val all = replay.toByteArray()
        val split = all.size - unseen
        unseen = 0
        Replay(all.copyOfRange(0, split), all.copyOfRange(split, all.size))
    }

    fun detach(old: TerminalSink) = synchronized(replayLock) {
        if (sink === old) sink = null
    }

    fun write(text: String) {
        if (_state.value is SessionState.Connected) connection?.write(text)
    }

    fun write(data: ByteArray) {
        if (_state.value is SessionState.Connected) connection?.write(data)
    }

    fun resize(newCols: Int, newRows: Int) {
        if (newCols <= 0 || newRows <= 0 || (newCols == cols && newRows == rows)) return
        cols = newCols
        rows = newRows
        connection?.resize(newCols, newRows)
    }

    /** Beendet die Verbindung bzw. den Verbindungsaufbau und kehrt in den Ruhezustand zurück. */
    fun disconnect() {
        generation++
        _hostKeyPrompt.value?.answer?.complete(false)
        _hostKeyPrompt.value = null
        val c = connection
        connection = null
        c?.disconnect()
        _state.value = SessionState.Idle
        onActiveChanged(false, null)
    }

    /** Öffnet den grafischen Desktop des Servers (siehe [DesktopStart]). */
    suspend fun openDesktop(script: String, width: Int, height: Int, ratio: Double): DesktopResult {
        val conn = connection?.takeIf { _state.value is SessionState.Connected }
            ?: return DesktopResult(DesktopStatus.FAILED, "Du bist nicht mit dem Server verbunden.")
        return try {
            DesktopStart.open(conn, script, width, height, ratio)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DesktopResult(DesktopStatus.FAILED, e.message.orEmpty())
        }
    }

    /** Passt die Vergrößerung des laufenden Desktops an. */
    suspend fun rescaleDesktop(script: String, width: Int, height: Int, ratio: Double) {
        val conn = connection ?: return
        runCatching { conn.run("sh -s scale ${DesktopStart.size(width, height)} ${DesktopStart.scale(ratio)}", script) }
    }

    fun recordCommand(cmd: String) {
        val server = (_state.value as? SessionState.Connected)?.server ?: return
        store.addHistory(server.id, cmd)
    }

    companion object {
        const val REPLAY_LIMIT = 512 * 1024
    }
}
