package com.chimekit.callback

import com.chimekit.model.ChimeAudioDevice
import com.chimekit.model.ChimeCallError
import com.chimekit.model.ChimeCallEvent
import com.chimekit.model.ChimeCallPhase
import com.chimekit.model.ChimeCallState
import com.chimekit.model.ChimeParticipant
import com.chimekit.model.ChimeVideoTile

/**
 * Main-thread callback interface for receiving Chime call updates without using Kotlin Coroutines.
 *
 * All methods provide default empty implementations so consumers only override the callbacks
 * they care about. Register and unregister via [com.chimekit.ChimeCallClient.addListener] and
 * [com.chimekit.ChimeCallClient.removeListener].
 */
interface ChimeCallListener {
    /** Called whenever the full immutable [ChimeCallState] snapshot changes. */
    fun onStateChanged(state: ChimeCallState) {}

    /** Called for one-shot events such as call end, missing permissions, or connection drops. */
    fun onEvent(event: ChimeCallEvent) {}

    /** Called when [ChimeCallState.phase] transitions. */
    fun onPhaseChanged(phase: ChimeCallPhase) {}

    /** Called when the sorted meeting roster changes. */
    fun onParticipantsChanged(participants: List<ChimeParticipant>) {}

    /** Called when active local or remote video tiles change. */
    fun onVideoTilesChanged(tiles: List<ChimeVideoTile>) {}

    /** Called when available audio output devices or the active selection changes. */
    fun onAudioDevicesChanged(devices: List<ChimeAudioDevice>, selected: ChimeAudioDevice?) {}

    /** Called when an error occurs during call setup or execution. */
    fun onError(error: ChimeCallError) {}
}
