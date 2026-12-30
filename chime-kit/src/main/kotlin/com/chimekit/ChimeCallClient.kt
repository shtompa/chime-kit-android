package com.chimekit

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.chimekit.callback.ChimeCallListener
import com.chimekit.internal.ChimeCallListenerBridge
import com.chimekit.internal.ChimeCallStateHolder
import com.chimekit.internal.ChimeCredentialsValidator
import com.chimekit.internal.PendingServiceActionQueue
import com.chimekit.logging.ChimeLogLevel
import com.chimekit.logging.ChimeLogger
import com.chimekit.logging.ChimeLoggerHolder
import com.chimekit.model.ChimeAudioDevice
import com.chimekit.model.ChimeCallConfig
import com.chimekit.model.ChimeCallError
import com.chimekit.model.ChimeCallErrorCode
import com.chimekit.model.ChimeCallEvent
import com.chimekit.model.ChimeCallMetrics
import com.chimekit.model.ChimeCallPhase
import com.chimekit.model.ChimeCallState
import com.chimekit.model.ChimeEndReason
import com.chimekit.model.ChimeMeetingCredentials
import com.chimekit.model.ChimeTranscriptEvent
import com.chimekit.permission.ChimePermissionHelper
import com.chimekit.service.ChimeCallService
import com.chimekit.video.ChimeVideoFilterHolder
import com.chimekit.video.ChimeVideoFilterProvider
import com.chimekit.view.ChimeVideoView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

/**
 * Single public entry point for managing Amazon Chime audio/video calls with `chime-kit`.
 *
 * `ChimeCallClient` stores only `applicationContext` and communicates with [ChimeCallService]
 * so your Activities and Fragments stay completely leak-free across rotations and backgrounding.
 *
 * ### Quick start (custom UI)
 * ```kotlin
 * val client = ChimeCallClient.getInstance(context)
 * client.addListener(object : ChimeCallListener {
 *     override fun onStateChanged(state: ChimeCallState) { render(state) }
 *     override fun onEvent(event: ChimeCallEvent) { handleEvent(event) }
 * })
 *
 * // After requesting permissions via ChimePermissionHelper:
 * client.startCall(credentials, ChimeCallConfig(enableVideo = true))
 * ```
 *
 * For a ready-made call screen, use `ChimeCallActivity.launch(...)` from `:chime-kit-ui`.
 */
