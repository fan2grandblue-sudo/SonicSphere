package com.sonicsphere.core.stage

import com.sonicsphere.core.smart.AnalysisMetrics
import kotlin.math.abs
import kotlin.math.max

/** Snapshot of the v0.23 musical event detector, computed on the control thread. */
data class DetectorSnapshot(
    val timestampMs: Long,
    val valid: Boolean,
    val silence: Boolean,
    val clipping: Boolean,
    val energy: Float,
    val flux: Float,
    val brightness: Float,
    val density: Float,
    val voice: Boolean,
    val width: Float,
    val rmsDb: Float,
    val shortDb: Float,
    val baseDb: Float,
    val fluxRatio: Float,
    /** Last event raised by the detector (carried until the next one). */
    val event: StageEvent = StageEvent.NONE,
    val eventConfidence: Float = 0f,
    val eventSerial: Long = 0L,
    val eventAtMs: Long = 0L,
    val eventLatencyMs: Int = -1,
    val eventReason: String = "",
    /** Sustained rise state (used by the director to grow a build and fire a riser). */
    val rising: Boolean = false,
    val risingForMs: Long = 0L,
    val risingStartMs: Long = 0L,
    /** Sustained step: last ~0.4 s average minus the ~0.4-1.2 s average before it (dB). */
    val stepDb: Float = 0f,
    val transient: Boolean = false,
    /** Break state (music dropped and has not recovered yet). */
    val inBreak: Boolean = false,
    val breakForMs: Long = 0L,
    val lastCutAtMs: Long = Long.MIN_VALUE / 4,
)

/**
 * v0.23 — reactive musical event detector (control thread only, deterministic, no clock-driven
 * effect). It turns the existing [AnalysisMetrics] into time-windowed indices with adaptive
 * thresholds, hysteresis, confirmation and per-event confidence:
 *
 *  - RISE: short-term energy rising over the 3 s baseline with flux / brightness support,
 *    confirmed after 0.6 s (no false positive on a single transient);
 *  - DROP: sudden energy jump (>= 4 dB over the 3 s baseline) with flux / transient support;
 *  - BREAK: sustained energy drop (>= 3.2 dB under the baseline) above the silence floor.
 *    A digital silence, a player pause or a quiet passage are NOT a break;
 *  - RESUME: recovery after a detected break (>= 2 dB above the break minimum, near the
 *    pre-break level), or return from a musical silence;
 *  - CUT: abrupt energy or spectral change between two consecutive analysis hops, with a
 *    flux surge. Alternation is handled by the director;
 *  - PHRASE_END: falling short-term energy with novelty support after a stable phrase;
 *  - ACCENT: isolated rhythmic transient when no structural event dominates;
 *  - TRANSITION: confirmed section change;
 *  - VOICE_IN / VOICE_OUT and WIDTH_CHANGE: slow voice-band and stereo-width changes.
 *
 * Honest limits: these are explicit DSP heuristics with confidence, not a structural ground
 * truth. Uncertainty yields no event (the director then stays in NO_OP).
 */
class MusicEventDetectorV023(private val tickHintMs: Long = 50L) {
    private class Sample(val t: Long, val rms: Float, val flux: Float, val high: Float, val side: Float, val voice: Float)

    private val capacity = 128
    private val ring = arrayOfNulls<Sample>(capacity)
    private var head = 0
    private var count = 0

    private var hadSignal = false
    private var wasSilent = true
    private var silenceEmitted = false

    private var riseStartMs = 0L
    private var riseActive = false
    private var riseConfirmed = false
    private var inBreak = false
    private var breakStartMs = 0L
    private var breakPreDb = -30f
    private var breakMinDb = 0f
    private var breakConfirmed = false
    private var breakCandidateAtMs = 0L

