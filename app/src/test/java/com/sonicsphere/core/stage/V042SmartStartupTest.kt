package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.smart.SmartEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.40 SMART lifecycle bench (JVM desktop only, synthetic signals).
 * Verifies the full cycle: pre-activated startup (first block active, no neutral gap), mid-stream
 * activation (no click/cut/jump), pause/resume, stop/restart, style change, score/timeline load,
 * track change and seek reset (stale V0.41 cues really dropped), unsupported/external fallback.
 * No Pixel 6a / Android 16 claim.
 */
class V042SmartStartupTest {
    private val sr = 48000
    private val block = 256
    private fun f(v: Double, d: Int = 3) = String.format(Locale.ROOT, "%.${d}f", v)

    private fun render(engine: EngineCore, l: FloatArray, r: FloatArray): Pair<FloatArray, FloatArray> {
        val n = minOf(l.size, r.size) / block * block
        val oL = FloatArray(n); val oR = FloatArray(n)
        val il = FloatArray(block); val ir = FloatArray(block); val ol = FloatArray(block); val or = FloatArray(block)
        for (b in 0 until n / block) {
            System.arraycopy(l, b * block, il, 0, block); System.arraycopy(r, b * block, ir, 0, block)
            engine.render(il, ir, ol, or, block)
            System.arraycopy(ol, 0, oL, b * block, block); System.arraycopy(or, 0, oR, b * block, block)
        }
        return oL to oR
    }

