package de.irondrax.terminaler.mobile.ssh

import kotlin.math.roundToInt

enum class DesktopStatus(val key: String) {
    READY("ready"), STARTED("started"), MISSING_VNC("missing-vnc"), MISSING_DESKTOP("missing-desktop"),
    FAILED("failed"), STOPPED("stopped"),
}

/** Ergebnis des Startskripts; [socket] ist gesetzt, wenn die Verbindung zum Desktop steht. */
class DesktopResult(val status: DesktopStatus, val detail: String, val socket: SshSocket? = null)

/**
 * Grafischer Desktop des Servers – wie in der Desktop-Version (src/main/desktop.js) und mit demselben
 * Startskript (src/main/desktop-start.sh).
 */
object DesktopStart {
    fun size(width: Int, height: Int) = "${width.coerceIn(640, 7680)}x${height.coerceIn(480, 4320)}"

    /** Vergrößerung in Prozent (100–400). */
    fun scale(ratio: Double): Int = if (ratio.isFinite()) (ratio * 100).roundToInt().coerceIn(100, 400) else 100

    /** Liest die Zeile "TERMINALER <status> <text>"; andere Ausgaben (z. B. Begrüßungen) werden ignoriert. */
    fun parse(output: String): DesktopResult {
        val failed = DesktopResult(DesktopStatus.FAILED, "")
        val line = output.lines().lastOrNull { it.startsWith("TERMINALER ") } ?: return failed
        val parts = line.removePrefix("TERMINALER ").split(" ", limit = 2)
        val status = DesktopStatus.entries.firstOrNull { it.key == parts[0] } ?: return failed
        val detail = parts.getOrElse(1) { "" }.trim()
        val running = status == DesktopStatus.READY || status == DesktopStatus.STARTED
        return if (running && !detail.startsWith("/")) failed else DesktopResult(status, detail)
    }

    /** Startet den Desktop (oder findet den laufenden) und verbindet sich durch SSH mit ihm. */
    suspend fun open(ssh: SshConnection, script: String, width: Int, height: Int, ratio: Double): DesktopResult {
        val result = parse(ssh.run("sh -s start ${size(width, height)} ${scale(ratio)}", script))
        if (result.status != DesktopStatus.READY && result.status != DesktopStatus.STARTED) return result
        return try {
            DesktopResult(result.status, result.detail, ssh.openSocket(result.detail))
        } catch (e: Exception) {
            DesktopResult(DesktopStatus.FAILED, "Der Server erlaubt die Weiterleitung nicht (${e.message}).")
        }
    }
}
