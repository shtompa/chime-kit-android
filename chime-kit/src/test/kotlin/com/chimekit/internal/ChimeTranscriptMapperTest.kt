package com.chimekit.internal

import com.chimekit.model.ChimeTranscriptEvent
import com.chimekit.model.ChimeTranscriptResult
import com.chimekit.model.ChimeTranscriptionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChimeTranscriptMapperTest {

    @Test
    fun mapStatusType_mapsKnownValuesCaseInsensitively() {
        assertEquals(ChimeTranscriptionStatus.STARTED, ChimeTranscriptMapper.mapStatusType("Started"))
        assertEquals(ChimeTranscriptionStatus.INTERRUPTED, ChimeTranscriptMapper.mapStatusType("interrupted"))
        assertEquals(ChimeTranscriptionStatus.RESUMED, ChimeTranscriptMapper.mapStatusType("RESUMED"))
        assertEquals(ChimeTranscriptionStatus.PAUSED, ChimeTranscriptMapper.mapStatusType("PAUSED"))
        assertEquals(ChimeTranscriptionStatus.STOPPED, ChimeTranscriptMapper.mapStatusType("STOPPED"))
        assertEquals(ChimeTranscriptionStatus.FAILED, ChimeTranscriptMapper.mapStatusType("FAILED"))
        assertEquals(ChimeTranscriptionStatus.UNKNOWN, ChimeTranscriptMapper.mapStatusType("something_else"))
        assertEquals(ChimeTranscriptionStatus.UNKNOWN, ChimeTranscriptMapper.mapStatusType(null))
    }

    @Test
    fun toStatusEvent_preservesMessageAndTimestamp() {
        val event = ChimeTranscriptMapper.toStatusEvent(
            rawType = "STARTED",
            message = "Transcription active",
            eventTimeMs = 12345L
        )
        assertEquals(ChimeTranscriptionStatus.STARTED, event.status)
        assertEquals("Transcription active", event.message)
        assertEquals(12345L, event.eventTimeMs)
    }

    @Test
    fun toTranscriptEvent_returnsNullForEmptyResults() {
        assertNull(ChimeTranscriptMapper.toTranscriptEvent(emptyList()))
    }

    @Test
    fun toTranscriptEvent_wrapsPartialAndFinalResults() {
        val alt = ChimeTranscriptMapper.toAlternative("Hello world", "att-1", "Alex")
        val result = ChimeTranscriptResult(resultId = "r-1", isPartial = true, alternatives = listOf(alt))
        val event = ChimeTranscriptMapper.toTranscriptEvent(listOf(result))
        assertEquals(
            ChimeTranscriptEvent.Transcript(listOf(result)),
            event
        )
    }
}
