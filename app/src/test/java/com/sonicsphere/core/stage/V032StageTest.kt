package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * v0.32 — stage-level contract tests for MusicSpatialStageV032, voice-carrier profile, targeted
 * wet guard, rest-bus peak protector, transient-selective bass tamer, protection coordination and
 * the three SMART modes. Synthetic signals and repository excerpts only; no listening claim.
 */
class V032StageTest {
    private val sr = 48000
    private val block = 256

    private fun base(
        style: AtmosphereStyle = AtmosphereStyle.CINEMATIC,
        reverbDb: Float = -60f,
        az: Float = 0.95f,
    ) = SpatialDirectiveV032(
        style = style, active = true, orbitMix = 0.82f, wideMix = 0.50f, airMix = 0.25f,
        azimuth = az, azimuthHigh = -az * 0.95f, azimuthAir = az * 0.9f,
        distance = 0.62f, elevation = 0.18f, width = 0.90f, air = 0.72f, reflections = 0.72f,
        reverbDb = reverbDb, bassTrimDb = 0f, sideBoostDb = 5.0f, protectVoice = true,
    )

    private fun base31(
        style: AtmosphereStyle = AtmosphereStyle.CINEMATIC,
        reverbDb: Float = -60f,
        az: Float = 0.95f,
    ) = SpatialDirectiveV031(
        style = style, active = true, orbitMix = 0.82f, wideMix = 0.50f, airMix = 0.25f,
        azimuth = az, azimuthHigh = -az * 0.95f, azimuthAir = az * 0.9f,
        distance = 0.62f, elevation = 0.18f, width = 0.90f, air = 0.72f, reflections = 0.72f,
        reverbDb = reverbDb, bassTrimDb = 0f, sideBoostDb = 5.0f,
    )

    private class StageRun(val outL: FloatArray, val outR: FloatArray, val tel: List<StageTelemetryV032>)

    private fun runStage(l: FloatArray, r: FloatArray, d: (Int, Int) -> SpatialDirectiveV032?): StageRun {
        val stage = MusicSpatialStageV032(sr)
        val n = min(l.size, r.size)
        val outL = l.copyOf(n); val outR = r.copyOf(n)
        val tels = ArrayList<StageTelemetryV032>()
        val bl = FloatArray(block); val br = FloatArray(block)
        var pos = 0
        while (pos + block <= n) {
            System.arraycopy(l, pos, bl, 0, block); System.arraycopy(r, pos, br, 0, block)
            stage.process(bl, br, block, d(pos, pos / block))
            System.arraycopy(bl, 0, outL, pos, block); System.arraycopy(br, 0, outR, pos, block)
            tels.add(stage.telemetry())
            pos += block
        }
        return StageRun(outL, outR, tels)
    }

    /** Same run on the v0.31 stage, used to isolate the v0.32 voice-carrier gain. */
    private fun runStage31(l: FloatArray, r: FloatArray, d: (Int, Int) -> SpatialDirectiveV031?): Pair<FloatArray, FloatArray> {
        val stage = MusicSpatialStageV031(sr)
        val n = min(l.size, r.size)
        val outL = l.copyOf(n); val outR = r.copyOf(n)
        val bl = FloatArray(block); val br = FloatArray(block)
        var pos = 0
        while (pos + block <= n) {
            System.arraycopy(l, pos, bl, 0, block); System.arraycopy(r, pos, br, 0, block)
            stage.process(bl, br, block, d(pos, pos / block))
            System.arraycopy(bl, 0, outL, pos, block); System.arraycopy(br, 0, outR, pos, block)
            pos += block
        }
        return outL to outR
    }

