package com.chimekit.ui

import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.GridLayoutManager
import com.chimekit.ChimeCallClient
import com.chimekit.model.ChimeCallEvent
import com.chimekit.model.ChimeCallPhase
import com.chimekit.model.ChimeCallState
import com.chimekit.model.ChimeNetworkQuality
import com.chimekit.ui.adapter.VideoTileAdapter
import com.chimekit.ui.adapter.VideoTileUiItem
import com.chimekit.ui.databinding.FragmentChimeCallBinding
import kotlinx.coroutines.launch

/**
 * Reusable, drop-in call screen [Fragment] backed by [ChimeCallClient].
 *
 * Can be hosted inside [ChimeCallActivity] or embedded directly inside any host Activity.
 */
class ChimeCallFragment : Fragment() {

    private var _binding: FragmentChimeCallBinding? = null
    private val binding get() = _binding!!

    private lateinit var client: ChimeCallClient
    private lateinit var videoAdapter: VideoTileAdapter
    private var isCompactMode = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val themedInflater = ChimeUiThemeHelper.ensureTheme(inflater, requireContext())
        _binding = FragmentChimeCallBinding.inflate(themedInflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        client = ChimeCallClient.getInstance(requireContext())
        applyEdgeToEdgeInsets()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
            activity?.isInPictureInPictureMode == true
        ) {
            isCompactMode = true
        }
        applyCompactMode()

        videoAdapter = VideoTileAdapter(
            onBindTile = { tileId, videoView -> client.bindVideoView(tileId, videoView) },
            onUnbindTile = { tileId -> client.unbindVideoView(tileId) }
        )

        binding.recyclerVideoTiles.layoutManager = GridLayoutManager(requireContext(), 2)
        binding.recyclerVideoTiles.adapter = videoAdapter

        binding.btnMute.setOnClickListener { client.toggleMute() }
        binding.btnCamera.setOnClickListener { client.toggleCamera() }
        binding.btnFlipCamera.setOnClickListener { client.switchCamera() }
        binding.btnVoiceFocus.setOnClickListener {
            client.setVoiceFocusEnabled(!client.callState.value.isVoiceFocusEnabled)
        }
        binding.btnAudioDevice.setOnClickListener {
            AudioDeviceBottomSheet().show(childFragmentManager, AudioDeviceBottomSheet.TAG)
        }
        binding.btnEndCall.setOnClickListener {
            client.endCall()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    client.callState.collect { state -> renderState(state) }
                }
                launch {
                    client.events.collect { event -> handleEvent(event) }
                }
            }
        }
    }

    private fun applyEdgeToEdgeInsets() {
        val header = binding.headerBar
        val headerStart = header.paddingStart
        val headerTop = header.paddingTop
        val headerEnd = header.paddingEnd
        val headerBottom = header.paddingBottom

        val controls = binding.controlBar
        val controlsStart = controls.paddingStart
        val controlsTop = controls.paddingTop
        val controlsEnd = controls.paddingEnd
        val controlsBottom = controls.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            header.setPaddingRelative(
                headerStart + insets.left,
                headerTop + insets.top,
                headerEnd + insets.right,
                headerBottom
            )
            controls.setPaddingRelative(
                controlsStart + insets.left,
                controlsTop,
                controlsEnd + insets.right,
                controlsBottom + insets.bottom
            )
            windowInsets
        }
        ViewCompat.requestApplyInsets(binding.root)
    }

    private fun renderState(state: ChimeCallState) {
        binding.txtCallStatus.text = when (state.phase) {
            is ChimeCallPhase.Idle,
            is ChimeCallPhase.Connecting -> getString(R.string.chime_ui_connecting)
            is ChimeCallPhase.Connected ->
                state.selectedAudioDevice?.label ?: getString(R.string.chime_ui_connected)
            is ChimeCallPhase.Reconnecting -> getString(R.string.chime_ui_reconnecting)
            is ChimeCallPhase.Ended -> getString(R.string.chime_ui_call_ended)
        }

        binding.txtParticipants.text = getString(
            R.string.chime_ui_participants_count,
            state.participants.size.coerceAtLeast(1)
        )

        binding.txtDuration.text = ChimeCallDurationFormatter.format(state.callDurationSeconds)

        binding.txtNetworkBanner.visibility = if (!isCompactMode &&
            (state.networkQuality == ChimeNetworkQuality.POOR ||
                state.networkQuality == ChimeNetworkQuality.LOST)
        ) {
            View.VISIBLE
        } else {
            View.GONE
        }

        val hasTiles = state.videoTiles.isNotEmpty()
        binding.txtAudioOnlyPlaceholder.visibility = if (hasTiles) View.GONE else View.VISIBLE

        val participantsById = state.participants.associateBy { it.attendeeId }
        val tileItems = state.videoTiles.map { tile ->
            val participant = participantsById[tile.attendeeId]
            val isMuted = if (tile.isLocal) state.isMuted else participant?.isMuted == true
            val isSpeaking = tile.attendeeId in state.activeSpeakerIds
            VideoTileUiItem(tile = tile, isSpeaking = isSpeaking, isMuted = isMuted)
        }
        videoAdapter.submitList(tileItems)

        binding.btnMute.text = getString(
            if (state.isMuted) R.string.chime_ui_unmute else R.string.chime_ui_mute
        )
        binding.btnCamera.alpha = if (state.isCameraEnabled) 1f else 0.6f
        binding.btnVoiceFocus.alpha = if (state.isVoiceFocusEnabled) 1f else 0.6f
    }

    /** Toggles minimal chrome (used automatically during Picture-in-Picture mode). */
    fun setCompactMode(compact: Boolean) {
        isCompactMode = compact
        applyCompactMode()
    }

    private fun applyCompactMode() {
        val b = _binding ?: return
        val chromeVisibility = if (isCompactMode) View.GONE else View.VISIBLE
        b.headerBar.visibility = chromeVisibility
        b.controlBar.visibility = chromeVisibility
        if (isCompactMode) {
            b.txtNetworkBanner.visibility = View.GONE
        }
    }

    private fun handleEvent(event: ChimeCallEvent) {
        when (event) {
            is ChimeCallEvent.CallEnded -> {
                parentFragmentManager.setFragmentResult(
                    REQUEST_KEY_CALL_ENDED,
                    bundleOf(RESULT_KEY_REASON to event.reason.name)
                )
            }
            is ChimeCallEvent.Error -> {
                Toast.makeText(requireContext(), event.error.message, Toast.LENGTH_SHORT).show()
            }
            else -> Unit
        }
    }

    override fun onDestroyView() {
        binding.recyclerVideoTiles.adapter = null
        _binding = null
        super.onDestroyView()
    }

    companion object {
        /** Fragment Result key emitted when the active call ends so hosts decide how to navigate. */
        const val REQUEST_KEY_CALL_ENDED = "com.chimekit.ui.request.CALL_ENDED"
        /** String extra carrying [com.chimekit.model.ChimeEndReason.name] inside [REQUEST_KEY_CALL_ENDED]. */
        const val RESULT_KEY_REASON = "com.chimekit.ui.result.END_REASON"
    }
}