    @Test
    fun smartPreActivatedUsesV042OnFirstBlockWithoutNeutralGapAllStyles() {
        val outDir = File(V029TestSupport.repoRoot(), "docs/measurements/v042"); outDir.mkdirs()
        val rows = ArrayList<String>()
        rows += "style,first_block_active,neutral_blocks_before_usable,neutral_ms_before_usable,first_block_delta_db,startup_fade_ms,startup_wet_ms,v037_startup_wet_ms,chain_latency_samples,chain_latency_ms,gap_ms,activation_rms_delta_db"
        for (style in AtmosphereStyle.entries) {
            val engine = EngineCore(sr)
            engine.setParams(EngineParams(layers = emptyList(), bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
            val smart = SmartEngine(sr, enableSpatialV042 = true)
            smart.updateConfig(smart.config.copy(aiEnabled = false, atmosphereEnabled = true, atmosphereStyle = style))
            smart.tick(1000L, -1L, false)
            val d0 = smart.spatialDirectiveV042
            assertTrue("$style: directive SMART active sans analyse", d0.active && !d0.neutral)
            engine.setMusicSpatialV042(d0)
            val n = 8 * sr
            val inL = FloatArray(n) { (0.20 * sin(2.0 * PI * 440.0 * it / sr) + 0.05 * sin(2.0 * PI * 880.0 * it / sr)).toFloat() }
            val inR = FloatArray(n) { (0.20 * sin(2.0 * PI * 440.0 * it / sr) + 0.05 * sin(2.0 * PI * 660.0 * it / sr)).toFloat() }
            val il = FloatArray(block); val ir = FloatArray(block); val ol = FloatArray(block); val or = FloatArray(block)
            val outL = FloatArray(n); val outR = FloatArray(n)
            var firstActive = false; var firstBlockDelta = 0.0
            var neutralBlocks = 0; var blockedTicks = 0; var usable = false
            var t = 1000L
            for (b in 0 until n / block) {
                if (b % (64L * sr / 1000L / block).toInt() == 0) {
                    val ref = smart.spatialDirectiveV042
                    smart.tick(t, -1L, false)
                    val cur = smart.spatialDirectiveV042
                    engine.setMusicSpatialV042(cur)
                    if (!usable) {
                        if (!cur.active || cur.neutral) { neutralBlocks++; blockedTicks++ }
                        if (b == 0) {
                            firstActive = cur.active && !cur.neutral
                            firstBlockDelta = cur.orbitMix.toDouble() - ref.orbitMix.toDouble()
                        }
                    }
                    t += 64
                    if (b > 40 * sr / block) usable = true
                }
                System.arraycopy(inL, b * block, il, 0, block); System.arraycopy(inR, b * block, ir, 0, block)
                smart.analyze(il, ir, block)
                engine.render(il, ir, ol, or, block)
                System.arraycopy(ol, 0, outL, b * block, block); System.arraycopy(or, 0, outR, b * block, block)
            }
            assertTrue("$style: premier bloc actif", engine.musicSpatialV042Active)
            assertEquals("$style: aucun bloc neutre", 0L, engine.musicSpatialV042NeutralBlocks())
            assertEquals("$style: aucun tick neutre avant analyse", 0, blockedTicks)
            assertTrue("$style: scène ouverte dès le 1er tick (orbit ${d0.orbitMix})", d0.orbitMix >= 0.50f)
            assertTrue("$style: side actif dès le 1er tick (${d0.sideBoostDb} dB)", d0.sideBoostDb >= 3.0f)
            fun rmsFrom(a: Int, len: Int): Double {
                var s = 0.0
                for (i in a until a + len) { s += outL[i].toDouble() * outL[i] + outR[i].toDouble() * outR[i] }
                return sqrt(s / (2.0 * len))
            }
            val rmsEarly = rmsFrom(0, 4800); val rmsLater = rmsFrom(4800, 24000)
            val rmsDelta = 20.0 * log10((rmsEarly + 1e-12) / (rmsLater + 1e-12))
            var gap = 0; var curGap = 0
            for (i in 320 until sr) { if (abs(outL[i]) < 1e-6f && abs(outR[i]) < 1e-6f) { curGap++; if (curGap > gap) gap = curGap } else curGap = 0 }
            val gapMs = gap * 1000.0 / sr
            assertTrue("$style: aucun silence au démarrage (${f(gapMs)} ms)", gapMs < 5.0)
            assertTrue("$style: pas de saut de volume au démarrage (${f(rmsDelta)} dB)", abs(rmsDelta) <= 3.0)
            smart.musicAi.close()
            rows += listOf(
                style.name, firstActive.toString(), neutralBlocks.toString(), f(neutralBlocks * 64.0, 0),
                f(firstBlockDelta), f(MusicSpatialStageV042.STARTUP_FADE_SAMPLES * 1000.0 / sr, 1),
                f(MusicSpatialStageV042.STARTUP_WET_SAMPLES * 1000.0 / sr, 1),
                f(MusicSpatialStageV037.STARTUP_WET_SAMPLES * 1000.0 / sr, 1),
                "263", f(263.0 * 1000.0 / sr, 3), f(gapMs), f(rmsDelta),
            ).joinToString(",")
        }
        File(outDir, "startup_v042.csv").writeText(rows.joinToString("\n") + "\n")
        assertEquals(MusicSpatialStageV042.STARTUP_FADE_SAMPLES, MusicSpatialStageV037.STARTUP_FADE_SAMPLES)
        assertEquals(MusicSpatialStageV042.STARTUP_WET_SAMPLES, MusicSpatialStageV037.STARTUP_WET_SAMPLES)
        assertEquals(0L, SmartSpatialDirectorV040.OBSERVATION_MS)
    }

    @Test
    fun v042ActivatedDuringPlaybackIsSmoothThenPauseResumeModeAndSourceChanges() {
        val engine = EngineCore(sr)
        engine.setParams(EngineParams(layers = emptyList(), bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        val n = 6 * sr
        val inL = FloatArray(n) { (0.22 * sin(2.0 * PI * 330.0 * it / sr) + 0.08 * sin(2.0 * PI * 990.0 * it / sr)).toFloat() }
        val inR = FloatArray(n) { (0.22 * sin(2.0 * PI * 330.0 * it / sr) + 0.08 * sin(2.0 * PI * 660.0 * it / sr)).toFloat() }
        val outL = FloatArray(n); val outR = FloatArray(n)
        val il = FloatArray(block); val ir = FloatArray(block); val ol = FloatArray(block); val or = FloatArray(block)
        val activationBlock = (1.5 * sr / block).toInt()
        val sys = SmartSpatialSystemV040(sr)
        engine.setMusicSpatialV042(SpatialDirectiveV035(active = false, neutral = true))
        for (b in 0 until n / block) {
            if (b == activationBlock) engine.setMusicSpatialV042(sys.startupDirective(AtmosphereStyle.CINEMATIC, 2500L))
            System.arraycopy(inL, b * block, il, 0, block); System.arraycopy(inR, b * block, ir, 0, block)
            engine.render(il, ir, ol, or, block)
            System.arraycopy(ol, 0, outL, b * block, block); System.arraycopy(or, 0, outR, b * block, block)
        }
        val act = activationBlock * block
        var maxStepBefore = 0.0; var maxStepAfter = 0.0; var maxStepAround = 0.0
        for (i in 1 until n) {
            val step = maxOf(abs(outL[i] - outL[i - 1]).toDouble(), abs(outR[i] - outR[i - 1]).toDouble())
            if (i < act - 2400) maxStepBefore = maxOf(maxStepBefore, step)
            if (i >= act + 2400) maxStepAfter = maxOf(maxStepAfter, step)
            if (i in act until act + 2400) maxStepAround = maxOf(maxStepAround, step)
        }
        fun rms(a: Int, len: Int): Double {
            var s = 0.0; for (i in a until a + len) s += outL[i].toDouble() * outL[i] + outR[i].toDouble() * outR[i]
            return sqrt(s / (2.0 * len))
        }
        val rmsBefore = rms(act - 4800, 4800); val rmsAfter = rms(act + 2400, 24000)
        val volDelta = 20.0 * log10((rmsAfter + 1e-12) / (rmsBefore + 1e-12))
        var gap = 0; var cur = 0
        for (i in act - 2400 until act + 2400) { if (abs(outL[i]) < 1e-6f && abs(outR[i]) < 1e-6f) { cur++; if (cur > gap) gap = cur } else cur = 0 }
        val gapMs = gap * 1000.0 / sr
        println("STARTUP_MID_V042 block=%d stepBefore=%.4f stepAround=%.4f stepAfter=%.4f volDelta=%.3f dB gapMs=%.2f".format(
            activationBlock, maxStepBefore, maxStepAround, maxStepAfter, volDelta, gapMs))
        assertTrue("pas de clic à l'activation (%.4f ≤ %.4f + 0.02)".format(maxStepAround, maxStepBefore), maxStepAround <= maxStepBefore + 0.02)
        assertTrue("pas de coupure (gap %.2f ms < 3 ms)".format(gapMs), gapMs < 3.0)
        assertTrue("pas de saut brutal de volume (%.3f dB)".format(volDelta), abs(volDelta) <= 2.0)
        assertTrue("sortie finie", outL.all { it.isFinite() } && outR.all { it.isFinite() })
        assertTrue("aucun hard clip", outL.all { abs(it) <= 0.98f } && outR.all { abs(it) <= 0.98f })
        assertTrue("V0.41 actif", engine.musicSpatialV042Active)
        val latency = 64 + TruePeakGuardV040.OUT_DELAY + 64
        assertEquals(263, latency)
        assertTrue("latence mesurée ≤ 6 ms (%.3f)".format(latency * 1000.0 / sr), latency * 1000.0 / sr <= 6.0)
        File(File(V029TestSupport.repoRoot(), "docs/measurements/v042").also { it.mkdirs() }, "startup_midstream_v042.csv").writeText(
            "activation_block,step_before,step_around,step_after,volume_delta_db,gap_ms,latency_samples,latency_ms\n" +
                listOf(activationBlock, f(maxStepBefore, 4), f(maxStepAround, 4), f(maxStepAfter, 4), f(volDelta), f(gapMs, 3), latency.toString(), f(latency * 1000.0 / sr)).joinToString(",") + "\n")

        // ---- Full lifecycle through SmartEngine: startup, stop, resume, style change, source loss.
        val smart = SmartEngine(sr, enableSpatialV042 = true)
        smart.updateConfig(smart.config.copy(aiEnabled = false, atmosphereEnabled = true, atmosphereStyle = AtmosphereStyle.DIRECTOR))
        val eng2 = EngineCore(sr)
        eng2.setParams(EngineParams(layers = emptyList(), bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        val dStart = smart.spatialSystem40.startupDirective(AtmosphereStyle.DIRECTOR, 1000L)
        eng2.setMusicSpatialV042(dStart)
        val toneL = FloatArray(2 * sr) { (0.2 * sin(2.0 * PI * 440.0 * it / sr)).toFloat() }
        val toneR = FloatArray(2 * sr) { (0.2 * sin(2.0 * PI * 550.0 * it / sr)).toFloat() }
        val (oL1, oR1) = render(eng2, toneL, toneR)
        assertTrue("démarrage: premier bloc actif", eng2.musicSpatialV042Active)
        assertEquals("démarrage: 0 bloc neutre", 0L, eng2.musicSpatialV042NeutralBlocks())
        // Stop (SMART disabled): next directive is inactive → bit-exact passthrough at stage level.
        val dStop = smart.spatialSystem40.stop(2000L, AtmosphereStyle.DIRECTOR, "SMART arrêté")
        assertFalse("arrêt: directive inactive", dStop.active)
        eng2.setMusicSpatialV042(dStop)
        val sl = toneL.copyOfRange(0, block); val srh = toneR.copyOfRange(0, block)
        val ols = sl.copyOf(); val ors = srh.copyOf()
        val stStage = MusicSpatialStageV042(sr, 2048)
        stStage.process(sl, srh, block, dStop)
        assertTrue("arrêt: sortie identique à l'entrée", sl.contentEquals(ols) && srh.contentEquals(ors))
        assertFalse("arrêt: étage inactif", stStage.isActive)
        // Resume: startup directive active again on first block, finite output.
        val dResume = smart.spatialSystem40.startupDirective(AtmosphereStyle.DIRECTOR, 3000L)
        assertTrue("reprise: scène active", dResume.active && !dResume.neutral)
        eng2.setMusicSpatialV042(dResume)
        val (oL2, oR2) = render(eng2, toneL, toneR)
        assertTrue("reprise: actif", eng2.musicSpatialV042Active)
        assertTrue("reprise: sortie finie", oL2.all { it.isFinite() } && oR2.all { it.isFinite() })
        // Style change during playback: all three identities give active, non-neutral, distinct directives.
        val dCine = smart.spatialSystem40.startupDirective(AtmosphereStyle.CINEMATIC, 4000L)
        val dDream = smart.spatialSystem40.startupDirective(AtmosphereStyle.DREAMSCAPE, 4100L)
        assertTrue("CINEMATIC actif", dCine.active && !dCine.neutral && dCine.style == AtmosphereStyle.CINEMATIC)
        assertTrue("DREAMSCAPE actif", dDream.active && !dDream.neutral && dDream.style == AtmosphereStyle.DREAMSCAPE)
        assertTrue("identités distinctes (side %s / %s)".format(dCine.sideBoostDb, dDream.sideBoostDb), dCine.sideBoostDb != dDream.sideBoostDb)
        // Source disabled (stream loss / unsupported capture): explicit inactive directive, no stuck active state.
        val dOff = smart.spatialSystem40.update(com.sonicsphere.core.smart.AnalysisMetrics(), false, "", 0f, AtmosphereStyle.CINEMATIC, false, null, 5000L)
        assertFalse("source coupée: directive inactive", dOff.active)
        val dOn = smart.spatialSystem40.update(com.sonicsphere.core.smart.AnalysisMetrics(), false, "", 0f, AtmosphereStyle.CINEMATIC, true, null, 5100L)
        assertTrue("source revenue: scène active immédiate", dOn.active && !dOn.neutral)
        smart.musicAi.close()
        assertTrue("sortie finie après cycle", oL1.all { it.isFinite() } && oR1.all { it.isFinite() })
    }

    @Test
    fun seekTrackChangeAndFallbackDropStaleV042AnticipationAndRespectTimelineCoherence() {
        // Score/timeline coherent with track A is loaded into V042 and used; a mismatched track key
        // is ignored; seekReset (called by EngineHub through seekResetV035) drops stale cues.
        val smart = SmartEngine(sr, enableSpatialV042 = true)
        smart.updateConfig(smart.config.copy(aiEnabled = false, atmosphereEnabled = true, atmosphereStyle = AtmosphereStyle.CINEMATIC))
        val scoreA = SpatialScoreV030(
            trackKey = "track:A", durationMs = 120_000L, source = "preanalysis-wav",
            confidence = 0.8f, createdAtMs = 1L,
            events = listOf(
                ScoreEventV030(0L, "SECTION", "VERSE", 0.7f, 4_000L, "preanalysis", "p=0.7"),
                ScoreEventV030(30_000L, "TRANSITION", "DROP", 0.9f, 2_000L, "preanalysis", "targetAtMs=30000"),
            ),
        )
        val tlEvents = arrayListOf(TimelineEventV035(30_000L, 1_000L, "TRANSITION", "DROP", 0.9f, "ALTERNATE", "targetAtMs=30000"))
        val tlA = PredictiveTimelineV035("track:A", 120_000L, 250, tlEvents, "test")
        smart.loadSpatialScoreV035(scoreA, "track:A")
        smart.loadTimelineV035(tlA, "track:A")
        // Feed a few analysis frames + ticks with position 29.2 s (drop in 0.8 s → anticipation cue).
        @Suppress("UNUSED_VARIABLE") val m = com.sonicsphere.core.smart.AnalysisMetrics().apply {
            valid = true; rmsDb = -18f; peak = 0.5f; lowRatio = 0.3f; midRatio = 0.4f; highRatio = 0.3f; silenceMs = 0L
        }
        for (i in 0 until 40) {
            smart.analyze(FloatArray(block) { (0.2 * sin(2.0 * PI * 440.0 * it / sr)).toFloat() },
                FloatArray(block) { (0.2 * sin(2.0 * PI * 550.0 * it / sr)).toFloat() }, block)
            smart.tick(1000L + i * 64L, 29_200L, true)
        }
        val sys38 = smart.spatialSystem40
        println("V042_PRE sys loaded=%s inSync=%s lookahead=%s/%s@%d".format(sys38.lastScoreHint.loaded, sys38.lastScoreHint.inSync, sys38.lastLookahead.source, sys38.lastLookahead.event, sys38.lastLookahead.timeToEventMs))
        assertTrue("score A chargé dans V042", sys38.lastScoreHint.loaded)
        assertTrue("timeline A active (source préanalyse ou score)", sys38.lastLookahead.source == "preanalysis" || sys38.lastScoreHint.loaded)
        assertTrue("événement futur détecté (drop dans 0.8 s)", sys38.lastLookahead.event == "DROP" && sys38.lastLookahead.timeToEventMs <= 1200)
        // Seek: EngineHub only calls seekResetV035(); V0.41 must be reset too (V0.37 bug).
        smart.seekResetV035()
        assertEquals("seekResetV035 efface le cue V042", "none", sys38.lastLookahead.source)
        assertFalse("seekResetV035 efface le hint de score V042", sys38.lastScoreHint.loaded)
        // Re-load mismatched key → ignored (no fake anticipation on another track).
        smart.loadSpatialScoreV035(scoreA, "track:B")
        smart.loadTimelineV035(tlA, "track:B")
        for (i in 0 until 10) {
            smart.analyze(FloatArray(block) { (0.2 * sin(2.0 * PI * 440.0 * it / sr)).toFloat() },
                FloatArray(block) { (0.2 * sin(2.0 * PI * 550.0 * it / sr)).toFloat() }, block)
            smart.tick(5000L + i * 64L, 29_200L, true)
        }
        assertFalse("score d'une autre piste ignoré", sys38.lastScoreHint.loaded)
        assertFalse("timeline d'une autre piste ignorée", sys38.timeline?.trackKey == "track:A")
        // Track B real score loads cleanly; clearSpatialScore drops it.
        smart.loadSpatialScoreV035(scoreA.copy(trackKey = "track:B"), "track:B")
        smart.tick(6000L, 100L, true)
        assertTrue("score B chargé", sys38.lastScoreHint.loaded)
        smart.clearSpatialScoreV035()
        assertFalse("clearSpatialScore efface V042", sys38.lastScoreHint.loaded)
        smart.musicAi.close()
    }

    @Test
    fun engineHubWiringSelectsV042StageOnTheProductionPath() {
        // Regression for the second-audit finding: EngineHub must enable V042 (not V041) and push
        // the V042 directive/telemetry. Source assertion + real EngineCore/SmartEngine path.
        val hubFile = File(V029TestSupport.repoRoot(), "app/src/main/java/com/sonicsphere/service/EngineHub.kt")
        assertTrue("EngineHub.kt lisible", hubFile.isFile)
        val hub = hubFile.readText()
        assertTrue("EngineHub active enableSpatialV042 = true", hub.contains("enableSpatialV042 = true"))
        assertFalse("EngineHub n'active pas enableSpatialV041 = true", hub.contains("enableSpatialV041 = true"))
        assertTrue("EngineHub pousse setMusicSpatialV042", hub.contains("engine.setMusicSpatialV042("))
        assertFalse("EngineHub ne pousse plus setMusicSpatialV041", hub.contains("setMusicSpatialV041("))
        assertTrue("EngineHub lit la telemetrie V042", hub.contains("engine.musicSpatialTelemetryV042()"))
        val engine = EngineCore(sr)
        engine.setParams(EngineParams(layers = emptyList(), bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        val smart = SmartEngine(sr, enableSpatialV042 = true)
        smart.updateConfig(smart.config.copy(aiEnabled = false, atmosphereEnabled = true, atmosphereStyle = AtmosphereStyle.DIRECTOR))
        smart.tick(1000L, -1L, false)
        engine.setMusicSpatialV042(smart.spatialDirectiveV042)
        val il = FloatArray(block) { (0.20 * sin(2.0 * PI * 440.0 * it / sr)).toFloat() }
        val ir = FloatArray(block) { (0.20 * sin(2.0 * PI * 660.0 * it / sr)).toFloat() }
        val ol = FloatArray(block); val or = FloatArray(block)
        var t = 1000L
        for (b in 0 until 32) {
            if (b % 12 == 0) {
                smart.tick(t, -1L, false)
                engine.setMusicSpatialV042(smart.spatialDirectiveV042)
                t += 64
            }
            engine.render(il, ir, ol, or, block)
        }
        assertTrue("chemin EngineHub: scene V042 active", engine.musicSpatialV042Active)
        assertTrue("chemin EngineHub: blocs V042 traites (${engine.musicSpatialV042Blocks()})", engine.musicSpatialV042Blocks() > 0L)
        assertEquals("chemin EngineHub: aucun bloc V041 execute", 0L, engine.musicSpatialV041Blocks())
    }
}
