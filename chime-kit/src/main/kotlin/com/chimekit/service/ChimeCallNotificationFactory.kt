package com.chimekit.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.chimekit.R
import com.chimekit.model.ChimeCallConfig

/**
 * Builds the ongoing foreground-service notification for [ChimeCallService].
 *
 * Includes quick Mute/Unmute and End Call actions with `FLAG_IMMUTABLE` pending intents
 * so users can control background calls directly from the notification shade.
 */
internal object ChimeCallNotificationFactory {

    const val CHANNEL_ID = "chime_kit_call_channel"
    const val NOTIFICATION_ID = 41001

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.chime_kit_notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.chime_kit_notification_channel_description)
            setShowBadge(false)
            setSound(null, null)
        }
        manager.createNotificationChannel(channel)
    }

    fun build(
        context: Context,
        config: ChimeCallConfig,
        isMuted: Boolean,
        subtitleOverride: String? = null
    ): Notification {
        ensureChannel(context)

        val muteIntent = Intent(context, ChimeCallService::class.java).apply {
            action = ChimeCallService.ACTION_TOGGLE_MUTE
        }
        val mutePendingIntent = PendingIntent.getService(
            context,
            101,
            muteIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val endIntent = Intent(context, ChimeCallService::class.java).apply {
            action = ChimeCallService.ACTION_END_CALL
        }
        val endPendingIntent = PendingIntent.getService(
            context,
            102,
            endIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val muteLabel = if (isMuted) {
            context.getString(R.string.chime_kit_action_unmute)
        } else {
            context.getString(R.string.chime_kit_action_mute)
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(config.notificationIconRes ?: R.drawable.ic_chime_call)
            .setContentTitle(config.notificationTitle)
            .setContentText(subtitleOverride ?: config.notificationSubtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(R.drawable.ic_chime_mic_off, muteLabel, mutePendingIntent)
            .addAction(
                R.drawable.ic_chime_call_end,
                context.getString(R.string.chime_kit_action_end_call),
                endPendingIntent
            )

        config.contentIntent?.let { builder.setContentIntent(it) }
        return builder.build()
    }

    fun buildScreenShareNotification(
        context: Context,
        contentIntent: PendingIntent? = null
    ): Notification {
        ensureChannel(context)

        val stopIntent = Intent(context, ChimeScreenShareService::class.java).apply {
            action = ChimeScreenShareService.ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            context,
            103,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_chime_call)
            .setContentTitle(context.getString(R.string.chime_kit_screen_share_title))
            .setContentText(context.getString(R.string.chime_kit_screen_share_subtitle))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(
                R.drawable.ic_chime_call_end,
                context.getString(R.string.chime_kit_action_stop_share),
                stopPendingIntent
            )

        contentIntent?.let { builder.setContentIntent(it) }
        return builder.build()
    }
}
