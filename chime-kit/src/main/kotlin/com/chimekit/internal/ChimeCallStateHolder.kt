package com.chimekit.internal

import com.chimekit.model.ChimeCallEvent
import com.chimekit.model.ChimeCallMetrics
import com.chimekit.model.ChimeCallState
import com.chimekit.model.ChimeTranscriptEvent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Process-scoped holder for immutable [ChimeCallState] and one-shot [ChimeCallEvent] streams.
 *
 * Holds zero `Context`, `Activity`, or `Service` references — eliminating the static
 * `LangTalkService.langTalkService` memory leak from `android-main`.
 */
internal object ChimeCallStateHolder {

    private val _state = MutableStateFlow(ChimeCallState())
    val state: StateFlow<ChimeCallState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<ChimeCallEvent>(
        replay = 0,
        extraBufferCapacity = 32
    )
    val events: SharedFlow<ChimeCallEvent> = _events.asSharedFlow()

    private val _metrics = MutableSharedFlow<ChimeCallMetrics>(
        replay = 0,
        extraBufferCapacity = 16
    )
    val metrics: SharedFlow<ChimeCallMetrics> = _metrics.asSharedFlow()

    private val _transcripts = MutableSharedFlow<ChimeTranscriptEvent>(
        replay = 0,
        extraBufferCapacity = 64
    )
    val transcripts: SharedFlow<ChimeTranscriptEvent> = _transcripts.asSharedFlow()

    fun updateState(transform: (ChimeCallState) -> ChimeCallState) {
        _state.update(transform)
    }

    fun setState(newState: ChimeCallState) {
        _state.value = newState
    }

    fun emitEvent(event: ChimeCallEvent) {
        _events.tryEmit(event)
    }

    fun emitMetrics(metrics: ChimeCallMetrics) {
        _metrics.tryEmit(metrics)
    }

    fun emitTranscript(event: ChimeTranscriptEvent) {
        _transcripts.tryEmit(event)
    }

    fun reset() {
        _state.value = ChimeCallState()
    }
}
