package de.irondrax.terminaler.mobile.session

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class ReplayBufferTest {
    private fun bytes(s: String) = s.toByteArray()

    @Test fun `behaelt alles, solange es passt`() {
        val b = ReplayBuffer(10)
        b.append(bytes("abc"))
        b.append(bytes("defg"))
        assertEquals("abcdefg", String(b.toByteArray()))
    }

    @Test fun `verwirft die aeltesten Bytes`() {
        val b = ReplayBuffer(5)
        b.append(bytes("abcd"))
        b.append(bytes("efg"))
        assertEquals("cdefg", String(b.toByteArray()))
        b.append(bytes("h"))
        assertEquals("defgh", String(b.toByteArray()))
    }

    @Test fun `zu grosser Block behaelt nur das Ende`() {
        val b = ReplayBuffer(4)
        b.append(bytes("xy"))
        b.append(bytes("0123456789"))
        assertEquals("6789", String(b.toByteArray()))
    }

    @Test fun `Teilbereich und Leeren`() {
        val b = ReplayBuffer(8)
        b.append(bytes("--abc--"), 2, 3)
        assertEquals("abc", String(b.toByteArray()))
        b.clear()
        assertEquals(0, b.length)
        assertEquals("", String(b.toByteArray()))
    }

    @Test fun `gleiches Ergebnis wie einfaches Anhaengen und Abschneiden`() {
        val rnd = Random(42)
        val b = ReplayBuffer(1000)
        var expected = ByteArray(0)
        repeat(2000) {
            val chunk = ByteArray(rnd.nextInt(0, 700)) { rnd.nextInt().toByte() }
            b.append(chunk)
            expected = (expected + chunk).takeLast(1000).toByteArray()
            assertArrayEquals(expected, b.toByteArray())
        }
    }
}
