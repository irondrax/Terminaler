package de.irondrax.terminaler.mobile.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class StoreTest {
    @get:Rule val tmp = TemporaryFolder()

    /** Testverschlüsselung: umkehrbar, aber nicht im Klartext. */
    private val cipher = object : SecretCipher {
        override fun encrypt(plain: String) = "enc:" + plain.reversed()
        override fun decrypt(encrypted: String) = encrypted.removePrefix("enc:").reversed()
    }
    private var now = 1_000L
    /** Im Test sofort schreiben, damit die Datei direkt geprüft werden kann. */
    private val direct = java.util.concurrent.Executor { it.run() }
    private lateinit var file: File
    private lateinit var store: Store

    @Before fun setUp() {
        file = File(tmp.root, "data.json")
        store = Store(file, cipher, writer = direct) { now }
    }

    private fun addServer(password: String? = "geheim") =
        store.saveServer(ServerInput(name = "Mint", host = "192.168.178.20", username = "matthias", password = password))

    @Test fun `speichert Server mit verschluesseltem Passwort`() {
        val s = addServer()
        assertTrue(s.hasSavedPassword)
        assertEquals("geheim", store.getServerSecret(s.id))
        assertFalse("Passwort darf nicht im Klartext in der Datei stehen", file.readText().contains("\"geheim\""))
    }

    @Test fun `laedt gespeicherte Daten neu`() {
        val s = addServer()
        store.addHistory(s.id, "ls -la")
        val reloaded = Store(file, cipher, writer = direct)
        assertEquals("Mint", reloaded.getServer(s.id)?.name)
        assertEquals("ls -la", reloaded.getHistory(s.id).single().cmd)
        assertEquals("geheim", reloaded.getServerSecret(s.id))
    }

    @Test fun `prueft Eingaben`() {
        for ((input, msg) in listOf(
            ServerInput(name = "", host = "", username = "x") to "Adresse",
            ServerInput(name = "", host = "1.2.3.4", username = " ") to "Benutzernamen",
            ServerInput(name = "", host = "1.2.3.4", username = "x", port = "99999") to "Port",
            ServerInput(name = "", host = "1.2.3.4", username = "x", port = "abc") to "Port",
        )) {
            try {
                store.saveServer(input)
                fail("Erwartet: Fehler für $input")
            } catch (e: StoreException) {
                assertTrue(e.message!!, e.message!!.contains(msg))
            }
        }
    }

    @Test fun `ohne Namen wird die Adresse verwendet`() {
        val s = store.saveServer(ServerInput(name = " ", host = " 10.0.0.5 ", username = "pi", port = ""))
        assertEquals("10.0.0.5", s.name)
        assertEquals(22, s.port)
    }

    @Test fun `Passwort beim Bearbeiten behalten, aendern oder loeschen`() {
        val s = addServer()
        store.saveServer(ServerInput(id = s.id, name = "Neu", host = s.host, username = s.username, password = null))
        assertEquals("geheim", store.getServerSecret(s.id))
        assertEquals("Neu", store.getServer(s.id)?.name)
        store.saveServer(ServerInput(id = s.id, name = "Neu", host = s.host, username = s.username, password = "anders"))
        assertEquals("anders", store.getServerSecret(s.id))
        store.saveServer(ServerInput(id = s.id, name = "Neu", host = s.host, username = s.username, password = ""))
        assertNull(store.getServerSecret(s.id))
        assertEquals(1, store.servers.size)
    }

    @Test fun `ohne Passwort merken wird nichts gespeichert`() {
        val s = store.saveServer(ServerInput(name = "a", host = "h", username = "u", password = "pw", rememberPassword = false))
        assertFalse(s.hasSavedPassword)
    }

    @Test fun `Verlauf ohne Duplikate mit Zaehler, neuester zuerst`() {
        val s = addServer()
        store.addHistory(s.id, "ls")
        now += 10
        store.addHistory(s.id, "df -h")
        now += 10
        store.addHistory(s.id, "  ls  ")
        val h = store.getHistory(s.id)
        assertEquals(listOf("ls", "df -h"), h.map { it.cmd })
        assertEquals(2, h[0].count)
        assertEquals(1_020L, h[0].ts)
    }

    @Test fun `leere und mehrzeilige Befehle`() {
        val s = addServer()
        store.addHistory(s.id, "   ")
        assertTrue(store.getHistory(s.id).isEmpty())
        store.addHistory(s.id, "echo a\necho b")
        assertEquals("echo a echo b", store.getHistory(s.id).single().cmd)
    }

    @Test fun `Favoriten bleiben beim Loeschen und beim Kuerzen erhalten`() {
        val s = addServer()
        store.addHistory(s.id, "wichtig")
        store.togglePin(s.id, "wichtig")
        repeat(Store.MAX_HISTORY + 20) { store.addHistory(s.id, "befehl $it") }
        val h = store.getHistory(s.id)
        assertEquals(Store.MAX_HISTORY, h.size)
        assertTrue(h.any { it.cmd == "wichtig" && it.pinned })
        store.clearHistory(s.id)
        assertEquals(listOf("wichtig"), store.getHistory(s.id).map { it.cmd })
    }

    @Test fun `Favorit wieder entfernen und Eintrag loeschen`() {
        val s = addServer()
        store.addHistory(s.id, "a")
        store.addHistory(s.id, "b")
        store.togglePin(s.id, "a")
        store.togglePin(s.id, "a")
        assertFalse(store.getHistory(s.id).first { it.cmd == "a" }.pinned)
        store.removeHistory(s.id, "a")
        assertEquals(listOf("b"), store.getHistory(s.id).map { it.cmd })
    }

    @Test fun `Server loeschen entfernt auch den Verlauf`() {
        val s = addServer()
        store.addHistory(s.id, "ls")
        store.deleteServer(s.id)
        assertNull(store.getServer(s.id))
        assertTrue(store.getHistory(s.id).isEmpty())
    }

    @Test fun `bekannte Server und zuletzt verwendet`() {
        val s = addServer()
        assertNull(store.getKnownHost("h", 22))
        store.setKnownHost("h", 22, "SHA256:abc", "ssh-ed25519")
        assertEquals("SHA256:abc", store.getKnownHost("h", 22)?.fingerprint)
        now = 5_000
        store.touchServer(s.id)
        assertEquals(5_000L, store.getServer(s.id)?.lastUsed)
    }

    @Test fun `Einstellungen mit Grenzen`() {
        store.updateSettings { it.copy(fontSize = 99, appTheme = "tag") }
        assertEquals(Settings.MAX_FONT_SIZE, store.settings.fontSize)
        assertEquals("tag", Store(file, cipher, writer = direct).settings.appTheme)
    }

    @Test fun `kaputte Datei fuehrt zu leeren Daten`() {
        file.writeText("{ kaputt")
        val s = Store(file, cipher, writer = direct)
        assertTrue(s.servers.isEmpty())
        assertNotNull(s.settings)
        // Die unlesbare Datei bleibt als Sicherung erhalten und wird nicht überschrieben.
        s.updateSettings { it.copy(fontSize = 15) }
        val backup = tmp.root.listFiles()!!.single { it.name.startsWith("data.json.unlesbar-") }
        assertEquals("{ kaputt", backup.readText())
    }

    @Test fun `Speichern im Hintergrund schreibt nur den neuesten Stand`() {
        val queued = mutableListOf<Runnable>()
        val st = Store(file, cipher, writer = { queued += it }) { now }
        val s = st.saveServer(ServerInput(name = "a", host = "h", username = "u"))
        repeat(20) { st.addHistory(s.id, "befehl $it") }
        assertEquals("viele Änderungen, ein Schreibauftrag", 1, queued.size)
        queued.single().run()
        assertEquals(20, Store(file, cipher, writer = direct).getHistory(s.id).size)
    }

    @Test fun `unbekannte Felder werden ignoriert`() {
        file.writeText("""{"servers":[{"id":"1","name":"x","host":"h","username":"u","neu":true}],"zukunft":1}""")
        assertEquals("x", Store(file, cipher, writer = direct).getServer("1")?.name)
    }
}
