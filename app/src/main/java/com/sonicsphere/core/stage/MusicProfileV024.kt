package com.sonicsphere.core.stage

import com.sonicsphere.core.smart.AnalysisMetrics
import kotlin.math.abs

/**
 * v0.24 — local music profile analyzer (control thread only, never called from the audio thread).
 *
 * Estimates the musical environment from the existing SMART analysis metrics only (RMS, energy,
 * flux, transient density, spectrum, width, dynamics, sub-bass) and from the Voice Anchor state.
 * It never identifies a title or an artist: it produces a coarse family ([MusicProfile]) used to
 * accept or refuse stage sounds. Features are smoothed (~1.3 s EMA), the profile is confirmed by a
 * short hysteresis so a single beat never flips it, and every decision carries a readable reason.
 *
 * Honest limit: the 8 v0.21 real excerpts measured with these features show very close spectral
 * shapes (calm piano, melancholic piano, epic orchestra, choir all have low/mid dominated spectra).
 * The analyzer separates broad families (electronic / orchestral / acoustic calm / rock / ambient)
 * at best effort; the reason string always exposes the measured features so the choice stays
 * explainable. A wide, dense, loud mix can legitimately look "electronic" to this analyzer.
 */
class MusicProfileAnalyzerV024 {
    companion object {
        const val SWITCH_HOLD_MS = 700L
        const val OBSERVATION_TICKS = 3
        const val EMA = 0.055f
        /** Minimum best score: under it the profile stays UNKNOWN (prudent, fewer sounds accepted). */
        const val MIN_SCORE = 0.46f
        private val SCORED = listOf(
            MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ELECTRONIC_AMBIENT,
            MusicProfile.ORCHESTRAL, MusicProfile.ROCK, MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.AMBIENT,
        )
        private val FEATURE_NAMES = arrayOf(
            "rms", "perc", "onset", "low", "mid", "high", "air", "side", "voice", "flat", "spread", "flux", "sub", "pres", "corr", "centroid",
        )
    }

    private var ticks = 0
    // EMA features in the order of FEATURE_NAMES.
    private val f = FloatArray(16)
    private var current = MusicProfile.UNKNOWN
    private var candidate = MusicProfile.UNKNOWN
    private var candidateSinceMs = 0L
    private val scores = FloatArray(MusicProfile.entries.size)
    private var lastConfidence = 0f
    private var lastReason = "Analyse en cours"
    /** EMA of the Voice Anchor state (0..1). */
    private var voiceRate = 0f
    /** Latched VOICE_IN evidence from the v0.23 detector (conservative: never unlatched). */
    private var voiceSeen = false

    fun reset() {
        ticks = 0
        f.fill(0f)
        current = MusicProfile.UNKNOWN
        candidate = MusicProfile.UNKNOWN
        candidateSinceMs = 0L
        scores.fill(0f)
        lastConfidence = 0f
        lastReason = "Analyse en cours"
        voiceRate = 0f
        voiceSeen = false
        context = MusicalContextV024()
    }

    val profile: MusicProfile get() = current

    /** Current musical context snapshot (the last computed value when [update] sees silence). */
    var context: MusicalContextV024 = MusicalContextV024()
        private set

    /** Smoothed feature snapshot (diagnostics / bench, copy). */
    fun features(): Map<String, Float> = FEATURE_NAMES.indices.associate { FEATURE_NAMES[it] to f[it] }

    /** Scores of the 8 scored profiles (diagnostics / bench, copy). */
    fun scoreSnapshot(): Map<MusicProfile, Float> = SCORED.associateWith { scores[it.ordinal] }

    /**
     * Complementary voice evidence from the v0.23 event detector: a VOICE_IN event latches the
     * voice state for the rest of the track. On the synthetic « voice + bass » mix the sub-bass
     * carries most of the energy, so the spectral Voice Anchor alone never reaches its threshold,
     * while the detector raises VOICE_IN at the entry of the sung lead.
     */
    fun noteVoiceEvent(ev: StageEvent) {
        if (ev == StageEvent.VOICE_IN) voiceSeen = true
    }

