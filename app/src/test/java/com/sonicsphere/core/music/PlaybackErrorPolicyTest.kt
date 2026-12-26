package com.sonicsphere.core.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.5.1: queue recovery when a file is missing, unreadable or fails to decode. */
class PlaybackErrorPolicyTest {

    private val queue = listOf("a", "b", "c", "d")

    @Test fun middleFailureSkipsToTheNextItem() {
        val t = PlaybackErrorPolicy.Tracker()
        assertEquals(2, t.onError(queue, 1, RepeatMode.OFF))
        assertTrue(t.hasFailed("b"))
        assertEquals(1, t.failedCount)
    }

    @Test fun lastItemFailureStopsWhenRepeatIsOff() {
        val t = PlaybackErrorPolicy.Tracker()
        assertNull(t.onError(queue, 3, RepeatMode.OFF))
        assertEquals(1, t.failedCount)
    }

    @Test fun repeatAllWrapsAroundToTheFirstPlayableItem() {
        val t = PlaybackErrorPolicy.Tracker()
        assertEquals(0, t.onError(queue, 3, RepeatMode.ALL))
        assertEquals(1, t.onError(queue, 0, RepeatMode.ALL))
    }

    @Test fun allItemsFailingStopsAfterVisitingEachOnce() {
        val t = PlaybackErrorPolicy.Tracker()
        var index = 0
        val visited = ArrayList<Int>()
        while (true) {
            visited += index
            index = t.onError(queue, index, RepeatMode.ALL) ?: break
        }
        assertEquals(listOf(0, 1, 2, 3), visited)
        assertEquals(4, t.failedCount)
    }

    @Test fun repeatOneDoesNotLoopOnTheSameBrokenFile() {
        val t = PlaybackErrorPolicy.Tracker()
        // Repeat ONE: the failing item is never returned again; the next readable item plays.
        assertEquals(2, t.onError(queue, 1, RepeatMode.ONE))
        assertNull("last item under repeat ONE stops instead of retrying", t.onError(queue, 3, RepeatMode.ONE))
    }

    @Test fun resetAndForgetAllowExplicitRetries() {
        val t = PlaybackErrorPolicy.Tracker()
        assertNull(t.onError(listOf("only"), 0, RepeatMode.ALL))
        assertTrue(t.hasFailed("only"))
        t.forget("only")
        assertFalse(t.hasFailed("only"))
        assertEquals(1, t.onError(listOf("a", "only"), 0, RepeatMode.ALL)) // "a" fails, "only" is retried
        t.reset()
        assertEquals(0, t.failedCount)
        // A single-item queue under repeat ALL never retries the same file in a loop; an explicit
        // reset (user presses play again) clears the failure so the player may try once more.
        assertNull(t.onError(listOf("x"), 0, RepeatMode.ALL))
        assertEquals(1, t.failedCount)
        t.reset()
        assertEquals(0, t.failedCount)
        assertNull(t.onError(listOf("x"), 0, RepeatMode.ALL))
        assertEquals(1, t.failedCount)
    }

    @Test fun emptyQueueAndOutOfRangeIndexAreHandled() {
        val t = PlaybackErrorPolicy.Tracker()
        assertNull(t.onError(emptyList(), 0, RepeatMode.ALL))
        assertEquals(0, t.failedCount)
        // Out-of-range current index is clamped instead of throwing.
        assertEquals(0, t.onError(queue, 99, RepeatMode.ALL)) // clamped to "d", wraps to "a"
        assertTrue(t.hasFailed("d"))
    }
}
