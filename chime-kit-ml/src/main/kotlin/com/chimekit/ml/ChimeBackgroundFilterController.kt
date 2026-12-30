package com.chimekit.ml

import android.content.Context
import com.amazonaws.services.chime.sdk.meetings.audiovideo.video.VideoSource
import com.amazonaws.services.chime.sdk.meetings.audiovideo.video.backgroundfilter.backgroundblur.BackgroundBlurConfiguration
import com.amazonaws.services.chime.sdk.meetings.audiovideo.video.backgroundfilter.backgroundblur.BackgroundBlurVideoFrameProcessor
import com.amazonaws.services.chime.sdk.meetings.audiovideo.video.backgroundfilter.backgroundreplacement.BackgroundReplacementConfiguration
import com.amazonaws.services.chime.sdk.meetings.audiovideo.video.backgroundfilter.backgroundreplacement.BackgroundReplacementVideoFrameProcessor
import com.amazonaws.services.chime.sdk.meetings.audiovideo.video.capture.VideoCaptureSource
import com.amazonaws.services.chime.sdk.meetings.audiovideo.video.gl.DefaultEglCoreFactory
import com.amazonaws.services.chime.sdk.meetings.utils.logger.ConsoleLogger
import com.amazonaws.services.chime.sdk.meetings.utils.logger.LogLevel

/**
 * Lifecycle-safe wrapper around Amazon Chime SDK's ML background blur and replacement processors.
 *
 * Host apps should prefer [ChimeBackgroundFilters] with `ChimeCallClient.setBackgroundFilter(...)`
 * so no AWS SDK `VideoCaptureSource` types are required.
 */
class ChimeBackgroundFilterController(context: Context) {

    private val appContext = context.applicationContext
    private val logger = ConsoleLogger(LogLevel.WARN)
    private val eglCoreFactory = DefaultEglCoreFactory()

    private var blurProcessor: BackgroundBlurVideoFrameProcessor? = null
    private var replacementProcessor: BackgroundReplacementVideoFrameProcessor? = null
    private var activeFilter: ChimeBackgroundFilter = ChimeBackgroundFilter.None

    /** Currently configured background filter. */
    val currentFilter: ChimeBackgroundFilter
        get() = activeFilter

    /**
     * Attaches the requested [filter] to [source], detaches any previous filter cleanly,
     * and returns the processed [VideoSource] to pass to `startLocalVideo(...)` (or `null`
     * when [filter] is [ChimeBackgroundFilter.None]).
     */
    fun apply(filter: ChimeBackgroundFilter, source: VideoCaptureSource): VideoSource? {
        detachCurrentProcessor(source)
        activeFilter = filter

        return when (filter) {
            is ChimeBackgroundFilter.None -> null

            is ChimeBackgroundFilter.Blur -> {
                val radius = ChimeBackgroundFilter.clampBlurRadius(filter.radius)
                val processor = BackgroundBlurVideoFrameProcessor(
                    logger = logger,
                    eglCoreFactory = eglCoreFactory,
                    context = appContext,
                    configurations = BackgroundBlurConfiguration(blurStrength = radius)
                )
                blurProcessor = processor
                source.addVideoSink(processor)
                processor
            }

            is ChimeBackgroundFilter.Replacement -> {
                val processor = BackgroundReplacementVideoFrameProcessor(
                    logger = logger,
                    eglCoreFactory = eglCoreFactory,
                    context = appContext,
                    configurations = BackgroundReplacementConfiguration(filter.image)
                )
                replacementProcessor = processor
                source.addVideoSink(processor)
                processor
            }
        }
    }

    /** Releases all native ML/GL processor resources. Safe to call multiple times. */
    fun release(source: VideoCaptureSource? = null) {
        if (source != null) {
            detachCurrentProcessor(source)
        }
        runCatching { blurProcessor?.release() }
        blurProcessor = null
        runCatching { replacementProcessor?.release() }
        replacementProcessor = null
        activeFilter = ChimeBackgroundFilter.None
    }

    private fun detachCurrentProcessor(source: VideoCaptureSource) {
        blurProcessor?.let {
            runCatching { source.removeVideoSink(it) }
            runCatching { it.release() }
        }
        blurProcessor = null
        replacementProcessor?.let {
            runCatching { source.removeVideoSink(it) }
            runCatching { it.release() }
        }
        replacementProcessor = null
    }
}
