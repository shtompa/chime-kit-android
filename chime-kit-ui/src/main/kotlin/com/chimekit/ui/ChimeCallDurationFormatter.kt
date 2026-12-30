package com.chimekit.ui

import java.util.Locale

/**
 * Pure JVM formatter for elapsed call durations shown in `:chime-kit-ui`.
 */
internal object ChimeCallDurationFormatter {

    fun format(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val hours = safe / 3600L
        val minutes = (safe % 3600L) / 60L
        val seconds = safe % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}
