package com.chimekit.state

import com.chimekit.model.ChimeCallState
import com.chimekit.model.ChimeParticipant
import com.chimekit.model.ChimeVideoTile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChimeCallStateReducerTest {

    @Test
    fun upsertParticipant_sortsLocalFirstThenSpeakersThenAlphabetical() {
        val state = ChimeCallState(activeSpeakerIds = setOf("speaker-1"))
        val afterZoe = ChimeCallStateReducer.upsertParticipant(
            state,
            ChimeParticipant(attendeeId = "z-1", externalUserId = "Zoe")
        )
        val afterAdam = ChimeCallStateReducer.upsertParticipant(
            afterZoe,
            ChimeParticipant(attendeeId = "a-1", externalUserId = "Adam")
        )
        val afterSpeaker = ChimeCallStateReducer.upsertParticipant(
            afterAdam,
            ChimeParticipant(attendeeId = "speaker-1", externalUserId = "Charlie")
        )
        val afterLocal = ChimeCallStateReducer.upsertParticipant(
            afterSpeaker,
            ChimeParticipant(attendeeId = "local-1", externalUserId = "Me", isLocal = true)
        )

        assertEquals(
            listOf("local-1", "speaker-1", "a-1", "z-1"),
            afterLocal.participants.map { it.attendeeId }
        )
        assertTrue(afterLocal.videoTiles.isEmpty())
    }

    @Test
    fun upsertVideoTile_tracksRealTileIdsAndLocalFirst() {
        val withParticipant = ChimeCallStateReducer.upsertParticipant(
            ChimeCallState(),
            ChimeParticipant(attendeeId = "remote-1", externalUserId = "Taylor")
        )
        val withRemoteTile = ChimeCallStateReducer.upsertVideoTile(
            withParticipant,
            ChimeVideoTile(tileId = 7, attendeeId = "remote-1", isLocal = false)
        )
        val withLocalTile = ChimeCallStateReducer.upsertVideoTile(
            withRemoteTile,
            ChimeVideoTile(tileId = 3, attendeeId = "local-1", externalUserId = "Me", isLocal = true)
        )

        assertEquals(listOf(3, 7), withLocalTile.videoTiles.map { it.tileId })
        assertEquals("Taylor", withLocalTile.videoTiles[1].externalUserId)

        val removed = ChimeCallStateReducer.removeVideoTile(withLocalTile, 7)
        assertEquals(listOf(3), removed.videoTiles.map { it.tileId })
    }

    @Test
    fun removeParticipant_removesAssociatedTilesAndSpeakerFlag() {
        val state = ChimeCallState(
            participants = listOf(ChimeParticipant("r1", "Alex", isSpeaking = true)),
            videoTiles = listOf(ChimeVideoTile(12, "r1", "Alex")),
            activeSpeakerIds = setOf("r1")
        )
        val updated = ChimeCallStateReducer.removeParticipant(state, "r1")
        assertTrue(updated.participants.isEmpty())
        assertTrue(updated.videoTiles.isEmpty())
        assertTrue(updated.activeSpeakerIds.isEmpty())
    }

    @Test
    fun computeClampedPageIndex_neverRecursesAndAlwaysClamps() {
        assertEquals(0, ChimeCallStateReducer.computeClampedPageIndex(totalTiles = 0, pageSize = 4, currentIndex = 3))
        assertEquals(0, ChimeCallStateReducer.computeClampedPageIndex(totalTiles = 4, pageSize = 4, currentIndex = -2))
        assertEquals(1, ChimeCallStateReducer.computeClampedPageIndex(totalTiles = 6, pageSize = 4, currentIndex = 5))
        assertEquals(1, ChimeCallStateReducer.computeClampedPageIndex(totalTiles = 8, pageSize = 4, currentIndex = 1))
    }

    @Test
    fun updateActiveSpeakers_resortsParticipantsAndMarksSpeakingFlags() {
        val initial = ChimeCallState(
            participants = listOf(
                ChimeParticipant("a-1", "Adam"),
                ChimeParticipant("z-1", "Zoe")
            )
        )
        val updated = ChimeCallStateReducer.updateActiveSpeakers(initial, setOf("z-1"))

        assertEquals(listOf("z-1", "a-1"), updated.participants.map { it.attendeeId })
        assertTrue(updated.participants.first().isSpeaking)
        assertEquals(setOf("z-1"), updated.activeSpeakerIds)
    }

    @Test
    fun upsertVideoTile_placesLocalBeforeRegularAndContentTiles() {
        var state = ChimeCallState()
        state = ChimeCallStateReducer.upsertVideoTile(
            state,
            ChimeVideoTile(tileId = 20, attendeeId = "r-2", isLocal = false, isContent = true)
        )
        state = ChimeCallStateReducer.upsertVideoTile(
            state,
            ChimeVideoTile(tileId = 10, attendeeId = "r-1", isLocal = false, isContent = false)
        )
        state = ChimeCallStateReducer.upsertVideoTile(
            state,
            ChimeVideoTile(tileId = 5, attendeeId = "me", isLocal = true, isContent = false)
        )

        assertEquals(listOf(5, 10, 20), state.videoTiles.map { it.tileId })
    }

    @Test
    fun upsertVideoTile_updatesDimensionsWithoutDuplicatingTile() {
        val initial = ChimeCallStateReducer.upsertVideoTile(
            ChimeCallState(),
            ChimeVideoTile(tileId = 9, attendeeId = "r-1", width = 640, height = 360)
        )
        val resized = ChimeCallStateReducer.upsertVideoTile(
            initial,
            initial.videoTiles.first().copy(width = 1280, height = 720)
        )
        assertEquals(1, resized.videoTiles.size)
        assertEquals(1280, resized.videoTiles.first().width)
        assertEquals(720, resized.videoTiles.first().height)
    }
}
