package com.sonicsphere.core.mix

import com.sonicsphere.core.engine.EffectSpecs
import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.engine.LayerConfig
import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Curve used to crossfade between two MIX scenes. */
enum class TransitionCurve(val label: String) {
    LINEAR("Linéaire"),
    EQUAL_POWER("Puissance constante"),
    S_CURVE("Courbe en S"),
}

/** MIX behaviour presets. They scale dwell time, transition time and randomness. */
enum class MixTempo(val label: String, val dwellScale: Float, val transitionScale: Float, val randomBonus: Float) {
    STABLE("Stable", 1.6f, 1.4f, 0f),
    BALANCED("Équilibré", 1.0f, 1.0f, 0f),
    DYNAMIC("Dynamique", 0.6f, 0.8f, 0.1f),
    EXPERIMENTAL("Expérimental", 0.4f, 0.6f, 0.3f),
}

/** A MIX scene: a named combination of layers. */
data class MixScene(val name: String, val layers: List<LayerConfig>)

/**
 * User configurable rules of the MIX automation.
 *
 * MIX follows these configured rules over time (ordered scenes, tempo,
 * unpredictability). It does not analyse the signal content: that is SMART's job.
 */
data class MixConfig(
    val scenes: List<MixScene> = defaultScenes(),
    val allowedTypes: Set<EffectType> = EffectType.entries.toSet(),
    val forbiddenTypes: Set<EffectType> = emptySet(),
    /** Minimum time spent in a scene before a change is allowed (scaled by tempo). */
    val minDwellMs: Long = 10_000L,
    /** Duration of a crossfade between two scenes (scaled by tempo). */
    val transitionMs: Long = 2_500L,
    val curve: TransitionCurve = TransitionCurve.EQUAL_POWER,
    val intensityMin: Float = 0.55f,
    val intensityMax: Float = 1.0f,
    /** 0..1 probability of choosing a non-sequential scene. */
    val unpredictability: Float = 0.15f,
    val tempo: MixTempo = MixTempo.BALANCED,
    /** Allowed "From>To" transitions (scene names). Empty = all transitions allowed. */
    val allowedTransitions: Set<String> = emptySet(),
    /** When false, MIX stops on the last scene. */
    val loop: Boolean = true,
) {
    companion object {
        fun defaultScenes(): List<MixScene> {
            fun l(id: String, type: EffectType, mix: Float, vararg params: Pair<String, Float>) =
                LayerConfig(id = id, type = type, enabled = true, mix = mix, params = params.toMap())

            return listOf(
                MixScene(
                    "Calme 3D",
                    listOf(
                        l("s3d", EffectType.SPATIAL_3D, 0.55f, "focus" to 0f, "width" to 0.55f, "depth" to 0.2f, "elevation" to 0f, "hrtf" to 0.4f, "stereoKeep" to 0.55f),
                    ),
                ),
                MixScene(
                    "Rythmé 4D",
                    listOf(
                        l("s4d", EffectType.ORBIT_4D, 0.75f, "speed" to 0.14f, "radius" to 0.85f, "depth" to 0.4f, "elevation" to 0.2f, "distance" to 0.3f, "hrtf" to 0.65f, "stereoKeep" to 0.2f, "wobble" to 0.1f),
                        l("bass4d", EffectType.BASS_ENHANCE, 0.3f, "boost" to 3.5f, "harmonics" to 0.25f),
                    ),
                ),
                MixScene(
                    "Refrain 8D",
                    listOf(
                        l("s8d", EffectType.ORBIT_8D, 0.9f, "speed" to 0.21f, "radius" to 1f, "depth" to 0.55f, "elevation" to 0.35f, "distance" to 0.28f, "hrtf" to 0.75f, "stereoKeep" to 0.12f, "wobble" to 0.2f, "rhythm" to 0.3f),
                        l("rev8d", EffectType.REVERB, 0.2f, "room" to 0.74f, "damping" to 0.38f, "width" to 1f, "preDelay" to 24f),
                        l("wide8d", EffectType.STEREO_WIDENING, 0.25f, "width" to 1.35f, "bassMono" to 150f, "protectMono" to 1f),
                    ),
                ),
                MixScene(
                    "Retour calme",
                    listOf(
                        l("s3d_retour", EffectType.SPATIAL_3D, 0.5f, "focus" to 0f, "width" to 0.6f, "depth" to 0.25f, "elevation" to 0f, "hrtf" to 0.45f, "stereoKeep" to 0.5f),
                        l("haas_retour", EffectType.HAAS_SPACE, 0.16f, "delay" to 16f, "mix" to 0.2f),
                    ),
                ),
            )
        }
    }
}

