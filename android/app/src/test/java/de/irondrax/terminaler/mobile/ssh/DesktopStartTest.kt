package de.irondrax.terminaler.mobile.ssh

import org.junit.Assert.assertEquals
import org.junit.Test

/** Gleiches Verhalten wie test/desktop.test.js der Desktop-Version. */
class DesktopStartTest {
    @Test fun `Groesse und Vergroesserung bleiben in sinnvollen Grenzen`() {
        assertEquals("1080x1924", DesktopStart.size(1080, 1924))
        assertEquals("640x4320", DesktopStart.size(10, 99999))
        assertEquals(200, DesktopStart.scale(2.0))
        assertEquals(133, DesktopStart.scale(1.333))
        assertEquals(100, DesktopStart.scale(0.8))
        assertEquals(100, DesktopStart.scale(Double.NaN))
    }

    @Test fun `Ergebnis des Startskripts wird sicher gelesen`() {
        val ok = DesktopStart.parse("Willkommen!\nTERMINALER started /home/a b/.terminaler/desktop.sock\n")
        assertEquals(DesktopStatus.STARTED, ok.status)
        assertEquals("/home/a b/.terminaler/desktop.sock", ok.detail)
        assertEquals(DesktopStatus.MISSING_VNC, DesktopStart.parse("TERMINALER missing-vnc \n").status)
        for (bad in listOf("", "TERMINALER ready", "TERMINALER quatsch /x", "TERMINALER ready relativ")) {
            assertEquals(bad, DesktopStatus.FAILED, DesktopStart.parse(bad).status)
        }
    }
}
