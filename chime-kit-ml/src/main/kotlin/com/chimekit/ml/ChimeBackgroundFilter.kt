package com.chimekit.ml

import android.graphics.Bitmap

/**
 * Virtual background filter modes supported by `:chime-kit-ml`.
 */
sealed class ChimeBackgroundFilter {
    /** Disables background filtering and forwards raw camera frames. */
    data object None : ChimeBackgroundFilter()

    /**
     * Applies Gaussian background blur behind the detected foreground person.
     *
     * @property radius Blur strength clamped to `[1.0f, 25.0f]`.
     */
    data class Blur(val radius: Float = DEFAULT_BLUR_RADIUS) : ChimeBackgroundFilter()

    /**
     * Replaces the segmented background with [image].
     */
    data class Replacement(val image: Bitmap) : ChimeBackgroundFilter()

    companion object {
        const val MIN_BLUR_RADIUS = 1.0f
        const val MAX_BLUR_RADIUS = 25.0f
        const val DEFAULT_BLUR_RADIUS = 7.5f

        /** Pure helper clamping any requested blur radius to Chime's safe range. */
        fun clampBlurRadius(radius: Float): Float = radius.coerceIn(MIN_BLUR_RADIUS, MAX_BLUR_RADIUS)
    }
}