    @Test
    fun inactiveDirectiveIsBitExactPassthrough() {
        val (l, r) = V032TestSupport.material("hot_bass_voice")
        val n = 2 * sr
        val a = runStage(l.copyOf(n), r.copyOf(n)) { _, _ -> null }
        val b = runStage(l.copyOf(n), r.copyOf(n)) { _, _ -> base().copy(active = false) }
        var diff = 0
        for (i in 0 until n) if (a.outL[i] != l[i] || a.outR[i] != r[i] || b.outL[i] != l[i] || b.outR[i] != r[i]) diff++
        assertEquals("null/inactive directive: exact passthrough", 0, diff)
        assertEquals(-120f, a.tel.last().appliedRevWetDb, 0f)
        assertFalse(b.tel.last().active)
    }

    @Test
    fun voiceCarrierProfileKeepsVoiceBandMoreStableThanV031UnderMovement() {
        // Same source, same moving directive (azimuth sweep ±0.92, orbit 0.82, ITD range 0.45/
        // 0.65 ms): only the v0.32 voice-carrier profile, wet weighting and guards differ.
        val (l, r) = V032TestSupport.material("voice_only")
        val n = min(l.size, r.size)
        val s32 = runStage(l.copyOf(n), r.copyOf(n)) { pos, _ ->
            val t = pos.toDouble() / sr
            val az = (sin(2.0 * PI * 0.45 * t) * 0.92).toFloat()
            base(az = az)
        }
        val (o31L, o31R) = runStage31(l.copyOf(n), r.copyOf(n)) { pos, _ ->
            val t = pos.toDouble() / sr
            val az = (sin(2.0 * PI * 0.45 * t) * 0.92).toFloat()
            base31(az = az)
        }
        val st32 = V029TestSupport.stability(l, r, s32.outL, s32.outR)
        val st31 = V029TestSupport.stability(l, r, o31L, o31R)
        assertTrue("v0.32 voice p05 %.2f dB > v0.31 %.2f dB + 0.20".format(st32.voiceP05, st31.voiceP05),
            st32.voiceP05 > st31.voiceP05 + 0.20)
        assertTrue("v0.32 voice p05 %.2f dB > -1.8 dB".format(st32.voiceP05), st32.voiceP05 > -1.8)
        assertTrue("v0.32 voice step %.2f dB ≤ v0.31 %.2f dB".format(st32.voiceStepMax, st31.voiceStepMax),
            st32.voiceStepMax <= st31.voiceStepMax + 0.05)
        val last = s32.tel.last()
        assertTrue("voice confidence reported (%.2f ≥ 0.5)".format(last.voiceConfidence), last.voiceConfidence >= 0.5f)
        assertTrue("mid wet scale reduced by voice protection (%.2f ≤ 0.95)".format(last.midWetScale), last.midWetScale <= 0.95f)
        assertTrue("stage output finite", s32.outL.all { it.isFinite() } && s32.outR.all { it.isFinite() })
    }

