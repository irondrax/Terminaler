package de.irondrax.terminaler.mobile.ui

import de.irondrax.terminaler.mobile.data.HistoryEntry
import de.irondrax.terminaler.mobile.ui.terminal.KeyCodes
import de.irondrax.terminaler.mobile.ui.terminal.Suggestions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KeyCodesTest {
    @Test fun `Strg-Tasten`() {
        assertEquals("\u0003", KeyCodes.ctrl('c'))
        assertEquals("\u0003", KeyCodes.ctrl('C'))
        assertEquals("\u0018", KeyCodes.ctrl('x'))
        assertEquals("\u001a", KeyCodes.ctrl('z'))
        assertEquals("\u001b", KeyCodes.ctrl('['))
        assertNull(KeyCodes.ctrl('ä'))
    }

    @Test fun `Pfeiltasten in beiden Modi`() {
        assertEquals("\u001b[A", KeyCodes.arrow(KeyCodes.Arrow.UP, false))
        assertEquals("\u001bOD", KeyCodes.arrow(KeyCodes.Arrow.LEFT, true))
    }

    @Test fun `Direkteingabe – Unterschied als Tastendruecke`() {
        assertEquals("a", KeyCodes.diff(" ", " a"))
        assertEquals("\u007f", KeyCodes.diff(" ", ""))
        assertEquals("hallo", KeyCodes.diff(" ", " hallo"))
        // Autokorrektur ersetzt ein Wort
        assertEquals("\u007f\u007fas", KeyCodes.diff(" dsa", " das"))
        assertEquals("\r", KeyCodes.diff(" ", " \n"))
        assertEquals("", KeyCodes.diff(" ", " "))
        // Cursor steht vor dem Platzhalter (Benutzer hat ins Feld getippt)
        assertEquals("a", KeyCodes.diff(" ", "a "))
        assertEquals("ab", KeyCodes.diff(" ", "ab "))
        // Rücktaste ganz vorne: nichts zu löschen, nichts senden
        assertEquals("", KeyCodes.diff(" ", " "))
        assertEquals("\u007f", KeyCodes.diff(" abc", " ab"))
    }

    @Test fun `Vorschlaege – Favoriten zuerst, dann passende Befehle`() {
        val h = listOf(
            HistoryEntry("sudo apt update", 3),
            HistoryEntry("ls -la", 2),
            HistoryEntry("df -h", 1, pinned = true),
            HistoryEntry("cat /etc/apt/sources.list", 0),
        )
        assertEquals("df -h", Suggestions.forInput(h, "").first().cmd)
        assertEquals(listOf("sudo apt update", "cat /etc/apt/sources.list"), Suggestions.forInput(h, "apt").map { it.cmd })
        assertEquals(listOf("ls -la"), Suggestions.forInput(h, "LS").map { it.cmd })
        // Der genau eingegebene Befehl wird nicht noch einmal vorgeschlagen
        assertEquals(emptyList<String>(), Suggestions.forInput(h, "ls -la").map { it.cmd })
    }
}
