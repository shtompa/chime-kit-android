package com.chimekit.internal

import java.util.ArrayDeque

/**
 * Bounded, thread-safe FIFO queue holding service commands issued while
 * [com.chimekit.service.ChimeCallService] is still binding.
 */
internal class PendingServiceActionQueue<T>(
    private val maxSize: Int = 64
) {
    init {
        require(maxSize > 0) { "maxSize must be positive" }
    }

    private val lock = Any()
    private val queue = ArrayDeque<T>()

    val size: Int
        get() = synchronized(lock) { queue.size }

    fun enqueue(action: T) {
        synchronized(lock) {
            while (queue.size >= maxSize) {
                queue.removeFirst()
            }
            queue.addLast(action)
        }
    }

    fun drain(): List<T> {
        synchronized(lock) {
            if (queue.isEmpty()) return emptyList()
            val items = ArrayList<T>(queue.size)
            while (queue.isNotEmpty()) {
                items.add(queue.removeFirst())
            }
            return items
        }
    }

    fun clear() {
        synchronized(lock) { queue.clear() }
    }
}