/** Frame produced by [MixEngine.frame]; [layers] is ready to be compiled into EngineParams. */
data class MixFrame(
    val layers: List<LayerConfig>,
    val sceneIndex: Int,
    val sceneName: String,
    val nextSceneName: String?,
    val inTransition: Boolean,
    val transitionProgress: Float,
    val sceneElapsedMs: Long,
    val dwellMs: Long,
    val intensity: Float,
    val locked: Boolean,
    val paused: Boolean,
)

/** Entry of the MIX history. */
data class MixEvent(val timestampMs: Long, val from: String, val to: String, val reason: String)

/**
 * MIX automation engine: deterministic state machine, pure Kotlin, no Android
 * dependency so it can be tested on the JVM with an injected clock and Random.
 *
 * Guarantees:
 *  - crossfades use [MixConfig.curve] and are never shorter than [MIN_TRANSITION_MS];
 *  - a scene always stays at least the dwell time (scaled by tempo) before a change;
 *  - anti-oscillation: the next scene is never identical in content to the current one
 *    and the previous scene is avoided unless no other scene is allowed;
 *  - pause, lock, manual return and history are supported.
 */
class MixEngine(private val random: Random = Random(0x50A1C5L)) {

    companion object {
        const val MIN_TRANSITION_MS = 250L
        const val FAST_TRANSITION_MS = 700L
        const val MAX_SCENES = 12
    }

    var config: MixConfig = MixConfig()
        private set

    private var running = false
    private var paused = false
    private var pausedAtMs = 0L
    private var locked = false

    private var sceneIndex = 0
    private var previousIndex = -1
    private var transitionFrom = -1
    private var transitionTo = -1
    private var transitionStartMs = -1L
    private var currentTransMs = 2_500L
    private var sceneStartMs = 0L
    private var dwellMs = 10_000L

    // Guarded because the UI reads the history while the control thread writes it.
    private val historyLock = Any()
    private val _history = ArrayDeque<MixEvent>()
    val history: List<MixEvent> get() = synchronized(historyLock) { _history.toList() }

    val isRunning: Boolean get() = running
    val isPaused: Boolean get() = paused
    val isLocked: Boolean get() = locked
    val currentSceneIndex: Int get() = sceneIndex

    fun updateConfig(cfg: MixConfig) {
        config = cfg
        computeTiming()
        if (sceneIndex >= cfg.scenes.size) sceneIndex = max(0, cfg.scenes.size - 1)
        if (transitionFrom >= cfg.scenes.size) transitionFrom = -1
        if (transitionTo >= cfg.scenes.size) transitionTo = -1
        if (transitionFrom < 0 || transitionTo < 0) transitionStartMs = -1L
    }

    private fun computeTiming() {
        val tempo = config.tempo
        dwellMs = max(500L, (config.minDwellMs * tempo.dwellScale).toLong())
        currentTransMs = max(MIN_TRANSITION_MS, (config.transitionMs * tempo.transitionScale).toLong())
    }

    /** Starts (or restarts) MIX from [scene] at [nowMs]. */
    fun start(nowMs: Long, scene: Int = 0) {
        computeTiming()
        val n = config.scenes.size
        sceneIndex = if (n == 0) 0 else scene.coerceIn(0, n - 1)
        previousIndex = -1
        transitionFrom = -1; transitionTo = -1; transitionStartMs = -1L
        sceneStartMs = nowMs
        running = true
        paused = false
        locked = false
        addEvent(MixEvent(nowMs, sceneName(sceneIndex), sceneName(sceneIndex), "Démarrage MIX"))
    }

    fun stop() {
        running = false
        paused = false
        locked = false
        transitionFrom = -1; transitionTo = -1; transitionStartMs = -1L
    }

