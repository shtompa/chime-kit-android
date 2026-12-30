package com.chimekit.internal

import org.junit.Assert.assertEquals
import org.junit.Test

class PendingServiceActionQueueTest {

    @Test
    fun enqueueAndDrain_preservesFifoOrderAndClearsQueue() {
        val queue = PendingServiceActionQueue<String>(maxSize = 4)
        queue.enqueue("bind")
        queue.enqueue("subscribe")
        queue.enqueue("mute")

        assertEquals(listOf("bind", "subscribe", "mute"), queue.drain())
        assertEquals(emptyList<String>(), queue.drain())
        assertEquals(0, queue.size)
    }

    @Test
    fun enqueue_whenAtCapacity_dropsOldestAction() {
        val queue = PendingServiceActionQueue<Int>(maxSize = 2)
        queue.enqueue(1)
        queue.enqueue(2)
        queue.enqueue(3)

        assertEquals(listOf(2, 3), queue.drain())
    }

    @Test
    fun clear_discardsAllPendingActions() {
        val queue = PendingServiceActionQueue<String>(maxSize = 4)
        queue.enqueue("a")
        queue.enqueue("b")
        queue.clear()

        assertEquals(0, queue.size)
        assertEquals(emptyList<String>(), queue.drain())
    }
}
