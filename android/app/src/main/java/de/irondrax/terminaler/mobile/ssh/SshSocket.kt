package de.irondrax.terminaler.mobile.ssh

import com.jcraft.jsch.Channel
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/** Verbindung zu einem Unix-Socket auf dem Server, geführt durch die bestehende SSH-Verbindung. */
class SshSocket internal constructor(
    private val channel: Channel,
    private val input: InputStream,
    private val output: OutputStream,
) {
    private val outgoing = LinkedBlockingQueue<ByteArray>()
    private val closed = AtomicBoolean(false)

    /** Beginnt zu lesen. [onData]: der Puffer wird wiederverwendet. [onClosed] kommt nur, wenn der Server beendet. */
    fun start(onData: (ByteArray, Int) -> Unit, onClosed: () -> Unit) {
        thread(name = "Terminaler-Desktop-Lesen", isDaemon = true) {
            val buf = ByteArray(32 * 1024)
            try {
                while (!closed.get()) {
                    val n = input.read(buf)
                    if (n < 0) break
                    if (n > 0) onData(buf, n)
                }
            } catch (_: Exception) {
                // Verbindung beendet
            }
            if (!closed.get()) {
                close()
                onClosed()
            }
        }
        thread(name = "Terminaler-Desktop-Schreiben", isDaemon = true) {
            try {
                while (!closed.get()) {
                    val data = outgoing.take()
                    if (data.isEmpty()) break
                    output.write(data)
                    output.flush()
                }
            } catch (_: Exception) {
                // Das Ende meldet der Lese-Thread
            }
        }
    }

    fun write(data: ByteArray) {
        if (data.isNotEmpty() && !closed.get()) outgoing.add(data)
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        outgoing.add(ByteArray(0)) // weckt den Schreib-Thread
        thread(isDaemon = true) { runCatching { channel.disconnect() } } // nie im UI-Thread
    }
}
