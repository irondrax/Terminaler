package de.irondrax.terminaler.mobile.session

import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Bremst das Lesen vom Server, solange das Terminal mehr als [limit] Bytes noch nicht verarbeitet hat.
 * Ohne Bremse läuft bei einer Ausgabeflut (z. B. "yes") der Speicher voll, und "Stopp" wirkt erst viel später.
 * Die Wartezeit ist begrenzt: Im Hintergrund, wo Android das Terminal ausbremst, bleibt nichts stehen.
 */
class FlowGate(private val limit: Int, private val maxWaitMs: Long = 250) {
    private val lock = ReentrantLock()
    private val drained = lock.newCondition()
    private var open = 0L

    fun added(bytes: Int) = lock.withLock { open += bytes }

    fun consumed(bytes: Int) = lock.withLock {
        open = (open - bytes).coerceAtLeast(0)
        if (open <= limit) drained.signalAll()
    }

    fun reset() = consumed(Int.MAX_VALUE)

    fun await() = lock.withLock {
        var left = TimeUnit.MILLISECONDS.toNanos(maxWaitMs)
        while (open > limit && left > 0) left = drained.awaitNanos(left)
    }
}
