package com.chimekit.ui.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.chimekit.model.ChimeAudioDevice
import com.chimekit.ui.databinding.ItemChimeAudioDeviceBinding

/**
 * `DiffUtil`-backed adapter for displaying selectable audio output devices.
 */
internal class AudioDeviceAdapter(
    initialSelectedId: String? = null,
    private val onSelected: (ChimeAudioDevice) -> Unit
) : ListAdapter<ChimeAudioDevice, AudioDeviceAdapter.DeviceViewHolder>(DiffCallback) {

    private var selectedId: String? = initialSelectedId

    fun updateSelectedId(newId: String?) {
        val oldId = selectedId
        if (oldId == newId) return
        selectedId = newId
        val oldIndex = currentList.indexOfFirst { it.id == oldId }
        val newIndex = currentList.indexOfFirst { it.id == newId }
        if (oldIndex >= 0) notifyItemChanged(oldIndex)
        if (newIndex >= 0) notifyItemChanged(newIndex)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DeviceViewHolder {
        val binding = ItemChimeAudioDeviceBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return DeviceViewHolder(binding)
    }

    override fun onBindViewHolder(holder: DeviceViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class DeviceViewHolder(
        private val binding: ItemChimeAudioDeviceBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(device: ChimeAudioDevice) {
            binding.txtDeviceLabel.text = device.label
            binding.txtSelectedBadge.visibility =
                if (device.id == selectedId) View.VISIBLE else View.GONE
            binding.root.setOnClickListener { onSelected(device) }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<ChimeAudioDevice>() {
        override fun areItemsTheSame(oldItem: ChimeAudioDevice, newItem: ChimeAudioDevice): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: ChimeAudioDevice, newItem: ChimeAudioDevice): Boolean {
            return oldItem == newItem
        }
    }
}
