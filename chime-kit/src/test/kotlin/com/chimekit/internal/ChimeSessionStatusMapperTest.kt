package com.chimekit.internal

import com.chimekit.model.ChimeCallErrorCode
import com.chimekit.model.ChimeEndReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChimeSessionStatusMapperTest {

    @Test
    fun toEndReason_mapsKnownStatusCodes() {
        assertEquals(ChimeEndReason.LOCAL_HANGUP, ChimeSessionStatusMapper.toEndReason("OK"))
        assertEquals(ChimeEndReason.LOCAL_HANGUP, ChimeSessionStatusMapper.toEndReason("Left"))
        assertEquals(ChimeEndReason.MEETING_ENDED, ChimeSessionStatusMapper.toEndReason("AudioCallEnded"))
        assertEquals(
            ChimeEndReason.REMOTE_REMOVED,
            ChimeSessionStatusMapper.toEndReason("AudioJoinedFromAnotherDevice")
        )
        assertEquals(
            ChimeEndReason.START_FAILED,
            ChimeSessionStatusMapper.toEndReason("AudioAuthenticationRejected")
        )
        assertEquals(
            ChimeEndReason.RECONNECT_FAILED,
            ChimeSessionStatusMapper.toEndReason("AudioDisconnected")
        )
        assertEquals(ChimeEndReason.UNKNOWN, ChimeSessionStatusMapper.toEndReason("Other"))
    }

    @Test
    fun toError_mapsFatalStatusesAndReturnsNullForOk() {
        assertNull(ChimeSessionStatusMapper.toError("OK"))
        assertEquals(
            ChimeCallErrorCode.INVALID_CREDENTIALS,
            ChimeSessionStatusMapper.toError("AudioAuthenticationRejected")?.code
        )
        assertEquals(
            ChimeCallErrorCode.AUDIO_ERROR,
            ChimeSessionStatusMapper.toError("AudioServiceUnavailable")?.code
        )
    }
}
