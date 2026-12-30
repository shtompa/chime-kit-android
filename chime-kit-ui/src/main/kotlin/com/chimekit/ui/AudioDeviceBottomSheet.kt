package com.chimekit.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.chimekit.ChimeCallClient
import com.chimekit.ui.adapter.AudioDeviceAdapter
import com.chimekit.ui.databinding.BottomSheetAudioDevicesBinding
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.launch

/**
 * Bottom sheet allowing users to switch between speakerphone, earpiece, wired headset,
 * and Bluetooth audio devices. Updates live as routes connect or disconnect.
 */
class AudioDeviceBottomSheet : BottomSheetDialogFragment() {

    private var _binding: BottomSheetAudioDevicesBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val themedInflater = ChimeUiThemeHelper.ensureTheme(inflater, requireContext())
        _binding = BottomSheetAudioDevicesBinding.inflate(themedInflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val client = ChimeCallClient.getInstance(requireContext())
        val initialState = client.callState.value
        val adapter = AudioDeviceAdapter(initialSelectedId = initialState.selectedAudioDevice?.id) { device ->
            client.selectAudioDevice(device)
            dismiss()
        }
        binding.recyclerAudioDevices.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerAudioDevices.adapter = adapter

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                client.callState.collect { state ->
                    adapter.submitList(state.audioDevices) {
                        adapter.updateSelectedId(state.selectedAudioDevice?.id)
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        binding.recyclerAudioDevices.adapter = null
        _binding = null
        super.onDestroyView()
    }

    companion object {
        const val TAG = "ChimeAudioDeviceBottomSheet"
    }
}
