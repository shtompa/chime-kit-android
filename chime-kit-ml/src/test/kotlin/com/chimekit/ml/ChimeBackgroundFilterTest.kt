package com.chimekit.ml

import org.junit.Assert.assertEquals
import org.junit.Test

class ChimeBackgroundFilterTest {

    @Test
    fun clampBlurRadius_boundsExtremeValues() {
        assertEquals(
            ChimeBackgroundFilter.MIN_BLUR_RADIUS,
            ChimeBackgroundFilter.clampBlurRadius(-5f),
            0.001f
        )
        assertEquals(
            ChimeBackgroundFilter.MAX_BLUR_RADIUS,
            ChimeBackgroundFilter.clampBlurRadius(99f),
            0.001f
        )
        assertEquals(
            12.5f,
            ChimeBackgroundFilter.clampBlurRadius(12.5f),
            0.001f
        )
    }

    @Test
    fun blurDefault_usesSafeDefaultRadius() {
        val blur = ChimeBackgroundFilter.Blur()
        assertEquals(ChimeBackgroundFilter.DEFAULT_BLUR_RADIUS, blur.radius, 0.001f)
    }
}