    @Test
    fun wetGuardDucksTextureFirstProtectsVoiceCarrierAndStaysBounded() {
        val (l0, r0) = V032TestSupport.material("hot_bass_voice")
        val n = minOf(l0.size, r0.size, 8 * sr)
        val run = runStage(l0.copyOf(n), r0.copyOf(n)) { pos, _ ->
            val t = pos.toDouble() / sr
            base(az = (sin(2.0 * PI * 0.45 * t) * 0.92).toFloat())
        }
        val tel = run.tel.drop(4)
        val active = tel.filter { it.wetGuardActiveBlocks > 0L }
        assertTrue("wet guard intervenes on hot material", active.isNotEmpty() || tel.any { it.appliedTextureWetTrim < 0.999f })
        val minTex = tel.minOf { it.appliedTextureWetTrim }
        val minHigh = tel.minOf { it.appliedHighWetTrim }
        val minVoice = tel.minOf { it.appliedVoiceWetTrim }
        assertTrue("texture layer ducked (min %.2f < 0.95)".format(minTex), minTex < 0.95f)
        assertTrue("texture floor 0.55 respected (%.3f)".format(minTex), minTex >= 0.549f)
        assertTrue("high-orbit floor 0.90 respected (%.3f)".format(minHigh), minHigh >= 0.899f)
        assertTrue("voice-carrier floor 0.88 respected (%.3f)".format(minVoice), minVoice >= 0.879f)
        // Texture is always at least as ducked as the orbit layers (voice-first order).
        var orderOk = true
        for (t in tel) {
            if (t.appliedTextureWetTrim > t.appliedVoiceWetTrim + 1e-3f || t.appliedTextureWetTrim > t.appliedHighWetTrim + 1e-3f) orderOk = false
        }
        assertTrue("texture ducked before high orbit and voice carrier at every tick", orderOk)
        // Effective wet-power reduction: no −6 dB neutralisation any more.
        val minEff = tel.minOf { it.wetGuardGainDb }
        assertTrue("effective wet reduction bounded (%.2f dB within [-3.6, 0])".format(minEff), minEff >= -3.6f && minEff <= 0f)
        val maxSeen = tel.minOf { it.wetGuardMaxReductionDb }
        assertTrue("cumulative worst wet reduction (%.2f dB > -3.6 dB)".format(maxSeen), maxSeen >= -3.6f)
        // The dry core is never raised by the guard (the power-complement bug is gone).
        for (t in tel) {
            assertTrue("dry core kept (%.3f in 0.30..1.0)".format(t.appliedDryGain), t.appliedDryGain in 0.30f..1.0f)
        }
    }

    @Test
    fun restPeakProtectorBoundsRestWithoutSustainedCompressionAndLeavesBassToItsOwnGuard() {
        val (l0, r0) = V032TestSupport.material("electronic_dense")
        val n = minOf(l0.size, r0.size, 8 * sr)
        val run = runStage(l0.copyOf(n), r0.copyOf(n)) { pos, _ ->
            val t = pos.toDouble() / sr
            base(az = (sin(2.0 * PI * 0.45 * t) * 0.92).toFloat())
        }
        val tel = run.tel.drop(4)
        val restMax = tel.maxOf { it.preLimiterRestPeak }
        assertTrue("rest-bus peak bounded by protector (%.3f ≤ 0.845)".format(restMax), restMax <= 0.845f)
        val last = run.tel.last()
        assertTrue("protector engaged on dense material (max %.2f dB < -1)".format(last.restLimiterMaxReductionDb),
            last.restLimiterMaxReductionDb < -1.0f)
        assertTrue("protector mean GR is peak-only, not sustained (%.2f dB > -0.6)".format(last.restLimiterMeanDb),
            last.restLimiterMeanDb > -0.6f)
        assertTrue("protector activity in 1..100 %% (%.1f)".format(last.restLimiterActivePct), last.restLimiterActivePct in 1f..100f)
        // Bass is untouched by the rest protector: the bass band stays close to the input and the
        // bass guard (if any) is the only bass reduction.
        assertTrue("low band peak remains real (%.2f > 0.3)".format(tel.maxOf { it.preLimiterLowPeak }), tel.maxOf { it.preLimiterLowPeak } > 0.3f)
        assertTrue("bass band within ±1.0 dB (%.2f)".format(last.bassBandDeltaDb), abs(last.bassBandDeltaDb) <= 1.0f)
        assertTrue("stage output finite", run.outL.all { it.isFinite() } && run.outR.all { it.isFinite() })
    }

