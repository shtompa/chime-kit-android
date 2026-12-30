package com.chimekit.service

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ScreenShareForegroundGateTest {

    @Test
    fun awaitFlag_returnsTrueImmediatelyWhenAlreadyActive() = runTest {
        val flag = MutableStateFlow(true)
        assertTrue(ChimeScreenShareService.awaitFlag(flag, timeoutMs = 1_000L))
    }

    @Test
    fun awaitFlag_returnsTrueWhenFlagBecomesActiveBeforeTimeout() = runTest {
        val flag = MutableStateFlow(false)
        val result = async { ChimeScreenShareService.awaitFlag(flag, timeoutMs = 1_000L) }
        advanceTimeBy(200L)
        flag.value = true
        runCurrent()
        assertTrue(result.await())
    }

    @Test
    fun awaitFlag_returnsFalseOnTimeout() = runTest {
        val flag = MutableStateFlow(false)
        val result = async { ChimeScreenShareService.awaitFlag(flag, timeoutMs = 500L) }
        advanceTimeBy(600L)
        runCurrent()
        assertFalse(result.await())
    }
}
