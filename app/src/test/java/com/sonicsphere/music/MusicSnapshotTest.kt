package com.sonicsphere.music

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for the end-of-queue play/pause decision.
 *
 * Media3 keeps playWhenReady=true when the last item finishes (STATE_ENDED, isPlaying=false).
 * Before v0.6.0 that stale flag made the widget "Lecture" button and the mini-player Play button
 * call pause() instead of restarting playback after a queue had played to its end.
 */
class MusicSnapshotTest {

    @Test
    fun playingTrackIsActive() {
        assertTrue(MusicSnapshot(connected = true, playing = true, playWhenReady = true).isActive)
    }

    @Test
    fun preparingOrBufferingTrackIsActive() {
        assertTrue(MusicSnapshot(connected = true, playing = false, playWhenReady = true, buffering = true).isActive)
        assertTrue(MusicSnapshot(connected = true, playing = false, playWhenReady = true).isActive)
    }

    @Test
    fun pausedTrackIsNotActive() {
        assertFalse(MusicSnapshot(connected = true, playing = false, playWhenReady = false).isActive)
    }

    @Test
    fun finishedQueueIsNotActiveEvenWhenPlayWhenReadyStaysTrue() {
        val ended = MusicSnapshot(connected = true, playing = false, playWhenReady = true, ended = true)
        assertFalse("a finished queue must be restarted by Play, not paused", ended.isActive)
    }

    @Test
    fun endedAndPausedQueueIsNotActive() {
        assertFalse(MusicSnapshot(connected = true, playing = false, playWhenReady = false, ended = true).isActive)
    }

    @Test
    fun disconnectedPlayerIsNotActive() {
        assertFalse(MusicSnapshot().isActive)
    }
}
