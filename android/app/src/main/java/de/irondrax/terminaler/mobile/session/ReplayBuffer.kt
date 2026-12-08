package de.irondrax.terminaler.mobile.session

/**
 * Behält die letzten [capacity] Bytes der Terminalausgabe (Ringpuffer).
 * Anhängen kostet nur so viel, wie neue Daten kommen – unabhängig davon, wie voll der Puffer ist.
 * Nicht threadsicher: Aufrufer synchronisieren.
 */
class ReplayBuffer(private val capacity: Int) {
    private val buf = ByteArray(capacity)
    private var start = 0
    private var size = 0

    val length: Int get() = size

    fun append(data: ByteArray, offset: Int = 0, length: Int = data.size) {
        var off = offset
        var len = length
        if (len >= capacity) {
            // Nur das Ende passt hinein
            off += len - capacity
            len = capacity
            start = 0
            size = 0
        }
        var end = (start + size) % capacity
        var remaining = len
        while (remaining > 0) {
            val n = minOf(remaining, capacity - end)
            System.arraycopy(data, off, buf, end, n)
            off += n
            remaining -= n
            end = (end + n) % capacity
        }
        val overflow = size + len - capacity
        if (overflow > 0) {
            start = (start + overflow) % capacity
            size = capacity
        } else {
            size += len
        }
    }

    fun toByteArray(): ByteArray {
        val out = ByteArray(size)
        val first = minOf(size, capacity - start)
        System.arraycopy(buf, start, out, 0, first)
        System.arraycopy(buf, 0, out, first, size - first)
        return out
    }

    fun clear() {
        start = 0
        size = 0
    }
}
