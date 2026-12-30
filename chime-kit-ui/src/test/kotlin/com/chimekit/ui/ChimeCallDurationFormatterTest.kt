package com.chimekit.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ChimeCallDurationFormatterTest {

    @Test
    fun format_handlesZeroSecondsMinutesHoursAndNegativeValues() {
        assertEquals("00:00", ChimeCallDurationFormatter.format(0L))
        assertEquals("00:00", ChimeCallDurationFormatter.format(-15L))
        assertEquals("00:59", ChimeCallDurationFormatter.format(59L))
        assertEquals("12:05", ChimeCallDurationFormatter.format(12L * 60L + 5L))
        assertEquals("01:02:03", ChimeCallDurationFormatter.format(3600L + 120L + 3L))
    }
}
