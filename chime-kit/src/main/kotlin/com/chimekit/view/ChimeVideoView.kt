package com.chimekit.view

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.widget.FrameLayout
import com.amazonaws.services.chime.sdk.meetings.audiovideo.video.DefaultVideoRenderView
import com.amazonaws.services.chime.sdk.meetings.audiovideo.video.VideoScalingType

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
