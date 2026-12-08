package de.irondrax.terminaler.mobile.ui.terminal

import de.irondrax.terminaler.mobile.data.HistoryEntry

/** Tastenfolgen, wie ein Terminal sie an den Server schickt. */
object KeyCodes {
    const val ENTER = "\r"
    const val TAB = "\t"
    const val ESC = "\u001b"
    const val BACKSPACE = "\u007f"
    const val CTRL_C = "\u0003"
    /** Strg+U: löscht die bisher eingegebene Zeile in der Shell. */
    const val CLEAR_LINE = "\u0015"

    enum class Arrow(val code: Char) { UP('A'), DOWN('B'), RIGHT('C'), LEFT('D') }

    fun arrow(a: Arrow, applicationMode: Boolean): String = (if (applicationMode) "\u001bO" else "\u001b[") + a.code

    /** Strg + Zeichen (z. B. Strg+X für nano). null, wenn es dafür keinen Steuercode gibt. */
    fun ctrl(c: Char): String? = when (val u = c.uppercaseChar()) {
        in 'A'..'Z' -> (u.code - 64).toChar().toString()
        '@', ' ', '2' -> "\u0000"
        '[', '3' -> ESC
        '\\', '4' -> "\u001c"
        ']', '5' -> "\u001d"
        '^', '6' -> "\u001e"
        '_', '-', '7' -> "\u001f"
        '?', '8' -> BACKSPACE
        else -> null
    }

    /**
     * Unterschied zwischen altem und neuem Feldinhalt als Tastendrücke (für die Direkteingabe):
     * gelöschte Zeichen werden zu Rücktaste, neue Zeichen werden direkt gesendet.
     */
    fun diff(old: String, new: String): String {
        val max = minOf(old.length, new.length)
        var prefix = 0
        while (prefix < max && old[prefix] == new[prefix]) prefix++
        // Gemeinsames Ende ebenfalls abziehen: Steht der Cursor vor dem Platzhalter, wird sonst
        // aus einem getippten Zeichen "Rücktaste + Zeichen + Platzhalter".
        var suffix = 0
        while (suffix < max - prefix && old[old.length - 1 - suffix] == new[new.length - 1 - suffix]) suffix++
        val deleted = old.length - prefix - suffix
        return BACKSPACE.repeat(deleted) + new.substring(prefix, new.length - suffix).replace("\n", ENTER)
    }
}

/** Vorschläge aus dem Verlauf für die Befehlszeile. */
object Suggestions {
    fun forInput(history: List<HistoryEntry>, input: String, limit: Int = 12): List<HistoryEntry> {
        val q = input.trim()
        if (q.isEmpty()) {
            val pinned = history.filter { it.pinned }
            return (pinned + history.filter { !it.pinned }).take(limit)
        }
        val matches = history.filter { it.cmd.contains(q, ignoreCase = true) && it.cmd != input }
        val (starts, contains) = matches.partition { it.cmd.startsWith(q, ignoreCase = true) }
        return (starts.sortedByDescending { it.pinned } + contains).take(limit)
    }
}
