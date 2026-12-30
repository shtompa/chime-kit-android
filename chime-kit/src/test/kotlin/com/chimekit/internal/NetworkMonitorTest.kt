package com.chimekit.internal

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NetworkMonitorTest {

    @Test
    fun debouncer_ignoresTransientDropWhenNetworkRecoversQuickly() = runTest {
        var lostCount = 0
        var availableCount = 0
        val debouncer = NetworkLostDebouncer(
            scope = this,
            debounceMs = 1_500L,
            onConfirmedLost = { lostCount++ },
            onAvailable = { availableCount++ }
        )

        debouncer.signalLost()
        advanceTimeBy(500L)
        debouncer.signalAvailable()
        advanceTimeBy(2_000L)
        runCurrent()

        assertEquals(0, lostCount)
        assertEquals(1, availableCount)
    }

    @Test
    fun debouncer_firesLostAfterSustainedOutage() = runTest {
        var lostCount = 0
        val debouncer = NetworkLostDebouncer(
            scope = this,
            debounceMs = 1_500L,
            onConfirmedLost = { lostCount++ },
            onAvailable = {}
        )

        debouncer.signalLost()
        advanceTimeBy(1_500L)
        runCurrent()

        assertEquals(1, lostCount)
    }
}