    fun update(m: AnalysisMetrics, voiceAnchor: Boolean, nowMs: Long): MusicalContextV024 {
        if (!m.valid || m.silenceMs > 1_200L) {
            // Silence / pause: keep the confirmed profile, do not feed the estimator with zeros.
            return context
        }
        val v = floatArrayOf(
            m.rmsDb.coerceIn(-60f, 0f),
            m.percussiveness.coerceIn(0f, 1f),
            m.onsetRateHz.coerceIn(0f, 20f),
            m.lowRatio.coerceIn(0f, 1f),
            m.midRatio.coerceIn(0f, 1f),
            m.highRatio.coerceIn(0f, 1f),
            m.airRatio.coerceIn(0f, 1f),
            m.sideMidRatio.coerceIn(0f, 2f),
            m.voiceScore.coerceIn(0f, 1f),
            m.spectralFlatness.coerceIn(0f, 1f),
            m.dynamicSpreadDb.coerceIn(0f, 40f),
            m.spectralFlux.coerceIn(0f, 5f),
            m.subBassRatio.coerceIn(0f, 1f),
            m.presenceRatio.coerceIn(0f, 1f),
            m.stereoCorrelation.coerceIn(-1f, 1f),
            m.spectralCentroidHz.coerceIn(0f, 12000f),
        )
        ticks++
        if (ticks == 1) {
            System.arraycopy(v, 0, f, 0, f.size)
            voiceRate = if (voiceAnchor) 1f else 0f
        } else {
            for (i in f.indices) f[i] += (v[i] - f[i]) * EMA
            voiceRate += ((if (voiceAnchor) 1f else 0f) - voiceRate) * 0.08f
        }
        classify()
        if (ticks >= OBSERVATION_TICKS) {
            val best = bestProfile()
            if (best != current) {
                if (best != candidate) {
                    candidate = best
                    candidateSinceMs = nowMs
                }
                if ((current == MusicProfile.UNKNOWN && best != MusicProfile.UNKNOWN) || nowMs - candidateSinceMs >= SWITCH_HOLD_MS) {
                    current = best
                    candidateSinceMs = nowMs
                }
            } else {
                candidate = current
            }
        }
        val conf = ((ticks.toFloat() / 14f).coerceIn(0f, 1f)) * lastConfidence
        context = MusicalContextV024(
            profile = current,
            confidence = conf.coerceIn(0f, 1f),
            reason = lastReason,
            voice = voiceAnchor || voiceRate >= 0.45f || voiceSeen,
            bassHeavy = f[12] >= 0.28f || f[3] >= 0.44f,
            dense = f[0] >= -20f || (((f[1] - 0.22f) / 0.40f).coerceIn(0f, 1f) >= 0.45f && f[0] >= -24f),
            bright = f[5] >= 0.08f || f[6] >= 0.02f || f[13] >= 0.12f,
            calm = f[0] <= -26f && ((f[1] - 0.22f) / 0.40f).coerceIn(0f, 1f) <= 0.35f && f[10] <= 6.6f,
            melodicRisk = voiceAnchor || voiceRate >= 0.40f || voiceSeen,
            energy = ((f[0] + 40f) / 28f).coerceIn(0f, 1f),
        )
        return context
    }

    private fun bestProfile(): MusicProfile {
        var best = MusicProfile.UNKNOWN
        var bestScore = MIN_SCORE
        for (p in SCORED) {
            val s = scores[p.ordinal]
            if (s > bestScore) { bestScore = s; best = p }
        }
        return best
    }

