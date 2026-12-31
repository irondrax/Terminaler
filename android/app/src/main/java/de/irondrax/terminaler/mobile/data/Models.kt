package de.irondrax.terminaler.mobile.data

import kotlinx.serialization.Serializable

@Serializable
data class Server(
    val id: String,
    val name: String,
    val host: String,
    val port: Int = 22,
    val username: String,
    /** Verschlüsseltes Passwort (Android-Schlüsselspeicher) oder null. */
    val secret: String? = null,
    val createdAt: Long = 0,
    val lastUsed: Long? = null,
) {
    val hasSavedPassword: Boolean get() = secret != null
    val address: String get() = if (port == 22) host else "$host:$port"
}

@Serializable
data class HistoryEntry(
    val cmd: String,
    val ts: Long,
    val count: Int = 1,
    val pinned: Boolean = false,
)

@Serializable
data class KnownHost(
    val fingerprint: String,
    val keyType: String,
    val addedAt: Long,
)

@Serializable
data class Settings(
    val fontSize: Int = DEFAULT_FONT_SIZE,
    val appTheme: String = "nachtblau",
    /** Hintergrund aller Widgets: transparent, milchglas, liquid oder smoke (siehe WidgetStyle). */
    val widgetStyle: String = "transparent",
    val terminalTheme: String = "auto",
    val autoUpdate: Boolean = true,
    /** Vorschläge aus dem Verlauf über der Befehlszeile anzeigen. */
    val suggestions: Boolean = true,
    /** Tastenleiste (Esc, Tab, Strg, Pfeile …) anzeigen. */
    val keyBar: Boolean = true,
    /** Die Erlaubnis für die Verbindungs-Benachrichtigung wurde schon einmal angefragt. */
    val notificationsAsked: Boolean = false,
    /** Grafischer Desktop: So viel passt auf die kurze Seite des Handys (weniger = größere Darstellung). */
    val desktopUnits: Int = 540,
    val desktopHelpSeen: Boolean = false,
    /** Lage des schwebenden Knopfes über dem Desktop (0..1, von links bzw. oben). */
    val desktopButtonX: Float = 1f,
    val desktopButtonY: Float = 0.45f,
) {
    companion object {
        const val DEFAULT_FONT_SIZE = 13
        const val MIN_FONT_SIZE = 8
        const val MAX_FONT_SIZE = 26
        const val MIN_DESKTOP_UNITS = 420
        const val MAX_DESKTOP_UNITS = 900
        const val DESKTOP_UNITS_STEP = 60
    }
}

@Serializable
data class StoreData(
    val version: Int = 1,
    val servers: List<Server> = emptyList(),
    val history: Map<String, List<HistoryEntry>> = emptyMap(),
    val knownHosts: Map<String, KnownHost> = emptyMap(),
    val settings: Settings = Settings(),
)

/** Eingaben aus dem Server-Formular. */
data class ServerInput(
    val id: String? = null,
    val name: String,
    val host: String,
    val port: String = "22",
    val username: String,
    /** null = unverändert lassen, "" = gespeichertes Passwort löschen, sonst neu speichern. */
    val password: String? = null,
    val rememberPassword: Boolean = true,
)
