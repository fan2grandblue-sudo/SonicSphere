package com.sonicsphere.music

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.annotation.OptIn
import com.google.common.util.concurrent.ListenableFuture
import com.sonicsphere.core.music.MusicLibrary
import com.sonicsphere.core.music.PlaybackErrorPolicy
import com.sonicsphere.core.music.PlaybackQueue
import com.sonicsphere.core.music.RepeatMode
import com.sonicsphere.core.music.Track
import com.sonicsphere.core.music.TrackSort
import java.io.File
import java.util.Random
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/** Immutable UI-facing snapshot of the local music player (polled by EngineHub, ~250 ms refresh). */
data class MusicSnapshot(
    val connected: Boolean = false,
    val playing: Boolean = false,
    val playWhenReady: Boolean = false,
    val buffering: Boolean = false,
    val ended: Boolean = false,
    val trackId: String? = null,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val artworkPath: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val index: Int = 0,
    val repeat: RepeatMode = RepeatMode.OFF,
    val shuffle: Boolean = false,
    val loudnessMatch: Boolean = false,
    val musicPreferred: Boolean = false,
    val error: String = "",
    val importBusy: Boolean = false,
    val importMessage: String = "",
    val sort: TrackSort = TrackSort.TITLE,
    val libraryRevision: Long = 0L,
    val queueRevision: Long = 0L,
    val queueIds: List<String> = emptyList(),
    val inputRate: Int = 0,
    val inputChannels: Int = 0,
    val inputFloat: Boolean = false,
    val formatLabel: String = "—",
    val dspBuffers: Long = 0L,
) {
    val queueSize: Int get() = queueIds.size

    /**
     * True while the player is playing, buffering or preparing. Media3 keeps [playWhenReady] true
     * after the queue reached its end (STATE_ENDED with isPlaying=false), so a finished queue must
     * not be treated as active: pressing Play must restart playback instead of calling pause().
     */
    val isActive: Boolean get() = playing || (playWhenReady && !ended)
}

/**
 * Local music library and playback controller.
 *
 * Threading: every Media3 call and every mutable field is confined to the main looper
 * ([onMain]); the rest of the app reads the volatile [snapshot] and the immutable [library].
 * File analysis runs on a single background thread.
 */
