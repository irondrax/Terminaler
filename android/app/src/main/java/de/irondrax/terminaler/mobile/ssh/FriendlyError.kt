package de.irondrax.terminaler.mobile.ssh

import com.jcraft.jsch.JSchException
import java.io.EOFException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Verständliche Fehlermeldung. `command` ist ein Befehl, den man zum Beheben auf dem Server eingeben kann. */
data class FriendlyError(val title: String, val detail: String, val command: String? = null)

/** Der Benutzer hat den Fingerabdruck des Servers nicht bestätigt. */
class HostKeyRejectedException : Exception("Server nicht bestätigt")

/** Der Benutzer hat den Verbindungsaufbau abgebrochen. */
class ConnectAbortedException : Exception("Abgebrochen")

object FriendlyErrors {
    /** Wandelt technische Fehler in verständliche deutsche Hinweise um (wie die Desktop-Version). */
    fun from(error: Throwable, host: String, port: Int): FriendlyError {
        val where = if (port != 22) "$host:$port" else host
        val chain = generateSequence(error) { it.cause }.take(8).toList()
        val messages = chain.joinToString(" | ") { it.message.orEmpty() }

        fun has(type: Class<*>) = chain.any { type.isInstance(it) }

        return when {
            has(ConnectAbortedException::class.java) -> FriendlyError("Abgebrochen", "")
            has(HostKeyRejectedException::class.java) ->
                FriendlyError("Verbindung abgebrochen", "Der Server wurde nicht als vertrauenswürdig bestätigt.")
            has(UnknownHostException::class.java) -> FriendlyError(
                "Adresse unbekannt",
                "Den Namen „$host“ kennt das Netzwerk nicht. Versuche es mit der IP-Adresse (z. B. 192.168.178.20).\n" +
                    "Die IP-Adresse findest du auf dem Server mit diesem Befehl:",
                command = "hostname -I",
            )
            has(ConnectException::class.java) && messages.contains("ECONNREFUSED", ignoreCase = true) ||
                messages.contains("Connection refused", ignoreCase = true) -> FriendlyError(
                "Server lehnt die Verbindung ab",
                "Der Rechner $where ist erreichbar, aber dort läuft kein SSH-Dienst.\n" +
                    "Öffne auf dem Linux-Mint-Server ein Terminal und gib ein:",
                command = "sudo apt install openssh-server",
            )
            has(SocketTimeoutException::class.java) || has(NoRouteToHostException::class.java) ||
                Regex("ETIMEDOUT|EHOSTUNREACH|ENETUNREACH|timed out|timeout", RegexOption.IGNORE_CASE).containsMatchIn(messages) ||
                has(ConnectException::class.java) -> FriendlyError(
                "Server nicht erreichbar",
                "Unter $where antwortet niemand.\n" +
                    "Prüfe, ob der Server eingeschaltet ist, ob die Adresse stimmt und ob dein Handy im selben WLAN ist (nicht im Mobilfunknetz).",
            )
            Regex("Auth fail|Auth cancel|USERAUTH fail|authentication", RegexOption.IGNORE_CASE).containsMatchIn(messages) ->
                FriendlyError("Anmeldung fehlgeschlagen", "Benutzername oder Passwort sind falsch. Achte auf Groß- und Kleinschreibung.")
            has(EOFException::class.java) || has(SocketException::class.java) ||
                Regex("Connection reset|connection is closed|session is down|socket is not established", RegexOption.IGNORE_CASE)
                    .containsMatchIn(messages) ->
                FriendlyError("Verbindung unterbrochen", "Die Verbindung zum Server wurde unerwartet getrennt.")
            error is JSchException && messages.contains("Algorithm negotiation fail", ignoreCase = true) -> FriendlyError(
                "Verbindung fehlgeschlagen",
                "Der Server verwendet ein Verschlüsselungsverfahren, das Terminaler Mobile nicht kennt.",
            )
            else -> FriendlyError("Verbindung fehlgeschlagen", error.message?.takeIf { it.isNotBlank() } ?: "Unbekannter Fehler.")
        }
    }
}
