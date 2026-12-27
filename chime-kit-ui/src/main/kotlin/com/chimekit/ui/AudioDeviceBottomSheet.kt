package com.chimekit.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import com.chimekit.ChimeCallClient
import com.chimekit.ui.adapter.AudioDeviceAdapter
import com.chimekit.ui.databinding.BottomSheetAudioDevicesBinding
import com.google.android.material.bottomsheet.BottomSheetDialogFragment

/**
 * Bottom sheet allowing users to switch between speakerphone, earpiece, wired headset,
 * and Bluetooth audio devices.
 */
class AudioDeviceBottomSheet : BottomSheetDialogFragment() {

    private var _binding: BottomSheetAudioDevicesBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetAudioDevicesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val client = ChimeCallClient.getInstance(requireContext())
        val state = client.callState.value
        val adapter = AudioDeviceAdapter(selectedId = state.selectedAudioDevice?.id) { device ->
            client.selectAudioDevice(device)
            dismiss()
        }
        binding.recyclerAudioDevices.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerAudioDevices.adapter = adapter
        adapter.submitList(state.audioDevices)
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        const val TAG = "ChimeAudioDeviceBottomSheet"
    }
}
