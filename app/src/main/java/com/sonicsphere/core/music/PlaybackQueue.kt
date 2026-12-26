package com.sonicsphere.core.music

import org.json.JSONArray
import org.json.JSONObject
import java.util.Random

/** Planned queue order: the media ids in playback order and the index of the current item. */
data class QueuePlan(val ids: List<String>, val index: Int) {
    val currentId: String? get() = ids.getOrNull(index)
    val isEmpty: Boolean get() = ids.isEmpty()
}

/**
 * Pure queue logic shared by the Android music controller and the JVM tests:
 * queue construction, optional shuffle order, current-index tracking after removals,
 * next/previous preview and persistence of the saved playback session.
 */
object PlaybackQueue {

    const val STATE_FORMAT = "sonicsphere.music.session"
    const val STATE_VERSION = 1

    /** Fisher-Yates shuffle with an explicit [random] so tests are deterministic. Does not mutate [ids]. */
    fun shuffled(ids: List<String>, random: Random): List<String> {
        val out = ids.toMutableList()
        for (i in out.size - 1 downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = out[i]; out[i] = out[j]; out[j] = tmp
        }
        return out
    }

    /**
     * Builds a queue from [queueIds] (order shown to the user). When [shuffle] is true the
     * [startId] (if present) is kept first and the rest is shuffled. Returns index of [startId],
     * or 0 when it is absent. An empty input yields an empty plan.
     */
    fun plan(queueIds: List<String>, startId: String?, shuffle: Boolean, random: Random = Random()): QueuePlan {
        val clean = queueIds.distinct()
        if (clean.isEmpty()) return QueuePlan(emptyList(), 0)
        if (!shuffle) {
            val idx = startId?.let { clean.indexOf(it) }?.takeIf { it >= 0 } ?: 0
            return QueuePlan(clean, idx)
        }
        val first = startId?.takeIf { it in clean }
        val rest = clean.filter { it != first }
        val shuffledRest = shuffled(rest, random)
        val ordered = if (first != null) listOf(first) + shuffledRest else shuffledRest
        return QueuePlan(ordered, 0)
    }

    /** Index after removing the item at [removedIndex] from a queue of [size] items, current was [currentIndex]. */
    fun indexAfterRemoval(currentIndex: Int, removedIndex: Int, size: Int): Int {
        if (size <= 1) return 0
        val newSize = size - 1
        return when {
            removedIndex < currentIndex -> (currentIndex - 1).coerceIn(0, newSize - 1)
            removedIndex == currentIndex -> currentIndex.coerceIn(0, newSize - 1)
            else -> currentIndex.coerceIn(0, newSize - 1)
        }
    }

    /** Index reached by "previous" at [currentIndex] under [repeat] (used for the mini-player button state and tests). */
    fun previousIndex(currentIndex: Int, size: Int, repeat: RepeatMode, positionMs: Long = Long.MAX_VALUE): Int {
        if (size <= 0) return 0
        val cur = currentIndex.coerceIn(0, size - 1)
        // Standard player behaviour: "previous" restarts the current track after the first seconds.
        if (positionMs > 3000L) return cur
        return when {
            cur > 0 -> cur - 1
            repeat == RepeatMode.ALL -> size - 1
            else -> 0
        }
    }

    /** Index reached by "next" at [currentIndex] under [repeat]. ONE stays on the current item. */
    fun nextIndex(currentIndex: Int, size: Int, repeat: RepeatMode): Int {
        if (size <= 0) return 0
        val cur = currentIndex.coerceIn(0, size - 1)
        if (repeat == RepeatMode.ONE) return cur
        return when {
            cur < size - 1 -> cur + 1
            repeat == RepeatMode.ALL -> 0
            else -> size - 1
        }
    }

    /** Saved playback session (persisted across app restarts). */
    data class SavedSession(
        val queueIds: List<String> = emptyList(),
        val index: Int = 0,
        val positionMs: Long = 0L,
        val repeat: RepeatMode = RepeatMode.OFF,
        val shuffle: Boolean = false,
        val loudnessMatch: Boolean = false,
        val musicPreferred: Boolean = false,
    )

    fun encodeSession(s: SavedSession): String {
        val root = JSONObject()
        root.put("format", STATE_FORMAT)
        root.put("version", STATE_VERSION)
        val ids = JSONArray()
        for (id in s.queueIds) ids.put(id)
        root.put("queue", ids)
        root.put("index", s.index)
        root.put("positionMs", s.positionMs)
        root.put("repeat", s.repeat.key)
        root.put("shuffle", s.shuffle)
        root.put("loudnessMatch", s.loudnessMatch)
        root.put("musicPreferred", s.musicPreferred)
        return root.toString()
    }

    fun decodeSession(json: String?): SavedSession {
        if (json.isNullOrBlank()) return SavedSession()
        return try {
            val root = JSONObject(json)
            if (root.optString("format") != STATE_FORMAT) return SavedSession()
            val arr = root.optJSONArray("queue") ?: JSONArray()
            val ids = ArrayList<String>(arr.length())
            for (i in 0 until arr.length()) {
                val id = arr.optString(i, "")
                if (id.isNotBlank()) ids += id
            }
            val index = if (ids.isEmpty()) 0 else root.optInt("index", 0).coerceIn(0, ids.size - 1)
            SavedSession(
                queueIds = ids,
                index = index,
                positionMs = root.optLong("positionMs", 0L).coerceAtLeast(0L),
                repeat = RepeatMode.fromKey(root.optString("repeat", "off")),
                shuffle = root.optBoolean("shuffle", false),
                loudnessMatch = root.optBoolean("loudnessMatch", false),
                musicPreferred = root.optBoolean("musicPreferred", false),
            )
        } catch (_: Throwable) {
            SavedSession()
        }
    }
}
