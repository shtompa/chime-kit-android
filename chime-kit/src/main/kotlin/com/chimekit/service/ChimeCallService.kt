package com.chimekit.service

import android.Manifest
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.chimekit.internal.ChimeCallEngine
import com.chimekit.internal.ChimeCallStateHolder
import com.chimekit.model.ChimeAudioDevice
import com.chimekit.model.ChimeCallConfig
import com.chimekit.model.ChimeCallError
import com.chimekit.model.ChimeCallErrorCode
import com.chimekit.model.ChimeCallEvent
import com.chimekit.model.ChimeCallPhase
import com.chimekit.model.ChimeEndReason
import com.chimekit.model.ChimeMeetingCredentials
import com.chimekit.video.ChimeVideoFilterProvider
import com.chimekit.view.ChimeVideoView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground [Service] that owns the live Amazon Chime call session so calls continue
 * reliably when the app is backgrounded, rotated, or the screen is locked.
 *
 * Key Android 12–15 guarantees:
 * - Uses `START_NOT_STICKY` so Android never restarts a dead call with a null intent.
 * - Dynamically computes `ServiceInfo.FOREGROUND_SERVICE_TYPE_*` flags on API 34+ based on
 *   actually granted runtime permissions (`microphone`, `camera` when permitted, and optional
 *   `phoneCall` only when opted in via [ChimeCallConfig.usePhoneCallForegroundType]).
 * - Holds zero static references to itself; UI clients observe immutable state via
 *   [com.chimekit.ChimeCallClient].
 */
class ChimeCallService : Service() {

    internal inner class LocalBinder : Binder() {
        fun getService(): ChimeCallService = this@ChimeCallService
    }

    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var engine: ChimeCallEngine? = null
    private var screenShareStartJob: Job? = null
    private var activeConfig: ChimeCallConfig = ChimeCallConfig()
    private var isForegroundStarted = false
    private var activeForegroundTypes = 0

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_CALL -> {
                val credentials = IntentCompat.getParcelableExtra(
                    intent,
                    EXTRA_CREDENTIALS,
                    ChimeMeetingCredentials::class.java
                )
                val config = IntentCompat.getParcelableExtra(
                    intent,
                    EXTRA_CONFIG,
                    ChimeCallConfig::class.java
                ) ?: ChimeCallConfig()

                if (credentials == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startCallInternal(credentials, config)
            }

            ACTION_TOGGLE_MUTE -> {
                val currentMuted = ChimeCallStateHolder.state.value.isMuted
                engine?.setMuted(!currentMuted)
                updateNotification()
            }

            ACTION_TOGGLE_CAMERA -> {
                val currentEnabled = ChimeCallStateHolder.state.value.isCameraEnabled
                engine?.setCameraEnabled(!currentEnabled)
            }

            ACTION_END_CALL -> {
                endCall(ChimeEndReason.LOCAL_HANGUP)
            }

            ACTION_STOP_SCREEN_SHARE -> {
                stopScreenShare()
            }

            else -> {
                if (engine == null) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        ChimeScreenShareService.onStopRequested = { stopScreenShare() }
    }

    override fun onDestroy() {
        ChimeScreenShareService.onStopRequested = null
        screenShareStartJob?.cancel()
        screenShareStartJob = null
        engine?.stop(ChimeEndReason.LOCAL_HANGUP)
        engine = null
        serviceScope.cancel()
        stopForegroundSafely()
        super.onDestroy()
    }

    internal fun setMuted(muted: Boolean) {
        engine?.setMuted(muted)
        updateNotification()
    }

    internal fun setCameraEnabled(enabled: Boolean) {
        if (enabled && !isPermissionGranted(Manifest.permission.CAMERA)) {
            ChimeCallStateHolder.emitEvent(
                ChimeCallEvent.PermissionMissing(listOf(Manifest.permission.CAMERA))
            )
            ChimeCallStateHolder.emitEvent(
                ChimeCallEvent.Error(
                    ChimeCallError(
                        code = ChimeCallErrorCode.PERMISSION_MISSING,
                        message = "CAMERA permission is required to enable video."
                    )
                )
            )
            return
        }
        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            (activeForegroundTypes and ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA) == 0
        ) {
            val upgradedConfig = activeConfig.copy(enableVideo = true)
            val promoted = runCatching { promoteToForeground(upgradedConfig) }
            if (promoted.isFailure) {
                ChimeCallStateHolder.emitEvent(
                    ChimeCallEvent.Error(
                        ChimeCallError(
                            code = ChimeCallErrorCode.CAMERA_ERROR,
                            message = "Unable to enable camera while app is not in foreground.",
                            cause = promoted.exceptionOrNull()
                        )
                    )
                )
                return
            }
            activeConfig = upgradedConfig
        }
        engine?.setCameraEnabled(enabled)
    }

    internal fun switchCamera() {
        engine?.switchCamera()
    }

    internal fun setVoiceFocusEnabled(enabled: Boolean) {
        engine?.setVoiceFocusEnabled(enabled)
    }

    internal fun setBackgroundFilter(provider: ChimeVideoFilterProvider?) {
        engine?.setBackgroundFilter(provider)
    }

    internal fun selectAudioDevice(device: ChimeAudioDevice) {
        engine?.selectAudioDevice(device)
    }

    internal fun bindVideoView(tileId: Int, videoView: ChimeVideoView) {
        engine?.bindVideoView(tileId, videoView)
    }

    internal fun unbindVideoView(tileId: Int) {
        engine?.unbindVideoView(tileId)
    }

