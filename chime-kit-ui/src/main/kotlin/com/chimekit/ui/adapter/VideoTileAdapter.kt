package com.chimekit.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.chimekit.model.ChimeVideoTile
import com.chimekit.ui.databinding.ItemChimeVideoTileBinding
import com.chimekit.view.ChimeVideoView

/**
 * `DiffUtil`-backed adapter for rendering active [ChimeVideoTile] streams inside [ChimeVideoView].
 */
internal class VideoTileAdapter(
    private val onBindTile: (tileId: Int, videoView: ChimeVideoView) -> Unit,
    private val onUnbindTile: (tileId: Int) -> Unit
) : ListAdapter<ChimeVideoTile, VideoTileAdapter.VideoTileViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VideoTileViewHolder {
        val binding = ItemChimeVideoTileBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return VideoTileViewHolder(binding)
    }

    override fun onBindViewHolder(holder: VideoTileViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    override fun onViewRecycled(holder: VideoTileViewHolder) {
        holder.unbind()
        super.onViewRecycled(holder)
    }

    inner class VideoTileViewHolder(
        private val binding: ItemChimeVideoTileBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        private var boundTileId: Int? = null

        fun bind(tile: ChimeVideoTile) {
            if (boundTileId != null && boundTileId != tile.tileId) {
                boundTileId?.let(onUnbindTile)
            }
            binding.videoView.isMirrored = tile.isLocal
            binding.txtAttendeeName.text = when {
                tile.isLocal -> "You"
                tile.externalUserId.isNotBlank() -> tile.externalUserId
                else -> tile.attendeeId
            }
            onBindTile(tile.tileId, binding.videoView)
            boundTileId = tile.tileId
        }

        fun unbind() {
            boundTileId?.let(onUnbindTile)
            boundTileId = null
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<ChimeVideoTile>() {
        override fun areItemsTheSame(oldItem: ChimeVideoTile, newItem: ChimeVideoTile): Boolean {
            return oldItem.tileId == newItem.tileId
        }

        override fun areContentsTheSame(oldItem: ChimeVideoTile, newItem: ChimeVideoTile): Boolean {
            return oldItem == newItem
        }
    }
}
