package com.chimekit.ui.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.chimekit.model.ChimeVideoTile
import com.chimekit.ui.R
import com.chimekit.ui.databinding.ItemChimeVideoTileBinding
import com.chimekit.view.ChimeVideoView

/**
 * UI projection pairing a [ChimeVideoTile] with participant speaker and mute status so
 * `DiffUtil` updates badges/borders without rebinding the underlying [ChimeVideoView].
 */
internal data class VideoTileUiItem(
    val tile: ChimeVideoTile,
    val isSpeaking: Boolean = false,
    val isMuted: Boolean = false
)

/**
 * `DiffUtil`-backed adapter for rendering active [ChimeVideoTile] streams inside [ChimeVideoView].
 */
internal class VideoTileAdapter(
    private val onBindTile: (tileId: Int, videoView: ChimeVideoView) -> Unit,
    private val onUnbindTile: (tileId: Int) -> Unit
) : ListAdapter<VideoTileUiItem, VideoTileAdapter.VideoTileViewHolder>(DiffCallback) {

    private val boundHolders = mutableSetOf<VideoTileViewHolder>()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VideoTileViewHolder {
        val binding = ItemChimeVideoTileBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return VideoTileViewHolder(binding)
    }

    override fun onBindViewHolder(holder: VideoTileViewHolder, position: Int) {
        boundHolders.add(holder)
        holder.bind(getItem(position))
    }

    override fun onViewRecycled(holder: VideoTileViewHolder) {
        boundHolders.remove(holder)
        holder.unbind()
        super.onViewRecycled(holder)
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        boundHolders.forEach { it.unbind() }
        boundHolders.clear()
        super.onDetachedFromRecyclerView(recyclerView)
    }

    inner class VideoTileViewHolder(
        private val binding: ItemChimeVideoTileBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        private var boundTileId: Int? = null
        private val speakerStrokePx =
            (2f * binding.root.resources.displayMetrics.density).toInt().coerceAtLeast(1)

        fun bind(item: VideoTileUiItem) {
            val tile = item.tile
            binding.videoView.isMirrored = tile.isLocal
            binding.txtAttendeeName.text = when {
                tile.isLocal -> binding.root.context.getString(R.string.chime_ui_you)
                tile.externalUserId.isNotBlank() -> tile.externalUserId
                else -> tile.attendeeId
            }
            binding.txtMutedBadge.visibility = if (item.isMuted) View.VISIBLE else View.GONE
            binding.cardVideoTile.strokeWidth = if (item.isSpeaking) speakerStrokePx else 0

            if (boundTileId != tile.tileId) {
                boundTileId?.let(onUnbindTile)
                onBindTile(tile.tileId, binding.videoView)
                boundTileId = tile.tileId
            }
        }

        fun unbind() {
            boundTileId?.let(onUnbindTile)
            boundTileId = null
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<VideoTileUiItem>() {
        override fun areItemsTheSame(oldItem: VideoTileUiItem, newItem: VideoTileUiItem): Boolean {
            return oldItem.tile.tileId == newItem.tile.tileId
        }

        override fun areContentsTheSame(oldItem: VideoTileUiItem, newItem: VideoTileUiItem): Boolean {
            return oldItem == newItem
        }
    }
}
