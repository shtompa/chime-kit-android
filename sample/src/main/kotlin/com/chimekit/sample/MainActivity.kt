package com.chimekit.sample

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.chimekit.model.ChimeCallConfig
import com.chimekit.model.ChimeMediaPlacement
import com.chimekit.model.ChimeMeetingCredentials
import com.chimekit.sample.databinding.ActivityMainBinding
import com.chimekit.ui.ChimeCallActivity

/**
 * Sample launcher demonstrating both ways to integrate `chime-kit`:
 * 1. **Drop-in UI**: launch [ChimeCallActivity] in a few lines.
 * 2. **Custom UI**: open [CustomCallActivity] wired directly to `ChimeCallClient`.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnJoinDropIn.setOnClickListener {
            val credentials = readCredentialsOrToast() ?: return@setOnClickListener
            val config = ChimeCallConfig(
                enableVideo = binding.chkVideo.isChecked,
                enableVoiceFocus = true
            )
            // One call launches permissions, background foreground service, and full call UI.
            ChimeCallActivity.launch(this, credentials, config)
        }

        binding.btnJoinCustom.setOnClickListener {
            val credentials = readCredentialsOrToast() ?: return@setOnClickListener
            val intent = Intent(this, CustomCallActivity::class.java).apply {
                putExtra(CustomCallActivity.EXTRA_CREDENTIALS, credentials)
                putExtra(CustomCallActivity.EXTRA_VIDEO, binding.chkVideo.isChecked)
            }
            startActivity(intent)
        }
    }

    private fun readCredentialsOrToast(): ChimeMeetingCredentials? {
        val meetingId = binding.edtMeetingId.text.toString().trim()
        val audioHostUrl = binding.edtAudioHostUrl.text.toString().trim()
        val audioFallbackUrl = binding.edtAudioFallbackUrl.text.toString().trim()
        val signalingUrl = binding.edtSignalingUrl.text.toString().trim()
        val turnControlUrl = binding.edtTurnControlUrl.text.toString().trim()
        val attendeeId = binding.edtAttendeeId.text.toString().trim()
        val joinToken = binding.edtJoinToken.text.toString().trim()

        if (meetingId.isBlank() || audioHostUrl.isBlank() || attendeeId.isBlank() || joinToken.isBlank()) {
            Toast.makeText(
                this,
                "Please enter Meeting ID, Audio Host URL, Attendee ID, and Join Token.",
                Toast.LENGTH_SHORT
            ).show()
            return null
        }

        return ChimeMeetingCredentials(
            meetingId = meetingId,
            externalMeetingId = binding.edtExternalMeetingId.text.toString().trim().ifBlank { null },
            mediaRegion = binding.edtMediaRegion.text.toString().trim().ifBlank { "us-east-1" },
            mediaPlacement = ChimeMediaPlacement(
                audioHostUrl = audioHostUrl,
                audioFallbackUrl = audioFallbackUrl,
                signalingUrl = signalingUrl,
                turnControlUrl = turnControlUrl
            ),
            attendeeId = attendeeId,
            externalUserId = binding.edtExternalUserId.text.toString().trim().ifBlank { attendeeId },
            joinToken = joinToken
        )
    }
}