class ChimeCallClient private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val clientScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val listenerBridge = ChimeCallListenerBridge(
        stateFlow = ChimeCallStateHolder.state,
        eventFlow = ChimeCallStateHolder.events
    )

    private var serviceRef: WeakReference<ChimeCallService>? = null
    private var isBound = false
    private val pendingActions = PendingServiceActionQueue<(ChimeCallService) -> Unit>()

    init {
        clientScope.launch {
            ChimeCallStateHolder.events.collect { event ->
                if (event is ChimeCallEvent.CallEnded) {
                    pendingActions.clear()
                    unbindServiceIfNeeded()
                }
            }
        }
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val localBinder = service as? ChimeCallService.LocalBinder ?: return
            val boundService = localBinder.getService()
            serviceRef = WeakReference(boundService)
            pendingActions.drain().forEach { action -> action(boundService) }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            serviceRef = null
            isBound = false
            if (!isCallActive) {
                pendingActions.clear()
            }
        }
    }

    /** Immutable call state snapshot stream for Coroutines/Flow consumers. */
    val callState: StateFlow<ChimeCallState> = ChimeCallStateHolder.state

    /** One-shot call event stream (started, ended, connection drops, errors, missing permissions). */
    val events: SharedFlow<ChimeCallEvent> = ChimeCallStateHolder.events

    /** Periodic call diagnostics stream (bitrate, packet loss, RTT) emitted during active calls. */
    val metrics: SharedFlow<ChimeCallMetrics> = ChimeCallStateHolder.metrics

    /** Live captions/transcription event stream emitted when meeting transcription is active. */
    val transcripts: SharedFlow<ChimeTranscriptEvent> = ChimeCallStateHolder.transcripts

    /** Returns `true` when a call is currently connecting, connected, or reconnecting. */
    val isCallActive: Boolean
        get() = when (callState.value.phase) {
            is ChimeCallPhase.Connecting,
            is ChimeCallPhase.Connected,
            is ChimeCallPhase.Reconnecting -> true
            is ChimeCallPhase.Idle,
            is ChimeCallPhase.Ended -> false
        }

    /** Registers a main-thread [ChimeCallListener] and immediately delivers the current state. */
    fun addListener(listener: ChimeCallListener) {
        listenerBridge.addListener(listener)
        if (isCallActive && serviceRef?.get() == null) {
            bindServiceIfNeeded()
        }
    }

    /** Unregisters a previously added [ChimeCallListener]. */
    fun removeListener(listener: ChimeCallListener) {
        listenerBridge.removeListener(listener)
    }

    /** Configures optional log forwarding and minimum log level for Chime SDK diagnostics. */
    fun setLogger(logger: ChimeLogger?, minLevel: ChimeLogLevel = ChimeLogLevel.WARN) {
        ChimeLoggerHolder.logger = logger
        ChimeLoggerHolder.minLevel = minLevel
    }

    /**
     * Validates required permissions, starts [ChimeCallService] as a foreground service,
     * and joins the Chime meeting.
     *
     * If required permissions are missing, this does **not** start the service (preventing
     * Android 14 `SecurityException` crashes) and instead emits [ChimeCallEvent.PermissionMissing]
     * and returns `false`.
     *
     * @return `true` if the call service was started, `false` if required permissions were missing.
     */
    fun startCall(
        credentials: ChimeMeetingCredentials,
        config: ChimeCallConfig = ChimeCallConfig()
    ): Boolean {
        val invalidFields = ChimeCredentialsValidator.validate(credentials)
        if (invalidFields.isNotEmpty()) {
            ChimeCallStateHolder.emitEvent(
                ChimeCallEvent.Error(
                    ChimeCallError(
                        code = ChimeCallErrorCode.INVALID_CREDENTIALS,
                        message = "Invalid meeting credentials (blank): ${invalidFields.joinToString()}"
                    )
                )
            )
            return false
        }

        val missing = ChimePermissionHelper.missingRequiredPermissions(
            context = appContext,
            includeVideo = config.enableVideo
        )
        if (missing.isNotEmpty()) {
            ChimeCallStateHolder.emitEvent(ChimeCallEvent.PermissionMissing(missing))
            ChimeCallStateHolder.emitEvent(
                ChimeCallEvent.Error(
                    ChimeCallError(
                        code = ChimeCallErrorCode.PERMISSION_MISSING,
                        message = "Missing required call permissions: ${missing.joinToString()}"
                    )
                )
            )
            return false
        }

        val startIntent = ChimeCallService.createStartIntent(appContext, credentials, config)
        ContextCompat.startForegroundService(appContext, startIntent)
        bindServiceIfNeeded()
        return true
    }

    /** Toggles the local microphone mute state. Safe no-op when no call is active. */
    fun toggleMute() {
        setMuted(!callState.value.isMuted)
    }

    /** Explicitly mutes or unmutes the local microphone. */
    fun setMuted(muted: Boolean) {
        withService { it.setMuted(muted) }
    }

    /** Toggles the local camera stream on or off. Safe no-op when no call is active. */
    fun toggleCamera() {
        setCameraEnabled(!callState.value.isCameraEnabled)
    }

    /** Explicitly enables or disables the local camera stream. */
    fun setCameraEnabled(enabled: Boolean) {
        withService { it.setCameraEnabled(enabled) }
    }

    /** Switches between front and rear cameras when local video is active. */
    fun switchCamera() {
        withService { it.switchCamera() }
    }

    /** Enables or disables Amazon Voice Focus noise suppression. */
    fun setVoiceFocusEnabled(enabled: Boolean) {
        withService { it.setVoiceFocusEnabled(enabled) }
    }

    /**
     * Applies, switches, or clears (`null`) a local video background filter provider
     * (for example, from `:chime-kit-ml`'s `ChimeBackgroundFilters`).
     *
     * Can be called before or during an active call.
     */
    fun setBackgroundFilter(provider: ChimeVideoFilterProvider?) {
        ChimeVideoFilterHolder.activeProvider = provider
        withService { it.setBackgroundFilter(provider) }
    }

    /** Routes call audio to the selected [ChimeAudioDevice]. */
    fun selectAudioDevice(device: ChimeAudioDevice) {
        withService { it.selectAudioDevice(device) }
    }

    /** Binds a real Chime [tileId] to the provided [ChimeVideoView]. */
    fun bindVideoView(tileId: Int, videoView: ChimeVideoView) {
        withService { it.bindVideoView(tileId, videoView) }
    }

    /** Unbinds a previously bound Chime [tileId]. */
    fun unbindVideoView(tileId: Int) {
        withService { it.unbindVideoView(tileId) }
    }

    /** Pauses receiving video frames for a remote [tileId] to save bandwidth. */
    fun pauseRemoteVideoTile(tileId: Int) {
        withService { it.pauseRemoteVideoTile(tileId) }
    }

    /** Resumes receiving video frames for a previously paused remote [tileId]. */
    fun resumeRemoteVideoTile(tileId: Int) {
        withService { it.resumeRemoteVideoTile(tileId) }
    }

    /** Subscribes to real-time data messages on [topic]. Messages arrive as [ChimeCallEvent.DataMessageReceived]. */
    fun subscribeToDataTopic(topic: String) {
        withService { it.subscribeToDataTopic(topic) }
    }

    /** Unsubscribes from real-time data messages on [topic]. */
    fun unsubscribeFromDataTopic(topic: String) {
        withService { it.unsubscribeFromDataTopic(topic) }
    }

    /** Publishes raw [data] bytes to [topic] with optional [lifetimeMs] server retention. */
    fun sendDataMessage(topic: String, data: ByteArray, lifetimeMs: Int = 0) {
        withService { it.sendDataMessage(topic, data, lifetimeMs) }
    }

    /** Convenience overload that encodes [text] as UTF-8 and sends it on [topic]. */
    fun sendDataMessage(topic: String, text: String, lifetimeMs: Int = 0) {
        sendDataMessage(topic, text.toByteArray(Charsets.UTF_8), lifetimeMs)
    }

    /**
     * Starts screen sharing using a single-use `MediaProjection` result from
     * `MediaProjectionManager.createScreenCaptureIntent()`.
     *
     * Requires the optional `:chime-kit-screenshare` module (or an equivalent manifest entry for
     * `FOREGROUND_SERVICE_MEDIA_PROJECTION` and [ChimeScreenShareService]).
     */
    fun startScreenShare(
        permissionResultCode: Int,
        permissionResultData: Intent,
        maxBitRateKbps: Int = 1500
    ) {
        if (!isCallActive) return
        withService { it.startScreenShare(permissionResultCode, permissionResultData, maxBitRateKbps) }
    }

    /** Stops active screen sharing and releases the `mediaProjection` foreground service. */
    fun stopScreenShare() {
        withService { it.stopScreenShare() }
    }

    /** Ends the active call cleanly and stops the foreground service. */
    fun endCall(reason: ChimeEndReason = ChimeEndReason.LOCAL_HANGUP) {
        pendingActions.clear()
        val service = serviceRef?.get()
        if (service != null) {
            service.endCall(reason)
        } else {
            val stopIntent = Intent(appContext, ChimeCallService::class.java).apply {
                action = ChimeCallService.ACTION_END_CALL
            }
            val sent = runCatching { appContext.startService(stopIntent) }.isSuccess
            if (!sent && isCallActive) {
                pendingActions.enqueue {
                    it.endCall(reason)
                    unbindServiceIfNeeded()
                }
                bindServiceIfNeeded()
                return
            }
        }
        unbindServiceIfNeeded()
    }

    private fun withService(action: (ChimeCallService) -> Unit) {
        val service = serviceRef?.get()
        if (service != null) {
            action(service)
        } else if (isCallActive) {
            pendingActions.enqueue(action)
            bindServiceIfNeeded()
        }
    }

    private fun bindServiceIfNeeded() {
        if (isBound) return
        val intent = Intent(appContext, ChimeCallService::class.java)
        isBound = appContext.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
    }

    private fun unbindServiceIfNeeded() {
        if (!isBound) return
        runCatching { appContext.unbindService(serviceConnection) }
        serviceRef = null
        isBound = false
    }

    companion object {
        @Volatile
        private var instance: ChimeCallClient? = null

        /** Returns the process-wide [ChimeCallClient] singleton using `applicationContext`. */
        fun getInstance(context: Context): ChimeCallClient {
            return instance ?: synchronized(this) {
                instance ?: ChimeCallClient(context.applicationContext).also { instance = it }
            }
        }
    }
}
