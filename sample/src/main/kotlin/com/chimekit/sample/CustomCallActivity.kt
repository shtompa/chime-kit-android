package com.chimekit.sample

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.IntentCompat
import com.chimekit.ChimeCallClient
import com.chimekit.callback.ChimeCallListener
import com.chimekit.model.ChimeCallConfig
import com.chimekit.model.ChimeCallError
import com.chimekit.model.ChimeCallEvent
import com.chimekit.model.ChimeCallPhase
import com.chimekit.model.ChimeCallState
import com.chimekit.model.ChimeMeetingCredentials
import com.chimekit.model.ChimeVideoTile
import com.chimekit.permission.ChimePermissionHelper
import com.chimekit.permission.ChimePermissionLauncher
import com.chimekit.permission.ChimePermissionResult
import com.chimekit.sample.databinding.ActivityCustomCallBinding

/**
 * Demonstrates building a completely custom UI on top of `:chime-kit` using
 * [ChimePermissionHelper] and [ChimeCallListener] callbacks.
 */
class CustomCallActivity : AppCompatActivity(), ChimeCallListener {

    private lateinit var binding: ActivityCustomCallBinding
    private lateinit var client: ChimeCallClient
    private var credentials: ChimeMeetingCredentials? = null
    private var enableVideo: Boolean = true
    private var boundLocalTileId: Int? = null
    private var permissionLauncher: ChimePermissionLauncher? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCustomCallBinding.inflate(layoutInflater)
        setContentView(binding.root)

        client = ChimeCallClient.getInstance(this)
        credentials = IntentCompat.getParcelableExtra(
            intent,
            EXTRA_CREDENTIALS,
            ChimeMeetingCredentials::class.java
        )
        enableVideo = intent.getBooleanExtra(EXTRA_VIDEO, true)

        permissionLauncher = ChimePermissionHelper.createLauncher(
            caller = this,
            includeVideo = enableVideo
        ) { result ->
            if (result.canStartCall) {
                startCall()
            } else if (result is ChimePermissionResult.PermanentlyDenied) {
                ChimePermissionHelper.openAppSettings(this)
                finish()
            } else {
                Toast.makeText(this, "Call permissions are required.", Toast.LENGTH_SHORT).show()
                finish()
            }
        }

        binding.btnMute.setOnClickListener { client.toggleMute() }
        binding.btnCamera.setOnClickListener { client.toggleCamera() }
        binding.btnEnd.setOnClickListener { client.endCall() }

        client.addListener(this)

        if (savedInstanceState == null && !client.isCallActive) {
            if (ChimePermissionHelper.hasRequiredPermissions(this, enableVideo)) {
                startCall()
            } else {
                permissionLauncher?.launch()
            }
        }
    }

    override fun onDestroy() {
        boundLocalTileId?.let { client.unbindVideoView(it) }
        client.removeListener(this)
        super.onDestroy()
    }

    private fun startCall() {
        val creds = credentials ?: return finish()
        client.startCall(creds, ChimeCallConfig(enableVideo = enableVideo))
    }

    override fun onStateChanged(state: ChimeCallState) {
        binding.txtStatus.text = when (state.phase) {
            is ChimeCallPhase.Idle -> "Idle"
            is ChimeCallPhase.Connecting -> "Connecting…"
            is ChimeCallPhase.Connected -> "Connected (${state.callDurationSeconds}s)"
            is ChimeCallPhase.Reconnecting -> "Reconnecting…"
            is ChimeCallPhase.Ended -> "Ended"
        }
        binding.txtParticipants.text = "${state.participants.size} participants"
        binding.btnMute.text = if (state.isMuted) "Unmute" else "Mute"
    }

    override fun onVideoTilesChanged(tiles: List<ChimeVideoTile>) {
        val localTile = tiles.firstOrNull { it.isLocal }
        if (localTile != null && localTile.tileId != boundLocalTileId) {
            boundLocalTileId?.let { client.unbindVideoView(it) }
            binding.localVideoView.isMirrored = true
            client.bindVideoView(localTile.tileId, binding.localVideoView)
            boundLocalTileId = localTile.tileId
        }
    }

    override fun onEvent(event: ChimeCallEvent) {
        if (event is ChimeCallEvent.CallEnded) {
            finish()
        }
    }

    override fun onError(error: ChimeCallError) {
        Toast.makeText(this, error.message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val EXTRA_CREDENTIALS = "extra_credentials"
        const val EXTRA_VIDEO = "extra_video"
    }
}