@OptIn(UnstableApi::class)
class MusicController(
    private val context: Context,
    private val onChanged: () -> Unit,
) {
    companion object {
        private const val TAG = "SonicMusic"
        private const val PREFS = "sonic_sphere_music"
        private const val KEY_LIBRARY = "library_json_v1"
        private const val KEY_SESSION = "session_json_v1"
        private const val KEY_SORT = "library_sort"
        private const val TICK_MS = 250L
    }

    private val main = Handler(Looper.getMainLooper())
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val resolver = context.contentResolver
    private val reader = MusicMetadataReader(context)
    private val importExecutor = Executors.newSingleThreadExecutor { r -> Thread(r, "sonic-music-import").apply { isDaemon = true } }
    private val random = Random()

    @Volatile private var _library: MusicLibrary = MusicLibrary.decode(prefs.getString(KEY_LIBRARY, null))
    @Volatile private var _snapshot: MusicSnapshot = MusicSnapshot()
    private var libraryRev = 0L
    private var queueRev = 0L

    /** Immutable metadata list; safe to read from any thread. */
    val library: MusicLibrary get() = _library
    val snapshot: MusicSnapshot get() = _snapshot

    // ---------------------------------------------------------------- main-thread confined state
    private var ctrl: MediaController? = null
    private var ctrlFuture: ListenableFuture<MediaController>? = null
    private var released = false
    private var baseQueueIds: List<String> = emptyList()
    private var repeat: RepeatMode = RepeatMode.OFF
    private var shuffle = false
    private var loudnessMatch = false
    private var musicPreferred = false
    @Volatile private var sort: TrackSort = TrackSort.TITLE
    private var savedTrackId: String? = null
    private var savedPositionMs = 0L
    private var pendingPlay = false
    private var lastMarkedPlayId: String? = null
    private val errorTracker = PlaybackErrorPolicy.Tracker()
    private var errorMsg = ""
    private var importBusy = false
    private var importMsg = ""
    private var tickCount = 0
    private var librarySaveScheduled = false

    private val directExecutor = Executor { r -> r.run() }

    private val controllerListener = object : MediaController.Listener {
        override fun onDisconnected(controller: MediaController) {
            if (controller === ctrl) {
                ctrl = null
                refresh()
                main.removeCallbacks(tickRunnable)
                if (!released) main.postDelayed({ connect() }, 800)
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                errorMsg = ""
                ensureMarkPlayed()
            }
            refresh()
            onChanged()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) {
                errorMsg = ""
                ensureMarkPlayed()
            }
            if (playbackState == Player.STATE_ENDED) saveSessionNow()
            refresh()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (mediaItem != null) {
                savedTrackId = mediaItem.mediaId
                savedPositionMs = 0L
                errorMsg = ""
                if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) lastMarkedPlayId = null
                ensureMarkPlayed()
            }
            refresh()
            saveSessionNow()
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            refresh()
        }

        override fun onPlayerError(error: PlaybackException) {
            // A deleted / unreadable file or a decoder failure must not stop the whole queue:
            // remember the failing item and continue with the next track that did not fail yet.
            val c = ctrl
            val queueIds: List<String> = if (c != null && c.mediaItemCount > 0) {
                (0 until c.mediaItemCount).map { c.getMediaItemAt(it).mediaId }
            } else emptyList()
            val index = if (c != null && c.mediaItemCount > 0) c.currentMediaItemIndex else -1
            val wantedToPlay = c?.playWhenReady == true || _snapshot.playWhenReady || _snapshot.playing
            val fallback = if (c != null && wantedToPlay && index in queueIds.indices) {
                errorTracker.onError(queueIds, index, repeat)
            } else null
            Log.w(TAG, "playback error: ${error.errorCodeName} at index $index, next=$fallback", error)
            if (c != null && fallback != null) {
                val failedTitle = _library.track(queueIds.getOrNull(index) ?: "")?.title ?: "morceau"
                errorMsg = "« $failedTitle » illisible — morceau suivant."
                c.seekTo(fallback, 0L)
                c.prepare()
                c.play()
            } else if (wantedToPlay && index in queueIds.indices && errorTracker.failedCount >= queueIds.size) {
                errorMsg = "Aucun morceau lisible dans la file."
            } else {
                errorMsg = describeError(error)
            }
            refresh()
            onChanged()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            refresh()
        }
    }

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (released) return
            refresh()
            tickCount++
            if (ctrl?.isPlaying == true && tickCount % 8 == 0) saveSessionNow()
            main.postDelayed(this, TICK_MS)
        }
    }

    init {
        val s = PlaybackQueue.decodeSession(prefs.getString(KEY_SESSION, null))
        sort = TrackSort.fromKey(prefs.getString(KEY_SORT, null))
        repeat = s.repeat
        shuffle = s.shuffle
        loudnessMatch = s.loudnessMatch
        musicPreferred = s.musicPreferred
        savedPositionMs = s.positionMs
        val lib = _library
        baseQueueIds = s.queueIds.filter { lib.track(it) != null }
        savedTrackId = s.queueIds.getOrNull(s.index)?.takeIf { lib.track(it) != null } ?: baseQueueIds.firstOrNull()
        refreshInitial()
        connect()
    }

    // ---------------------------------------------------------------- helpers
    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    private val RepeatMode.exo: Int
        get() = when (this) {
            RepeatMode.OFF -> Player.REPEAT_MODE_OFF
            RepeatMode.ALL -> Player.REPEAT_MODE_ALL
            RepeatMode.ONE -> Player.REPEAT_MODE_ONE
        }

    private fun toMediaItem(track: Track): MediaItem {
        val meta = MediaMetadata.Builder().setTitle(track.title)
        if (track.artist.isNotBlank()) meta.setArtist(track.artist)
        if (track.album.isNotBlank()) meta.setAlbumTitle(track.album)
        val art = track.artworkPath
        if (!art.isNullOrBlank()) {
            val f = File(art)
            if (f.exists()) meta.setArtworkUri(Uri.fromFile(f))
        }
        return MediaItem.Builder().setMediaId(track.id).setUri(track.uri).setMediaMetadata(meta.build()).build()
    }

    private fun refreshInitial() {
        val lib = _library
        val track = savedTrackId?.let { lib.track(it) }
        _snapshot = MusicSnapshot(
            connected = false,
            trackId = track?.id,
            title = track?.title ?: "",
            artist = track?.artist ?: "",
            album = track?.album ?: "",
            artworkPath = track?.artworkPath,
            positionMs = savedPositionMs,
            durationMs = track?.durationMs ?: 0L,
            index = baseQueueIds.indexOf(savedTrackId).coerceAtLeast(0),
            repeat = repeat,
            shuffle = shuffle,
            loudnessMatch = loudnessMatch,
            musicPreferred = musicPreferred,
            importBusy = importBusy,
            importMessage = importMsg,
            sort = sort,
            libraryRevision = libraryRev,
            queueRevision = queueRev,
            queueIds = baseQueueIds,
            formatLabel = MusicEngineBridge.formatLabel,
        )
    }

    /** Rebuilds the volatile snapshot from the MediaController state. Main thread. */
    private fun refresh() {
        val c = ctrl
        val lib0 = _library
        if (c != null) maybeUpdateDuration(c, lib0)
        val lib = _library
        val state = c?.playbackState ?: Player.STATE_IDLE
        val count = c?.mediaItemCount ?: 0
        val item = if (c != null && count > 0) c.currentMediaItem else null
        val trackId = item?.mediaId?.takeIf { lib.track(it) != null }
            ?: savedTrackId?.takeIf { lib.track(it) != null && count == 0 }
        val track = trackId?.let { lib.track(it) }
        val queueIds: List<String> = if (c != null && count > 0) {
            val out = ArrayList<String>(count)
            for (i in 0 until count) out += c.getMediaItemAt(i).mediaId
            out
        } else baseQueueIds
        val index = if (c != null && count > 0) c.currentMediaItemIndex.coerceIn(0, (count - 1).coerceAtLeast(0)) else queueIds.indexOf(trackId).coerceAtLeast(0)
        val pos = if (c != null && count > 0) c.currentPosition.coerceAtLeast(0L) else savedPositionMs
        val durRaw = if (c != null && count > 0) c.duration else C.TIME_UNSET
        val dur = if (durRaw == C.TIME_UNSET || durRaw < 0L) (track?.durationMs ?: 0L) else durRaw
        val stage = MusicEngineBridge.stage
        val next = MusicSnapshot(
            connected = c != null,
            playing = c?.isPlaying == true,
            playWhenReady = c?.playWhenReady == true,
            buffering = state == Player.STATE_BUFFERING,
            ended = state == Player.STATE_ENDED,
            trackId = trackId,
            title = track?.title ?: "",
            artist = track?.artist ?: "",
            album = track?.album ?: "",
            artworkPath = track?.artworkPath,
            positionMs = pos,
            durationMs = dur,
            index = index,
            repeat = repeat,
            shuffle = shuffle,
            loudnessMatch = loudnessMatch,
            musicPreferred = musicPreferred,
            error = errorMsg,
            importBusy = importBusy,
            importMessage = importMsg,
            sort = sort,
            libraryRevision = libraryRev,
            queueRevision = queueRev,
            queueIds = queueIds,
            inputRate = stage?.inputSampleRate ?: 0,
            inputChannels = stage?.inputChannels ?: 0,
            inputFloat = stage?.floatPcm ?: false,
            formatLabel = MusicEngineBridge.formatLabel,
            dspBuffers = MusicEngineBridge.processor?.buffersProcessed ?: 0L,
        )
        _snapshot = next
    }

    /** Learns the real duration from the decoder when the media store had none. Main thread. */
    private fun maybeUpdateDuration(c: MediaController, lib: MusicLibrary) {
        if (c.playbackState == Player.STATE_IDLE || c.mediaItemCount == 0) return
        val id = c.currentMediaItem?.mediaId ?: return
        val t = lib.track(id) ?: return
        val d = c.duration
        if (t.durationMs <= 0L && d > 0L && d != C.TIME_UNSET) {
            _library = MusicLibrary.of(lib.tracks.map { if (it.id == id) it.copy(durationMs = d) else it })
            libraryRev++
            saveLibrarySoon()
        }
    }

    private fun ensureMarkPlayed() {
        val c = ctrl ?: return
        if (!c.isPlaying) return
        val id = c.currentMediaItem?.mediaId ?: return
        if (id == lastMarkedPlayId) return
        lastMarkedPlayId = id
        val lib = _library
        if (lib.track(id) == null) return
        _library = lib.markPlayed(id, System.currentTimeMillis())
        libraryRev++
        saveLibrarySoon()
        onChanged()
    }

    private fun describeError(error: PlaybackException): String = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> "Fichier introuvable ou accès refusé."
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED -> "Format audio non pris en charge ou fichier corrompu."
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
        PlaybackException.ERROR_CODE_DECODING_FAILED -> "Décodeur indisponible pour ce format."
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE -> "Lecture du fichier impossible (E/S)."
        else -> "Lecture impossible (${error.errorCodeName})."
    }

    // ---------------------------------------------------------------- persistence
    private fun saveLibraryNow() {
        librarySaveScheduled = false
        prefs.edit().putString(KEY_LIBRARY, _library.encode()).apply()
    }

    private fun saveLibrarySoon() {
        if (librarySaveScheduled) return
        librarySaveScheduled = true
        main.postDelayed({ if (!released) saveLibraryNow() }, 700)
    }

    private fun saveSessionNow() {
        if (Looper.myLooper() != Looper.getMainLooper()) { onMain { saveSessionNow() }; return }
        val c = ctrl
        val curId = (if (c != null && c.mediaItemCount > 0) c.currentMediaItem?.mediaId else null) ?: savedTrackId
        val pos = (if (c != null && c.mediaItemCount > 0) c.currentPosition else savedPositionMs).coerceAtLeast(0L)
        val idx = baseQueueIds.indexOf(curId).let { if (it < 0) 0 else it }
        val s = PlaybackQueue.SavedSession(baseQueueIds, idx, pos, repeat, shuffle, loudnessMatch, musicPreferred)
        prefs.edit().putString(KEY_SESSION, PlaybackQueue.encodeSession(s)).apply()
    }

    private fun saveSessionSoon() {
        main.postDelayed({ if (!released) saveSessionNow() }, 250)
    }

    // ---------------------------------------------------------------- connection
    private fun connect() {
        if (released || ctrl != null) return
        try {
            val token = SessionToken(context, ComponentName(context, MusicService::class.java))
            val future = MediaController.Builder(context, token)
                .setApplicationLooper(Looper.getMainLooper())
                .setListener(controllerListener)
                .buildAsync()
            ctrlFuture = future
            future.addListener({
                try {
                    val c = future.get()
                    if (released) {
                        c.release()
                        return@addListener
                    }
                    ctrl = c
                    c.addListener(playerListener)
                    c.setShuffleModeEnabled(false)
                    restoreQueueOnConnect(c)
                    main.removeCallbacks(tickRunnable)
                    main.post(tickRunnable)
                    refresh()
                    if (pendingPlay) {
                        pendingPlay = false
                        play()
                    }
                    onChanged()
                } catch (t: Throwable) {
                    Log.w(TAG, "MediaController connection failed", t)
                    if (!released) main.postDelayed({ connect() }, 1500)
                }
            }, directExecutor)
        } catch (t: Throwable) {
            Log.w(TAG, "MediaController build failed", t)
            main.postDelayed({ connect() }, 1500)
        }
    }

    private fun restoreQueueOnConnect(c: MediaController) {
        val lib = _library
        val valid = baseQueueIds.filter { lib.track(it) != null }
        baseQueueIds = valid
        if (valid.isEmpty()) return
        val start = savedTrackId?.takeIf { it in valid } ?: valid.first()
        val plan = PlaybackQueue.plan(valid, start, shuffle, random)
        val items = plan.ids.mapNotNull { id -> lib.track(id)?.let { toMediaItem(it) } }
        c.setShuffleModeEnabled(false)
        c.setRepeatMode(repeat.exo)
        c.setMediaItems(items, plan.index, savedPositionMs.coerceAtLeast(0L))
        errorTracker.reset()
        queueRev++
    }

    // ---------------------------------------------------------------- public commands (any thread)
    fun play() = onMain {
        val c = ctrl
        if (c == null) {
            pendingPlay = true
            if (baseQueueIds.isEmpty() && _library.isEmpty) {
                errorMsg = "Bibliothèque vide : importez des fichiers audio."
                refresh()
                onChanged()
            }
            connect()
            return@onMain
        }
        if (c.mediaItemCount == 0) {
            val lib = _library
            if (lib.isEmpty) {
                errorMsg = "Bibliothèque vide : importez des fichiers audio."
                refresh(); onChanged()
                return@onMain
            }
            val ids = lib.sorted(sort).map { it.id }
            startQueue(c, ids, ids.first())
            return@onMain
        }
        errorMsg = ""
        errorTracker.reset()
        // After the queue ended, Play restarts the whole queue from its first item.
        if (c.playbackState == Player.STATE_ENDED) c.seekTo(0, 0L)
        if (c.playbackState == Player.STATE_IDLE || c.playerError != null) c.prepare()
        c.play()
        refresh(); onChanged()
    }

    fun pause() = onMain {
        ctrl?.pause()
        saveSessionNow()
        refresh(); onChanged()
    }

    fun togglePlayPause() = onMain {
        val c = ctrl
        val active = c != null && (c.isPlaying || (c.playWhenReady && c.playbackState != Player.STATE_ENDED))
        if (active) {
            c?.pause()
            saveSessionNow()
            refresh(); onChanged()
        } else {
            play()
        }
    }

    fun playFrom(ids: List<String>, startId: String) = onMain {
        val lib = _library
        val valid = ids.filter { lib.track(it) != null }.distinct()
        if (valid.isEmpty()) {
            importMsg = "Aucun morceau lisible dans la sélection."
            refresh(); onChanged()
            return@onMain
        }
        val start = if (startId in valid) startId else valid.first()
        val c = ctrl
        if (c == null) {
            baseQueueIds = valid
            queueRev++
            savedTrackId = start
            savedPositionMs = 0L
            pendingPlay = true
            refresh(); onChanged()
            connect()
            return@onMain
        }
        startQueue(c, valid, start)
    }

    private fun startQueue(c: MediaController, ids: List<String>, startId: String, positionMs: Long = 0L) {
        val lib = _library
        baseQueueIds = ids
        val plan = PlaybackQueue.plan(ids, startId, shuffle, random)
        val items = plan.ids.mapNotNull { id -> lib.track(id)?.let { toMediaItem(it) } }
        if (items.isEmpty()) return
        errorMsg = ""
        errorTracker.reset()
        savedTrackId = startId
        savedPositionMs = positionMs.coerceAtLeast(0L)
        lastMarkedPlayId = null
        c.setShuffleModeEnabled(false)
        c.setRepeatMode(repeat.exo)
        c.setMediaItems(items, plan.index, savedPositionMs)
        c.prepare()
        c.play()
        queueRev++
        refresh(); saveSessionNow(); onChanged()
    }

    fun next() = onMain {
        val c = ctrl ?: return@onMain
        val n = c.mediaItemCount
        if (n <= 0) return@onMain
        errorTracker.reset()
        errorMsg = ""
        val idx = c.currentMediaItemIndex.coerceIn(0, n - 1)
        if (repeat == RepeatMode.OFF && idx == n - 1) {
            c.seekTo(idx, 0L)
        } else {
            val target = if (repeat == RepeatMode.ONE) (idx + 1) % n else PlaybackQueue.nextIndex(idx, n, repeat)
            c.seekTo(target, 0L)
        }
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        refresh(); saveSessionSoon(); onChanged()
    }

    fun previous() = onMain {
        val c = ctrl ?: return@onMain
        val n = c.mediaItemCount
        if (n <= 0) return@onMain
        errorTracker.reset()
        errorMsg = ""
        val idx = c.currentMediaItemIndex.coerceIn(0, n - 1)
        val pos = c.currentPosition.coerceAtLeast(0L)
        val target = if (pos > 3000L) idx else PlaybackQueue.previousIndex(idx, n, repeat, pos)
        c.seekTo(target, 0L)
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        refresh(); saveSessionSoon(); onChanged()
    }

    fun seekToFraction(fraction: Float) = onMain {
        val c = ctrl ?: return@onMain
        val dur = c.duration
        if (dur == C.TIME_UNSET || dur <= 0L) return@onMain
        c.seekTo((dur * fraction.toDouble().coerceIn(0.0, 1.0)).toLong())
        refresh(); saveSessionSoon()
    }

    fun seekToMs(ms: Long) = onMain {
        val c = ctrl ?: return@onMain
        val dur = c.duration
        val target = if (dur == C.TIME_UNSET || dur <= 0L) ms.coerceAtLeast(0L) else ms.coerceIn(0L, dur)
        c.seekTo(target)
        refresh(); saveSessionSoon()
    }

    fun cycleRepeat() = onMain { setRepeatInternal(repeat.next()) }

    fun setRepeat(mode: RepeatMode) = onMain { setRepeatInternal(mode) }

    private fun setRepeatInternal(mode: RepeatMode) {
        repeat = mode
        ctrl?.setRepeatMode(mode.exo)
        saveSessionNow(); refresh(); onChanged()
    }

    fun toggleShuffle() = onMain { setShuffleInternal(!shuffle) }

    fun setShuffle(enabled: Boolean) = onMain { setShuffleInternal(enabled) }

    private fun setShuffleInternal(enabled: Boolean) {
        if (enabled == shuffle) return
        shuffle = enabled
        val c = ctrl
        if (c == null || baseQueueIds.isEmpty() || c.mediaItemCount == 0) {
            saveSessionNow(); refresh(); onChanged()
            return
        }
        val lib = _library
        val curId = c.currentMediaItem?.mediaId
        val pos = c.currentPosition.coerceAtLeast(0L)
        val wasPlayWhenReady = c.playWhenReady
        val plan = PlaybackQueue.plan(baseQueueIds, curId, shuffle, random)
        val items = plan.ids.mapNotNull { id -> lib.track(id)?.let { toMediaItem(it) } }
        if (items.isEmpty()) return
        c.setMediaItems(items, plan.index, pos)
        c.prepare()
        if (wasPlayWhenReady) c.play()
        queueRev++
        saveSessionNow(); refresh(); onChanged()
    }

    fun setLoudnessMatch(enabled: Boolean) = onMain {
        if (loudnessMatch == enabled) return@onMain
        loudnessMatch = enabled
        saveSessionNow(); refresh(); onChanged()
    }

    fun setMusicPreferred(enabled: Boolean) = onMain {
        if (musicPreferred == enabled) return@onMain
        musicPreferred = enabled
        saveSessionNow(); refresh(); onChanged()
    }

    fun setSort(next: TrackSort) = onMain {
        if (sort == next) return@onMain
        sort = next
        prefs.edit().putString(KEY_SORT, next.key).apply()
        refresh(); onChanged()
    }

    // ---------------------------------------------------------------- queue management
    fun addToQueue(trackId: String) = onMain {
        val t = _library.track(trackId) ?: return@onMain
        if (baseQueueIds.contains(trackId)) {
            importMsg = "« ${t.title} » est déjà dans la file"
            refresh(); onChanged()
            return@onMain
        }
        baseQueueIds = baseQueueIds + trackId
        queueRev++
        ctrl?.addMediaItem(toMediaItem(t))
        saveSessionSoon(); refresh(); onChanged()
    }

    fun removeFromQueue(index: Int) = onMain {
        val c = ctrl ?: return@onMain
        if (index < 0 || index >= c.mediaItemCount) return@onMain
        val id = c.getMediaItemAt(index).mediaId
        c.removeMediaItem(index)
        errorTracker.forget(id)
        baseQueueIds = baseQueueIds - id
        if (c.mediaItemCount == 0) {
            c.stop()
            c.clearMediaItems()
            savedTrackId = null
            savedPositionMs = 0L
        }
        queueRev++
        saveSessionSoon(); refresh(); onChanged()
    }

    fun clearQueue() = onMain {
        ctrl?.let { c ->
            c.stop()
            c.clearMediaItems()
        }
        baseQueueIds = emptyList()
        savedTrackId = null
        savedPositionMs = 0L
        lastMarkedPlayId = null
        errorTracker.reset()
        errorMsg = ""
        queueRev++
        saveSessionNow(); refresh(); onChanged()
    }

    // ---------------------------------------------------------------- library
    fun importUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        onMain {
            if (importBusy) {
                importMsg = "Import déjà en cours…"
                refresh(); onChanged()
                return@onMain
            }
            importBusy = true
            importMsg = "Analyse de ${uris.size} fichier${if (uris.size > 1) "s" else ""}…"
            refresh(); onChanged()
            importExecutor.execute {
                val added = ArrayList<Track>()
                val errors = ArrayList<String>()
                for (u in uris) {
                    try {
                        resolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    } catch (_: Throwable) {
                        // Not persistable (or already held): the current grant still allows reading now.
                    }
                    val r = reader.read(u)
                    if (r.track != null) added += r.track!! else if (errors.size < 3) errors += (r.error ?: "Fichier ignoré")
                }
                main.post {
                    if (released) return@post
                    importBusy = false
                    if (added.isNotEmpty()) {
                        _library = _library.addAll(added)
                        libraryRev++
                        saveLibraryNow()
                    }
                    val imported = added.size
                    var msg = when {
                        imported == 0 -> "Aucun fichier importé"
                        imported == 1 -> "1 morceau importé"
                        else -> "$imported morceaux importés"
                    }
                    if (errors.isNotEmpty()) {
                        msg += " · ${errors.size + (uris.size - imported - errors.size).coerceAtLeast(0)} ignoré${if (errors.size > 1) "s" else ""} : ${errors.joinToString(" ; ")}"
                    }
                    importMsg = msg
                    refresh(); onChanged()
                }
            }
        }
    }

    fun removeFromLibrary(trackId: String) = onMain {
        val lib = _library
        if (lib.track(trackId) == null) return@onMain
        val c = ctrl
        if (c != null) {
            val hits = ArrayList<Int>()
            for (i in 0 until c.mediaItemCount) if (c.getMediaItemAt(i).mediaId == trackId) hits += i
            for (i in hits.reversed()) if (i < c.mediaItemCount) c.removeMediaItem(i)
            if (c.mediaItemCount == 0) {
                c.stop()
                c.clearMediaItems()
            }
        }
        baseQueueIds = baseQueueIds - trackId
        errorTracker.forget(trackId)
        if (savedTrackId == trackId) savedTrackId = null
        queueRev++
        reader.deleteArtwork(trackId)
        _library = lib.remove(trackId)
        libraryRev++
        saveLibraryNow()
        saveSessionNow()
        refresh(); onChanged()
    }

    /** Library search + sort for the Compose sheet (pure, callable from any thread). */
    fun filtered(query: String, sortBy: TrackSort): List<Track> = _library.search(query, sortBy)

    // ---------------------------------------------------------------- lifecycle
    fun release() {
        onMain {
            released = true
            main.removeCallbacksAndMessages(null)
            try { ctrl?.release() } catch (_: Throwable) {}
            ctrl = null
            importExecutor.shutdownNow()
        }
    }
}
