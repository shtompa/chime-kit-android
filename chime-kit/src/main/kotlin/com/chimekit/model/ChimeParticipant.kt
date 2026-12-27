package com.chimekit.model

/**
 * Represents a participant currently present in the meeting roster.
 *
 * @property attendeeId Chime attendee identifier.
 * @property externalUserId Caller-defined user identifier or display name.
 * @property isLocal Whether this participant is the local device user.
 * @property isMuted Whether this participant's microphone is currently muted.
 * @property isSpeaking Whether this participant is currently detected as an active speaker.
 * @property signalStrength Normalized signal strength reported by Chime (`0` = none, `1` = low, `2` = high).
 * @property volumeLevel Normalized volume level reported by Chime (`-1` muted, `0` silent, `1` speaking).
 */
data class ChimeParticipant(
    val attendeeId: String,
    val externalUserId: String,
    val isLocal: Boolean = false,
    val isMuted: Boolean = false,
    val isSpeaking: Boolean = false,
    val signalStrength: Int = 2,
    val volumeLevel: Int = 0
)
