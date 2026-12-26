package com.sonicsphere.core.music

/**
 * Pure decision logic used by the music controller when the decoder or the file source fails on
 * one queue item (deleted / unreadable file, unsupported codec, I/O error, corrupt data).
 *
 * Policy: while the listener wants playback to continue, the failing track is remembered and the
 * player moves to the next item of the queue that has not failed yet. A queue where every item
 * fails stops cleanly instead of looping forever. Repeat ALL wraps around the queue; repeat ONE
 * does not retry the same failing file in a loop; repeat OFF stops at the end of the queue.
 * Explicit user actions (play, next, previous, new queue) call [Tracker.reset] to allow a retry.
 */
object PlaybackErrorPolicy {

    class Tracker {
        private val failed = LinkedHashSet<String>()

        /** Number of distinct queue items that failed since the last [reset]. */
        val failedCount: Int get() = failed.size

        /** Forgets every failure (explicit user action or new queue). */
        fun reset() {
            failed.clear()
        }

        /** Forgets one item (for example when it is removed from the queue or library). */
        fun forget(trackId: String?) {
            if (trackId != null) failed.remove(trackId)
        }

        /** True when [trackId] already failed since the last [reset]. */
        fun hasFailed(trackId: String): Boolean = trackId in failed

        /**
         * Records that the item at [currentIndex] failed and returns the index of the next item
         * to try, or null when no un-failed item remains.
         */
        fun onError(queueIds: List<String>, currentIndex: Int, repeat: RepeatMode): Int? {
            if (queueIds.isEmpty()) return null
            val current = currentIndex.coerceIn(0, queueIds.size - 1)
            failed += queueIds[current]
            val n = queueIds.size
            val order: List<Int> = when (repeat) {
                RepeatMode.ALL -> (1..n).map { (current + it) % n }
                RepeatMode.ONE, RepeatMode.OFF -> (current + 1 until n).toList()
            }
            return order.firstOrNull { queueIds[it] !in failed }
        }
    }
}
