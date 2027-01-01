package com.sonicsphere.core.stage

/**
 * v0.36 — automatic real-time fallback / re-arm policy for external-source lookahead.
 *
 * V0.35 only watched [LookaheadStatsV035.underrunBlocks]. V0.36 adds independent capture-health
 * signals so a failing capture is detected before/without audible underruns:
 *  - underrun / overflow bursts (existing counters),
 *  - capture stall: pushedSamples stops advancing for 1.5 s while playing,
 *  - future-buffer depletion: buffered future falls below 25 % of the effective delay for 0.6 s,
 *  - flush storm: 3 flushes within 5 s (seek/re-sync instability).
 * Re-arm still needs the cooldown, active playback, and recent capture progress. Pure policy:
 * no I/O, no allocation in update(), fully JVM-testable.
 */
class LookaheadAutoFallbackV036(
    private val cooldownMs: Long = 12_000L,
    private val underrunDelta: Long = 2L,
    private val overflowDelta: Long = 2L,
    private val warmupMs: Long = 2_000L,
    private val stallMs: Long = 1_500L,
    private val depletionMs: Long = 600L,
    private val flushWindowMs: Long = 5_000L,
    private val flushCountTrigger: Int = 3,
) {
    enum class Action { NONE, FALLBACK, REARM }
    var fallbackActive: Boolean = false
        private set
    /** Last trigger ("underruns", "overflow", "capture_stall", "buffer_depletion", "flush_storm", "rearmed"). */
    var reason: String = ""
        private set
    private var fallbackAtMs = 0L
    private var lastUnderruns = 0L
    private var lastOverflows = 0L
    private var lastFlushes = 0L
    private var lastPushed = 0L
    private var lastProgressAtMs = 0L
    private var lowBufferSinceMs = -1L
    private var flushWindowStartMs = -1L
    private var flushWindowCount = 0

    fun reset() {
        fallbackActive = false; reason = ""; fallbackAtMs = 0L
        lastUnderruns = 0L; lastOverflows = 0L; lastFlushes = 0L
        lastPushed = 0L; lastProgressAtMs = 0L; lowBufferSinceMs = -1L
        flushWindowStartMs = -1L; flushWindowCount = 0
    }

    fun update(nowMs: Long, externalSource: Boolean, desiredDelayMs: Int, anyPlaying: Boolean, stats: LookaheadStatsV035, sampleRate: Int): Action {
        if (!externalSource || desiredDelayMs <= 0) {
            fallbackActive = false; fallbackAtMs = 0L; reason = ""
            lastUnderruns = stats.underrunBlocks; lastOverflows = stats.overflowBlocks; lastFlushes = stats.flushCount
            lastPushed = stats.pushedSamples; lastProgressAtMs = nowMs
            lowBufferSinceMs = -1L; flushWindowStartMs = -1L; flushWindowCount = 0
            return Action.NONE
        }
        val delaySamples = desiredDelayMs.toLong() * sampleRate / 1000L
        val warm = stats.pulledSamples > delaySamples + sampleRate.toLong() * warmupMs / 1000L
        if (!warm) {
            lastUnderruns = stats.underrunBlocks; lastOverflows = stats.overflowBlocks; lastFlushes = stats.flushCount
            lastPushed = stats.pushedSamples; lastProgressAtMs = nowMs
            lowBufferSinceMs = -1L; flushWindowStartMs = -1L; flushWindowCount = 0
            return Action.NONE
        }
        // Counter resets (buffer flush/reset) move the reference down, never trigger.
        if (stats.underrunBlocks < lastUnderruns) lastUnderruns = stats.underrunBlocks
        if (stats.overflowBlocks < lastOverflows) lastOverflows = stats.overflowBlocks
        if (stats.flushCount < lastFlushes) { lastFlushes = stats.flushCount; flushWindowCount = 0; flushWindowStartMs = -1L }
        // Capture progress tracking.
        if (stats.pushedSamples != lastPushed) {
            lastPushed = stats.pushedSamples
            lastProgressAtMs = nowMs
        }
        // Flush storm window.
        if (stats.flushCount > lastFlushes) {
            val delta = (stats.flushCount - lastFlushes).toInt()
            lastFlushes = stats.flushCount
            if (flushWindowStartMs < 0L || nowMs - flushWindowStartMs > flushWindowMs) {
                flushWindowStartMs = nowMs; flushWindowCount = delta
            } else flushWindowCount += delta
        }
        // Future-buffer depletion (only while the delay line is active and playing).
        val activeLine = stats.state == "actif" || stats.state == "active"
        val lowThreshold = maxOf(1L, delaySamples / 4L)
        val depletedNow = anyPlaying && activeLine && stats.effectiveDelaySamples > 0 && stats.futureBufferedSamples.toLong() < lowThreshold
        if (depletedNow) { if (lowBufferSinceMs < 0L) lowBufferSinceMs = nowMs }
        else lowBufferSinceMs = -1L

        if (!fallbackActive) {
            var trig = ""
            when {
                stats.underrunBlocks > lastUnderruns + underrunDelta -> trig = "underruns"
                stats.overflowBlocks > lastOverflows + overflowDelta -> trig = "overflow"
                anyPlaying && nowMs - lastProgressAtMs >= stallMs -> trig = "capture_stall"
                lowBufferSinceMs >= 0L && nowMs - lowBufferSinceMs >= depletionMs -> trig = "buffer_depletion"
                flushWindowCount >= flushCountTrigger -> trig = "flush_storm"
            }
            if (trig.isNotEmpty()) {
                fallbackActive = true; fallbackAtMs = nowMs; reason = trig
                lastUnderruns = stats.underrunBlocks; lastOverflows = stats.overflowBlocks
                lowBufferSinceMs = -1L; flushWindowStartMs = -1L; flushWindowCount = 0
                return Action.FALLBACK
            }
        } else {
            // Re-arm: cooldown elapsed, playback active, capture progressed recently, no fresh flush storm.
            val recentProgress = nowMs - lastProgressAtMs < stallMs
            val healthy = recentProgress && flushWindowCount < flushCountTrigger
            if (anyPlaying && healthy && nowMs - fallbackAtMs >= cooldownMs) {
                fallbackActive = false; fallbackAtMs = 0L; reason = "rearmed"
                lastUnderruns = stats.underrunBlocks; lastOverflows = stats.overflowBlocks
                lastFlushes = stats.flushCount; lowBufferSinceMs = -1L; flushWindowStartMs = -1L; flushWindowCount = 0
                return Action.REARM
            }
        }
        return Action.NONE
    }
}
