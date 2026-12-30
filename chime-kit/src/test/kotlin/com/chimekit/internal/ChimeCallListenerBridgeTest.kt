package com.chimekit.internal

import com.chimekit.callback.ChimeCallListener
import com.chimekit.model.ChimeCallError
import com.chimekit.model.ChimeCallErrorCode
import com.chimekit.model.ChimeCallEvent
import com.chimekit.model.ChimeCallPhase
import com.chimekit.model.ChimeCallState
import com.chimekit.model.ChimeEndReason
import com.chimekit.model.ChimeParticipant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChimeCallListenerBridgeTest {

    @Test
    fun bridge_forwardsStatePhaseParticipantsAndErrorCallbacks() = runTest {
        val stateFlow = MutableStateFlow(ChimeCallState())
        val eventFlow = MutableSharedFlow<ChimeCallEvent>(extraBufferCapacity = 8)
        val bridge = ChimeCallListenerBridge(
            stateFlow = stateFlow,
            eventFlow = eventFlow,
            dispatcher = UnconfinedTestDispatcher(testScheduler)
        )

        val phases = mutableListOf<ChimeCallPhase>()
        val participantCounts = mutableListOf<Int>()
        val errors = mutableListOf<ChimeCallErrorCode>()

        bridge.addListener(object : ChimeCallListener {
            override fun onPhaseChanged(phase: ChimeCallPhase) {
                phases.add(phase)
            }

            override fun onParticipantsChanged(participants: List<ChimeParticipant>) {
                participantCounts.add(participants.size)
            }

            override fun onError(error: ChimeCallError) {
                errors.add(error.code)
            }
        })

        stateFlow.value = ChimeCallState(
            phase = ChimeCallPhase.Connected,
            participants = listOf(ChimeParticipant("1", "Alex"))
        )
        eventFlow.tryEmit(
            ChimeCallEvent.Error(ChimeCallError(ChimeCallErrorCode.AUDIO_ERROR, "boom"))
        )
        stateFlow.value = stateFlow.value.copy(phase = ChimeCallPhase.Ended(ChimeEndReason.LOCAL_HANGUP))

        assertEquals(
            listOf(ChimeCallPhase.Connected, ChimeCallPhase.Ended(ChimeEndReason.LOCAL_HANGUP)),
            phases
        )
        assertEquals(listOf(1), participantCounts)
        assertEquals(listOf(ChimeCallErrorCode.AUDIO_ERROR), errors)
    }

    @Test
    fun bridge_isolatesListenerExceptionsAndContinuesDelivering() = runTest {
        val stateFlow = MutableStateFlow(ChimeCallState())
        val eventFlow = MutableSharedFlow<ChimeCallEvent>(extraBufferCapacity = 8)
        val caught = mutableListOf<Throwable>()
        val bridge = ChimeCallListenerBridge(
            stateFlow = stateFlow,
            eventFlow = eventFlow,
            dispatcher = UnconfinedTestDispatcher(testScheduler),
            onListenerError = { caught.add(it) }
        )

        val phases = mutableListOf<ChimeCallPhase>()
        val errors = mutableListOf<ChimeCallErrorCode>()

        bridge.addListener(object : ChimeCallListener {
            override fun onPhaseChanged(phase: ChimeCallPhase) {
                throw IllegalStateException("state boom")
            }

            override fun onEvent(event: ChimeCallEvent) {
                throw IllegalStateException("event boom")
            }
        })
        bridge.addListener(object : ChimeCallListener {
            override fun onPhaseChanged(phase: ChimeCallPhase) {
                phases.add(phase)
            }

            override fun onError(error: ChimeCallError) {
                errors.add(error.code)
            }
        })

        stateFlow.value = stateFlow.value.copy(phase = ChimeCallPhase.Connected)
        eventFlow.tryEmit(
            ChimeCallEvent.Error(ChimeCallError(ChimeCallErrorCode.AUDIO_ERROR, "audio"))
        )
        stateFlow.value = stateFlow.value.copy(phase = ChimeCallPhase.Ended(ChimeEndReason.LOCAL_HANGUP))

        assertEquals(
            listOf(ChimeCallPhase.Connected, ChimeCallPhase.Ended(ChimeEndReason.LOCAL_HANGUP)),
            phases
        )
        assertEquals(listOf(ChimeCallErrorCode.AUDIO_ERROR), errors)
        assertEquals(3, caught.size)
    }

    @Test
    fun addListener_deliversInitialStateOnConfiguredDispatcher() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val stateFlow = MutableStateFlow(ChimeCallState(phase = ChimeCallPhase.Connected))
        val eventFlow = MutableSharedFlow<ChimeCallEvent>(extraBufferCapacity = 8)
        val bridge = ChimeCallListenerBridge(
            stateFlow = stateFlow,
            eventFlow = eventFlow,
            dispatcher = dispatcher
        )

        val received = mutableListOf<ChimeCallPhase>()
        bridge.addListener(object : ChimeCallListener {
            override fun onStateChanged(state: ChimeCallState) {
                received.add(state.phase)
            }
        })

        assertEquals(emptyList<ChimeCallPhase>(), received)
        testScheduler.runCurrent()
        assertEquals(listOf(ChimeCallPhase.Connected), received)
    }
}
