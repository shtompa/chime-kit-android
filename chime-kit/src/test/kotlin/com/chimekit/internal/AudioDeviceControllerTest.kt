package com.chimekit.internal

import android.media.AudioManager
import com.amazonaws.services.chime.sdk.meetings.audiovideo.AudioVideoFacade
import com.amazonaws.services.chime.sdk.meetings.device.MediaDevice
import com.amazonaws.services.chime.sdk.meetings.device.MediaDeviceType
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Test

class AudioDeviceControllerTest {

    @Test
    fun startAndStop_requestsFocusAndRestoresPreviousAudioMode() {
        val audioManager = mockk<AudioManager>(relaxed = true)
        every { audioManager.mode } returns AudioManager.MODE_RINGTONE

        val facade = mockk<AudioVideoFacade>(relaxed = true)
        val handset = MediaDevice("Handset", MediaDeviceType.AUDIO_HANDSET)
        every { facade.listAudioDevices() } returns listOf(handset)
        every { facade.getActiveAudioDevice() } returns handset

        var requests = 0
        var abandons = 0
        val fakeFocus = object : AudioFocusHandle {
            override fun request(): Boolean {
                requests++
                return true
            }

            override fun abandon() {
                abandons++
            }
        }

        val controller = AudioDeviceController(audioManager, facade, fakeFocus) { _, _ -> }
        controller.start(preferSpeakerphone = false)
        controller.stop()
        controller.stop()

        assertEquals(1, requests)
        assertEquals(1, abandons)
        verify(exactly = 1) { audioManager.mode = AudioManager.MODE_IN_COMMUNICATION }
        verify(exactly = 1) { audioManager.mode = AudioManager.MODE_RINGTONE }
    }
}
