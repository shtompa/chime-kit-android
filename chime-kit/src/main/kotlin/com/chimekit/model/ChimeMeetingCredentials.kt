package com.chimekit.model

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

/**
 * Media endpoint URLs returned by AWS Chime's `CreateMeeting` API.
 *
 * Pass these directly from your backend response — no AWS SDK types required.
 *
 * @property audioHostUrl WebRTC audio host endpoint.
 * @property audioFallbackUrl Fallback HTTPS audio endpoint.
 * @property signalingUrl WebSocket signaling endpoint.
 * @property turnControlUrl TURN control endpoint for NAT traversal.
 * @property screenDataUrl Screen-sharing data endpoint (optional for audio/video calls).
 * @property screenSharingUrl Screen-sharing endpoint (optional for audio/video calls).
 * @property screenViewingUrl Screen-viewing endpoint (optional for audio/video calls).
 * @property eventIngestionUrl Optional analytics event ingestion endpoint.
 */
@Parcelize
data class ChimeMediaPlacement(
    val audioHostUrl: String,
    val audioFallbackUrl: String,
    val signalingUrl: String,
    val turnControlUrl: String,
    val screenDataUrl: String = "",
    val screenSharingUrl: String = "",
    val screenViewingUrl: String = "",
    val eventIngestionUrl: String? = null
) : Parcelable

/**
 * Credentials required to join an Amazon Chime meeting.
 *
 * This model is completely decoupled from Retrofit, Socket.IO, Realm, or AWS SDK classes
 * so any backend architecture can construct it cleanly.
 *
 * @property meetingId Unique Chime meeting identifier.
 * @property externalMeetingId Optional caller-defined meeting identifier.
 * @property mediaRegion AWS region hosting the meeting media (for example, `"us-east-1"`).
 * @property mediaPlacement Media placement URLs returned by AWS Chime.
 * @property attendeeId Unique attendee identifier for the local user.
 * @property externalUserId Caller-defined user identifier (for example, user ID or display name).
 * @property joinToken Ephemeral join token for the attendee.
 */
@Parcelize
data class ChimeMeetingCredentials(
    val meetingId: String,
    val externalMeetingId: String? = null,
    val mediaRegion: String,
    val mediaPlacement: ChimeMediaPlacement,
    val attendeeId: String,
    val externalUserId: String,
    val joinToken: String
) : Parcelable
