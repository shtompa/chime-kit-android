package com.chimekit.model

/**
 * High-level status of an Amazon Transcribe live captions session.
 */
enum class ChimeTranscriptionStatus {
    STARTED,
    RESUMED,
    PAUSED,
    STOPPED,
    INTERRUPTED,
    FAILED,
    UNKNOWN
}

/**
 * Single speaker alternative inside a [ChimeTranscriptResult].
 */
data class ChimeTranscriptAlternative(
    val transcript: String,
    val speakerAttendeeId: String? = null,
    val speakerExternalUserId: String? = null
)

/**
 * Single live transcript utterance (partial or final).
 */
data class ChimeTranscriptResult(
    val resultId: String,
    val isPartial: Boolean,
    val alternatives: List<ChimeTranscriptAlternative>
)

/**
 * Live captions event emitted via [com.chimekit.ChimeCallClient.transcripts].
 */
sealed class ChimeTranscriptEvent {
    /** Transcription lifecycle state changed (started, paused, stopped, failed, etc.). */
    data class Status(
        val status: ChimeTranscriptionStatus,
        val message: String? = null,
        val eventTimeMs: Long = 0L
    ) : ChimeTranscriptEvent()

    /** One or more partial or final transcript results were received. */
    data class Transcript(
        val results: List<ChimeTranscriptResult>
    ) : ChimeTranscriptEvent()
}