    /** Freezes the animation; the frame is computed as of the pause time. */
    fun pause(nowMs: Long) {
        if (!running || paused) return
        paused = true
        pausedAtMs = nowMs
        addEvent(MixEvent(nowMs, effectiveSceneName(), effectiveSceneName(), "Pause"))
    }

    fun resume(nowMs: Long) {
        if (!running || !paused) return
        val delta = nowMs - pausedAtMs
        sceneStartMs += delta
        if (transitionStartMs >= 0) transitionStartMs += delta
        paused = false
        addEvent(MixEvent(nowMs, effectiveSceneName(), effectiveSceneName(), "Reprise"))
    }

    /** Temporarily locks the current (or incoming) scene until [unlock]. */
    fun lock(nowMs: Long) {
        if (!running) return
        locked = true
        addEvent(MixEvent(nowMs, effectiveSceneName(), effectiveSceneName(), "Verrouillage temporaire"))
    }

    fun unlock(nowMs: Long) {
        if (!running || !locked) return
        locked = false
        if (transitionStartMs < 0) sceneStartMs = nowMs
        addEvent(MixEvent(nowMs, effectiveSceneName(), effectiveSceneName(), "Déverrouillage"))
    }

    /** Manual return: crossfades quickly to [index] regardless of the current phase. */
    fun forceScene(nowMs: Long, index: Int) {
        if (!running || config.scenes.isEmpty()) return
        val n = config.scenes.size
        val target = ((index % n) + n) % n
        val from = effectiveSceneIndex()
        if (target == from) {
            sceneStartMs = nowMs
            return
        }
        transitionFrom = from
        transitionTo = target
        transitionStartMs = nowMs
        currentTransMs = max(MIN_TRANSITION_MS, minOf(FAST_TRANSITION_MS, (config.transitionMs * config.tempo.transitionScale).toLong()))
        addEvent(MixEvent(nowMs, sceneName(from), sceneName(target), "Retour manuel"))
    }

    fun clearHistory() { synchronized(historyLock) { _history.clear() } }

    private fun addEvent(e: MixEvent) {
        synchronized(historyLock) {
            _history.addLast(e)
            while (_history.size > 50) _history.removeFirst()
        }
    }

    private fun sceneName(i: Int): String = config.scenes.getOrNull(i)?.name ?: "—"

    private fun effectiveSceneIndex(): Int = if (transitionStartMs >= 0 && transitionTo >= 0) transitionTo else sceneIndex
    private fun effectiveSceneName(): String = sceneName(effectiveSceneIndex())

    /** Effective time: frozen at pause time while paused. */
    private fun effectiveNow(nowMs: Long): Long = if (paused) pausedAtMs else nowMs

