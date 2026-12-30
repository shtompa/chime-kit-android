package com.chimekit.internal

import android.content.Context
import android.content.Intent
import com.amazonaws.services.chime.sdk.meetings.audiovideo.AttendeeInfo
import com.amazonaws.services.chime.sdk.meetings.audiovideo.AudioVideoFacade
import com.amazonaws.services.chime.sdk.meetings.audiovideo.AudioVideoObserver
import com.amazonaws.services.chime.sdk.meetings.audiovideo.SignalUpdate
import com.amazonaws.services.chime.sdk.meetings.audiovideo.Transcript
import com.amazonaws.services.chime.sdk.meetings.audiovideo.TranscriptEvent
import com.amazonaws.services.chime.sdk.meetings.audiovideo.TranscriptionStatus
import com.amazonaws.services.chime.sdk.meetings.audiovideo.VolumeUpdate
import com.amazonaws.services.chime.sdk.meetings.audiovideo.audio.activespeakerdetector.ActiveSpeakerObserver
import com.amazonaws.services.chime.sdk.meetings.audiovideo.audio.activespeakerpolicy.DefaultActiveSpeakerPolicy
import com.amazonaws.services.chime.sdk.meetings.audiovideo.metric.MetricsObserver
import com.amazonaws.services.chime.sdk.meetings.audiovideo.metric.ObservableMetric
import com.amazonaws.services.chime.sdk.meetings.audiovideo.contentshare.ContentShareObserver
import com.amazonaws.services.chime.sdk.meetings.audiovideo.contentshare.ContentShareSource
import com.amazonaws.services.chime.sdk.meetings.audiovideo.contentshare.ContentShareStatus
import com.amazonaws.services.chime.sdk.meetings.audiovideo.video.LocalVideoConfiguration
import com.amazonaws.services.chime.sdk.meetings.audiovideo.video.VideoSource
import com.amazonaws.services.chime.sdk.meetings.audiovideo.video.VideoTileObserver
import com.amazonaws.services.chime.sdk.meetings.audiovideo.video.VideoTileState
import com.amazonaws.services.chime.sdk.meetings.audiovideo.video.capture.DefaultCameraCaptureSource
import com.amazonaws.services.chime.sdk.meetings.audiovideo.video.capture.DefaultScreenCaptureSource
import com.amazonaws.services.chime.sdk.meetings.audiovideo.video.capture.DefaultSurfaceTextureCaptureSourceFactory
import com.amazonaws.services.chime.sdk.meetings.audiovideo.video.gl.DefaultEglCoreFactory
import com.amazonaws.services.chime.sdk.meetings.realtime.RealtimeObserver
import com.amazonaws.services.chime.sdk.meetings.realtime.TranscriptEventObserver
import com.amazonaws.services.chime.sdk.meetings.realtime.datamessage.DataMessage
import com.amazonaws.services.chime.sdk.meetings.realtime.datamessage.DataMessageObserver
import com.amazonaws.services.chime.sdk.meetings.session.Attendee
import com.amazonaws.services.chime.sdk.meetings.session.CreateAttendeeResponse
import com.amazonaws.services.chime.sdk.meetings.session.CreateMeetingResponse
import com.amazonaws.services.chime.sdk.meetings.session.DefaultMeetingSession
import com.amazonaws.services.chime.sdk.meetings.session.MediaPlacement
import com.amazonaws.services.chime.sdk.meetings.session.Meeting
import com.amazonaws.services.chime.sdk.meetings.session.MeetingSessionConfiguration
import com.amazonaws.services.chime.sdk.meetings.session.MeetingSessionStatus
import com.amazonaws.services.chime.sdk.meetings.session.MeetingSessionStatusCode
import com.amazonaws.services.chime.sdk.meetings.utils.logger.ConsoleLogger
import com.amazonaws.services.chime.sdk.meetings.utils.logger.LogLevel
import com.amazonaws.services.chime.sdk.meetings.utils.logger.Logger
import com.chimekit.logging.ChimeLogLevel
import com.chimekit.logging.ChimeLoggerHolder
import com.chimekit.model.ChimeAudioDevice
import com.chimekit.model.ChimeAudioDeviceType
import com.chimekit.model.ChimeCallConfig
import com.chimekit.model.ChimeCallError
import com.chimekit.model.ChimeCallErrorCode
import com.chimekit.model.ChimeCallEvent
import com.chimekit.model.ChimeCallMetrics
import com.chimekit.model.ChimeCallPhase
import com.chimekit.model.ChimeCallState
import com.chimekit.model.ChimeDataMessage
import com.chimekit.model.ChimeEndReason
import com.chimekit.model.ChimeMeetingCredentials
import com.chimekit.model.ChimeNetworkQuality
import com.chimekit.model.ChimeParticipant
import com.chimekit.model.ChimeTranscriptResult
import com.chimekit.model.ChimeVideoTile
import com.chimekit.state.ChimeCallStateReducer
import com.chimekit.video.ChimeVideoFilterHolder
import com.chimekit.video.ChimeVideoFilterProvider
import com.chimekit.view.ChimeVideoView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Core Amazon Chime call engine owned exclusively by [com.chimekit.service.ChimeCallService].
 *
 * Encapsulates all AWS Chime SDK observers, camera capture, Voice Focus, audio routing,
 * proximity sensor, network monitoring, and a structured coroutine duration timer.
 *
 * Fixes every critical lifecycle/concurrency defect from `android-main`:
 * - Zero `lateinit` crash risk.
 * - Idempotent `start()` and `stop()` via [AtomicBoolean] guards.
 * - Real `tileId` tracking (no fabricated `-1` tiles or hardcoded `0` unbind bug).
 * - Proper reconnect, dropped-session, and poor-network state propagation.
 * - Structured [CoroutineScope] cancelled cleanly when the call ends.
 */
