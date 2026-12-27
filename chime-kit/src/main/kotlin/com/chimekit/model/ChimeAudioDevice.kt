package com.chimekit.model

/**
 * Categorized audio output route types supported by `chime-kit`.
 */
enum class ChimeAudioDeviceType {
    SPEAKER,
    HANDSET,
    WIRED_HEADSET,
    BLUETOOTH,
    OTHER
}

/**
 * Represents an available audio output device for the active call.
 *
 * @property id Stable identifier derived from the device label and type.
 * @property label Human-readable device name suitable for displaying in a picker.
 * @property type Categorized audio output route type.
 */
data class ChimeAudioDevice(
    val id: String,
    val label: String,
    val type: ChimeAudioDeviceType
)