    internal fun pauseRemoteVideoTile(tileId: Int) {
        engine?.pauseRemoteVideoTile(tileId)
    }

    internal fun resumeRemoteVideoTile(tileId: Int) {
        engine?.resumeRemoteVideoTile(tileId)
    }

    internal fun subscribeToDataTopic(topic: String) {
        engine?.subscribeToDataTopic(topic)
    }

    internal fun unsubscribeFromDataTopic(topic: String) {
        engine?.unsubscribeFromDataTopic(topic)
    }

    internal fun sendDataMessage(topic: String, data: ByteArray, lifetimeMs: Int) {
        engine?.sendDataMessage(topic, data, lifetimeMs)
    }

    internal fun startScreenShare(
        permissionResultCode: Int,
        permissionResultData: Intent,
        maxBitRateKbps: Int
    ) {
        val currentEngine = engine ?: return
        screenShareStartJob?.cancel()
        ChimeScreenShareService.start(applicationContext, activeConfig.contentIntent)
        screenShareStartJob = serviceScope.launch {
            val ready = ChimeScreenShareService.awaitForeground()
            if (!ready) {
                ChimeScreenShareService.stop(applicationContext)
                ChimeCallStateHolder.emitEvent(
                    ChimeCallEvent.Error(
                        ChimeCallError(
                            code = ChimeCallErrorCode.CAMERA_ERROR,
                            message = "Screen share foreground service did not start in time."
                        )
                    )
                )
                return@launch
            }
            if (engine === currentEngine) {
                currentEngine.startScreenShare(permissionResultCode, permissionResultData, maxBitRateKbps)
            }
        }
    }

    internal fun stopScreenShare() {
        screenShareStartJob?.cancel()
        screenShareStartJob = null
        engine?.stopScreenShare()
        ChimeScreenShareService.stop(applicationContext)
    }

    internal fun endCall(reason: ChimeEndReason = ChimeEndReason.LOCAL_HANGUP) {
        screenShareStartJob?.cancel()
        screenShareStartJob = null
        engine?.stop(reason)
        engine = null
        ChimeScreenShareService.stop(applicationContext)
        stopForegroundSafely()
        stopSelf()
    }

    private fun startCallInternal(credentials: ChimeMeetingCredentials, config: ChimeCallConfig) {
        screenShareStartJob?.cancel()
        screenShareStartJob = null
        ChimeScreenShareService.stop(applicationContext)

        activeConfig = config
        promoteToForeground(config)

        // Stop any previous session safely before starting the new one.
        engine?.stop(ChimeEndReason.LOCAL_HANGUP)

        lateinit var newEngine: ChimeCallEngine
        newEngine = ChimeCallEngine(applicationContext) {
            if (engine === newEngine) {
                engine = null
            }
            stopForegroundSafely()
            stopSelf()
        }
        engine = newEngine
        newEngine.start(credentials, config)
    }

    private fun promoteToForeground(config: ChimeCallConfig) {
        val notification = ChimeCallNotificationFactory.build(
            context = this,
            config = config,
            isMuted = ChimeCallStateHolder.state.value.isMuted
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var serviceType = 0
            if (isPermissionGranted(Manifest.permission.RECORD_AUDIO)) {
                serviceType = serviceType or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            if (config.enableVideo && isPermissionGranted(Manifest.permission.CAMERA)) {
                serviceType = serviceType or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            }
            if (config.usePhoneCallForegroundType) {
                serviceType = serviceType or ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
            }
            if (serviceType != 0) {
                startForeground(ChimeCallNotificationFactory.NOTIFICATION_ID, notification, serviceType)
            } else {
                startForeground(ChimeCallNotificationFactory.NOTIFICATION_ID, notification)
            }
            activeForegroundTypes = serviceType
        } else {
            startForeground(ChimeCallNotificationFactory.NOTIFICATION_ID, notification)
            activeForegroundTypes = 0
        }
        isForegroundStarted = true
    }

    private fun updateNotification() {
        if (!isForegroundStarted) return
        val state = ChimeCallStateHolder.state.value
        if (state.phase is ChimeCallPhase.Ended || state.phase is ChimeCallPhase.Idle) return

        val notification = ChimeCallNotificationFactory.build(
            context = this,
            config = activeConfig,
            isMuted = state.isMuted
        )
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        manager?.notify(ChimeCallNotificationFactory.NOTIFICATION_ID, notification)
    }

    private fun stopForegroundSafely() {
        activeForegroundTypes = 0
        if (!isForegroundStarted) return
        isForegroundStarted = false
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun isPermissionGranted(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }

    internal companion object {
        const val ACTION_START_CALL = "com.chimekit.action.START_CALL"
        const val ACTION_TOGGLE_MUTE = "com.chimekit.action.TOGGLE_MUTE"
        const val ACTION_TOGGLE_CAMERA = "com.chimekit.action.TOGGLE_CAMERA"
        const val ACTION_STOP_SCREEN_SHARE = "com.chimekit.action.STOP_SCREEN_SHARE"
        const val ACTION_END_CALL = "com.chimekit.action.END_CALL"

        const val EXTRA_CREDENTIALS = "com.chimekit.extra.CREDENTIALS"
        const val EXTRA_CONFIG = "com.chimekit.extra.CONFIG"

        fun createStartIntent(
            context: Context,
            credentials: ChimeMeetingCredentials,
            config: ChimeCallConfig
        ): Intent = Intent(context, ChimeCallService::class.java).apply {
            action = ACTION_START_CALL
            putExtra(EXTRA_CREDENTIALS, credentials)
            putExtra(EXTRA_CONFIG, config)
        }
    }
}
