package de.irondrax.terminaler.mobile.ssh

import com.jcraft.jsch.JSchException
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class FriendlyErrorsTest {
    private fun title(e: Throwable) = FriendlyErrors.from(e, "192.168.178.20", 22).title

    @Test fun meldungen() {
        assertEquals("Server lehnt die Verbindung ab", title(ConnectException("failed to connect to /192.168.178.20 (port 22): connect failed: ECONNREFUSED (Connection refused)")))
        assertEquals("Server nicht erreichbar", title(SocketTimeoutException("failed to connect after 8000ms")))
        assertEquals("Server nicht erreichbar", title(ConnectException("connect failed: EHOSTUNREACH (No route to host)")))
        assertEquals("Adresse unbekannt", title(UnknownHostException("Unable to resolve host \"mint\"")))
        assertEquals("Anmeldung fehlgeschlagen", title(JSchException("Auth fail for methods 'password,keyboard-interactive'")))
        assertEquals("Verbindung abgebrochen", title(HostKeyRejectedException()))
        assertEquals("Verbindung unterbrochen", title(JSchException("Session.connect: java.net.SocketException: Connection reset", java.net.SocketException("Connection reset"))))
        assertEquals("Verbindung fehlgeschlagen", title(IllegalStateException("seltsam")))
    }

    @Test fun `Befehl zum Beheben`() {
        val e = FriendlyErrors.from(ConnectException("ECONNREFUSED"), "10.0.0.2", 2222)
        assertEquals("sudo apt install openssh-server", e.command)
        assert(e.detail.contains("10.0.0.2:2222"))
    }
}
