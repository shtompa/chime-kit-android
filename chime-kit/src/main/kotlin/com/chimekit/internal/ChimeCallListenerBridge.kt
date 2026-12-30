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
    dispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val onListenerError: (Throwable) -> Unit = {}
) {
    private val listeners = CopyOnWriteArraySet<ChimeCallListener>()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    @Volatile
    private var lastState: ChimeCallState = stateFlow.value
    private var initialEmissionSeen = false

    init {
        scope.launch {
            stateFlow.collect { state ->
                if (!initialEmissionSeen) {
                    initialEmissionSeen = true
                    if (state == lastState) return@collect
                }
                val previous = lastState
                lastState = state
                for (listener in listeners) {
                    notifySafely { listener.onStateChanged(state) }
                    if (state.phase != previous.phase) {
                        notifySafely { listener.onPhaseChanged(state.phase) }
                    }
                    if (state.participants != previous.participants) {
                        notifySafely { listener.onParticipantsChanged(state.participants) }
                    }
                    if (state.videoTiles != previous.videoTiles) {
                        notifySafely { listener.onVideoTilesChanged(state.videoTiles) }
                    }
                    if (state.audioDevices != previous.audioDevices ||
                        state.selectedAudioDevice != previous.selectedAudioDevice
                    ) {
                        notifySafely {
                            listener.onAudioDevicesChanged(state.audioDevices, state.selectedAudioDevice)
                        }
                    }
                }
            }
        }

        scope.launch {
            eventFlow.collect { event ->
                for (listener in listeners) {
                    notifySafely { listener.onEvent(event) }
                    if (event is ChimeCallEvent.Error) {
                        notifySafely { listener.onError(event.error) }
                    }
                }
            }
        }
    }

    fun addListener(listener: ChimeCallListener) {
        listeners.add(listener)
        val snapshot = lastState
        scope.launch {
            if (listener in listeners) {
                notifySafely { listener.onStateChanged(snapshot) }
            }
        }
    }

    fun removeListener(listener: ChimeCallListener) {
        listeners.remove(listener)
    }

    private inline fun notifySafely(block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            onListenerError(t)
        }
    }
}
