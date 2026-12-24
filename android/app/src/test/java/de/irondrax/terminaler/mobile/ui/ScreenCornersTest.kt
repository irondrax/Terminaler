package de.irondrax.terminaler.mobile.ui

import de.irondrax.terminaler.mobile.ui.desktop.ScreenCorners
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class ScreenCornersTest {
    @Test fun `alle Ecken liegen innerhalb der Rundung, bei wenig Verlust`() {
        for ((w, h) in listOf(1560 to 720, 2340 to 1080, 3120 to 1440, 1080 to 2340)) for (r in listOf(40f, 80f, 160f)) {
            val i = ScreenCorners.inset(r, w, h)
            // Abstand der Bildecke vom Mittelpunkt des Kreisbogens: genau auf dem Bogen
            assertEquals("$w x $h, $r", r, hypot(r - i.horizontal, r - i.vertical), 0.01f)
            fun loss(x: Float, y: Float) = 1 - (w - 2 * x) * (h - 2 * y) / (w * h)
            val same = r * 0.2929f // gleicher Rand auf allen Seiten
            assertTrue(loss(i.horizontal, i.vertical) <= loss(same, same) + 0.0001f)
        }
        // Typisches Handy im Querformat: vor allem seitlich, kaum Höhe
        val i = ScreenCorners.inset(80f, 1560, 720)
        assertTrue("$i", i.vertical < 8f && i.horizontal < 48f)
    }

    @Test fun `ohne Rundung kein Rand`() = assertEquals(ScreenCorners.Inset(0f, 0f), ScreenCorners.inset(0f, 1560, 720))
}