    private var lastSerial = 0L
    private var lastEvent = StageEvent.NONE
    private var lastConfidence = 0f
    private var lastEventAtMs = 0L
    private var lastLatencyMs = -1
    private var lastReason = ""
    private var lastEventByType = LongArray(StageEvent.entries.size) { Long.MIN_VALUE / 4 }
    private var lastCutAtMs = Long.MIN_VALUE / 4
    private var lastPhraseEndAtMs = Long.MIN_VALUE / 4
    private var lastVoiceInAtMs = Long.MIN_VALUE / 4
    // CUT / DROP need a SUSTAINED change: a single drum hit is never a cut.
    private var cutArmed = false
    private var cutOnsetMs = -1L
    private var dropOnsetMs = -1L
    // A structural event owns the stage for a short while: no CUT right after it, no DROP right after a BREAK/RESUME/RISE.
    private var cutBlockedUntilMs = 0L
    private var dropBlockedUntilMs = 0L
    // After a confirmed cut the new level must settle before a new abrupt observation can arm.
    private var cutArmBlockedUntilMs = 0L
    private var firstValidMs = -1L

    private var lastSection = ""
    private var sectionChangedAtMs = -1L
    private var voiceSmoothed = 0f
    private var voiceBelowSinceMs = -1L
    private var voiceAboveSinceMs = -1L
    private var voiceState = false

    fun reset() {
        ring.fill(null); head = 0; count = 0
        hadSignal = false; wasSilent = true; silenceEmitted = false
        riseStartMs = 0L; riseActive = false; riseConfirmed = false
        inBreak = false; breakStartMs = 0L; breakConfirmed = false
        lastSerial = 0L; lastEvent = StageEvent.NONE; lastConfidence = 0f; lastEventAtMs = 0L
        lastLatencyMs = -1; lastReason = ""
        lastEventByType.fill(Long.MIN_VALUE / 4)
        lastCutAtMs = Long.MIN_VALUE / 4; lastPhraseEndAtMs = Long.MIN_VALUE / 4; lastVoiceInAtMs = Long.MIN_VALUE / 4
        cutArmed = false; cutOnsetMs = -1L; dropOnsetMs = -1L
        cutBlockedUntilMs = 0L; dropBlockedUntilMs = 0L; cutArmBlockedUntilMs = 0L; firstValidMs = -1L
        lastSection = ""; sectionChangedAtMs = -1L
        voiceSmoothed = 0f; voiceBelowSinceMs = -1L; voiceAboveSinceMs = -1L; voiceState = false
    }

    private fun push(s: Sample) {
        ring[head] = s
        head = (head + 1) % capacity
        if (count < capacity) count++
    }

    private fun avgRms(fromAgoMs: Long, toAgoMs: Long, now: Long): Float =
        avg(now, fromAgoMs, toAgoMs) { it.rms }

    private fun avg(now: Long, fromAgoMs: Long, toAgoMs: Long, f: (Sample) -> Float): Float {
        var sum = 0f; var n = 0
        for (k in 0 until count) {
            val s = ring[k] ?: continue
            val age = now - s.t
            if (age in fromAgoMs..toAgoMs) { sum += f(s); n++ }
        }
        return if (n > 0) sum / n else Float.NaN
    }

    private fun clamp(v: Float): Float = if (v.isFinite()) v.coerceIn(0f, 1f) else 0f

