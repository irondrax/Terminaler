package de.irondrax.terminaler.mobile.session

import de.irondrax.terminaler.mobile.data.SecretCipher
import de.irondrax.terminaler.mobile.data.ServerInput
import de.irondrax.terminaler.mobile.data.Store
import de.irondrax.terminaler.mobile.ssh.TestSshServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class SessionManagerTest {
    @get:Rule val tmp = TemporaryFolder()

    private val cipher = object : SecretCipher {
        override fun encrypt(plain: String) = "enc:$plain"
        override fun decrypt(encrypted: String) = encrypted.removePrefix("enc:")
    }
    private lateinit var sshd: TestSshServer
    private lateinit var store: Store
    private lateinit var sessions: SessionManager
    private val activeChanges = mutableListOf<Boolean>()

    private class Sink : TerminalSink {
        val out = ByteArrayOutputStream()
        var resets = 0
        override fun write(data: ByteArray, length: Int) = synchronized(out) { out.write(data, 0, length) }
        override fun reset() { resets++ }
        fun text() = synchronized(out) { out.toString(Charsets.UTF_8) }
    }

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        sshd = TestSshServer()
        store = Store(File(tmp.root, "d.json"), cipher)
        sessions = SessionManager(store) { active, _ -> synchronized(activeChanges) { activeChanges += active } }
    }

    @After fun tearDown() {
        sessions.disconnect()
        sshd.close()
        Dispatchers.resetMain()
    }

    private fun waitUntil(what: String, timeoutMs: Long = 8000, check: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (!check()) {
            if (System.currentTimeMillis() > end) fail("Zeitüberschreitung: $what (Zustand: ${sessions.state.value})")
            Thread.sleep(20)
        }
    }

    private fun server(password: String? = null) = store.saveServer(
        ServerInput(name = "Mint", host = "127.0.0.1", port = sshd.port.toString(), username = "matthias", password = password),
    )

    @Test fun `ohne gespeichertes Passwort wird danach gefragt`() {
        val s = server()
        sessions.connect(s)
        assertEquals(SessionState.NeedPassword(s, wrongPassword = false), sessions.state.value)
    }

    @Test fun `erste Verbindung mit Fingerabdruck, Verlauf und erneutem Anzeigen`() {
        val s = server()
        val sink = Sink()
        sessions.attach(sink)
        sessions.connect(s, password = "richtig", rememberPassword = true)
        assertTrue("Zustand: ${sessions.state.value}", sessions.state.value is SessionState.Connecting)

        waitUntil("Fingerabdruck-Abfrage") { sessions.hostKeyPrompt.value != null }
        assertFalse(sessions.hostKeyPrompt.value!!.changed)
        sessions.answerHostKey(true)

        waitUntil("verbunden") { sessions.state.value is SessionState.Connected }
        assertEquals("Passwort wurde gemerkt", "richtig", store.getServerSecret(s.id))
        assertTrue(store.getKnownHost("127.0.0.1", sshd.port) != null)
        assertTrue(synchronized(activeChanges) { activeChanges.contains(true) })

        waitUntil("Prompt im Terminal") { sink.text().contains("matthias@mint:~$ ") }
        sessions.write("uptime\r")
        sessions.recordCommand("uptime")
        waitUntil("Antwort") { sink.text().contains("Du hast \"uptime\" eingegeben") }
        assertEquals("uptime", store.getHistory(s.id).single().cmd)

        // Ein neues Terminal (z. B. nach dem Zurückkehren in die App) bekommt die bisherige Ausgabe.
        sessions.detach(sink)
        val sink2 = Sink()
        val replay = sessions.attach(sink2)
        assertTrue(String(replay.shown).contains("Du hast \"uptime\" eingegeben"))
        assertEquals("alles war schon zu sehen", 0, replay.unseen.size)

        // Was ohne Terminal ankommt, gilt als ungesehen (Abfragen darin sind noch unbeantwortet).
        sessions.detach(sink2)
        sessions.write("neu\r")
        Thread.sleep(500)
        val later = sessions.attach(Sink())
        assertTrue(String(later.shown).contains("uptime"))
        assertTrue(String(later.unseen).contains("Du hast \"neu\" eingegeben"))

        sessions.write("exit\r")
        waitUntil("beendet") { sessions.state.value is SessionState.Ended }
        assertNull("Reguläres Ende", (sessions.state.value as SessionState.Ended).error)
    }

    @Test fun `bekannter Server ohne Rueckfrage, falsches Passwort fragt erneut`() {
        val s = server(password = "falsch")
        store.setKnownHost("127.0.0.1", sshd.port, "SHA256:alt", "ssh-rsa")
        sessions.connect(s)
        waitUntil("Warnung wegen geändertem Fingerabdruck") { sessions.hostKeyPrompt.value != null }
        assertTrue(sessions.hostKeyPrompt.value!!.changed)
        sessions.answerHostKey(true)
        waitUntil("Passwort falsch") { sessions.state.value is SessionState.NeedPassword }
        assertTrue((sessions.state.value as SessionState.NeedPassword).wrongPassword)

        // Jetzt ist der neue Fingerabdruck bekannt: keine Rückfrage mehr.
        sessions.connect(s, password = "richtig")
        waitUntil("verbunden") { sessions.state.value is SessionState.Connected }
        assertNull(sessions.hostKeyPrompt.value)
        assertEquals("ohne Merken bleibt das alte Passwort", "falsch", store.getServerSecret(s.id))
    }

    @Test fun `Abbrechen waehrend der Fingerabdruck-Abfrage`() {
        val s = server()
        sessions.connect(s, password = "richtig")
        waitUntil("Fingerabdruck-Abfrage") { sessions.hostKeyPrompt.value != null }
        sessions.disconnect()
        assertEquals(SessionState.Idle, sessions.state.value)
        assertNull(sessions.hostKeyPrompt.value)
        Thread.sleep(300)
        assertEquals(SessionState.Idle, sessions.state.value)
        assertNull(store.getKnownHost("127.0.0.1", sshd.port))
    }

    @Test fun `Server nicht erreichbar`() {
        val port = java.net.ServerSocket(0).use { it.localPort }
        val s = store.saveServer(ServerInput(name = "x", host = "127.0.0.1", port = port.toString(), username = "u", password = "p"))
        sessions.connect(s)
        waitUntil("Fehler") { sessions.state.value is SessionState.Failed }
        assertEquals("Server lehnt die Verbindung ab", (sessions.state.value as SessionState.Failed).error.title)
    }
}
