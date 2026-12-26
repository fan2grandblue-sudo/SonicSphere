package com.sonicsphere.core.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.util.Random

class PlaybackQueueTest {

    @Test fun planWithoutShuffleStartsAtRequestedTrack() {
        val p = PlaybackQueue.plan(listOf("a", "b", "c"), "b", shuffle = false)
        assertEquals(listOf("a", "b", "c"), p.ids)
        assertEquals(1, p.index)
        assertEquals("b", p.currentId)
    }

    @Test fun planHandlesMissingStartAndDuplicates() {
        val p = PlaybackQueue.plan(listOf("a", "b", "a", "c"), "zzz", shuffle = false)
        assertEquals(listOf("a", "b", "c"), p.ids)
        assertEquals(0, p.index)
        assertEquals(QueuePlan(emptyList(), 0), PlaybackQueue.plan(emptyList(), "a", false))
    }

    @Test fun shuffleKeepsStartFirstAndIsDeterministic() {
        val ids = (1..8).map { "t$it" }
        val p1 = PlaybackQueue.plan(ids, "t3", shuffle = true, random = Random(42))
        val p2 = PlaybackQueue.plan(ids, "t3", shuffle = true, random = Random(42))
        assertEquals("t3", p1.ids.first())
        assertEquals(0, p1.index)
        assertEquals(p1.ids, p2.ids)
        assertEquals(ids.toSet(), p1.ids.toSet())
        assertEquals(ids.size, p1.ids.size)
        assertNotEquals(ids, p1.ids) // with 8 items a shuffle of 42 is not the identity order
    }

    @Test fun indexAfterRemoval() {
        assertEquals(1, PlaybackQueue.indexAfterRemoval(currentIndex = 2, removedIndex = 0, size = 4))
        assertEquals(2, PlaybackQueue.indexAfterRemoval(currentIndex = 2, removedIndex = 3, size = 4))
        assertEquals(2, PlaybackQueue.indexAfterRemoval(currentIndex = 2, removedIndex = 2, size = 4))
        assertEquals(0, PlaybackQueue.indexAfterRemoval(currentIndex = 0, removedIndex = 0, size = 1))
        assertEquals(2, PlaybackQueue.indexAfterRemoval(currentIndex = 3, removedIndex = 3, size = 4))
    }

    @Test fun nextAndPreviousUnderRepeatModes() {
        assertEquals(2, PlaybackQueue.nextIndex(1, 3, RepeatMode.OFF))
        assertEquals(2, PlaybackQueue.nextIndex(2, 3, RepeatMode.OFF))
        assertEquals(0, PlaybackQueue.nextIndex(2, 3, RepeatMode.ALL))
        assertEquals(1, PlaybackQueue.nextIndex(1, 3, RepeatMode.ONE))
        assertEquals(0, PlaybackQueue.previousIndex(0, 3, RepeatMode.OFF, positionMs = 0))
        assertEquals(2, PlaybackQueue.previousIndex(0, 3, RepeatMode.ALL, positionMs = 0))
        assertEquals(0, PlaybackQueue.previousIndex(1, 3, RepeatMode.OFF, positionMs = 0))
        // After 3 seconds "previous" restarts the current track.
        assertEquals(1, PlaybackQueue.previousIndex(1, 3, RepeatMode.ALL, positionMs = 4000))
        assertEquals(0, PlaybackQueue.nextIndex(0, 0, RepeatMode.ALL))
        assertEquals("all", RepeatMode.OFF.next().key)
        assertEquals("one", RepeatMode.ALL.next().key)
        assertEquals("off", RepeatMode.ONE.next().key)
        assertEquals(RepeatMode.ALL, RepeatMode.fromKey("all"))
        assertEquals(RepeatMode.OFF, RepeatMode.fromKey("bogus"))
    }

    @Test fun sessionRoundTripAndInvalidInput() {
        val s = PlaybackQueue.SavedSession(listOf("a", "b", "c"), index = 2, positionMs = 12345, repeat = RepeatMode.ONE, shuffle = true, loudnessMatch = true, musicPreferred = true)
        val decoded = PlaybackQueue.decodeSession(PlaybackQueue.encodeSession(s))
        assertEquals(s, decoded)
        assertEquals(PlaybackQueue.SavedSession(), PlaybackQueue.decodeSession(null))
        assertEquals(PlaybackQueue.SavedSession(), PlaybackQueue.decodeSession("garbage"))
        assertEquals(PlaybackQueue.SavedSession(), PlaybackQueue.decodeSession("{\"format\":\"nope\"}"))
        val clamped = PlaybackQueue.decodeSession("{\"format\":\"sonicsphere.music.session\",\"queue\":[\"a\",\"b\"],\"index\":99,\"positionMs\":-4}")
        assertEquals(1, clamped.index)
        assertEquals(0L, clamped.positionMs)
    }
}
