package com.chimekit.model

/**
 * High-level lifecycle phase of the active Chime call.
 */
sealed class ChimeCallPhase {
    /** No active call is running. */
    data object Idle : ChimeCallPhase()

    /** Foreground service has started and the SDK is connecting to the meeting. */
    data object Connecting : ChimeCallPhase()

    /** Audio (and optionally video) session is live and connected. */
    data object Connected : ChimeCallPhase()

    /** Session experienced a temporary drop and Chime is attempting to reconnect. */
    data object Reconnecting : ChimeCallPhase()

    /** Call has ended with the specified [reason]. */
    data class Ended(val reason: ChimeEndReason) : ChimeCallPhase()
}

/**
 * Reason explaining why a Chime call ended.
 */
enum class ChimeEndReason {
    LOCAL_HANGUP,
    REMOTE_REMOVED,
    MEETING_ENDED,
    RECONNECT_FAILED,
    PERMISSION_DENIED,
    START_FAILED,
    UNKNOWN
}

/**
 * Simplified network quality indicator derived from Chime and Android connectivity callbacks.
 */
enum class ChimeNetworkQuality {
    UNKNOWN,
    GOOD,
    POOR,
    LOST
}

/**
 * Single immutable snapshot describing the complete UI state of the current call.
 *
 * Observe via [com.chimekit.ChimeCallClient.callState] or [com.chimekit.callback.ChimeCallListener.onStateChanged].
 */
data class ChimeCallState(
    val phase: ChimeCallPhase = ChimeCallPhase.Idle,
    val meetingId: String? = null,
    val localAttendeeId: String? = null,
    val isMuted: Boolean = false,
    val isCameraEnabled: Boolean = false,
    val isScreenSharing: Boolean = false,
    val isVoiceFocusEnabled: Boolean = false,
    val isFrontCamera: Boolean = true,
    val callDurationSeconds: Long = 0L,
    val participants: List<ChimeParticipant> = emptyList(),
    val videoTiles: List<ChimeVideoTile> = emptyList(),
    val activeSpeakerIds: Set<String> = emptySet(),
    val audioDevices: List<ChimeAudioDevice> = emptyList(),
    val selectedAudioDevice: ChimeAudioDevice? = null,
    val networkQuality: ChimeNetworkQuality = ChimeNetworkQuality.UNKNOWN,
    val isProximityNear: Boolean = false
)
