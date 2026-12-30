package com.chimekit.internal

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import com.amazonaws.services.chime.sdk.meetings.audiovideo.AudioVideoFacade
import com.amazonaws.services.chime.sdk.meetings.device.DeviceChangeObserver
import com.amazonaws.services.chime.sdk.meetings.device.MediaDevice
import com.amazonaws.services.chime.sdk.meetings.device.MediaDeviceType
import com.chimekit.model.ChimeAudioDevice
import com.chimekit.model.ChimeAudioDeviceType
import java.util.concurrent.atomic.AtomicBoolean

/** Abstraction over platform audio focus APIs for clean JVM unit testing. */
internal interface AudioFocusHandle {
    fun request(): Boolean
    fun abandon()
}

internal class AndroidAudioFocusHandle(
    private val audioManager: AudioManager?
) : AudioFocusHandle {

    private var focusRequest: AudioFocusRequest? = null

    override fun request(): Boolean {
        val manager = audioManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener { }
                .build()
            focusRequest = request
            manager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            manager.requestAudioFocus(
                null,
                AudioManager.STREAM_VOICE_CALL,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
            ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    override fun abandon() {
        val manager = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { runCatching { manager.abandonAudioFocusRequest(it) } }
            focusRequest = null
        } else {
            @Suppress("DEPRECATION")
            runCatching { manager.abandonAudioFocus(null) }
        }
    }
}

/**
 * Manages audio focus, audio output routing, and device change observation for an active Chime call.
 *
 * Replaces the legacy `AudioDeviceManager` (which carried obsolete API 21–23 workarounds),
 * requests/abandons voice communication audio focus, restores the prior [AudioManager.mode],
 * and registers/unregisters [DeviceChangeObserver] cleanly with the call lifecycle.
 */
internal class AudioDeviceController(
    private val audioManager: AudioManager?,
    private val audioVideo: AudioVideoFacade,
    private val audioFocus: AudioFocusHandle,
    private val onDevicesUpdated: (devices: List<ChimeAudioDevice>, selected: ChimeAudioDevice?) -> Unit
) {
    constructor(
        context: Context,
        audioVideo: AudioVideoFacade,
        onDevicesUpdated: (devices: List<ChimeAudioDevice>, selected: ChimeAudioDevice?) -> Unit
    ) : this(
        audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager,
        audioVideo = audioVideo,
        audioFocus = AndroidAudioFocusHandle(
            context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        ),
        onDevicesUpdated = onDevicesUpdated
    )

    private val isStarted = AtomicBoolean(false)
    private var previousAudioMode: Int? = null
    private var deviceMap: Map<String, MediaDevice> = emptyMap()
    private var selectedDevice: ChimeAudioDevice? = null

    private val observer = object : DeviceChangeObserver {
        override fun onAudioDeviceChanged(freshAudioDeviceList: List<MediaDevice>) {
            refreshDevices(freshAudioDeviceList)
        }
    }

    /**
     * Requests audio focus, starts observing audio device changes, and optionally selects speakerphone.
     */
    fun start(preferSpeakerphone: Boolean) {
        if (!isStarted.compareAndSet(false, true)) return
        previousAudioMode = audioManager?.mode
        audioFocus.request()
        audioManager?.mode = AudioManager.MODE_IN_COMMUNICATION
        audioVideo.addDeviceChangeObserver(observer)
        refreshDevices(audioVideo.listAudioDevices())

        val preferred = if (preferSpeakerphone) {
            deviceMap.values.firstOrNull { it.type == MediaDeviceType.AUDIO_BUILTIN_SPEAKER }
        } else {
            deviceMap.values.firstOrNull { it.type == MediaDeviceType.AUDIO_BLUETOOTH }
                ?: deviceMap.values.firstOrNull { it.type == MediaDeviceType.AUDIO_WIRED_HEADSET }
                ?: deviceMap.values.firstOrNull { it.type == MediaDeviceType.AUDIO_HANDSET }
        }
        preferred?.let { selectInternal(it) }
    }

    /**
     * Routes call audio to the requested [ChimeAudioDevice].
     */
    fun selectDevice(device: ChimeAudioDevice) {
        val mediaDevice = deviceMap[device.id] ?: return
        selectInternal(mediaDevice)
    }

    /**
     * Stops observing device changes, abandons audio focus, and restores the prior audio mode.
     */
    fun stop() {
        if (!isStarted.compareAndSet(true, false)) return
        runCatching { audioVideo.removeDeviceChangeObserver(observer) }
        runCatching { audioFocus.abandon() }
        runCatching { audioManager?.mode = previousAudioMode ?: AudioManager.MODE_NORMAL }
        previousAudioMode = null
        deviceMap = emptyMap()
        selectedDevice = null
    }

    private fun selectInternal(mediaDevice: MediaDevice) {
        val ok = runCatching { audioVideo.chooseAudioDevice(mediaDevice) }.isSuccess
        if (!ok) return
        val mapped = mediaDevice.toChimeAudioDevice()
        selectedDevice = mapped
        onDevicesUpdated(deviceMap.values.map { it.toChimeAudioDevice() }, mapped)
    }

    private fun refreshDevices(devices: List<MediaDevice>) {
        val unique = LinkedHashMap<String, MediaDevice>()
        devices.forEach { device ->
            val mapped = device.toChimeAudioDevice()
            unique[mapped.id] = device
        }
        deviceMap = unique
        val active = audioVideo.getActiveAudioDevice()?.toChimeAudioDevice()
            ?: selectedDevice?.takeIf { it.id in deviceMap }
            ?: deviceMap.values.firstOrNull()?.toChimeAudioDevice()
        selectedDevice = active
        onDevicesUpdated(deviceMap.values.map { it.toChimeAudioDevice() }, active)
    }

    private fun MediaDevice.toChimeAudioDevice(): ChimeAudioDevice {
        val mappedType = when (type) {
            MediaDeviceType.AUDIO_BUILTIN_SPEAKER -> ChimeAudioDeviceType.SPEAKER
            MediaDeviceType.AUDIO_HANDSET -> ChimeAudioDeviceType.HANDSET
            MediaDeviceType.AUDIO_WIRED_HEADSET -> ChimeAudioDeviceType.WIRED_HEADSET
            MediaDeviceType.AUDIO_BLUETOOTH -> ChimeAudioDeviceType.BLUETOOTH
            else -> ChimeAudioDeviceType.OTHER
        }
        return ChimeAudioDevice(
            id = "${mappedType.name}:$label",
            label = label,
            type = mappedType
        )
    }
}
