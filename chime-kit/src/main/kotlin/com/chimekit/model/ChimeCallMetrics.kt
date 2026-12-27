package com.chimekit.model

/**
 * Snapshot of Amazon Chime call diagnostics reported by `MetricsObserver`.
 *
 * Keys are normalized metric names (e.g., `audioReceiveBitrate`, `videoSendBitrate`),
 * keeping AWS SDK `ObservableMetric` types encapsulated inside `:chime-kit`.
 *
 * @property timestampMs Local wall-clock timestamp when the metrics batch was received.
 * @property values Map of metric name to numeric reading.
 */
data class ChimeCallMetrics(
    val timestampMs: Long,
    val values: Map<String, Double>
)
