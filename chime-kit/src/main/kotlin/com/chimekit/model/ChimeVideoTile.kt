package com.chimekit.model

/**
 * Represents an active video tile reported by Amazon Chime's `VideoTileObserver`.
 *
 * Unlike legacy implementations that fabricated placeholder `-1` tiles on attendee join,
 * entries in [ChimeCallState.videoTiles] always correspond to real SDK video tiles.
 *
 * @property tileId Real Chime video tile identifier used for `bindVideoView` / `unbindVideoView`.
 * @property attendeeId Attendee identifier that owns this video tile.
 * @property externalUserId Optional display label resolved from the roster.
 * @property isLocal Whether this tile renders the local camera stream.
 * @property isContent Whether this tile represents a content/screen-share stream.
 * @property isPaused Whether the video stream is currently paused.
 * @property width Intrinsic video stream width in pixels (`0` if not yet known).
 * @property height Intrinsic video stream height in pixels (`0` if not yet known).
 */
data class ChimeVideoTile(
    val tileId: Int,
    val attendeeId: String,
    val externalUserId: String = "",
    val isLocal: Boolean = false,
    val isContent: Boolean = false,
    val isPaused: Boolean = false,
    val width: Int = 0,
    val height: Int = 0
)
