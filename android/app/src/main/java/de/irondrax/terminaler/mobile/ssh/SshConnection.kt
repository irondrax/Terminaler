package de.irondrax.terminaler.mobile.ssh

import com.jcraft.jsch.ChannelDirectStreamLocal
import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.jcraft.jsch.UIKeyboardInteractive
import com.jcraft.jsch.UserInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.atomic.AtomicBoolean

data class HostKeyInfo(val host: String, val port: Int, val fingerprint: String, val keyType: String)

/** Wie die Sitzung endete: [error] ist null, wenn sie regulär (z. B. mit "exit") beendet wurde. */
data class CloseReason(val byUser: Boolean, val error: FriendlyError?)

data class ConnectParams(
    val host: String,
    val port: Int = 22,
    val username: String,
    val password: String?,
    val cols: Int = 80,
    val rows: Int = 24,
)

/**
 * Eine SSH-Verbindung mit einer interaktiven Shell (auf Basis von JSch).
 * Diese Klasse hat keine Abhängigkeit zu Android und wird mit einem echten SSH-Server getestet.
 */
class SshConnection(
    /** Wird aufgerufen, um den Fingerabdruck des Servers bestätigen zu lassen (true = vertrauen). */
    private val verifyHostKey: suspend (HostKeyInfo) -> Boolean,
    /** Empfangene Daten. Der Puffer wird wiederverwendet und muss bei Bedarf kopiert werden. */
    private val onData: (ByteArray, Int) -> Unit,
    private val onClose: (CloseReason) -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val outgoing = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val closedByUser = AtomicBoolean(false)
    private val finished = AtomicBoolean(false)

    @Volatile private var session: Session? = null
    @Volatile private var channel: ChannelShell? = null
    @Volatile private var output: OutputStream? = null

    val isConnected: Boolean get() = channel?.isConnected == true && !finished.get()

    /** Baut die Verbindung auf und öffnet eine Shell. Wirft bei Fehlern eine Ausnahme (siehe [FriendlyErrors]). */
    suspend fun connect(p: ConnectParams) = withContext(Dispatchers.IO) {
        // Erst prüfen, ob der Port erreichbar ist: verständlichere Fehler und kürzere Wartezeit.
        Socket().use { it.connect(InetSocketAddress(p.host, p.port), PROBE_TIMEOUT_MS) }
        if (closedByUser.get()) throw ConnectAbortedException()

        var hostKeyRejected = false
        val jsch = JSch()
        jsch.hostKeyRepository = object : HostKeyRepository {
            override fun check(host: String?, key: ByteArray): Int {
                val info = HostKeyInfo(p.host, p.port, fingerprint(key), keyType(key))
                // Läuft im Verbindungs-Thread von JSch; warten auf die Antwort des Benutzers ist hier in Ordnung.
                val ok = runBlocking { verifyHostKey(info) }
                if (!ok) hostKeyRejected = true
                return if (ok) HostKeyRepository.OK else HostKeyRepository.NOT_INCLUDED
            }
            override fun add(hostkey: HostKey?, ui: UserInfo?) = Unit
            override fun remove(host: String?, type: String?) = Unit
            override fun remove(host: String?, type: String?, key: ByteArray?) = Unit
            override fun getKnownHostsRepositoryID(): String = "terminaler"
            override fun getHostKey(): Array<HostKey> = emptyArray()
            override fun getHostKey(host: String?, type: String?): Array<HostKey> = emptyArray()
        }

        val s = jsch.getSession(p.username, p.host, p.port)
        session = s
        if (p.password != null) s.setPassword(p.password)
        s.userInfo = PasswordUserInfo(p.password)
        s.setConfig("StrictHostKeyChecking", "yes")
        s.setConfig("PreferredAuthentications", "password,keyboard-interactive")
        s.serverAliveInterval = 15_000
        s.serverAliveCountMax = 4
        try {
            s.connect(CONNECT_TIMEOUT_MS)
        } catch (e: Exception) {
            if (closedByUser.get()) throw ConnectAbortedException()
            if (hostKeyRejected) throw HostKeyRejectedException()
            throw e
        }
        if (closedByUser.get()) {
            s.disconnect()
            throw ConnectAbortedException()
        }

        val ch: ChannelShell
        val input: InputStream
        try {
            ch = s.openChannel("shell") as ChannelShell
            ch.setPtyType("xterm-256color", p.cols, p.rows, 0, 0)
            ch.setEnv("COLORTERM", "truecolor")
            input = ch.inputStream
            output = ch.outputStream
            ch.connect(CONNECT_TIMEOUT_MS)
        } catch (e: Exception) {
            if (closedByUser.get()) throw ConnectAbortedException()
            throw e
        }
        channel = ch
        if (closedByUser.get() || finished.get()) {
            // Während des Öffnens getrennt: nichts mehr starten.
            runCatching { ch.disconnect() }
            runCatching { s.disconnect() }
            throw ConnectAbortedException()
        }

        scope.launch { readLoop(input, ch, s) }
        scope.launch { for (job in outgoing) runCatching { job() } }
    }

    private fun readLoop(input: InputStream, ch: ChannelShell, s: Session) {
        val buf = ByteArray(16 * 1024)
        var error: Throwable? = null
        try {
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                if (n > 0) onData(buf, n)
            }
        } catch (e: Exception) {
            error = e
        }
        val byUser = closedByUser.get()
        // Der Exit-Status kommt manchmal erst kurz nach dem Ende der Ausgabe an.
        val deadline = System.currentTimeMillis() + 1000
        while (!byUser && ch.exitStatus < 0 && s.isConnected && System.currentTimeMillis() < deadline) {
            Thread.sleep(20)
        }
        // Regulär beendet (z. B. mit "exit"): Exit-Status vorhanden oder die SSH-Verbindung selbst besteht noch.
        val regular = byUser || ch.exitStatus >= 0 || s.isConnected
        finish(
            CloseReason(
                byUser = byUser,
                error = if (regular) null else FriendlyErrors.from(error ?: java.io.EOFException("Verbindung getrennt"), s.host, s.port),
            ),
        )
    }

    fun write(data: ByteArray) {
        if (finished.get()) return
        outgoing.trySend {
            output?.let {
                it.write(data)
                it.flush()
            }
        }
    }

    fun write(text: String) = write(text.toByteArray(Charsets.UTF_8))

    fun resize(cols: Int, rows: Int) {
        if (cols <= 0 || rows <= 0 || finished.get()) return
        outgoing.trySend { channel?.setPtySize(cols, rows, 0, 0) }
    }

    /** Führt einen Befehl neben der Shell aus (eigener Kanal) und liefert dessen Ausgabe. */
    suspend fun run(command: String, input: String = "", timeoutMs: Long = 60_000): String = withContext(Dispatchers.IO) {
        val s = session?.takeIf { it.isConnected && !finished.get() } ?: throw IOException("Nicht verbunden")
        val ch = s.openChannel("exec") as ChannelExec
        ch.setCommand(command)
        ch.setInputStream(ByteArrayInputStream(input.toByteArray(Charsets.UTF_8)))
        val out = ch.inputStream
        val timedOut = AtomicBoolean(false)
        // Lesen lässt sich nicht abbrechen: Nach Ablauf der Zeit den Kanal schließen, dann endet es.
        val watchdog = scope.launch {
            delay(timeoutMs)
            timedOut.set(true)
            ch.disconnect()
        }
        try {
            ch.connect(CONNECT_TIMEOUT_MS)
            val text = String(out.readBytes(), Charsets.UTF_8)
            if (timedOut.get()) throw IOException("Der Server antwortet nicht.")
            text
        } finally {
            watchdog.cancel()
            runCatching { ch.disconnect() }
        }
    }

    /** Verbindet sich durch SSH mit einem Unix-Socket auf dem Server. */
    suspend fun openSocket(path: String): SshSocket = withContext(Dispatchers.IO) {
        val s = session?.takeIf { it.isConnected && !finished.get() } ?: throw IOException("Nicht verbunden")
        val ch = s.openChannel("direct-streamlocal@openssh.com") as ChannelDirectStreamLocal
        ch.socketPath = path
        val input = ch.inputStream
        val out = ch.outputStream
        ch.connect(CONNECT_TIMEOUT_MS)
        // Inzwischen abgebrochen: Niemand nimmt die Verbindung mehr entgegen, also nicht offen lassen.
        if (!isActive) ch.disconnect()
        SshSocket(ch, input, out)
    }

    fun disconnect() {
        closedByUser.set(true)
        finish(CloseReason(byUser = true, error = null))
    }

    private fun finish(reason: CloseReason) {
        if (!finished.compareAndSet(false, true)) return
        outgoing.close()
        scope.cancel()
        val ch = channel
        val s = session
        // Netzwerkzugriffe nie im UI-Thread
        Thread {
            runCatching { ch?.disconnect() }
            runCatching { s?.disconnect() }
        }.start()
        onClose(reason)
    }

    private class PasswordUserInfo(private val password: String?) : UserInfo, UIKeyboardInteractive {
        override fun getPassphrase(): String? = null
        override fun getPassword(): String? = password
        override fun promptPassword(message: String?): Boolean = password != null
        override fun promptPassphrase(message: String?): Boolean = false
        override fun promptYesNo(message: String?): Boolean = false
        override fun showMessage(message: String?) = Unit

        // Linux Mint fragt das Passwort oft über "keyboard-interactive" ab.
        override fun promptKeyboardInteractive(
            destination: String?,
            name: String?,
            instruction: String?,
            prompt: Array<out String>?,
            echo: BooleanArray?,
        ): Array<String>? = if (password == null) null else Array(prompt?.size ?: 0) { password }
    }

    companion object {
        const val PROBE_TIMEOUT_MS = 8_000
        const val CONNECT_TIMEOUT_MS = 30_000

        /** Fingerabdruck im gleichen Format wie OpenSSH (SHA256:...). */
        fun fingerprint(key: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(key)
            return "SHA256:" + Base64.getEncoder().encodeToString(digest).trimEnd('=')
        }

        /** Liest den Schlüsseltyp (z. B. ssh-ed25519) aus dem SSH-Wire-Format. */
        fun keyType(key: ByteArray): String = try {
            val len = ((key[0].toInt() and 0xff) shl 24) or ((key[1].toInt() and 0xff) shl 16) or
                ((key[2].toInt() and 0xff) shl 8) or (key[3].toInt() and 0xff)
            String(key, 4, len, Charsets.US_ASCII)
        } catch (_: Exception) {
            "unbekannt"
        }
    }
}