    /**
     * Advances the state machine to [nowMs] (if not paused) and returns the
     * layers to render, already crossfaded and intensity-weighted.
     */
    fun frame(nowMs: Long): MixFrame {
        val scenes = config.scenes
        if (!running || scenes.isEmpty()) {
            return MixFrame(emptyList(), 0, "—", null, false, 0f, 0L, dwellMs, 0f, false, paused)
        }
        val t = effectiveNow(nowMs)
        val maxIdx = scenes.size - 1
        if (sceneIndex > maxIdx) sceneIndex = maxIdx

        // Finish a transition if it is over.
        if (transitionStartMs >= 0 && t - transitionStartMs >= currentTransMs) {
            previousIndex = transitionFrom
            sceneIndex = transitionTo.coerceIn(0, maxIdx)
            sceneStartMs = transitionStartMs + currentTransMs
            transitionStartMs = -1L
            transitionFrom = -1
            transitionTo = -1
        }

        // Start a new transition when the dwell time is over.
        if (transitionStartMs < 0 && !locked && t - sceneStartMs >= dwellMs) {
            val next = chooseNextScene()
            if (next >= 0) {
                transitionFrom = sceneIndex
                transitionTo = next
                transitionStartMs = t
                currentTransMs = max(MIN_TRANSITION_MS, (config.transitionMs * config.tempo.transitionScale).toLong())
                addEvent(MixEvent(t, sceneName(transitionFrom), sceneName(transitionTo), "Transition (${config.tempo.label})"))
            } else {
                // Stay on the last scene (loop = false or no allowed transition).
                sceneStartMs = t - dwellMs
            }
        }

        val minI = minOf(config.intensityMin, config.intensityMax).coerceIn(0f, 1f)
        val maxI = maxOf(config.intensityMin, config.intensityMax).coerceIn(0f, 1f)

        if (transitionStartMs >= 0 && transitionFrom >= 0 && transitionTo >= 0) {
            val raw = ((t - transitionStartMs).toFloat() / currentTransMs).coerceIn(0f, 1f)
            val layers = blendLayers(
                scenes[transitionFrom].layers, scenes[transitionTo].layers,
                raw, config.curve, maxI, minI,
            )
            return MixFrame(
                layers = layers,
                sceneIndex = transitionFrom,
                sceneName = sceneName(transitionFrom),
                nextSceneName = sceneName(transitionTo),
                inTransition = true,
                transitionProgress = raw,
                sceneElapsedMs = t - sceneStartMs,
                dwellMs = dwellMs,
                intensity = maxI + (minI - maxI) * raw,
                locked = locked,
                paused = paused,
            )
        }

        val elapsed = (t - sceneStartMs).coerceAtLeast(0L)
        val progress = (elapsed.toFloat() / dwellMs).coerceIn(0f, 1f)
        // Breathing intensity: smooth rise from min to max over the dwell time.
        val breath = 0.5f - 0.5f * cos(PI.toFloat() * progress)
        val intensity = minI + (maxI - minI) * breath
        val layers = scaleScene(scenes[sceneIndex].layers, intensity)
        return MixFrame(
            layers = layers,
            sceneIndex = sceneIndex,
            sceneName = sceneName(sceneIndex),
            nextSceneName = if (locked) null else sceneName(previewNextScene()),
            inTransition = false,
            transitionProgress = 0f,
            sceneElapsedMs = elapsed,
            dwellMs = dwellMs,
            intensity = intensity,
            locked = locked,
            paused = paused,
        )
    }

    /** Deterministic preview of the next scene (does not touch RNG state). */
    private fun previewNextScene(): Int {
        val n = config.scenes.size
        if (n <= 1) return sceneIndex
        if (!config.loop && sceneIndex + 1 >= n) return sceneIndex
        val sequential = if (config.loop) (sceneIndex + 1) % n else sceneIndex + 1
        return if (sequential > n - 1) sceneIndex else sequential
    }

    private fun chooseNextScene(): Int {
        val scenes = config.scenes
        val n = scenes.size
        if (n <= 1) return -1
        val current = sceneIndex
        val sequential = if (config.loop) (current + 1) % n else current + 1
        if (!config.loop && sequential >= n) return -1

        val allowed = ArrayList<Int>(n)
        for (i in 0 until n) {
            if (i == current) continue
            if (!config.loop && i < sequential) continue
            if (!transitionAllowed(current, i)) continue
            // Anti-oscillation: never switch to a scene with identical effect set.
            if (signature(scenes[i].layers) == signature(scenes[current].layers)) continue
            allowed.add(i)
        }
        if (allowed.isEmpty()) {
            // Fall back to any allowed scene different from current.
            for (i in 0 until n) {
                if (i != current && transitionAllowed(current, i)) allowed.add(i)
            }
        }
        if (allowed.isEmpty()) return -1

        // Avoid returning immediately to the previous scene when another choice exists.
        val withoutPrevious = allowed.filter { it != previousIndex }
        val pool = if (withoutPrevious.isNotEmpty()) withoutPrevious else allowed

        val unpredictability = (config.unpredictability + config.tempo.randomBonus).coerceIn(0f, 1f)
        val sequentialAllowed = sequential in allowed
        if (sequentialAllowed && withoutPrevious.isEmpty() && pool.contains(sequential)) {
            // Only the natural next scene remains.
            return sequential
        }
        if (sequentialAllowed && pool.contains(sequential) && random.nextFloat() >= unpredictability) {
            return sequential
        }
        // Pseudo-random choice among the pool, never the current scene.
        return pool[random.nextInt(pool.size)]
    }

    private fun transitionAllowed(from: Int, to: Int): Boolean {
        if (config.allowedTransitions.isEmpty()) return true
        val key = "${config.scenes[from].name}>${config.scenes[to].name}"
        return key in config.allowedTransitions
    }

