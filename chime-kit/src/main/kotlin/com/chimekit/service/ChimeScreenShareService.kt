package com.chimekit.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.chimekit.model.ChimeCallConfig

/**
 * Dedicated foreground [Service] for `MediaProjection` screen sharing on Android 10–16.
 *
 * Keeping `mediaProjection` in its own service (and declaring its permission in the optional
 * `:chime-kit-screenshare` module) prevents audio/video-only host apps from inheriting
 * `FOREGROUND_SERVICE_MEDIA_PROJECTION` in Google Play Console reviews.
 *
 * Start this service **before** invoking `DefaultScreenCaptureSource.start()` to satisfy
 * Android 14+ foreground service enforcement.
 */
class ChimeScreenShareService : Service() {

    private var isForegroundStarted = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val notification = ChimeCallNotificationFactory.build(
                    context = this,
                    config = ChimeCallConfig(
                        notificationTitle = "Sharing screen",
                        notificationSubtitle = "Tap to return to the call"
                    ),
                    isMuted = false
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
            }

            ACTION_STOP -> {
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
        if (!isForegroundStarted) return
        isForegroundStarted = false
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    companion object {
        private const val NOTIFICATION_ID = 4202
        const val ACTION_START = "com.chimekit.action.START_SCREEN_SHARE_FGS"
        const val ACTION_STOP = "com.chimekit.action.STOP_SCREEN_SHARE_FGS"

        fun start(context: Context) {
            val intent = Intent(context, ChimeScreenShareService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, ChimeScreenShareService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
