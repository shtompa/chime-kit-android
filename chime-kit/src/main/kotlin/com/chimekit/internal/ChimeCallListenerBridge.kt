package com.chimekit.internal

import com.chimekit.callback.ChimeCallListener
import com.chimekit.model.ChimeCallEvent
import com.chimekit.model.ChimeCallState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Bridges Kotlin [StateFlow] and [SharedFlow] streams to callback-style [ChimeCallListener]
 * implementations on the main dispatcher.
 */
internal class ChimeCallListenerBridge(
    stateFlow: StateFlow<ChimeCallState>,
    eventFlow: SharedFlow<ChimeCallEvent>,
    dispatcher: CoroutineDispatcher = Dispatchers.Main.immediate
) {
    private val listeners = CopyOnWriteArraySet<ChimeCallListener>()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private var lastState: ChimeCallState = stateFlow.value

    init {
        scope.launch {
            stateFlow.collect { state ->
                val previous = lastState
                lastState = state
                for (listener in listeners) {
                    listener.onStateChanged(state)
                    if (state.phase != previous.phase) {
                        listener.onPhaseChanged(state.phase)
                    }
                    if (state.participants != previous.participants) {
                        listener.onParticipantsChanged(state.participants)
                    }
                    if (state.videoTiles != previous.videoTiles) {
                        listener.onVideoTilesChanged(state.videoTiles)
                    }
                    if (state.audioDevices != previous.audioDevices ||
                        state.selectedAudioDevice != previous.selectedAudioDevice
                    ) {
                        listener.onAudioDevicesChanged(state.audioDevices, state.selectedAudioDevice)
                    }
                }
            }
        }

        scope.launch {
            eventFlow.collect { event ->
                for (listener in listeners) {
                    listener.onEvent(event)
                    if (event is ChimeCallEvent.Error) {
                        listener.onError(event.error)
                    }
                }
            }
        }
    }

    fun addListener(listener: ChimeCallListener) {
        listeners.add(listener)
        listener.onStateChanged(lastState)
    }

    fun removeListener(listener: ChimeCallListener) {
        listeners.remove(listener)
    }
}