    private fun classify() {
        val rms = f[0]
        val e = ((rms + 40f) / 28f).coerceIn(0f, 1f)
        val r = ((f[1] - 0.22f) / 0.40f).coerceIn(0f, 1f)
        val o = ((f[2] - 0.10f) / 2.0f).coerceIn(0f, 1f)
        val fl = ((f[11] - 0.15f) / 0.25f).coerceIn(0f, 1f)
        val su = (f[12] / 0.50f).coerceIn(0f, 1f)
        val s = (f[7] / 1.30f).coerceIn(0f, 1f)
        val sp = (f[10] / 11f).coerceIn(0f, 1f)
        val pr = (f[13] / 0.20f).coerceIn(0f, 1f)
        val low = f[3]
        val mid = f[4]
        val va = voiceRate
        // Tonal / acoustic base: quiet, articulated, low flux, light in the lows.
        val tonal = 0.30f * (1f - e) + 0.28f * o + 0.18f * (1f - fl) + 0.12f * (1f - r) + 0.12f * (1f - low)
        val lowPen = ((low - 0.30f) * 3f).coerceIn(0f, 1f)
        val calm = tonal - 0.55f * sp - 0.25f * abs(e - 0.15f) - 0.25f * lowPen
        // Classical / acoustic-melodic evidence: real dynamics AND wide stereo. It separates a wide,
        // dynamic piano/orchestral piece from a compressed loud master whose mid-heavy spectrum alone
        // could look "electronic". Narrow mixes (EBU-style loud masters, stereo side/mid < 0.42 * 1.3)
        // get no bonus at all.
        val classical = ((f[10] - 5.0f) / 2.5f).coerceIn(0f, 1f) * ((s - 0.42f) / 0.12f).coerceIn(0f, 1f)
        val mel = tonal - 0.35f * sp - 1.00f * abs(e - 0.44f) - 0.10f * s - 0.25f * lowPen + 0.50f * classical
        val amb = tonal - 0.55f * abs(e - 0.30f) + 0.45f * (s - 0.55f) - 0.25f * o + 0.50f * ((f[7] - 0.95f) / 0.40f).coerceIn(0f, 1f) - 0.30f * fl
        // Electronic base: loud, sub-bass, flux, presence, compressed, rhythmic; gated on energy.
        val gate = 0.90f * (0.62f - e).coerceAtLeast(0f)
        val pureMidPen = 0.30f * ((0.10f - low) / 0.10f).coerceIn(0f, 1f)
        val eb = 0.30f * e + 0.30f * su + 0.15f * fl + 0.10f * pr + 0.10f * (1f - sp) + 0.08f * (1f - r) + 0.07f * o - pureMidPen - gate - 0.55f * classical
        val rhythm = maxOf(r, o)
        // Real dynamics (piano / live drums) and guitar-like mid/high harmonics argue against a
        // compressed electronic-dense master; a pure mid-heavy acoustic piano (low < 0.25) has no
        // rock body and is never scored as rock.
        val dynTerm = ((f[10] - 5.5f) / 2.5f).coerceIn(0f, 1f)
        val rockBody = ((low - 0.25f) / 0.10f).coerceIn(0f, 1f)
        // Rock evidence: percussive onsets + mid/high harmonic content + real low body, with little sub-bass.
        val rockEv = ((r + 0.6f * o - 0.25f) / 0.55f).coerceIn(0f, 1f) *
            ((mid + 2f * f[5] - 0.25f) / 0.30f).coerceIn(0f, 1f) *
            ((low - 0.30f) / 0.20f).coerceIn(0f, 1f) * (1f - 0.85f * su)
        val dense = eb + 0.08f * e - 0.30f * va - 0.25f * (1f - rhythm) - 0.30f * rockEv * rockBody - 0.12f * dynTerm
        val rock = (rockBody * (0.25f * r + 0.15f * o + 0.10f * fl + 0.10f * pr + 0.15f * low + 0.10f * mid + 0.05f * (1f - sp) - 0.10f * su - 0.10f * s + 0.95f * rockEv) + 0.15f * dynTerm * rockBody).coerceAtMost(1f)
        val vocal = eb + 0.35f * va - 0.45f * (1f - va) + 0.08f * e - 0.90f * ((rock - 0.70f) * 2f).coerceIn(0f, 1f) - 0.25f * dynTerm
        val eamb = 0.30f * (1f - e) + 0.22f * s + 0.20f * su + 0.18f * fl + 0.15f * (1f - r) - 0.20f
        val orch = 0.40f * sp + 0.30f * (1f - fl) + 0.22f * low + 0.20f * mid + 0.15f * (1f - r) + 0.10f * e - 0.25f * s - 0.35f * o - 0.25f * su - 0.15f * pr
        scores.fill(0f)
        scores[MusicProfile.ACOUSTIC_CALM.ordinal] = calm
        scores[MusicProfile.MELANCHOLIC.ordinal] = mel
        scores[MusicProfile.AMBIENT.ordinal] = amb
        scores[MusicProfile.ELECTRONIC_DENSE.ordinal] = dense
        scores[MusicProfile.ELECTRONIC_VOCAL.ordinal] = vocal
        scores[MusicProfile.ELECTRONIC_AMBIENT.ordinal] = eamb
        scores[MusicProfile.ORCHESTRAL.ordinal] = orch
        scores[MusicProfile.ROCK.ordinal] = rock

        var second = -1f
        var bestScore = -1f
        for (p in SCORED) {
            val sc = scores[p.ordinal]
            if (sc > bestScore) { second = bestScore; bestScore = sc } else if (sc > second) second = sc
        }
        lastConfidence = (0.45f + 2.2f * (bestScore - second).coerceIn(0f, 0.25f)).coerceIn(0f, 1f)
        lastReason = "rms %.1f dB · énergie %.2f · perc %.2f · onset %.2f Hz · flux %.2f · low/mid/high %.2f/%.2f/%.2f · sub %.2f · stéréo %.2f · dyn %.1f dB · voix %.2f · score %.2f (2e %.2f)".format(
            rms, e, f[1], f[2], f[11], low, mid, f[5], f[12], f[7], f[10], va, bestScore, second,
        )
        if (bestScore < MIN_SCORE) {
            lastReason = "profil non concluant (meilleur score %.2f < %.2f) · %s".format(bestScore, MIN_SCORE, lastReason)
        }
    }
}

