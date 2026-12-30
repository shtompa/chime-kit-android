package com.chimekit.internal

import com.chimekit.model.ChimeCallError
import com.chimekit.model.ChimeCallErrorCode
import com.chimekit.model.ChimeEndReason

/**
 * Pure mapper converting Amazon Chime `MeetingSessionStatusCode` names into
 * public [ChimeEndReason] and optional [ChimeCallError] values.
 */
internal object ChimeSessionStatusMapper {

    fun toEndReason(statusCodeName: String?): ChimeEndReason = when (statusCodeName) {
        "OK", "Left" -> ChimeEndReason.LOCAL_HANGUP
        "AudioCallEnded" -> ChimeEndReason.MEETING_ENDED
        "AudioJoinedFromAnotherDevice", "AudioDisconnectAudio" -> ChimeEndReason.REMOTE_REMOVED
        "AudioAuthenticationRejected", "AudioCallAtCapacity" -> ChimeEndReason.START_FAILED
        "AudioDisconnected", "ConnectionHealthReconnect", "NetworkBecamePoor" ->
            ChimeEndReason.RECONNECT_FAILED
        else -> ChimeEndReason.UNKNOWN
    }

    fun toError(statusCodeName: String?): ChimeCallError? = when (statusCodeName) {
        "AudioAuthenticationRejected" -> ChimeCallError(
            code = ChimeCallErrorCode.INVALID_CREDENTIALS,
            message = "Meeting authentication was rejected. Check attendee credentials."
        )
        "AudioCallAtCapacity" -> ChimeCallError(
            code = ChimeCallErrorCode.SESSION_START_FAILED,
            message = "Meeting has reached maximum attendee capacity."
        )
        "AudioInternalServerError", "AudioServiceUnavailable" -> ChimeCallError(
            code = ChimeCallErrorCode.AUDIO_ERROR,
            message = "Audio service unavailable ($statusCodeName)."
        )
        "VideoServiceFailed" -> ChimeCallError(
            code = ChimeCallErrorCode.CAMERA_ERROR,
            message = "Video service failed."
        )
        "AudioDisconnected", "ConnectionHealthReconnect", "NetworkBecamePoor" -> ChimeCallError(
            code = ChimeCallErrorCode.RECONNECT_FAILED,
            message = "Audio connection lost ($statusCodeName)."
        )
        else -> null
    }
}