    private fun signature(layers: List<LayerConfig>): String =
        layers.filter { it.enabled && it.mix > 0.001f && !isForbidden(it.type) }.map { it.type }.sorted().joinToString(",")

    private fun isForbidden(type: EffectType): Boolean = type in config.forbiddenTypes || type !in config.allowedTypes

    private fun sceneLayers(layers: List<LayerConfig>): List<LayerConfig> =
        layers.filter { it.enabled && it.mix > 0.001f && !isForbidden(it.type) }

    private fun scaleScene(layers: List<LayerConfig>, intensity: Float): List<LayerConfig> {
        val out = ArrayList<LayerConfig>()
        var order = 0
        for (l in sceneLayers(layers)) {
            val mix = (l.mix * intensity).coerceIn(0f, 1f)
            if (mix <= 0.001f) continue
            out.add(l.copy(id = "mix_${l.type.name.lowercase()}", mix = mix, order = order++))
        }
        return out
    }

    /**
     * Blends two scenes. [raw] is the linear progress 0..1; [curve] shapes the
     * fade. Common effect types interpolate their parameters; types present in
     * only one scene fade out or in (equal-power sine/cosine or linear/S-curve).
     */
    internal fun blendLayers(
        a: List<LayerConfig>,
        b: List<LayerConfig>,
        raw: Float,
        curve: TransitionCurve,
        intensityA: Float,
        intensityB: Float,
    ): List<LayerConfig> {
        val t = raw.coerceIn(0f, 1f)
        val fadeOut: Float
        val fadeIn: Float
        when (curve) {
            TransitionCurve.LINEAR -> { fadeOut = 1f - t; fadeIn = t }
            TransitionCurve.EQUAL_POWER -> {
                val ang = t * (PI.toFloat() / 2f)
                fadeOut = cos(ang); fadeIn = sin(ang)
            }
            TransitionCurve.S_CURVE -> {
                val s = t * t * (3f - 2f * t)
                fadeOut = 1f - s; fadeIn = s
            }
        }
        val mapA = LinkedHashMap<EffectType, LayerConfig>()
        for (l in sceneLayers(a)) if (!mapA.containsKey(l.type) || l.mix > mapA[l.type]!!.mix) mapA[l.type] = l
        val mapB = LinkedHashMap<EffectType, LayerConfig>()
        for (l in sceneLayers(b)) if (!mapB.containsKey(l.type) || l.mix > mapB[l.type]!!.mix) mapB[l.type] = l

        val types = LinkedHashSet<EffectType>()
        types.addAll(mapA.keys)
        types.addAll(mapB.keys)
        val out = ArrayList<LayerConfig>(types.size)
        var order = 0
        for (type in types) {
            val la = mapA[type]
            val lb = mapB[type]
            val mix: Float
            val gainDb: Float
            val params: Map<String, Float>
            if (la != null && lb != null) {
                mix = la.mix * intensityA * fadeOut + lb.mix * intensityB * fadeIn
                gainDb = la.gainDb * fadeOut + lb.gainDb * fadeIn
                val keys = LinkedHashSet<String>()
                keys.addAll(EffectSpecs.specsFor(type).map { it.key })
                keys.addAll(la.params.keys); keys.addAll(lb.params.keys)
                val p = LinkedHashMap<String, Float>()
                for (k in keys) {
                    val va = la.params[k] ?: lb.params[k] ?: EffectSpecs.defaultFor(type, k)
                    val vb = lb.params[k] ?: la.params[k] ?: EffectSpecs.defaultFor(type, k)
                    p[k] = va + (vb - va) * fadeIn
                }
                params = p
            } else if (la != null) {
                mix = la.mix * intensityA * fadeOut
                gainDb = la.gainDb
                params = la.params
            } else {
                mix = lb!!.mix * intensityB * fadeIn
                gainDb = lb.gainDb
                params = lb.params
            }
            if (mix <= 0.0015f) continue
            out.add(
                LayerConfig(
                    id = "mix_${type.name.lowercase()}",
                    type = type,
                    enabled = true,
                    mix = mix.coerceIn(0f, 1f),
                    gainDb = gainDb.coerceIn(-24f, 12f),
                    params = EffectSpecs.sanitize(type, params),
                    order = order++,
                )
            )
        }
        return out
    }
}
