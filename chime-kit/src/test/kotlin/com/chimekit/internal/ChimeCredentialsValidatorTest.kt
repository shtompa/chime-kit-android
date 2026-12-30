package com.chimekit.internal

import com.chimekit.model.ChimeMediaPlacement
import com.chimekit.model.ChimeMeetingCredentials
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChimeCredentialsValidatorTest {

    private fun validCredentials() = ChimeMeetingCredentials(
        meetingId = "m-1",
        mediaRegion = "us-east-1",
        mediaPlacement = ChimeMediaPlacement(
            audioHostUrl = "wss://audio.example.com",
            audioFallbackUrl = "https://fallback.example.com",
            signalingUrl = "wss://signal.example.com",
            turnControlUrl = "https://turn.example.com"
        ),
        attendeeId = "a-1",
        externalUserId = "Alex",
        joinToken = "token-123"
    )

    @Test
    fun validate_returnsEmptyForValidCredentials() {
        assertTrue(ChimeCredentialsValidator.validate(validCredentials()).isEmpty())
    }

    @Test
    fun validate_reportsAllBlankRequiredFields() {
        val creds = validCredentials().copy(
            meetingId = " ",
            joinToken = "",
            mediaPlacement = validCredentials().mediaPlacement.copy(signalingUrl = "")
        )
        assertEquals(
            listOf("meetingId", "joinToken", "mediaPlacement.signalingUrl"),
            ChimeCredentialsValidator.validate(creds)
        )
    }
}
