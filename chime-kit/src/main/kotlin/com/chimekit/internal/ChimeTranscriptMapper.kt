package com.chimekit.internal

import com.chimekit.model.ChimeTranscriptAlternative
import com.chimekit.model.ChimeTranscriptEvent
import com.chimekit.model.ChimeTranscriptResult
import com.chimekit.model.ChimeTranscriptionStatus

/**
 * Pure Kotlin mapper for live caption events so mapping logic stays JVM unit-testable
 * without requiring Android runtime or AWS SDK mocks.
 */
internal object ChimeTranscriptMapper {

    fun mapStatusType(rawType: String?): ChimeTranscriptionStatus = when (rawType?.uppercase()) {
        "STARTED" -> ChimeTranscriptionStatus.STARTED
        "RESUMED" -> ChimeTranscriptionStatus.RESUMED
        "PAUSED" -> ChimeTranscriptionStatus.PAUSED
        "STOPPED" -> ChimeTranscriptionStatus.STOPPED
        "INTERRUPTED" -> ChimeTranscriptionStatus.INTERRUPTED
        "FAILED" -> ChimeTranscriptionStatus.FAILED
        else -> ChimeTranscriptionStatus.UNKNOWN
    }

    fun toStatusEvent(
        rawType: String?,
        message: String?,
        eventTimeMs: Long
    ): ChimeTranscriptEvent.Status = ChimeTranscriptEvent.Status(
        status = mapStatusType(rawType),
        message = message,
        eventTimeMs = eventTimeMs
    )

    fun toTranscriptEvent(
        results: List<ChimeTranscriptResult>
    ): ChimeTranscriptEvent.Transcript? {
        if (results.isEmpty()) return null
        return ChimeTranscriptEvent.Transcript(results = results)
    }

    fun toAlternative(
        transcript: String,
        speakerAttendeeId: String?,
        speakerExternalUserId: String?
    ): ChimeTranscriptAlternative = ChimeTranscriptAlternative(
        transcript = transcript,
        speakerAttendeeId = speakerAttendeeId,
        speakerExternalUserId = speakerExternalUserId
    )
}
