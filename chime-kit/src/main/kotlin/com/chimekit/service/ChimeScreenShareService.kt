package com.chimekit.service

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Dedicated foreground [Service] for `MediaProjection` screen sharing on Android 10–16.
 *
 * Keeping `mediaProjection` in its own service (and declaring its permission in the optional
 * `:chime-kit-screenshare` module) prevents audio/video-only host apps from inheriting
 * `FOREGROUND_SERVICE_MEDIA_PROJECTION` in Google Play Console reviews.
 *
 * Callers should wait for [awaitForeground] after [start] before invoking
 * `DefaultScreenCaptureSource.start()` to satisfy Android 14+ foreground service enforcement.
 */
class ChimeScreenShareService : Service() {

    private var isForegroundStarted = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val contentIntent = IntentCompat.getParcelableExtra(
                    intent,
                    EXTRA_CONTENT_INTENT,
                    PendingIntent::class.java
                )
                val notification = ChimeCallNotificationFactory.buildScreenShareNotification(
                    context = this,
                    contentIntent = contentIntent
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                isForegroundStarted = true
                _isForegroundActive.value = true
            }

            ACTION_STOP -> {
                // Ask ChimeCallService to stop content share so engine state stays in sync.
                val callback = onStopRequested
                if (callback != null) {
                    callback()
                } else {
                    runCatching {
                        startService(
                            Intent(this, ChimeCallService::class.java).apply {
                                action = ChimeCallService.ACTION_STOP_SCREEN_SHARE
                            }
                        )
                    }
                }
                stopForegroundSafely()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopForegroundSafely()
        super.onDestroy()
    }

    private fun stopForegroundSafely() {
        _isForegroundActive.value = false
        if (!isForegroundStarted) return
        isForegroundStarted = false
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    companion object {
        private const val NOTIFICATION_ID = 4202
        const val ACTION_START = "com.chimekit.action.START_SCREEN_SHARE_FGS"
        const val ACTION_STOP = "com.chimekit.action.STOP_SCREEN_SHARE_FGS"
        const val EXTRA_CONTENT_INTENT = "com.chimekit.extra.CONTENT_INTENT"

        private val _isForegroundActive = MutableStateFlow(false)
        val isForegroundActive: StateFlow<Boolean> = _isForegroundActive.asStateFlow()

        @Volatile
        internal var onStopRequested: (() -> Unit)? = null

        suspend fun awaitForeground(timeoutMs: Long = 3_000L): Boolean {
            return awaitFlag(isForegroundActive, timeoutMs)
        }

        internal suspend fun awaitFlag(flag: StateFlow<Boolean>, timeoutMs: Long): Boolean {
            if (flag.value) return true
            return withTimeoutOrNull(timeoutMs) {
                flag.first { it }
            } == true
        }

        fun start(context: Context, contentIntent: PendingIntent? = null) {
            val intent = Intent(context, ChimeScreenShareService::class.java).apply {
                action = ACTION_START
                contentIntent?.let { putExtra(EXTRA_CONTENT_INTENT, it) }
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            if (!_isForegroundActive.value) return
            val intent = Intent(context, ChimeScreenShareService::class.java)
            runCatching { context.stopService(intent) }
        }
    }
}
