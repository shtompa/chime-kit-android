package com.chimekit.internal

import android.content.Context
import android.media.AudioManager
import com.amazonaws.services.chime.sdk.meetings.audiovideo.AudioVideoFacade
import com.amazonaws.services.chime.sdk.meetings.device.DeviceChangeObserver
import com.amazonaws.services.chime.sdk.meetings.device.MediaDevice
import com.amazonaws.services.chime.sdk.meetings.device.MediaDeviceType
import com.chimekit.model.ChimeAudioDevice
import com.chimekit.model.ChimeAudioDeviceType
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Manages audio output routing and device change observation for an active Chime call.
 *
 * Replaces the legacy `AudioDeviceManager` (which carried obsolete API 21–23 workarounds)
 * and registers/unregisters [DeviceChangeObserver] cleanly with the call lifecycle.
 */
internal class AudioDeviceController(
    context: Context,
    private val audioVideo: AudioVideoFacade,
    private val onDevicesUpdated: (devices: List<ChimeAudioDevice>, selected: ChimeAudioDevice?) -> Unit
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val isStarted = AtomicBoolean(false)
    private var deviceMap: Map<String, MediaDevice> = emptyMap()
    private var selectedDevice: ChimeAudioDevice? = null

    private val observer = object : DeviceChangeObserver {
        override fun onAudioDeviceChanged(freshAudioDeviceList: List<MediaDevice>) {
            refreshDevices(freshAudioDeviceList)
        }
    }

    /**
     * Starts observing audio device changes and optionally selects speakerphone.
     */
    fun start(preferSpeakerphone: Boolean) {
        if (!isStarted.compareAndSet(false, true)) return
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
     * Stops observing device changes and restores normal audio mode.
     */
    fun stop() {
        if (!isStarted.compareAndSet(true, false)) return
        runCatching { audioVideo.removeDeviceChangeObserver(observer) }
        runCatching { audioManager?.mode = AudioManager.MODE_NORMAL }
        deviceMap = emptyMap()
        selectedDevice = null
    }

    private fun selectInternal(mediaDevice: MediaDevice) {
        runCatching { audioVideo.chooseAudioDevice(mediaDevice) }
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
