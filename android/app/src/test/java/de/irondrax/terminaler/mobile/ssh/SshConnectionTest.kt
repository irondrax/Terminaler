package de.irondrax.terminaler.mobile.ssh

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.ServerSocket
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

class SshConnectionTest {

    private class Client(trust: Boolean = true) {
        val output = ByteArrayOutputStream()
        val closed = CompletableFuture<CloseReason>()
        val hostKeys = mutableListOf<HostKeyInfo>()
        val conn = SshConnection(
            verifyHostKey = { info -> hostKeys += info; trust },
            onData = { buf, n -> synchronized(output) { output.write(buf, 0, n) } },
            onClose = { closed.complete(it) },
        )

        fun text() = synchronized(output) { output.toString(Charsets.UTF_8) }

        fun waitFor(s: String, timeoutMs: Long = 5000) {
            val end = System.currentTimeMillis() + timeoutMs
            while (!text().contains(s)) {
                if (System.currentTimeMillis() > end) fail("Nicht erhalten: \"$s\" – bisher: \"${text()}\"")
                Thread.sleep(20)
            }
        }
    }

    private fun params(port: Int, password: String? = "richtig", user: String = "matthias") =
        ConnectParams("127.0.0.1", port, user, password, cols = 100, rows = 30)

    @Test fun `verbindet, sendet Befehle und beendet die Sitzung regulaer`() = TestSshServer().use { server ->
        val c = Client()
        runBlocking { c.conn.connect(params(server.port)) }
        assertTrue(c.conn.isConnected)
        c.waitFor("matthias@mint:~$ ")
        assertEquals(1, c.hostKeys.size)
        assertTrue(c.hostKeys[0].fingerprint.startsWith("SHA256:"))

        c.conn.write("echo hallo\r")
        c.waitFor("Du hast \"echo hallo\" eingegeben")

        c.conn.write("size\r")
        c.waitFor("100x30")
        c.conn.resize(120, 40)
        Thread.sleep(300)
        c.conn.write("size\r")
        c.waitFor("120x40")

        c.conn.write("exit\r")
        val reason = c.closed.get(5, TimeUnit.SECONDS)
        assertFalse(reason.byUser)
        assertNull("Reguläres Ende ist kein Fehler", reason.error)
    }

    @Test fun `Anmeldung ueber keyboard-interactive (wie bei Linux Mint)`() = TestSshServer(keyboardInteractiveOnly = true).use { server ->
        val c = Client()
        runBlocking { c.conn.connect(params(server.port)) }
        c.waitFor("matthias@mint:~$ ")
        c.conn.disconnect()
        assertTrue(c.closed.get(5, TimeUnit.SECONDS).byUser)
    }

    @Test fun `falsches Passwort`() = TestSshServer().use { server ->
        val c = Client()
        try {
            runBlocking { c.conn.connect(params(server.port, password = "falsch")) }
            fail("Anmeldung hätte fehlschlagen müssen")
        } catch (e: Exception) {
            assertEquals("Anmeldung fehlgeschlagen", FriendlyErrors.from(e, "127.0.0.1", server.port).title)
        }
    }

    @Test fun `Fingerabdruck abgelehnt`() = TestSshServer().use { server ->
        val c = Client(trust = false)
        try {
            runBlocking { c.conn.connect(params(server.port)) }
            fail("Verbindung hätte abgebrochen werden müssen")
        } catch (e: Exception) {
            assertEquals("Verbindung abgebrochen", FriendlyErrors.from(e, "127.0.0.1", server.port).title)
        }
    }

    @Test fun `kein SSH-Dienst auf dem Port`() {
        val port = ServerSocket(0).use { it.localPort } // jetzt frei
        val c = Client()
        try {
            runBlocking { c.conn.connect(params(port)) }
            fail("Verbindung hätte fehlschlagen müssen")
        } catch (e: Exception) {
            val err = FriendlyErrors.from(e, "127.0.0.1", port)
            assertEquals("Server lehnt die Verbindung ab", err.title)
            assertNotNull(err.command)
        }
    }

    @Test fun `Server wird beendet`() {
        val server = TestSshServer()
        val c = Client()
        runBlocking { c.conn.connect(params(server.port)) }
        c.waitFor("$ ")
        server.close()
        val reason = c.closed.get(10, TimeUnit.SECONDS)
        assertFalse(reason.byUser)
        assertEquals("Verbindung unterbrochen", reason.error?.title)
    }

    @Test fun `Befehl neben der Shell mit Eingabe und Zeitgrenze`() = TestSshServer().use { server ->
        val c = Client()
        runBlocking {
            c.conn.connect(params(server.port))
            assertEquals("wc: 5000\n", c.conn.run("wc", "x".repeat(5000)))
            val error = runCatching { c.conn.run("warten", timeoutMs = 300) }.exceptionOrNull()
            assertEquals("Der Server antwortet nicht.", error?.message)
        }
        // Die Shell läuft davon unberührt weiter
        c.conn.write("noch da\r")
        c.waitFor("Du hast \"noch da\" eingegeben")
        c.conn.disconnect()
        assertTrue(runCatching { runBlocking { c.conn.run("wc") } }.isFailure)
    }

    @Test fun `Fingerabdruck im OpenSSH-Format`() {
        // ssh-ed25519-Schlüssel im Wire-Format: Länge + "ssh-ed25519" + ...
        val key = byteArrayOf(0, 0, 0, 11) + "ssh-ed25519".toByteArray() + ByteArray(36) { it.toByte() }
        assertEquals("ssh-ed25519", SshConnection.keyType(key))
        val fp = SshConnection.fingerprint(key)
        assertTrue(fp.startsWith("SHA256:"))
        assertFalse(fp.endsWith("="))
    }
}
