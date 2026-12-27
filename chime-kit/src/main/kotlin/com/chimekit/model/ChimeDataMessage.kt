package com.chimekit.model

/**
 * In-call data message delivered via Amazon Chime's real-time data channel.
 *
 * @property topic Topic channel the message was published on.
 * @property data Raw UTF-8 payload bytes.
 * @property senderAttendeeId Attendee ID of the sender.
 * @property senderExternalUserId External user ID / display label of the sender.
 * @property timestampMs Server timestamp in milliseconds.
 * @property throttled Whether the message was flagged as throttled by Chime.
 */
data class ChimeDataMessage(
    val topic: String,
    val data: ByteArray,
    val senderAttendeeId: String,
    val senderExternalUserId: String,
    val timestampMs: Long,
    val throttled: Boolean
) {
    /** Decodes [data] as a UTF-8 string. */
    fun text(): String = data.toString(Charsets.UTF_8)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ChimeDataMessage) return false
        return topic == other.topic &&
            data.contentEquals(other.data) &&
            senderAttendeeId == other.senderAttendeeId &&
            senderExternalUserId == other.senderExternalUserId &&
            timestampMs == other.timestampMs &&
            throttled == other.throttled
    }

    override fun hashCode(): Int {
        var result = topic.hashCode()
        result = 31 * result + data.contentHashCode()
        result = 31 * result + senderAttendeeId.hashCode()
        result = 31 * result + senderExternalUserId.hashCode()
        result = 31 * result + timestampMs.hashCode()
        result = 31 * result + throttled.hashCode()
        return result
    }
}