internal class ChimeCallEngine(
    context: Context,
    private val onCallEnded: (ChimeEndReason) -> Unit
) {
    private val appContext = context.applicationContext
    private val logger: Logger = ChimeSdkLoggerAdapter()
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val isStarted = AtomicBoolean(false)
    private val isStopped = AtomicBoolean(false)

    private var audioVideo: AudioVideoFacade? = null
    private var eventAnalyticsController: com.amazonaws.services.chime.sdk.meetings.analytics.EventAnalyticsController? = null
    private var cameraCaptureSource: DefaultCameraCaptureSource? = null
    private var screenCaptureSource: DefaultScreenCaptureSource? = null
    private var audioDeviceController: AudioDeviceController? = null
    private var proximityController: ProximityController? = null
    private var networkMonitor: NetworkMonitor? = null
    private var durationJob: Job? = null
    private var config: ChimeCallConfig = ChimeCallConfig()
    private var localAttendeeId: String? = null
    private var localVideoTileId: Int? = null
    private var attachedFilterProvider: ChimeVideoFilterProvider? = null
    private val subscribedDataTopics = mutableSetOf<String>()

    private val dataMessageObserver = object : DataMessageObserver {
        override fun onDataMessageReceived(dataMessage: DataMessage) {
            ChimeCallStateHolder.emitEvent(
                ChimeCallEvent.DataMessageReceived(
                    ChimeDataMessage(
                        topic = dataMessage.topic,
                        data = dataMessage.data,
                        senderAttendeeId = dataMessage.senderAttendeeId,
                        senderExternalUserId = dataMessage.senderExternalUserId,
                        timestampMs = dataMessage.timestampMs,
                        throttled = dataMessage.throttled
                    )
                )
            )
        }
    }

    private val audioVideoObserver = object : AudioVideoObserver {
        override fun onAudioSessionStartedConnecting(reconnecting: Boolean) {
            val phase = if (reconnecting) ChimeCallPhase.Reconnecting else ChimeCallPhase.Connecting
            ChimeCallStateHolder.updateState { it.copy(phase = phase) }
        }

        override fun onAudioSessionStarted(reconnecting: Boolean) {
            val meetingId = ChimeCallStateHolder.state.value.meetingId.orEmpty()
            ChimeCallStateHolder.updateState {
                it.copy(
                    phase = ChimeCallPhase.Connected,
                    networkQuality = ChimeNetworkQuality.GOOD
                )
            }
            if (reconnecting) {
                ChimeCallStateHolder.emitEvent(ChimeCallEvent.ConnectionRestored)
            } else {
                startDurationTimer()
                if (config.enableVoiceFocus) {
                    setVoiceFocusEnabled(true)
                }
                if (config.startMuted) {
                    setMuted(true)
                }
                if (config.enableVideo) {
                    setCameraEnabled(true)
                }
                ChimeCallStateHolder.emitEvent(ChimeCallEvent.CallStarted(meetingId))
            }
        }

        override fun onAudioSessionDropped() {
            ChimeCallStateHolder.updateState {
                it.copy(
                    phase = ChimeCallPhase.Reconnecting,
                    networkQuality = ChimeNetworkQuality.LOST
                )
            }
            ChimeCallStateHolder.emitEvent(ChimeCallEvent.ConnectionLost)
        }

        override fun onAudioSessionCancelledReconnect() {
            val error = ChimeCallError(
                code = ChimeCallErrorCode.RECONNECT_FAILED,
                message = "Unable to reconnect to the call."
            )
            ChimeCallStateHolder.emitEvent(ChimeCallEvent.Error(error))
            stop(ChimeEndReason.RECONNECT_FAILED)
        }

        override fun onAudioSessionStopped(sessionStatus: MeetingSessionStatus) {
            val codeName = sessionStatus.statusCode?.name
            ChimeSessionStatusMapper.toError(codeName)?.let {
                ChimeCallStateHolder.emitEvent(ChimeCallEvent.Error(it))
            }
            val reason = ChimeSessionStatusMapper.toEndReason(codeName)
            stop(reason)
        }

        override fun onConnectionRecovered() {
            ChimeCallStateHolder.updateState {
                it.copy(
                    phase = ChimeCallPhase.Connected,
                    networkQuality = ChimeNetworkQuality.GOOD
                )
            }
            ChimeCallStateHolder.emitEvent(ChimeCallEvent.ConnectionRestored)
        }

        override fun onConnectionBecamePoor() {
            ChimeCallStateHolder.updateState {
                it.copy(networkQuality = ChimeNetworkQuality.POOR)
            }
            ChimeCallStateHolder.emitEvent(ChimeCallEvent.ConnectionPoor)
        }

        override fun onVideoSessionStartedConnecting() = Unit

        override fun onVideoSessionStarted(sessionStatus: MeetingSessionStatus) {
            if (sessionStatus.statusCode != MeetingSessionStatusCode.OK) {
                ChimeCallStateHolder.emitEvent(
                    ChimeCallEvent.Error(
                        ChimeCallError(
                            code = ChimeCallErrorCode.CAMERA_ERROR,
                            message = "Video session error: ${sessionStatus.statusCode}"
                        )
                    )
                )
            }
        }

        override fun onVideoSessionStopped(sessionStatus: MeetingSessionStatus) = Unit

        override fun onRemoteVideoSourceAvailable(sources: List<com.amazonaws.services.chime.sdk.meetings.audiovideo.video.RemoteVideoSource>) = Unit

        override fun onRemoteVideoSourceUnavailable(sources: List<com.amazonaws.services.chime.sdk.meetings.audiovideo.video.RemoteVideoSource>) = Unit

        override fun onCameraSendAvailabilityUpdated(available: Boolean) = Unit
    }

    private val realtimeObserver = object : RealtimeObserver {
        override fun onVolumeChanged(volumeUpdates: Array<VolumeUpdate>) {
            ChimeCallStateHolder.updateState { state ->
                var next = state
                volumeUpdates.forEach { update ->
                    val existing = next.participants.firstOrNull { it.attendeeId == update.attendeeInfo.attendeeId }
                    if (existing != null) {
                        val level = update.volumeLevel.value
                        next = ChimeCallStateReducer.upsertParticipant(
                            next,
                            existing.copy(volumeLevel = level, isMuted = level < 0)
                        )
                    }
                }
                next
            }
        }

        override fun onSignalStrengthChanged(signalUpdates: Array<SignalUpdate>) {
            ChimeCallStateHolder.updateState { state ->
                var next = state
                signalUpdates.forEach { update ->
                    val existing = next.participants.firstOrNull { it.attendeeId == update.attendeeInfo.attendeeId }
                    if (existing != null) {
                        next = ChimeCallStateReducer.upsertParticipant(
                            next,
                            existing.copy(signalStrength = update.signalStrength.value)
                        )
                    }
                }
                next
            }
        }

        override fun onAttendeesJoined(attendeeInfo: Array<AttendeeInfo>) {
            ChimeCallStateHolder.updateState { state ->
                var next = state
                attendeeInfo.forEach { info ->
                    val isLocal = info.attendeeId == localAttendeeId
                    val existing = next.participants.firstOrNull { it.attendeeId == info.attendeeId }
                    next = ChimeCallStateReducer.upsertParticipant(
                        next,
                        existing?.copy(
                            externalUserId = info.externalUserId.ifBlank { existing.externalUserId },
                            isLocal = isLocal
                        ) ?: ChimeParticipant(
                            attendeeId = info.attendeeId,
                            externalUserId = info.externalUserId,
                            isLocal = isLocal
                        )
                    )
                }
                next
            }
        }

        override fun onAttendeesLeft(attendeeInfo: Array<AttendeeInfo>) {
            ChimeCallStateHolder.updateState { state ->
                var next = state
                attendeeInfo.forEach { info ->
                    next = ChimeCallStateReducer.removeParticipant(next, info.attendeeId)
                }
                next
            }
        }

        override fun onAttendeesDropped(attendeeInfo: Array<AttendeeInfo>) {
            onAttendeesLeft(attendeeInfo)
        }

        override fun onAttendeesMuted(attendeeInfo: Array<AttendeeInfo>) {
            updateMuteFlag(attendeeInfo, muted = true)
        }

        override fun onAttendeesUnmuted(attendeeInfo: Array<AttendeeInfo>) {
            updateMuteFlag(attendeeInfo, muted = false)
        }
    }

    private val videoTileObserver = object : VideoTileObserver {
        override fun onVideoTileAdded(tileState: VideoTileState) {
            if (tileState.isLocalTile) {
                localVideoTileId = tileState.tileId
            }
            val tile = ChimeVideoTile(
                tileId = tileState.tileId,
                attendeeId = tileState.attendeeId,
                isLocal = tileState.isLocalTile,
                isContent = tileState.isContent,
                isPaused = tileState.pauseState.ordinal != 0,
                width = tileState.videoStreamContentWidth,
                height = tileState.videoStreamContentHeight
            )
            ChimeCallStateHolder.updateState { ChimeCallStateReducer.upsertVideoTile(it, tile) }
        }

        override fun onVideoTileRemoved(tileState: VideoTileState) {
            if (tileState.isLocalTile && localVideoTileId == tileState.tileId) {
                localVideoTileId = null
            }
            ChimeCallStateHolder.updateState { ChimeCallStateReducer.removeVideoTile(it, tileState.tileId) }
        }

        override fun onVideoTilePaused(tileState: VideoTileState) {
            val tile = ChimeVideoTile(
                tileId = tileState.tileId,
                attendeeId = tileState.attendeeId,
                isLocal = tileState.isLocalTile,
                isContent = tileState.isContent,
                isPaused = true,
                width = tileState.videoStreamContentWidth,
                height = tileState.videoStreamContentHeight
            )
            ChimeCallStateHolder.updateState { ChimeCallStateReducer.upsertVideoTile(it, tile) }
        }

        override fun onVideoTileResumed(tileState: VideoTileState) {
            val tile = ChimeVideoTile(
                tileId = tileState.tileId,
                attendeeId = tileState.attendeeId,
                isLocal = tileState.isLocalTile,
                isContent = tileState.isContent,
                isPaused = false,
                width = tileState.videoStreamContentWidth,
                height = tileState.videoStreamContentHeight
            )
            ChimeCallStateHolder.updateState { ChimeCallStateReducer.upsertVideoTile(it, tile) }
        }

        override fun onVideoTileSizeChanged(tileState: VideoTileState) {
            ChimeCallStateHolder.updateState { state ->
                val existing = state.videoTiles.firstOrNull { it.tileId == tileState.tileId }
                    ?: return@updateState state
                val updated = existing.copy(
                    width = tileState.videoStreamContentWidth,
                    height = tileState.videoStreamContentHeight
                )
                ChimeCallStateReducer.upsertVideoTile(state, updated)
            }
        }
    }

    private val activeSpeakerObserver = object : ActiveSpeakerObserver {
        override val scoreCallbackIntervalMs: Int = 1000
        override fun onActiveSpeakerDetected(attendeeInfo: Array<AttendeeInfo>) {
            val ids = attendeeInfo.map { it.attendeeId }.toSet()
            ChimeCallStateHolder.updateState { ChimeCallStateReducer.updateActiveSpeakers(it, ids) }
        }
        override fun onActiveSpeakerScoreChanged(scores: Map<AttendeeInfo, Double>) = Unit
    }

    private val contentShareObserver = object : ContentShareObserver {
        override fun onContentShareStarted() {
            ChimeCallStateHolder.updateState { it.copy(isScreenSharing = true) }
            ChimeCallStateHolder.emitEvent(ChimeCallEvent.ScreenShareStarted)
        }

        override fun onContentShareStopped(status: ContentShareStatus) {
            runCatching { screenCaptureSource?.stop() }
            screenCaptureSource = null
            com.chimekit.service.ChimeScreenShareService.stop(appContext)
            ChimeCallStateHolder.updateState { it.copy(isScreenSharing = false) }
            ChimeCallStateHolder.emitEvent(
                ChimeCallEvent.ScreenShareStopped(status.statusCode.name)
            )
        }
    }

    private val transcriptEventObserver = object : TranscriptEventObserver {
        override fun onTranscriptEventReceived(transcriptEvent: TranscriptEvent) {
            when (transcriptEvent) {
                is TranscriptionStatus -> {
                    ChimeCallStateHolder.emitTranscript(
                        ChimeTranscriptMapper.toStatusEvent(
                            rawType = transcriptEvent.type.name,
                            message = transcriptEvent.message,
                            eventTimeMs = transcriptEvent.eventTimeMs
                        )
                    )
                }

                is Transcript -> {
                    val mapped = transcriptEvent.results.map { result ->
                        ChimeTranscriptResult(
                            resultId = result.resultId,
                            isPartial = result.isPartial,
                            alternatives = result.alternatives.map { alt ->
                                val speaker = alt.items.firstOrNull()?.attendee
                                ChimeTranscriptMapper.toAlternative(
                                    transcript = alt.transcript,
                                    speakerAttendeeId = speaker?.attendeeId,
                                    speakerExternalUserId = speaker?.externalUserId
                                )
                            }
                        )
                    }
                    ChimeTranscriptMapper.toTranscriptEvent(mapped)?.let {
                        ChimeCallStateHolder.emitTranscript(it)
                    }
                }
            }
        }
    }

    private val metricsObserver = object : MetricsObserver {
        override fun onMetricsReceived(metrics: Map<ObservableMetric, Any>) {
            val readings = buildMap {
                metrics.forEach { (metric, value) ->
                    val numeric = (value as? Number)?.toDouble() ?: return@forEach
                    put(metric.name, numeric)
                }
            }
            if (readings.isNotEmpty()) {
                ChimeCallStateHolder.emitMetrics(
                    ChimeCallMetrics(
                        timestampMs = System.currentTimeMillis(),
                        values = readings
                    )
                )
            }
        }
    }

    /**
     * Starts a new Chime meeting session. Calling this more than once is a safe no-op.
     */
    fun start(credentials: ChimeMeetingCredentials, callConfig: ChimeCallConfig) {
        if (!isStarted.compareAndSet(false, true)) return
        config = callConfig
        localAttendeeId = credentials.attendeeId

        ChimeCallStateHolder.setState(
            ChimeCallState(
                phase = ChimeCallPhase.Connecting,
                meetingId = credentials.meetingId,
                localAttendeeId = credentials.attendeeId,
                isVoiceFocusEnabled = callConfig.enableVoiceFocus,
                isMuted = callConfig.startMuted
            )
        )

        runCatching {
            val sessionConfig = buildSessionConfiguration(credentials)
            val session = DefaultMeetingSession(sessionConfig, logger, appContext)
            eventAnalyticsController = session.eventAnalyticsController
            val facade = session.audioVideo
            audioVideo = facade

            facade.addAudioVideoObserver(audioVideoObserver)
            facade.addRealtimeObserver(realtimeObserver)
            facade.addVideoTileObserver(videoTileObserver)
            facade.addActiveSpeakerObserver(DefaultActiveSpeakerPolicy(), activeSpeakerObserver)
            facade.addContentShareObserver(contentShareObserver)
            facade.addRealtimeTranscriptEventObserver(transcriptEventObserver)
            facade.addMetricsObserver(metricsObserver)

            audioDeviceController = AudioDeviceController(appContext, facade) { devices, selected ->
                ChimeCallStateHolder.updateState {
                    it.copy(audioDevices = devices, selectedAudioDevice = selected)
                }
                if (selected != null) {
                    ChimeCallStateHolder.emitEvent(ChimeCallEvent.AudioDeviceChanged(selected))
                    updateProximityForAudioDevice(selected)
                }
            }.also { it.start(callConfig.startWithSpeakerphone) }

            networkMonitor = NetworkMonitor(
                context = appContext,
                onAvailable = {
                    var recovered = false
                    ChimeCallStateHolder.updateState {
                        recovered = it.networkQuality == ChimeNetworkQuality.LOST
                        if (recovered) {
                            it.copy(networkQuality = ChimeNetworkQuality.GOOD)
                        } else {
                            it
                        }
                    }
                    if (recovered) {
                        ChimeCallStateHolder.emitEvent(ChimeCallEvent.ConnectionRestored)
                    }
                },
                onLost = {
                    ChimeCallStateHolder.updateState {
                        it.copy(networkQuality = ChimeNetworkQuality.LOST)
                    }
                    ChimeCallStateHolder.emitEvent(ChimeCallEvent.ConnectionLost)
                }
            ).also { it.start() }

            if (callConfig.enableProximitySensor) {
                proximityController = ProximityController.create(appContext) { isNear ->
                    ChimeCallStateHolder.updateState { it.copy(isProximityNear = isNear) }
                }
            }

            facade.start()
        }.onFailure { throwable ->
            val error = ChimeCallError(
                code = ChimeCallErrorCode.SESSION_START_FAILED,
                message = throwable.message ?: "Failed to start Amazon Chime session.",
                cause = throwable
            )
            ChimeCallStateHolder.emitEvent(ChimeCallEvent.Error(error))
            stop(ChimeEndReason.START_FAILED)
        }
    }

    fun setMuted(muted: Boolean) {
        val facade = audioVideo ?: return
        val success = if (muted) facade.realtimeLocalMute() else facade.realtimeLocalUnmute()
        if (success) {
            ChimeCallStateHolder.updateState { it.copy(isMuted = muted) }
        }
    }

    fun setCameraEnabled(enabled: Boolean) {
        val facade = audioVideo ?: return
        if (enabled) {
            val analytics = eventAnalyticsController ?: return
            val captureSource = cameraCaptureSource ?: DefaultCameraCaptureSource(
                appContext,
                logger,
                DefaultSurfaceTextureCaptureSourceFactory(logger, DefaultEglCoreFactory()),
                analytics
            ).also { cameraCaptureSource = it }
            captureSource.start()
            val processedSource = attachActiveFilter(captureSource)
            facade.startLocalVideo(processedSource ?: captureSource)
        } else {
            facade.stopLocalVideo()
            detachActiveFilter()
            cameraCaptureSource?.stop()
        }
        ChimeCallStateHolder.updateState { it.copy(isCameraEnabled = enabled) }
    }

    fun setBackgroundFilter(provider: ChimeVideoFilterProvider?) {
        val facade = audioVideo ?: return
        val captureSource = cameraCaptureSource
        if (!ChimeCallStateHolder.state.value.isCameraEnabled || captureSource == null) {
            // Filter will be attached automatically the next time camera starts.
            return
        }
        if (attachedFilterProvider === provider) return
        facade.stopLocalVideo()
        detachActiveFilter()
        val nextSource = if (provider != null) {
            attachProvider(provider, captureSource)
        } else {
            null
        }
        facade.startLocalVideo(nextSource ?: captureSource)
    }

    private fun attachActiveFilter(captureSource: DefaultCameraCaptureSource): VideoSource? {
        val provider = ChimeVideoFilterHolder.activeProvider ?: return null
        detachActiveFilter()
        return attachProvider(provider, captureSource)
    }

    private fun attachProvider(
        provider: ChimeVideoFilterProvider,
        captureSource: DefaultCameraCaptureSource
    ): VideoSource? {
        return runCatching {
            val processed = provider.attach(captureSource) as? VideoSource
            if (processed != null) {
                attachedFilterProvider = provider
            }
            processed
        }.onFailure { throwable ->
            runCatching { provider.detach(captureSource) }
            ChimeCallStateHolder.emitEvent(
                ChimeCallEvent.Error(
                    ChimeCallError(
                        code = ChimeCallErrorCode.CAMERA_ERROR,
                        message = "Failed to apply background filter '${provider.filterName}'.",
                        cause = throwable
                    )
                )
            )
        }.getOrNull()
    }

    private fun detachActiveFilter() {
        val attached = attachedFilterProvider ?: return
        attachedFilterProvider = null
        val captureSource = cameraCaptureSource ?: return
        runCatching { attached.detach(captureSource) }
    }

    fun switchCamera() {
        val source = cameraCaptureSource ?: return
        source.switchCamera()
        ChimeCallStateHolder.updateState { it.copy(isFrontCamera = !it.isFrontCamera) }
    }

    fun setVoiceFocusEnabled(enabled: Boolean) {
        val facade = audioVideo ?: return
        val ok = facade.realtimeSetVoiceFocusEnabled(enabled)
        if (ok) {
            ChimeCallStateHolder.updateState { it.copy(isVoiceFocusEnabled = enabled) }
        }
    }

    fun selectAudioDevice(device: ChimeAudioDevice) {
        audioDeviceController?.selectDevice(device)
    }

    fun bindVideoView(tileId: Int, videoView: ChimeVideoView) {
        audioVideo?.bindVideoView(videoView.renderView, tileId)
    }

    fun unbindVideoView(tileId: Int) {
        audioVideo?.unbindVideoView(tileId)
    }

    fun pauseRemoteVideoTile(tileId: Int) {
        audioVideo?.pauseRemoteVideoTile(tileId)
    }

    fun resumeRemoteVideoTile(tileId: Int) {
        audioVideo?.resumeRemoteVideoTile(tileId)
    }

    fun subscribeToDataTopic(topic: String) {
        val facade = audioVideo ?: return
        if (subscribedDataTopics.add(topic)) {
            facade.addRealtimeDataMessageObserver(topic, dataMessageObserver)
        }
    }

    fun unsubscribeFromDataTopic(topic: String) {
        val facade = audioVideo ?: return
        if (subscribedDataTopics.remove(topic)) {
            facade.removeRealtimeDataMessageObserverFromTopic(topic)
        }
    }

    fun sendDataMessage(topic: String, data: ByteArray, lifetimeMs: Int = 0) {
        audioVideo?.realtimeSendDataMessage(topic, data, lifetimeMs)
    }

    /**
     * Starts screen sharing using a single-use Android `MediaProjection` permission result.
     * Caller must start [com.chimekit.service.ChimeScreenShareService] first on Android 10+.
     */
    fun startScreenShare(
        permissionResultCode: Int,
        permissionResultData: Intent,
        maxBitRateKbps: Int = 1500
    ) {
        val facade = audioVideo ?: return
        runCatching {
            val source = DefaultScreenCaptureSource(
                appContext,
                logger,
                DefaultSurfaceTextureCaptureSourceFactory(logger, DefaultEglCoreFactory()),
                permissionResultCode,
                permissionResultData
            )
            screenCaptureSource?.stop()
            screenCaptureSource = source
            source.start()
            val contentShareSource = ContentShareSource().apply {
                videoSource = source
            }
            val config = LocalVideoConfiguration(maxBitRateKbps = maxBitRateKbps)
            facade.startContentShare(contentShareSource, config)
        }.onFailure { throwable ->
            runCatching { screenCaptureSource?.stop() }
            screenCaptureSource = null
            com.chimekit.service.ChimeScreenShareService.stop(appContext)
            ChimeCallStateHolder.updateState { it.copy(isScreenSharing = false) }
            ChimeCallStateHolder.emitEvent(
                ChimeCallEvent.Error(
                    ChimeCallError(
                        code = ChimeCallErrorCode.CAMERA_ERROR,
                        message = throwable.message ?: "Failed to start screen share.",
                        cause = throwable
                    )
                )
            )
        }
    }

    fun stopScreenShare() {
        runCatching { audioVideo?.stopContentShare() }
        runCatching { screenCaptureSource?.stop() }
        screenCaptureSource = null
        com.chimekit.service.ChimeScreenShareService.stop(appContext)
        ChimeCallStateHolder.updateState { it.copy(isScreenSharing = false) }
    }

    /**
     * Stops the call session and releases all observers, camera, wake lock, network callback,
     * and coroutine timer. Strictly idempotent — safe to call multiple times.
     */
    fun stop(reason: ChimeEndReason = ChimeEndReason.LOCAL_HANGUP) {
        if (!isStopped.compareAndSet(false, true)) return

        durationJob?.cancel()
        durationJob = null

        val facade = audioVideo
        audioVideo = null
        eventAnalyticsController = null

        runCatching { localVideoTileId?.let { facade?.unbindVideoView(it) } }
        localVideoTileId = null

        runCatching { facade?.stopContentShare() }
        runCatching { screenCaptureSource?.stop() }
        screenCaptureSource = null
        com.chimekit.service.ChimeScreenShareService.stop(appContext)

        runCatching { facade?.stopLocalVideo() }
        detachActiveFilter()
        runCatching { cameraCaptureSource?.stop() }
        cameraCaptureSource = null

        audioDeviceController?.stop()
        audioDeviceController = null

        proximityController?.stop()
        proximityController = null

        networkMonitor?.stop()
        networkMonitor = null

        if (facade != null) {
            subscribedDataTopics.toList().forEach { topic ->
                runCatching { facade.removeRealtimeDataMessageObserverFromTopic(topic) }
            }
            subscribedDataTopics.clear()
            runCatching { facade.removeAudioVideoObserver(audioVideoObserver) }
            runCatching { facade.removeRealtimeObserver(realtimeObserver) }
            runCatching { facade.removeVideoTileObserver(videoTileObserver) }
            runCatching { facade.removeActiveSpeakerObserver(activeSpeakerObserver) }
            runCatching { facade.removeContentShareObserver(contentShareObserver) }
            runCatching { facade.removeRealtimeTranscriptEventObserver(transcriptEventObserver) }
            runCatching { facade.removeMetricsObserver(metricsObserver) }
            runCatching { facade.stop() }
        }

        ChimeCallStateHolder.updateState {
            it.copy(
                phase = ChimeCallPhase.Ended(reason),
                isCameraEnabled = false,
                isScreenSharing = false,
                isProximityNear = false
            )
        }
        ChimeCallStateHolder.emitEvent(ChimeCallEvent.CallEnded(reason))
        engineScope.cancel()
        onCallEnded(reason)
    }

    private fun startDurationTimer() {
        durationJob?.cancel()
        durationJob = engineScope.launch {
            while (isActive) {
                delay(1000L)
                ChimeCallStateHolder.updateState {
                    it.copy(callDurationSeconds = it.callDurationSeconds + 1L)
                }
            }
        }
    }

    private fun updateMuteFlag(attendeeInfo: Array<AttendeeInfo>, muted: Boolean) {
        ChimeCallStateHolder.updateState { state ->
            var next = state
            attendeeInfo.forEach { info ->
                val existing = next.participants.firstOrNull { it.attendeeId == info.attendeeId }
                if (existing != null) {
                    next = ChimeCallStateReducer.upsertParticipant(
                        next,
                        existing.copy(isMuted = muted)
                    )
                }
                if (info.attendeeId == localAttendeeId) {
                    next = next.copy(isMuted = muted)
                }
            }
            next
        }
    }

    private fun updateProximityForAudioDevice(device: ChimeAudioDevice) {
        val controller = proximityController ?: return
        val shouldUseProximity = config.enableProximitySensor &&
            device.type == ChimeAudioDeviceType.HANDSET
        if (shouldUseProximity) {
            controller.start()
        } else {
            controller.stop()
        }
    }

    private fun buildSessionConfiguration(
        credentials: ChimeMeetingCredentials
    ): MeetingSessionConfiguration {
        val placement = credentials.mediaPlacement
        val mediaPlacement = MediaPlacement(
            AudioFallbackUrl = placement.audioFallbackUrl,
            AudioHostUrl = placement.audioHostUrl,
            SignalingUrl = placement.signalingUrl,
            TurnControlUrl = placement.turnControlUrl,
            EventIngestionUrl = placement.eventIngestionUrl
        )
        val meeting = Meeting(
            ExternalMeetingId = credentials.externalMeetingId,
            MediaPlacement = mediaPlacement,
            MediaRegion = credentials.mediaRegion,
            MeetingId = credentials.meetingId
        )
        val attendee = Attendee(
            AttendeeId = credentials.attendeeId,
            ExternalUserId = credentials.externalUserId,
            JoinToken = credentials.joinToken
        )
        return MeetingSessionConfiguration(
            CreateMeetingResponse(meeting),
            CreateAttendeeResponse(attendee)
        )
    }

    private class ChimeSdkLoggerAdapter : Logger {
        private val fallback = ConsoleLogger(mapToSdkLevel(ChimeLoggerHolder.minLevel))

        override fun verbose(tag: String, msg: String) = dispatch(ChimeLogLevel.VERBOSE, tag, msg) {
            fallback.verbose(tag, msg)
        }

        override fun debug(tag: String, msg: String) = dispatch(ChimeLogLevel.DEBUG, tag, msg) {
            fallback.debug(tag, msg)
        }

        override fun info(tag: String, msg: String) = dispatch(ChimeLogLevel.INFO, tag, msg) {
            fallback.info(tag, msg)
        }

        override fun warn(tag: String, msg: String) = dispatch(ChimeLogLevel.WARN, tag, msg) {
            fallback.warn(tag, msg)
        }

        override fun error(tag: String, msg: String) = dispatch(ChimeLogLevel.ERROR, tag, msg) {
            fallback.error(tag, msg)
        }

        override fun setLogLevel(level: LogLevel) {
            fallback.setLogLevel(level)
            ChimeLoggerHolder.minLevel = when (level) {
                LogLevel.VERBOSE -> ChimeLogLevel.VERBOSE
                LogLevel.DEBUG -> ChimeLogLevel.DEBUG
                LogLevel.INFO -> ChimeLogLevel.INFO
                LogLevel.WARN -> ChimeLogLevel.WARN
                LogLevel.ERROR -> ChimeLogLevel.ERROR
                LogLevel.OFF -> ChimeLogLevel.OFF
            }
        }

        override fun getLogLevel(): LogLevel = mapToSdkLevel(ChimeLoggerHolder.minLevel)

        private inline fun dispatch(
            level: ChimeLogLevel,
            tag: String,
            msg: String,
            fallbackCall: () -> Unit
        ) {
            val min = ChimeLoggerHolder.minLevel
            if (min == ChimeLogLevel.OFF || level.ordinal < min.ordinal) return
            val hostLogger = ChimeLoggerHolder.logger
            if (hostLogger != null) {
                hostLogger.log(level, tag, msg)
            } else {
                val targetLevel = mapToSdkLevel(min)
                if (fallback.getLogLevel() != targetLevel) {
                    fallback.setLogLevel(targetLevel)
                }
                fallbackCall()
            }
        }

        private fun mapToSdkLevel(level: ChimeLogLevel): LogLevel = when (level) {
            ChimeLogLevel.VERBOSE -> LogLevel.VERBOSE
            ChimeLogLevel.DEBUG -> LogLevel.DEBUG
            ChimeLogLevel.INFO -> LogLevel.INFO
            ChimeLogLevel.WARN -> LogLevel.WARN
            ChimeLogLevel.ERROR -> LogLevel.ERROR
            ChimeLogLevel.OFF -> LogLevel.OFF
        }
    }
}