    @Test
    fun bassTamerIsTransientSelectiveNotAStaticCutAndBounded() {
        // A steady, loud but non-transient low tone must not be tamed.
        val steady = FloatArray(4 * sr) { (0.72 * sin(2.0 * PI * 55.0 * it / sr)).toFloat() }
        val steadyRun = runStage(steady.copyOf(), steady.copyOf()) { _, _ -> base(reverbDb = -60f, az = 0f).copy(orbitMix = 0.3f, wideMix = 0f, airMix = 0f, sideBoostDb = 0f) }
        val steadyLast = steadyRun.tel.last()
        assertEquals("steady low tone: no tamer blocks", 0L, steadyLast.bassGuardActiveBlocks)
        assertEquals("steady low tone: tamer gain stays 1", 1f, steadyLast.bassGuardGainDb, 1e-4f)

        // Transient-rich hot material: tamer acts on peaks only, bounded to the 0.82 floor.
        val (l0, r0) = V032TestSupport.material("brickwall_pop")
        val n = minOf(l0.size, r0.size, 8 * sr)
        val run = runStage(l0.copyOf(n), r0.copyOf(n)) { _, _ -> base(reverbDb = -60f, az = 0f).copy(orbitMix = 0.3f, wideMix = 0f, airMix = 0f, sideBoostDb = 0f) }
        val tel = run.tel.drop(4)
        val last = run.tel.last()
        assertTrue("tamer acts on transient-rich hot material (active blocks ${last.bassGuardActiveBlocks})", last.bassGuardActiveBlocks > 0L)
        val activePct = last.bassGuardActiveBlocks * 100.0 / max(1L, last.blocks)
        assertTrue("tamer stays event-driven on brickwall_pop (%.1f%% < 85%% of blocks)".format(activePct), activePct < 85.0)
        val minDb = last.bassGuardMaxReductionDb
        assertTrue("tamer depth bounded (%.2f dB within [-1.75, -0.01])".format(minDb), minDb >= -1.75f && minDb < -0.01f)
        assertTrue("tamer gain never below 0.82 (%.3f)".format(tel.minOf { it.bassGuardGainDb }), tel.minOf { it.bassGuardGainDb } >= 0.819f)
        assertTrue("no static bass cut (Δ %.2f dB within ±1.2)".format(last.bassBandDeltaDb), abs(last.bassBandDeltaDb) <= 1.2f)
    }

    @Test
    fun reverbRoomStillOffWhenNotRequestedAndFadesWhenRequested() {
        val (l0, r0) = V032TestSupport.material("sudden_transitions")
        val n = minOf(l0.size, r0.size, 3 * sr)
        val off = runStage(l0.copyOf(n), r0.copyOf(n)) { _, _ -> base(reverbDb = -60f, az = 0.2f) }
        val on = runStage(l0.copyOf(n), r0.copyOf(n)) { _, _ -> base(reverbDb = -9f, az = 0.2f) }
        assertFalse("room off: inactive", off.tel.last().reverbActive)
        assertEquals("room off: silent wet", -120f, off.tel.last().appliedRevWetDb, 0.5f)
        assertTrue("room on: wet present", on.tel.last().appliedRevWetDb > -40f)
        assertTrue("room on/off audio differs", V030TestSupport.rmsDb(off.outL, off.outR) != V030TestSupport.rmsDb(on.outL, on.outR))
    }