    private fun emit(event: StageEvent, now: Long, confidence: Float, latencyMs: Int, reason: String) {
        lastSerial++
        lastEvent = event
        lastConfidence = clamp(confidence)
        lastEventAtMs = now
        lastLatencyMs = latencyMs.coerceAtLeast(0)
        lastReason = reason
        lastEventByType[event.ordinal] = now
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    fun update(m: AnalysisMetrics, section: String, sectionConfidence: Float, nowMs: Long): DetectorSnapshot {
        val silence = m.silenceMs >= 1500L || m.rmsDb < -55f
        val clipping = m.clipping || m.peak >= 0.999f
        val valid = m.valid && !silence && !clipping
        val energy = clamp((m.rmsDb + 42f) / 32f)
        val density = clamp(m.midRatio + m.highRatio)
        val brightness = clamp(m.highRatio * 2.4f + m.airRatio * 2.0f)
        val width = clamp((m.sideMidRatio.coerceAtLeast(0f)) * 3.0f)
        val voice = m.voiceScore

        // -------- invalid / silence / clipping
        if (!valid) {
            if (silence && hadSignal && !silenceEmitted) {
                emit(StageEvent.SILENCE, nowMs, 0.95f, 120, "Silence musical ou pause : le moteur s'arrête (aucun ajout, aucune texture)")
                silenceEmitted = true
            } else if (!silence) {
                lastEvent = StageEvent.NONE; lastConfidence = 0f; lastLatencyMs = -1; lastReason = ""
            }
            riseActive = false; riseConfirmed = false
            inBreak = false; breakConfirmed = false
            cutArmed = false; cutOnsetMs = -1L; dropOnsetMs = -1L
            cutBlockedUntilMs = 0L; dropBlockedUntilMs = 0L; cutArmBlockedUntilMs = 0L; firstValidMs = -1L
            wasSilent = silence || wasSilent
            if (clipping) lastReason = "Signal saturé : aucune décision"
            return DetectorSnapshot(
                timestampMs = nowMs, valid = false, silence = silence, clipping = clipping,
                energy = energy, flux = 0f, brightness = brightness, density = density, voice = voiceState, width = width,
                rmsDb = m.rmsDb, shortDb = m.rmsDb, baseDb = m.rmsDb, fluxRatio = 1f,
                event = lastEvent, eventConfidence = lastConfidence, eventSerial = lastSerial,
                eventAtMs = lastEventAtMs, eventLatencyMs = lastLatencyMs, eventReason = lastReason,
                rising = false, risingForMs = 0L, risingStartMs = 0L, inBreak = false, breakForMs = 0L, lastCutAtMs = lastCutAtMs, stepDb = 0f, transient = m.transient,
            )
        }

        val previous = if (count > 0) ring[(head - 1 + capacity) % capacity] else null
        push(Sample(nowMs, m.rmsDb, m.spectralFlux, m.highRatio, m.sideMidRatio.coerceAtLeast(0f), voice))
        if (firstValidMs < 0L) firstValidMs = nowMs
        // Adaptive baselines need time: no structural verdict on the first hops of a track.
        val historyMs = nowMs - firstValidMs

        // -------- time-windowed baselines
        val prevRms = previous?.rms ?: m.rmsDb
        val prevHigh = previous?.high ?: m.highRatio
        val shortDb = avgRms(0L, 420L, nowMs).let { if (it.isNaN()) m.rmsDb else it }
        val midDb = avgRms(420L, 1_200L, nowMs).let { if (it.isNaN()) shortDb else it }
        val base3 = avgRms(1_000L, 3_200L, nowMs).let { if (it.isNaN()) midDb else it }
        val baseDb = max(base3, midDb * 0.35f + base3 * 0.65f)
        val fluxAvg = avg(nowMs, 0L, 3_000L) { it.flux }.let { if (it.isNaN()) m.spectralFlux else it }
        val fluxRatio = m.spectralFlux / max(fluxAvg, 0.012f)
        val highAvg = avg(nowMs, 0L, 1_500L) { it.high }.let { if (it.isNaN()) m.highRatio else it }
        val deltaInstant = m.rmsDb - prevRms
        val deltaShort = shortDb - baseDb
        // Sustained step: last ~0.4 s average versus the ~0.4-1.2 s average before it.
        // A single drum hit raises rmsDb for one hop but barely moves the 0.4 s average.
        val stepDb = shortDb - midDb
        val cutAbruptNow = ((abs(deltaInstant) >= 4.0f && (m.transient || fluxRatio >= 1.35f)) ||
            (fluxRatio >= 2.5f && abs(deltaInstant) >= 2.0f) ||
            (abs(m.highRatio - prevHigh) >= 0.14f && fluxRatio >= 1.8f && abs(deltaInstant) >= 1.5f)) && m.rmsDb > -42f
        if (cutAbruptNow && !cutArmed && historyMs >= 1_200L && nowMs >= cutArmBlockedUntilMs) { cutArmed = true; cutOnsetMs = previous?.t ?: nowMs }
        val dropAbruptNow = deltaInstant >= 4.0f && (m.transient || fluxRatio >= 1.7f)
        if (dropAbruptNow && dropOnsetMs < 0L) dropOnsetMs = previous?.t ?: nowMs

        // -------- voice state (slow hysteresis)
        voiceSmoothed += (voice - voiceSmoothed) * 0.25f
        if (voiceSmoothed < 0.30f) { if (voiceBelowSinceMs < 0) voiceBelowSinceMs = nowMs; voiceAboveSinceMs = -1L } else if (voiceSmoothed > 0.44f) { if (voiceAboveSinceMs < 0) voiceAboveSinceMs = nowMs; voiceBelowSinceMs = -1L }
        var pendingVoice: StageEvent? = null
        if (!voiceState && voiceAboveSinceMs > 0 && nowMs - voiceAboveSinceMs >= 450L) {
            voiceState = true; pendingVoice = StageEvent.VOICE_IN
        } else if (voiceState && voiceBelowSinceMs > 0 && nowMs - voiceBelowSinceMs >= 700L) {
            voiceState = false; pendingVoice = StageEvent.VOICE_OUT
        }

        // -------- rise / build state
        val risingNow = shortDb > baseDb + 0.8f && shortDb - midDb > 0.25f &&
            (fluxRatio > 1.02f || m.highRatio > highAvg + 0.008f) && m.rmsDb > -40f
        if (risingNow) {
            if (!riseActive) { riseActive = true; riseStartMs = nowMs; riseConfirmed = false }
        } else if (riseActive && shortDb < baseDb + 0.2f) {
            riseActive = false; riseConfirmed = false
        }
        val riseFor = if (riseActive) nowMs - riseStartMs else 0L
        var candidate: StageEvent? = null
        var candidateConf = 0f
        var candidateLatency = 0
        var candidateReason = ""

        // -------- drop: sudden jump above baseline (not a resume from a break)
        val dropJump = m.rmsDb - baseDb
        val dropCooldownOk = nowMs - lastEventByType[StageEvent.DROP.ordinal] >= 1_400L
        val nearRise = riseActive || riseConfirmed || nowMs - lastEventByType[StageEvent.RISE.ordinal] < 6_000L
        // A drop is a SUDDEN jump that also holds (stepDb >= 2.5 dB): a slow crescendo under a snare roll never qualifies.
        val dropByJump = dropJump >= 4.0f && stepDb >= 2.5f && (m.transient || fluxRatio >= 1.7f || nearRise)
        val dropByBurst = deltaInstant >= 4.5f && stepDb >= 2.5f && fluxRatio >= 1.8f && nowMs - lastEventByType[StageEvent.CUT.ordinal] > 300L
        if (dropCooldownOk && nowMs >= dropBlockedUntilMs && historyMs >= 2_000L && (dropByJump || dropByBurst) && (nearRise || dropJump >= 5.5f) && !inBreak) {
            candidate = StageEvent.DROP
            candidateConf = clamp(0.50f + 0.06f * dropJump + 0.10f * (fluxRatio - 1f) + if (nearRise) 0.12f else 0f)
            candidateLatency = (nowMs - (if (dropOnsetMs >= 0L) dropOnsetMs else (previous?.t ?: nowMs))).toInt().coerceAtLeast(0)
            candidateReason = "Saut d'énergie brutal " + fmt1(dropJump) + " dB au-dessus de la base 3 s, tenu (+" + fmt1(stepDb) + " dB), flux ×" + fmt1(fluxRatio) +
                (if (nearRise) ", après une montée confirmée" else "")
        } else if (!inBreak && nowMs - lastEventByType[StageEvent.BREAK.ordinal] > 1_500L && nowMs - lastCutAtMs >= 1_500L) {
            // -------- break: sustained drop under the baseline, above the silence floor
            // A break is a FAST fall that stays low (not a slow fade-out): the last 0.4 s are at least 2 dB under
            // the 0.4-0.8 s before, and no spectral event dominates at the entry. The low level must then HOLD
            // for 380 ms (hysteresis): the entry guards are not re-evaluated during the confirmation.
            val beforeFallDb = avgRms(420L, 840L, nowMs).let { if (it.isNaN()) shortDb else it }
            val lowLevel = historyMs >= 2_000L && baseDb > -38f && shortDb <= baseDb - 3.2f && shortDb > -50f
            if (lowLevel) {
                if (breakCandidateAtMs == 0L && shortDb - beforeFallDb <= -2.0f && m.spectralFlux < fluxAvg * 1.6f) {
                    breakCandidateAtMs = nowMs; breakPreDb = baseDb; breakMinDb = shortDb
                }
                if (breakCandidateAtMs != 0L) {
                    breakMinDb = kotlin.math.min(breakMinDb, shortDb)
                    val levelThen = avgRms(180L, 340L, nowMs).let { if (it.isNaN()) shortDb else it }
                    val settled = kotlin.math.abs(shortDb - levelThen) <= 2.5f
                    // 650 ms of held low level: long enough to tell a break from a fade-out, short enough to stay in sync.
                    if (!breakConfirmed && settled && nowMs - breakCandidateAtMs >= 650L) {
                        inBreak = true; breakConfirmed = true; breakStartMs = breakCandidateAtMs
                        candidate = StageEvent.BREAK
                        candidateConf = clamp(0.45f + 0.05f * (breakPreDb - shortDb) + 0.08f * (1f - energy))
                        candidateLatency = (nowMs - breakCandidateAtMs).toInt().coerceAtLeast(0)
                        candidateReason = "Baisse soutenue de " + fmt1(breakPreDb - shortDb) + " dB sous la base (niveau " + fmt1(shortDb) + " dBFS) : respiration musicale, pas un silence numérique"
                    }
                }
            } else {
                breakCandidateAtMs = 0L
            }
        }
        // -------- resume after a confirmed break
        if (inBreak) {
            breakMinDb = kotlin.math.min(breakMinDb, shortDb)
            val recovered = shortDb >= breakPreDb - 2.2f && shortDb - breakMinDb >= 2.0f
            if (recovered) {
                inBreak = false; breakCandidateAtMs = 0L
                candidate = StageEvent.RESUME
                candidateConf = clamp(0.45f + 0.06f * (shortDb - breakMinDb) + 0.10f * clamp(fluxRatio - 1f))
                candidateLatency = (nowMs - (previous?.t ?: nowMs)).toInt().coerceAtLeast(0)
                candidateReason = "Reprise après respiration : +" + fmt1(shortDb - breakMinDb) + " dB au-dessus du creux, niveau retrouvé à " + fmt1(shortDb) + " dBFS"
            } else if (nowMs - breakStartMs > 25_000L) {
                inBreak = false; breakCandidateAtMs = 0L
            }
        }
        // -------- cut: an abrupt jump is OBSERVED, then CONFIRMED only if the new level holds
        // (|shortDb - midDb| >= 2.5 dB). A kick or a staccato note never becomes a cut.
        val cutCooldownOk = nowMs - lastCutAtMs >= 160L
        val fallingIntoBreak = stepDb <= -2.5f && shortDb <= baseDb - 3.2f && shortDb > -50f && baseDb > -38f
        if (candidate == null && cutCooldownOk && historyMs >= 1_200L && nowMs >= cutBlockedUntilMs && cutArmed && !fallingIntoBreak && !inBreak && abs(stepDb) >= 2.5f && nowMs - cutOnsetMs in 0L..1_000L &&
            nowMs - lastEventByType[StageEvent.DROP.ordinal] > 300L && m.rmsDb > -42f) {
            candidate = StageEvent.CUT
            candidateConf = clamp(0.36f + 0.06f * abs(stepDb) + 0.10f * clamp(fluxRatio - 1.2f))
            candidateLatency = (nowMs - cutOnsetMs).toInt().coerceAtLeast(0)
            candidateReason = "Rupture brutale confirmée : " + (if (stepDb >= 0f) "+" else "") + fmt1(stepDb) + " dB tenus entre deux hops, flux ×" + fmt1(fluxRatio)
        }

        // -------- rise event (confirmed sustained rise), after stronger events
        if (candidate == null && risingNow && !inBreak && !riseConfirmed && riseFor >= 600L && historyMs >= 900L &&
            nowMs - lastEventByType[StageEvent.RISE.ordinal] >= 3_000L && nowMs - lastEventByType[StageEvent.CUT.ordinal] >= 350L &&
            nowMs - lastEventByType[StageEvent.DROP.ordinal] >= 4_000L && nowMs - lastEventByType[StageEvent.RESUME.ordinal] >= 3_000L &&
            nowMs - lastEventByType[StageEvent.BREAK.ordinal] >= 2_000L) {
            riseConfirmed = true
            candidate = StageEvent.RISE
            candidateConf = clamp(0.38f + 0.07f * deltaShort + 0.08f * (fluxRatio - 1f) + 0.08f * riseFor / 600f)
            candidateLatency = riseFor.toInt()
            candidateReason = "Montée confirmée : +" + fmt1(deltaShort) + " dB au-dessus de la base, flux ×" + fmt1(fluxRatio) + ", tendance soutenue depuis " + (riseFor / 100L) / 10f + " s"
        }

        // -------- phrase end: falling energy after a stable phrase with novelty
        // Never on an abrupt drop (cut / break in progress): a phrase ends softly, it does not step down.
        if (candidate == null && !risingNow && !inBreak && !cutArmed && deltaInstant > -2.6f && nowMs - lastPhraseEndAtMs >= 3_500L &&
            nowMs - lastEventAtMs >= 2_200L && baseDb - shortDb >= 1.4f && shortDb > -46f && fluxRatio >= 0.90f &&
            m.rmsDb <= midDb - 0.4f) {
            candidate = StageEvent.PHRASE_END
            candidateConf = clamp(0.34f + 0.06f * (baseDb - shortDb) + 0.06f * clamp(fluxRatio - 0.9f))
            candidateLatency = (nowMs - (previous?.t ?: nowMs)).toInt().coerceAtLeast(0)
            candidateReason = "Fin de phrase estimée : énergie -" + fmt1(baseDb - shortDb) + " dB sous la base, flux encore présent ×" + fmt1(fluxRatio)
        }

        // -------- accent: isolated transient
        // Isolated accent only: a dense groove (percussiveness > 0.50) is the music's own rhythm, not an accent to stage.
        if (candidate == null && m.transient && !risingNow && !inBreak && !cutArmed && m.rmsDb > -34f && m.percussiveness <= 0.50f &&
            m.onsetRateHz <= 2.5f &&
            nowMs - lastEventByType[StageEvent.ACCENT.ordinal] >= 900L && nowMs - lastEventByType[StageEvent.CUT.ordinal] >= 220L) {
            candidate = StageEvent.ACCENT
            candidateConf = clamp(0.32f + 0.25f * m.percussiveness + 0.12f * clamp(fluxRatio - 1f))
            candidateLatency = tickHintMs.toInt()
            candidateReason = "Accent rythmique isolé (transitoire, percussion " + (m.percussiveness * 100).toInt() + " %)"
        }

        // -------- section transition
        val secUsable = section.isNotBlank() && section != "UNKNOWN" && sectionConfidence >= 0.35f
        if (secUsable && section != lastSection) {
            val previousSection = lastSection
            lastSection = section
            if (previousSection.isNotBlank() && previousSection != "UNKNOWN" && candidate == null &&
                nowMs - lastEventByType[StageEvent.TRANSITION.ordinal] >= 1_500L) {
                sectionChangedAtMs = nowMs
                candidate = StageEvent.TRANSITION
                candidateConf = clamp(0.40f + 0.35f * sectionConfidence)
                candidateLatency = tickHintMs.toInt()
                candidateReason = "Changement de section confirmé : $previousSection → $section (confiance " + (sectionConfidence * 100).toInt() + " %)"
            }
        }

        // -------- voice and width changes (lowest priority)
        if (candidate == null && pendingVoice != null && nowMs - lastVoiceInAtMs >= 1_200L && nowMs - lastPhraseEndAtMs >= 800L) {
            candidate = pendingVoice
            candidateConf = 0.40f
            candidateLatency = tickHintMs.toInt()
            candidateReason = if (pendingVoice == StageEvent.VOICE_IN) "Apparition de voix estimée (bande 300–3 400 Hz stable)" else "Disparition de voix estimée : passage instrumental"
            if (pendingVoice == StageEvent.VOICE_IN) lastVoiceInAtMs = nowMs
        }
        if (candidate == null) {
            val recentSide = avg(nowMs, 0L, 420L) { it.side }.let { if (it.isNaN()) m.sideMidRatio else it }
            val oldSide = avg(nowMs, 700L, 2_600L) { it.side }
            if (!oldSide.isNaN() && abs(recentSide - oldSide) >= 0.11f && nowMs - lastEventByType[StageEvent.WIDTH_CHANGE.ordinal] >= 1_800L &&
                nowMs - lastEventAtMs >= 900L) {
                candidate = StageEvent.WIDTH_CHANGE
                candidateConf = clamp(0.30f + 0.5f * abs(recentSide - oldSide))
                candidateLatency = 420
                candidateReason = "Changement de largeur stéréo estimé (" + (if (recentSide > oldSide) "ouverture" else "resserrement") + " de " + fmt1((recentSide - oldSide) * 100f) + " points de ratio side/mid)"
            }
        }

        if (candidate != null) {
            emit(candidate, nowMs, candidateConf, candidateLatency, candidateReason)
            if (candidate == StageEvent.CUT) { lastCutAtMs = nowMs; lastEventByType[StageEvent.CUT.ordinal] = nowMs; cutArmBlockedUntilMs = nowMs + 600L }
            if (candidate == StageEvent.PHRASE_END) lastPhraseEndAtMs = nowMs
            // Any decided event consumes the pending abrupt observation (no double staging).
            cutArmed = false; cutOnsetMs = -1L
            if (candidate == StageEvent.CUT) {
                dropBlockedUntilMs = nowMs + 600L
            } else {
                cutBlockedUntilMs = nowMs + 1_000L
                if (candidate == StageEvent.DROP) { dropOnsetMs = nowMs; dropBlockedUntilMs = nowMs + 2_500L }
                if (candidate == StageEvent.BREAK || candidate == StageEvent.RESUME) dropBlockedUntilMs = nowMs + 1_500L
                if (candidate == StageEvent.RISE) dropBlockedUntilMs = nowMs + 400L // the drop of a build may land right after the riser
            }
        } else if (lastEvent != StageEvent.NONE && nowMs - lastEventAtMs > 3_000L) {
            // Carry the last event label for 3 s in diagnostics, then return to NONE.
            lastEvent = StageEvent.NONE; lastConfidence = 0f; lastLatencyMs = -1; lastReason = ""
        }

        if (cutArmed && nowMs - cutOnsetMs > 1_000L) { cutArmed = false; cutOnsetMs = -1L }
        if (dropOnsetMs >= 0L && nowMs - dropOnsetMs > 900L) dropOnsetMs = -1L
        wasSilent = false; hadSignal = true; silenceEmitted = false
        return DetectorSnapshot(
            timestampMs = nowMs, valid = true, silence = false, clipping = false,
            energy = energy, flux = fluxRatio, brightness = brightness, density = density,
            voice = voiceState, width = width, rmsDb = m.rmsDb, shortDb = shortDb, baseDb = baseDb, fluxRatio = fluxRatio,
            event = lastEvent, eventConfidence = lastConfidence, eventSerial = lastSerial,
            eventAtMs = lastEventAtMs, eventLatencyMs = lastLatencyMs, eventReason = lastReason,
            rising = risingNow, risingForMs = riseFor, risingStartMs = riseStartMs,
            inBreak = inBreak, breakForMs = if (inBreak) nowMs - breakStartMs else 0L, lastCutAtMs = lastCutAtMs, stepDb = stepDb, transient = m.transient,
        )
    }

    private fun fmt1(v: Float): String = String.format(java.util.Locale.US, "%.1f", v)
}
