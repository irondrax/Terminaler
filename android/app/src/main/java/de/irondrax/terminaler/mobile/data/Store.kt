package de.irondrax.terminaler.mobile.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

/** Verschlüsselung für gespeicherte Passwörter. */
interface SecretCipher {
    fun encrypt(plain: String): String?
    fun decrypt(encrypted: String): String?
}

class StoreException(message: String) : Exception(message)

/**
 * Einfache JSON-Datenablage (Server, Verlauf, bekannte Server-Fingerabdrücke, Einstellungen).
 * Verhält sich wie die Datenablage der Desktop-Version (src/main/store.js).
 */
class Store(
    private val file: File,
    private val cipher: SecretCipher,
    /** Schreibt die Datei im Hintergrund, damit die Oberfläche nie auf das Speichern wartet. */
    private val writer: Executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "Terminaler-Speichern").apply { isDaemon = true }
    },
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** Neuester noch nicht geschriebener Stand (mehrere schnelle Änderungen = ein Schreibvorgang). */
    private val pendingWrite = AtomicReference<StoreData?>(null)

    private val _data = MutableStateFlow(load())
    val data: StateFlow<StoreData> = _data.asStateFlow()

    private val current: StoreData get() = _data.value

    private fun load(): StoreData {
        if (!file.exists()) return StoreData()
        return try {
            json.decodeFromString(StoreData.serializer(), file.readText())
        } catch (_: Exception) {
            // Unlesbare Datei nicht beim nächsten Speichern überschreiben, sondern aufheben.
            runCatching { file.renameTo(File(file.path + ".unlesbar-" + clock())) }
            StoreData()
        }
    }

    @Synchronized
    private fun update(transform: (StoreData) -> StoreData) {
        val next = transform(_data.value)
        if (next == _data.value) return
        _data.value = next
        save(next)
    }

    private fun save(d: StoreData) {
        if (pendingWrite.getAndSet(d) != null) return // Schreibvorgang ist schon angemeldet
        writer.execute {
            val latest = pendingWrite.getAndSet(null) ?: return@execute
            runCatching { writeFile(latest) }
        }
    }

    private fun writeFile(d: StoreData) {
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        tmp.writeText(json.encodeToString(StoreData.serializer(), d))
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }

    // ---------- Server ----------

    val servers: List<Server> get() = current.servers

    fun getServer(id: String): Server? = current.servers.firstOrNull { it.id == id }

    /** Speichert/aktualisiert einen Server und liefert ihn zurück. */
    fun saveServer(input: ServerInput): Server {
        val host = input.host.trim()
        val username = input.username.trim()
        if (host.isEmpty()) throw StoreException("Bitte gib die Adresse des Servers ein.")
        if (host.contains(' ')) throw StoreException("Die Adresse darf keine Leerzeichen enthalten.")
        if (username.isEmpty()) throw StoreException("Bitte gib deinen Benutzernamen ein.")
        val port = input.port.trim().ifEmpty { "22" }.toIntOrNull()
            ?: throw StoreException("Der Port muss eine Zahl sein (meistens 22).")
        if (port !in 1..65535) throw StoreException("Der Port muss zwischen 1 und 65535 liegen (meistens 22).")
        val name = input.name.trim().ifEmpty { host }

        var result: Server? = null
        update { d ->
            val existing = input.id?.let { id -> d.servers.firstOrNull { it.id == id } }
            var server = (existing ?: Server(id = UUID.randomUUID().toString(), name = name, host = host, username = username, createdAt = clock()))
                .copy(name = name, host = host, port = port, username = username)
            if (input.password != null) {
                server = server.copy(
                    secret = if (input.password.isNotEmpty() && input.rememberPassword) cipher.encrypt(input.password) else null,
                )
            }
            result = server
            val list = if (existing != null) d.servers.map { if (it.id == server.id) server else it } else d.servers + server
            d.copy(servers = list)
        }
        return result!!
    }

    fun setServerSecret(id: String, password: String?) {
        update { d ->
            d.copy(servers = d.servers.map {
                if (it.id == id) it.copy(secret = if (password.isNullOrEmpty()) null else cipher.encrypt(password)) else it
            })
        }
    }

    fun getServerSecret(id: String): String? {
        val secret = getServer(id)?.secret ?: return null
        return try {
            cipher.decrypt(secret)
        } catch (_: Exception) {
            null
        }
    }

    fun deleteServer(id: String) {
        update { d -> d.copy(servers = d.servers.filter { it.id != id }, history = d.history - id) }
    }

    fun touchServer(id: String) {
        val now = clock()
        update { d -> d.copy(servers = d.servers.map { if (it.id == id) it.copy(lastUsed = now) else it }) }
    }

    // ---------- Verlauf ----------

    fun getHistory(serverId: String): List<HistoryEntry> = current.history[serverId].orEmpty()

    fun addHistory(serverId: String, cmd: String): List<HistoryEntry> {
        val text = cmd.replace(Regex("[\\r\\n]+"), " ").trim()
        if (text.isEmpty() || text.length > MAX_COMMAND_LENGTH) return getHistory(serverId)
        update { d ->
            val list = d.history[serverId].orEmpty()
            val existing = list.firstOrNull { it.cmd == text }
            val filtered = list.filter { it.cmd != text }.toMutableList()
            filtered.add(0, HistoryEntry(cmd = text, ts = clock(), count = (existing?.count ?: 0) + 1, pinned = existing?.pinned ?: false))
            // Angeheftete Befehle werden nie automatisch entfernt.
            while (filtered.size > MAX_HISTORY) {
                val idx = filtered.indexOfLast { !it.pinned }
                if (idx < 0) break
                filtered.removeAt(idx)
            }
            d.copy(history = d.history + (serverId to filtered))
        }
        return getHistory(serverId)
    }

    fun removeHistory(serverId: String, cmd: String) {
        update { d -> d.copy(history = d.history + (serverId to d.history[serverId].orEmpty().filter { it.cmd != cmd })) }
    }

    fun togglePin(serverId: String, cmd: String) {
        update { d ->
            d.copy(history = d.history + (serverId to d.history[serverId].orEmpty().map {
                if (it.cmd == cmd) it.copy(pinned = !it.pinned) else it
            }))
        }
    }

    /** Löscht den Verlauf (eines Servers oder aller Server). Favoriten bleiben erhalten. */
    fun clearHistory(serverId: String? = null) {
        update { d ->
            d.copy(history = d.history.mapValues { (id, list) ->
                if (serverId == null || id == serverId) list.filter { it.pinned } else list
            })
        }
    }

    // ---------- Bekannte Server (Fingerabdrücke) ----------

    fun getKnownHost(host: String, port: Int): KnownHost? = current.knownHosts["$host:$port"]

    fun setKnownHost(host: String, port: Int, fingerprint: String, keyType: String) {
        update { d -> d.copy(knownHosts = d.knownHosts + ("$host:$port" to KnownHost(fingerprint, keyType, clock()))) }
    }

    // ---------- Einstellungen ----------

    val settings: Settings get() = current.settings

    fun updateSettings(transform: (Settings) -> Settings): Settings {
        update { d ->
            val s = transform(d.settings)
            d.copy(settings = s.copy(fontSize = s.fontSize.coerceIn(Settings.MIN_FONT_SIZE, Settings.MAX_FONT_SIZE)))
        }
        return settings
    }

    companion object {
        const val MAX_HISTORY = 500
        const val MAX_COMMAND_LENGTH = 2000
    }
}
