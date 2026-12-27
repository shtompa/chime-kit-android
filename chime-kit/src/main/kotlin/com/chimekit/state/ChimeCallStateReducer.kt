package com.chimekit.state

import com.chimekit.model.ChimeCallState
import com.chimekit.model.ChimeParticipant
import com.chimekit.model.ChimeVideoTile

/**
 * Pure, side-effect-free state transition helpers for [ChimeCallState].
 *
 * Keeping sorting and tile updates pure eliminates the legacy bugs from `android-main`:
 * - Discarded `sortedWith` result on roster updates.
 * - Fabricated `-1` placeholder video tiles on attendee join.
 * - Recursive `revalidateVideoPageIndex()` loops.
 */
object ChimeCallStateReducer {

    private val participantComparator = compareByDescending<ChimeParticipant> { it.isLocal }
        .thenByDescending { it.isSpeaking }
        .thenBy { it.externalUserId.lowercase() }
        .thenBy { it.attendeeId }

    /**
     * Returns a new sorted participant list with local user first, then active speakers,
     * then alphabetical by [ChimeParticipant.externalUserId].
     */
    fun sortParticipants(participants: Collection<ChimeParticipant>): List<ChimeParticipant> {
        return participants.sortedWith(participantComparator)
    }

    /**
     * Adds or updates a participant in the roster without fabricating video tiles.
     */
    fun upsertParticipant(
        state: ChimeCallState,
        participant: ChimeParticipant
    ): ChimeCallState {
        val byId = state.participants.associateByTo(LinkedHashMap()) { it.attendeeId }
        byId[participant.attendeeId] = participant.copy(
            isSpeaking = participant.attendeeId in state.activeSpeakerIds
        )
        val sorted = sortParticipants(byId.values)
        val updatedTiles = state.videoTiles.map { tile ->
            if (tile.attendeeId == participant.attendeeId && tile.externalUserId.isBlank()) {
                tile.copy(externalUserId = participant.externalUserId)
            } else {
                tile
            }
        }
        return state.copy(participants = sorted, videoTiles = updatedTiles)
    }

    /**
     * Removes a participant and any video tiles belonging to that attendee.
     */
    fun removeParticipant(state: ChimeCallState, attendeeId: String): ChimeCallState {
        val remaining = state.participants.filterNot { it.attendeeId == attendeeId }
        val remainingTiles = state.videoTiles.filterNot { it.attendeeId == attendeeId }
        val remainingSpeakers = state.activeSpeakerIds - attendeeId
        return state.copy(
            participants = sortParticipants(remaining),
            videoTiles = remainingTiles,
            activeSpeakerIds = remainingSpeakers
        )
    }

    /**
     * Updates the active speaker ID set and re-sorts the roster accordingly.
     */
    fun updateActiveSpeakers(
        state: ChimeCallState,
        speakerIds: Set<String>
    ): ChimeCallState {
        val updated = state.participants.map { participant ->
            participant.copy(isSpeaking = participant.attendeeId in speakerIds)
        }
        return state.copy(
            participants = sortParticipants(updated),
            activeSpeakerIds = speakerIds
        )
    }

    /**
     * Adds or replaces a real video tile keyed by [ChimeVideoTile.tileId].
     */
    fun upsertVideoTile(state: ChimeCallState, tile: ChimeVideoTile): ChimeCallState {
        val resolvedName = tile.externalUserId.ifBlank {
            state.participants.firstOrNull { it.attendeeId == tile.attendeeId }?.externalUserId.orEmpty()
        }
        val normalized = tile.copy(externalUserId = resolvedName)
        val tiles = state.videoTiles.filterNot { it.tileId == normalized.tileId } + normalized
        val sortedTiles = tiles.sortedWith(
            compareByDescending<ChimeVideoTile> { it.isLocal }
                .thenBy { it.isContent }
                .thenBy { it.tileId }
        )
        return state.copy(videoTiles = sortedTiles)
    }

    /**
     * Removes a video tile by its real Chime [tileId].
     */
    fun removeVideoTile(state: ChimeCallState, tileId: Int): ChimeCallState {
        return state.copy(videoTiles = state.videoTiles.filterNot { it.tileId == tileId })
    }

    /**
     * Clamps a pagination index to a valid page range without recursion.
     */
    fun computeClampedPageIndex(totalTiles: Int, pageSize: Int, currentIndex: Int): Int {
        if (totalTiles <= 0 || pageSize <= 0) return 0
        val maxPage = (totalTiles - 1) / pageSize
        return currentIndex.coerceIn(0, maxPage)
    }
}