    @Test
    fun stageStaysFiniteBoundedAndResetsCleanlyAfterPauseSeek() {
        val (l0, r0) = V032TestSupport.material("hot_bass_voice")
        val n = minOf(l0.size, r0.size, 2 * sr)
        val a = l0.copyOf(n); val b = r0.copyOf(n)
        for (i in 1000 until 1100) { a[i] = Float.NaN; b[i] = Float.POSITIVE_INFINITY }
        val run = runStage(a, b) { _, _ -> base(reverbDb = -9f, az = 0.3f) }
        assertTrue("finite output", run.outL.all { it.isFinite() } && run.outR.all { it.isFinite() })
        val peak = max(run.outL.maxOf { abs(it) }.toDouble(), run.outR.maxOf { abs(it) }.toDouble())
        assertTrue("bounded output without clamp (%.2f < 4 FS)".format(peak), peak < 4.0)

        val stage = MusicSpatialStageV032(sr)
        val (x, y) = V032TestSupport.material("dynamic_pop")
        val bl = FloatArray(block); val br = FloatArray(block)
        val d = base(reverbDb = -8f, az = 0.4f)
        fun feed(count: Int): FloatArray {
            val out = FloatArray(count)
            var pos = 0
            for (k in 0 until count / block) {
                System.arraycopy(x, pos, bl, 0, block); System.arraycopy(y, pos, br, 0, block)
                stage.process(bl, br, block, d)
                System.arraycopy(bl, 0, out, pos, block)
                pos += block
            }
            return out
        }
        val first = feed(2 * sr)
        val before = stage.telemetry()
        assertTrue("stage active before seek", before.active && before.blocks > 0L)
        stage.clear()
        val cleared = stage.telemetry()
        assertTrue("after clear: neutral telemetry", !cleared.active || cleared.outPeak == 0f || cleared.appliedRevWetDb <= -110f)
        java.util.Arrays.fill(bl, 0f); java.util.Arrays.fill(br, 0f)
        stage.process(bl, br, block, d)
        val tailPeak = max(bl.maxOf { abs(it) }, br.maxOf { abs(it) })
        assertTrue("after seek/clear no stale tail (peak %.5f)".format(tailPeak), tailPeak < 0.05f)
        stage.reset()
        val second = feed(2 * sr)
        var same = true
        for (i in 0 until first.size) if (abs(first[i] - second[i]) > 1e-6f) { same = false; break }
        assertTrue("reset() reproduces the same render bit-for-bit (no stale state)", same)
    }

    @Test
    fun coordinatorSelectsSingleOwnerAndDefersOverlappingGuards() {
        val coord = ProtectionCoordinatorV032()
        // Saturation alert (estimated peak > 1.03 FS) + voice risk (wet duck −2.2 dB): the stage
        // guard owns the correction, the control thread adds no trim and defers the voice trim.
        val sat = StageTelemetryV032(
            active = true, blocks = 100L, outPeak = 1.08f, estimatedPeak = 1.10f, preLimiterPeak = 1.08f,
            bodyDeltaDb = -0.6f, voiceBandRawDeltaDb = -0.5f, bassBandDeltaDb = -0.4f,
            wetGuardGainDb = -2.2f, wetGuardActiveBlocks = 40L, wetGuardMaxReductionDb = -2.2f,
            bassGuardGainDb = 0.92f, bassGuardActiveBlocks = 10L, bassGuardMaxReductionDb = -0.72f,
            midWetScale = 0.80f, voiceConfidence = 0.80f, appliedAzimuth = 0f, appliedAzimuthHigh = 0f, appliedAzimuthAir = 0f,
        )
        val d1 = coord.evaluate(sat, voiceRequested = true, voiceBandRatio = 0.40f, nowMs = 1000L, limiterGrDb = 1.0f)
        assertEquals("saturation alert: owner is the stage guard", "garde-fou saturation (étage)", d1.owner)
        assertEquals("ALERTE", d1.status)
        assertEquals("no control trim added by the coordinator", 1f, d1.trimTarget, 1e-5f)
        assertTrue("voice protection forwarded to the stage", d1.protectVoice)
        assertTrue("voice guard deferred, not applied twice (${d1.deferred})", d1.deferred.any { it.startsWith("protection voix") })
        assertEquals("voice owner switch counted once", 1L, coord.ownerSwitchCount())

        // Technical emergency (out of range): guardian neutralises, everyone else defers.
        val emergency = sat.copy(outPeak = 3.2f, estimatedPeak = 3.2f)
        val d2 = coord.evaluate(emergency, voiceRequested = true, voiceBandRatio = 0.40f, nowMs = 1100L, limiterGrDb = 0f)
        assertEquals("emergency: technical guardian owns", "sécurité technique (gardien)", d2.owner)
        assertTrue("emergency: scene trim 0", d2.emergency && d2.trimTarget == 0f)
        assertTrue("emergency: saturation deferred (${d2.deferred})", d2.deferred.any { it.startsWith("garde-fou saturation") })
        assertTrue("emergency: voice deferred (${d2.deferred})", d2.deferred.any { it.startsWith("protection voix") })

        // Technical trim only (programme RMS drift): guardian trim, no duplicated stage trim.
        val drift = sat.copy(outPeak = 0.95f, estimatedPeak = 0.95f, preLimiterPeak = 0.95f,
            rmsDeltaDb = 6.0f, wetGuardGainDb = -0.8f, wetGuardMaxReductionDb = -0.8f, bassGuardActiveBlocks = 0L,
            bassGuardGainDb = 1f, bassGuardMaxReductionDb = 0f)
        val d3 = coord.evaluate(drift, voiceRequested = true, voiceBandRatio = 0.40f, nowMs = 9000L, limiterGrDb = 0f)
        assertEquals("RMS drift: technical guardian owns", "gardien technique", d3.owner)
        assertTrue("guardian trim bounded (%.2f in 0.70..0.85)".format(d3.trimTarget), d3.trimTarget in 0.70f..0.85f)
        assertTrue("stage guard deferred during technical trim (${d3.deferred})", d3.deferred.any { it.startsWith("garde-fou saturation") })

        // Inactive stage: nobody owns.
        val d4 = coord.evaluate(StageTelemetryV032(active = false), voiceRequested = false, voiceBandRatio = 0f, nowMs = 9500L)
        assertFalse("inactive stage: no evaluation", d4.evaluated)
        assertEquals("aucun", d4.owner)
    }

