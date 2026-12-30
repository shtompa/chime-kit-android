package com.chimekit.video

import androidx.annotation.RestrictTo

/**
 * AWS-SDK-free contract allowing optional extension modules (such as `:chime-kit-ml`)
 * to attach custom video frame processors without exposing AWS SDK classes to host apps.
 *
 * Host apps should obtain instances from `:chime-kit-ml`'s `ChimeBackgroundFilters` and pass
 * them to [com.chimekit.ChimeCallClient.setBackgroundFilter].
 */
interface ChimeVideoFilterProvider {

    /** Human-readable identifier describing the filter (e.g., `"blur:7.5"`, `"replacement"`). */
    val filterName: String

    /**
     * Attaches a frame processor to the underlying capture source and returns the processed
     * video source to pass to `startLocalVideo`, or `null` to stream the raw capture source.
     */
    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    fun attach(rawCaptureSource: Any): Any?

    /**
     * Detaches the active frame processor from [rawCaptureSource] and releases native/GL
     * resources created by [attach]. Must be safe to call multiple times and keep this
     * provider reusable on future calls.
     */
    @RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    fun detach(rawCaptureSource: Any)
}

/**
 * Process-scoped holder keeping the requested [ChimeVideoFilterProvider] so filters set
 * **before** `startCall()` persist cleanly until the service binds and starts video.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
object ChimeVideoFilterHolder {
    @Volatile
    var activeProvider: ChimeVideoFilterProvider? = null
}
