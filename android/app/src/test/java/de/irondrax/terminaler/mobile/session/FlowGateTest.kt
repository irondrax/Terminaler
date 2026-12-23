package de.irondrax.terminaler.mobile.session

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.concurrent.thread
import kotlin.system.measureTimeMillis

class FlowGateTest {
    @Test fun `unter der Grenze wird nicht gewartet`() {
        val g = FlowGate(100, maxWaitMs = 2000)
        g.added(100)
        assertTrue(measureTimeMillis { g.await() } < 500)
    }

    @Test fun `wartet, bis das Terminal nachkommt`() {
        val g = FlowGate(100, maxWaitMs = 5000)
        g.added(300)
        thread { Thread.sleep(200); g.consumed(250) }
        val ms = measureTimeMillis { g.await() }
        assertTrue("$ms ms", ms in 150..3000)
    }

    @Test fun `bleibt ohne Rueckmeldung nie stehen`() {
        val g = FlowGate(100, maxWaitMs = 100)
        g.added(1000)
        assertTrue(measureTimeMillis { g.await() } in 80..2000)
        g.reset()
        assertTrue(measureTimeMillis { g.await() } < 80)
    }
}