    @Test
    fun voiceFirstAndSaturationReportsReflectTelemetry() {
        val t = StageTelemetryV032(
            active = true, blocks = 100L, appliedReverbDb = -60f, appliedRevWetDb = -120f,
            bassBandDeltaDb = -0.4f, bodyDeltaDb = -0.3f, voiceBandRawDeltaDb = -0.35f,
            outPeak = 0.95f, preLimiterPeak = 0.94f, estimatedPeak = 0.96f, rmsDeltaDb = -0.1f,
            wetGuardGainDb = -2.0f, wetGuardActiveBlocks = 10L, wetGuardMaxReductionDb = -2.0f,
            bassGuardGainDb = 0.90f, bassGuardActiveBlocks = 4L, bassGuardMaxReductionDb = -0.92f,
            preLimiterLowPeak = 0.55f, preLimiterRestPeak = 0.80f,
        )
        val vf = VoiceFirstProtectionV032()
        val vr = vf.evaluate(t, voiceRequested = true, voiceBandRatio = 0.35f)
        assertTrue("voice report evaluated", vr.evaluated && vr.voiceDetected)
        assertTrue("voice safe with small deltas", vr.voiceSafe)
        assertTrue("action names targeted wet reduction (${vr.action})", vr.action.contains("wet spatial"))
        assertTrue("protection active tracked", vr.protectionActive && vf.protectedPct() > 0f)
        val sg = SaturationGuardV032()
        val sr = sg.evaluate(t)
        assertTrue("saturation guard evaluated", sr.evaluated)
        assertTrue("guard names wet spatial as responsible (${sr.responsible})", sr.responsible.contains("wet spatial"))
        assertTrue("guard status VIGILANCE or OK (${sr.status})", sr.status == "OK" || sr.status == "VIGILANCE")
        // Hard case: pre-limiter estimate > 1.03 FS → ALERTE and owner switches to the stage guard.
        val hard = t.copy(estimatedPeak = 1.12f, preLimiterPeak = 1.08f)
        val sg2 = SaturationGuardV032()
        val sr2 = sg2.evaluate(hard)
        assertEquals("ALERTE", sr2.status)
        assertFalse("hard estimate not ok", sr2.ok)
        assertTrue("alert ticks counted", sg2.alertPct() > 0f)
    }

