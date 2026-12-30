package com.chimekit.internal

import com.chimekit.model.ChimeMeetingCredentials

/**
 * Pure pre-flight validator ensuring required Chime meeting fields are non-blank
 * before starting the foreground service.
 */
internal object ChimeCredentialsValidator {

    fun validate(credentials: ChimeMeetingCredentials): List<String> = buildList {
        if (credentials.meetingId.isBlank()) add("meetingId")
        if (credentials.mediaRegion.isBlank()) add("mediaRegion")
        if (credentials.attendeeId.isBlank()) add("attendeeId")
        if (credentials.joinToken.isBlank()) add("joinToken")

        val placement = credentials.mediaPlacement
        if (placement.audioHostUrl.isBlank()) add("mediaPlacement.audioHostUrl")
        if (placement.audioFallbackUrl.isBlank()) add("mediaPlacement.audioFallbackUrl")
        if (placement.signalingUrl.isBlank()) add("mediaPlacement.signalingUrl")
        if (placement.turnControlUrl.isBlank()) add("mediaPlacement.turnControlUrl")
    }
}
