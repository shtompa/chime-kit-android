package com.chimekit.model

/**
 * Categorized error codes emitted when starting or running a Chime call.
 */
enum class ChimeCallErrorCode {
    PERMISSION_MISSING,
    SESSION_START_FAILED,
    AUDIO_ERROR,
    CAMERA_ERROR,
    RECONNECT_FAILED,
    INVALID_CREDENTIALS,
    UNKNOWN
}

/**
 * Structured error information surfaced to the UI without exposing AWS SDK exceptions.
 *
 * @property code Categorized error code.
 * @property message Human-readable error message.
 * @property cause Optional underlying throwable for logging/diagnostics.
 */
data class ChimeCallError(
    val code: ChimeCallErrorCode,
    val message: String,
    val cause: Throwable? = null
)

/**
 * One-shot events emitted by [com.chimekit.ChimeCallClient.events] and
 * [com.chimekit.callback.ChimeCallListener.onEvent].
 */
sealed class ChimeCallEvent {
    /** Emitted once the call successfully connects. */
    data class CallStarted(val meetingId: String) : ChimeCallEvent()

    /** Emitted when the call finishes or fails to start. */
    data class CallEnded(val reason: ChimeEndReason) : ChimeCallEvent()

    /** Emitted when `startCall` is invoked without required runtime permissions. */
    data class PermissionMissing(val permissions: List<String>) : ChimeCallEvent()

    /** Emitted when network connectivity or the Chime audio session drops. */
    data object ConnectionLost : ChimeCallEvent()

    /** Emitted when the session recovers from a connection drop. */
    data object ConnectionRestored : ChimeCallEvent()

    /** Emitted when Chime reports poor connection quality. */
    data object ConnectionPoor : ChimeCallEvent()

    /** Emitted when the active audio output route changes. */
    data class AudioDeviceChanged(val device: ChimeAudioDevice) : ChimeCallEvent()

    /** Emitted when a real-time data message arrives on a subscribed topic. */
    data class DataMessageReceived(val message: ChimeDataMessage) : ChimeCallEvent()

    /** Emitted when local screen sharing starts. */
    data object ScreenShareStarted : ChimeCallEvent()

    /** Emitted when local screen sharing stops (locally or revoked by the OS). */
    data class ScreenShareStopped(val reason: String? = null) : ChimeCallEvent()

    /** Emitted when a recoverable or fatal error occurs. */
    data class Error(val error: ChimeCallError) : ChimeCallEvent()
}