    @Test
    fun threeModesAreBehaviourallyDistinctAndSafeInV032() {
        val (l0, r0) = V032TestSupport.material("structured_track")
        val n = minOf(l0.size, r0.size, 8 * sr)
        val l = l0.copyOf(n); val r = r0.copyOf(n)
        val outs = AtmosphereStyle.entries.associateWith { V032Chain.run(V032Chain.Version.V32, it, l, r) }
        val dir = outs[AtmosphereStyle.DIRECTOR]!!; val cine = outs[AtmosphereStyle.CINEMATIC]!!; val dream = outs[AtmosphereStyle.DREAMSCAPE]!!
        fun azAbs(gs: DoubleArray): Double = gs.drop(25).sumOf { abs(it) } / (gs.size - 25).coerceAtLeast(1)
        val dirAz = azAbs(dir.az); val cineAz = azAbs(cine.az); val dreamAz = azAbs(dream.az)
        assertTrue("CINEMATIC azimuth excursion > DIRECTOR (%.2f > %.2f × 1.15)".format(cineAz, dirAz), cineAz > dirAz * 1.15)
        assertTrue("DREAMSCAPE explores a wide azimuth field (%.2f > 0.10)".format(dreamAz), dreamAz > 0.10)
        assertTrue("DREAMSCAPE air layer ≥ CINEMATIC × 1.20 (%.3f vs %.3f)".format(
            dream.airMix.drop(25).average(), cine.airMix.drop(25).average()),
            dream.airMix.drop(25).average() >= cine.airMix.drop(25).average() * 1.20)
        val cineExclusive = setOf("CONVERGE", "DIVERGE", "GATHER", "DISPERSION", "ALTERNATE", "ORIENTATION", "SPIRAL_UP", "FRONT_BACK")
        assertTrue("CINEMATIC uses its own vocabulary (${cine.gestures.toSet()})", cine.gestures.count { it in cineExclusive } >= 2)
        assertEquals("DIRECTOR never borrows CINEMATIC's spectacular vocabulary", 0, dir.gestures.count { it in cineExclusive })
        assertEquals("DIRECTOR stays on its own subset", 0, dir.gestures.count { it in setOf("ORBIT_FULL", "ELLIPSE", "SPIRAL_UP", "SPIRAL_DOWN", "FRONT_BACK") })
        val dreamComplex = dream.gestures.count { it in setOf("ORBIT_FULL", "ELLIPSE", "SPIRAL", "SPIRAL_UP", "SPIRAL_DOWN", "FIGURE8") }
        val cineComplex = cine.gestures.count { it in setOf("ORBIT_FULL", "ELLIPSE", "SPIRAL", "SPIRAL_UP", "SPIRAL_DOWN", "FIGURE8") }
        assertTrue("DREAMSCAPE favours organic complex trajectories ($dreamComplex > $cineComplex)", dreamComplex > cineComplex)
        assertTrue("CINEMATIC mean orbit > DIRECTOR × 1.15 (%.2f vs %.2f)".format(cine.orbitMix.drop(25).average(), dir.orbitMix.drop(25).average()),
            cine.orbitMix.drop(25).average() > dir.orbitMix.drop(25).average() * 1.15)
        for ((style, o) in outs) {
            assertEquals("$style no hard clip", 0, V030TestSupport.hardClipCount(o.outL, o.outR))
            assertTrue("$style peak ≤ 0.971", V030TestSupport.maxPeak(o.outL, o.outR) <= 0.971)
            assertTrue("$style usable intelligence ≥ 80%% (%.1f%%)".format(100.0 * o.usableTicks / o.ticks.coerceAtLeast(1)),
                o.usableTicks >= o.ticks * 0.8)
            assertTrue("$style voice p05 > -3.0 dB", V029TestSupport.stability(l, r, o.outL, o.outR).voiceP05 > -3.0)
        }
    }
}