/** One candidate sound proposed by the director for a cue slot. */
data class SoundCandidateV024(
    val sound: StageSound,
    val intent: SoundIntent,
    /** Role affinity added to the compatibility score (0..0.5). */
    val bonus: Float = 0f,
)

/** Result of a contextual sound choice. [sound] is null when every candidate was refused. */
data class SoundChoiceV024(
    val sound: StageSound?,
    val compatibility: Float,
    val reason: String,
    val refusalReason: String,
)

/**
 * v0.24 contextual selector: compatibility first (profile, voice, bass, density, calm), then the
 * role bonus, minus an anti-repetition penalty. Under [SoundSelectionRulesV024.THRESHOLD] no sound
 * is chosen: the director stays silent rather than forcing an effect.
 */
class SoundSelectorV024 {
    private val lastUsedAtMs = LongArray(StageSound.entries.size) { Long.MIN_VALUE / 4 }
    private val playCount = IntArray(StageSound.entries.size)

    fun reset() {
        lastUsedAtMs.fill(Long.MIN_VALUE / 4)
        playCount.fill(0)
    }

    fun lastUsed(s: StageSound): Long = lastUsedAtMs[s.ordinal]

    fun markUsed(s: StageSound, atMs: Long) {
        lastUsedAtMs[s.ordinal] = atMs
        playCount[s.ordinal]++
    }

    /** How many times a sound was chosen (diagnostics / anti-repetition statistics). */
    fun playCount(s: StageSound): Int = playCount[s.ordinal]

    /**
     * Selection for one cue slot. [cooldownUntil] is indexed by sound ordinal and owned by the
     * director. Hard refusals exclude the candidate outright; the others are scored.
     */
    fun choose(
        candidates: List<SoundCandidateV024>,
        ctx: MusicalContextV024,
        nowMs: Long,
        cooldownUntil: LongArray,
    ): SoundChoiceV024 {
        var best: StageSound? = null
        var bestScore = -1f
        var bestComp = 0f
        var bestBonus = 0f
        var firstRefusal = ""
        var refusalCount = 0
        for (c in candidates) {
            if (nowMs < cooldownUntil[c.sound.ordinal]) continue
            val meta = SoundMetadataV024.meta(c.sound)
            val hard = SoundSelectionRulesV024.hardRefusal(meta, ctx, c.intent)
            if (hard != null) {
                if (firstRefusal.isEmpty()) firstRefusal = hard
                refusalCount++
                continue
            }
            val comp = SoundSelectionRulesV024.compatibility(meta, ctx, c.intent)
            val since = nowMs - lastUsedAtMs[c.sound.ordinal]
            var repeatPenalty = 0f
            if (since in 0 until 20_000L) repeatPenalty += 0.10f * (1f - since / 20_000f)
            if (since in 0 until 6_000L) repeatPenalty += 0.14f * (1f - since / 6_000f)
            if (playCount[c.sound.ordinal] >= 4 && ctx.profile != MusicProfile.UNKNOWN) repeatPenalty += 0.04f
            val total = (comp + c.bonus - repeatPenalty).coerceIn(0f, 1.2f)
            if (total > bestScore) {
                bestScore = total; best = c.sound; bestComp = comp; bestBonus = c.bonus
            }
        }
        if (best != null && bestScore >= SoundSelectionRulesV024.THRESHOLD) {
            val b = best
            // Refused candidates are never silent: the choice reason keeps their refusal text so the
            // diagnostics can explain why, for example, a bell was rejected at phrase end.
            val partialRefusal = if (refusalCount > 0) "refus contextuel : $firstRefusal" else ""
            val reason = "%s · compatibilité %.2f + rôle %.2f − répétition = %.2f (seuil %.2f) pour « %s »%s".format(
                b.label, bestComp, bestBonus, bestScore, SoundSelectionRulesV024.THRESHOLD, ctx.profile.label,
                if (refusalCount > 0) " · $refusalCount candidat(s) refusé(s) : $firstRefusal" else "",
            )
            return SoundChoiceV024(b, bestComp, reason, partialRefusal)
        }
        val why = when {
            best == null && refusalCount > 0 -> "refus contextuel : $firstRefusal"
            best == null -> "aucun candidat disponible (cooldown)"
            refusalCount > 0 -> "$firstRefusal ; meilleur score restant %.2f < %.2f".format(bestScore, SoundSelectionRulesV024.THRESHOLD)
            else -> "score insuffisant pour ${best.label} : %.2f < %.2f".format(bestScore, SoundSelectionRulesV024.THRESHOLD)
        }
        return SoundChoiceV024(null, if (best != null) bestComp else 0f, "aucun son retenu — silence préféré", why)
    }
}
