package com.chimekit.model

import android.app.PendingIntent
import android.os.Parcelable
import androidx.annotation.DrawableRes
import kotlinx.parcelize.Parcelize

/**
 * Behavioral and notification options for a Chime call session.
 *
 * @property enableVideo When `true`, requests `CAMERA` permission and starts the local camera when joined.
 * @property enableVoiceFocus Enables Amazon Voice Focus background noise suppression automatically on join.
 * @property startMuted When `true`, joins the meeting with the local microphone muted.
 * @property startWithSpeakerphone When `true`, prefers speakerphone routing on call start.
 * @property enableProximitySensor When `true`, turns off the screen when the device is held to the ear during audio-only output.
 * @property notificationTitle Title displayed in the ongoing foreground service notification.
 * @property notificationSubtitle Subtitle displayed in the ongoing foreground service notification.
 * @property notificationIconRes Optional small-icon drawable resource for the ongoing call notification.
 * @property usePhoneCallForegroundType When `true`, adds `FOREGROUND_SERVICE_TYPE_PHONE_CALL` on Android 14+.
 * Only enable this if your app declares `MANAGE_OWN_CALLS` or registers a Telecom `ConnectionService`.
 * @property contentIntent Optional [PendingIntent] launched when the user taps the ongoing call notification.
 */
@Parcelize
data class ChimeCallConfig(
    val enableVideo: Boolean = false,
    val enableVoiceFocus: Boolean = true,
    val startMuted: Boolean = false,
    val startWithSpeakerphone: Boolean = enableVideo,
    val enableProximitySensor: Boolean = true,
    val notificationTitle: String = "Ongoing call",
    val notificationSubtitle: String = "Tap to return to the call",
    @DrawableRes val notificationIconRes: Int? = null,
    val usePhoneCallForegroundType: Boolean = false,
    val contentIntent: PendingIntent? = null
) : Parcelable
