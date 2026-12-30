package com.chimekit.ml

import android.content.Context
import android.graphics.Bitmap
import androidx.annotation.RestrictTo
import com.amazonaws.services.chime.sdk.meetings.audiovideo.video.capture.VideoCaptureSource
import com.chimekit.video.ChimeVideoFilterProvider

/**
 * Zero-AWS-SDK factory for creating virtual background filters compatible with
 * [com.chimekit.ChimeCallClient.setBackgroundFilter].
 *
 * ```kotlin
 * val filters = ChimeBackgroundFilters(context)
 * client.setBackgroundFilter(filters.blur(radius = 10f))
 * client.setBackgroundFilter(filters.replacement(bitmap))
 * client.setBackgroundFilter(filters.none())
 * ```
 */
class ChimeBackgroundFilters(context: Context) {

    private val appContext = context.applicationContext

    /** Returns a background blur filter provider with radius clamped to `[1.0f, 25.0f]`. */
    fun blur(radius: Float = ChimeBackgroundFilter.DEFAULT_BLUR_RADIUS): ChimeVideoFilterProvider {
        val clamped = ChimeBackgroundFilter.clampBlurRadius(radius)
        return ControllerBackedFilterProvider(
            filterName = "blur:$clamped",
            filter = ChimeBackgroundFilter.Blur(clamped),
            controllerFactory = { ChimeBackgroundFilterController(appContext) }
        )
    }

    /** Returns a virtual background replacement filter provider using [image]. */
    fun replacement(image: Bitmap): ChimeVideoFilterProvider {
        return ControllerBackedFilterProvider(
            filterName = "replacement",
            filter = ChimeBackgroundFilter.Replacement(image),
            controllerFactory = { ChimeBackgroundFilterController(appContext) }
        )
    }

    /** Convenience helper returning `null` to clear any active background filter. */
    fun none(): ChimeVideoFilterProvider? = null
}

internal class ControllerBackedFilterProvider(
    override val filterName: String,
    private val filter: ChimeBackgroundFilter,
    private val controllerFactory: () -> ChimeBackgroundFilterController
) : ChimeVideoFilterProvider {

    private var controller: ChimeBackgroundFilterController? = null

    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    override fun attach(rawCaptureSource: Any): Any? {
        val captureSource = rawCaptureSource as? VideoCaptureSource ?: return null
        val activeController = controller ?: controllerFactory().also { controller = it }
        return activeController.apply(filter, captureSource)
    }

    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    override fun detach(rawCaptureSource: Any) {
        val activeController = controller ?: return
        controller = null
        activeController.release(rawCaptureSource as? VideoCaptureSource)
    }
}
