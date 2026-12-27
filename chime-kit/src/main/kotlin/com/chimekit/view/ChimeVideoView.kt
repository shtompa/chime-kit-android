package com.chimekit.view

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.widget.FrameLayout
import com.amazonaws.services.chime.sdk.meetings.audiovideo.video.DefaultVideoRenderView
import com.amazonaws.services.chime.sdk.meetings.audiovideo.video.VideoScalingType

/**
 * Scaling mode applied to a [ChimeVideoView].
 */
enum class ChimeVideoScalingType {
    /** Fits the full video frame inside the view (may letterbox). */
    FIT,
    /** Fills the entire view bounds (may crop edges). */
    ASPECT_FILL,
    /** Balances cropping and letterboxing automatically. */
    ASPECT_BALANCED
}

/**
 * Public video surface wrapper so consuming apps never need to reference AWS Chime's
 * `DefaultVideoRenderView` directly in XML layouts or Kotlin code.
 *
 * Bind and unbind via [com.chimekit.ChimeCallClient.bindVideoView] and
 * [com.chimekit.ChimeCallClient.unbindVideoView].
 */
class ChimeVideoView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    internal val renderView: DefaultVideoRenderView = DefaultVideoRenderView(context).apply {
        scalingType = VideoScalingType.AspectBalanced
    }

    init {
        addView(
            renderView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER)
        )
    }

    /**
     * Controls how the video frame is scaled inside this view.
     */
    var scalingType: ChimeVideoScalingType = ChimeVideoScalingType.ASPECT_BALANCED
        set(value) {
            field = value
            renderView.scalingType = when (value) {
                ChimeVideoScalingType.FIT -> VideoScalingType.AspectFit
                ChimeVideoScalingType.ASPECT_FILL -> VideoScalingType.AspectFill
                ChimeVideoScalingType.ASPECT_BALANCED -> VideoScalingType.AspectBalanced
            }
        }

    /**
     * Controls whether the video surface mirrors horizontally (typically `true` for front camera).
     */
    var isMirrored: Boolean = false
        set(value) {
            field = value
            renderView.mirror = value
        }

    /**
     * Releases any native rendering resources held by the underlying video surface.
     */
    fun release() {
        renderView.release()
    }
}
