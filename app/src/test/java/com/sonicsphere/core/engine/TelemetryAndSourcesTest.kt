package com.sonicsphere.core.engine

import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

/** Telemetry, spectrum and visual-source outputs of [EngineCore] (read by the visualizer and diagnostics). */
class TelemetryAndSourcesTest {

    private val fs = 48000
    private val block = 256

    private fun sineLeftOnly(frames: Int, freq: Double = 440.0, amp: Double = 0.4): Pair<FloatArray, FloatArray> {
        val l = FloatArray(frames) { (amp * sin(2.0 * PI * freq * it / fs)).toFloat() }
        val r = FloatArray(frames)
        return l to r
    }

    private fun render(engine: EngineCore, l: FloatArray, r: FloatArray, frames: Int): Pair<FloatArray, FloatArray> {
        val outL = FloatArray(frames)
        val outR = FloatArray(frames)
        val bl = FloatArray(block); val br = FloatArray(block)
        val ol = FloatArray(block); val or = FloatArray(block)
        var off = 0
        while (off < frames) {
            val n = minOf(block, frames - off)
            System.arraycopy(l, off, bl, 0, n); System.arraycopy(r, off, br, 0, n)
            engine.render(bl, br, ol, or, n)
            System.arraycopy(ol, 0, outL, off, n); System.arraycopy(or, 0, outR, off, n)
            off += n
        }
        return outL to outR
    }

    @Test
    fun telemetryReportsLevelsBlocksAndCorrelation() {
        val engine = EngineCore(fs, 2048)
        engine.setParams(Modes.paramsFor(ModeId.ORIGINAL))
        val frames = fs
        val (l, r) = sineLeftOnly(frames) // left only: correlation must be ~0
        render(engine, l, r, frames)
        val t = engine.telemetry
        val expectedBlocks = ((frames + block - 1) / block).toLong() // remainder block included
        assertTrue("blocks counted (${t.blocks} vs $expectedBlocks)", t.blocks == expectedBlocks)
        assertTrue("input peak measured (${t.inPeak})", t.inPeak > 0.35f && t.inPeak < 0.45f)
        assertTrue("output peak measured (${t.outPeak})", t.outPeak > 0.35f)
        // Left-only sine of amplitude 0.4 -> stereo RMS = 0.4 / sqrt(2) / sqrt(2) ≈ 0.2.
        assertTrue("rms measured (${t.outRms})", t.outRms > 0.15f && t.outRms < 0.30f)
        assertTrue("time advanced (${t.timeSec})", abs(t.timeSec - 1f) < 0.02f)
        assertTrue("block time measured", t.avgBlockNanos > 0f)
        assertTrue("left-only signal has near-zero correlation (${t.correlation})", abs(t.correlation) < 0.2f)

        // Centered identical channels -> correlation near +1.
        val engine2 = EngineCore(fs, 2048)
        engine2.setParams(Modes.paramsFor(ModeId.ORIGINAL))
        val stereoL = FloatArray(frames) { (0.3 * sin(2.0 * PI * 330.0 * it / fs)).toFloat() }
        render(engine2, stereoL, stereoL.copyOf(), frames)
        assertTrue("identical channels correlate (${engine2.telemetry.correlation})", engine2.telemetry.correlation > 0.95f)
    }

    @Test
    fun spectrumIsNormalizedFiniteAndReactsToSignal() {
        val engine = EngineCore(fs, 2048)
        engine.setParams(Modes.paramsFor(ModeId.ORIGINAL))
        val frames = fs
        val (l, r) = sineLeftOnly(frames, freq = 1000.0, amp = 0.5)
        render(engine, l, r, frames)
        assertTrue("spectrum sequence advanced (${engine.spectrumSeq})", engine.spectrumSeq > 10)
        val spec = FloatArray(EngineCore.SPECTRUM_BANDS)
        engine.copySpectrum(spec)
        assertTrue("all bands finite and in 0..1", spec.all { it.isFinite() && it >= 0f && it <= 1f })
        var maxBand = 0
        var maxVal = 0f
        for (i in spec.indices) if (spec[i] > maxVal) { maxVal = spec[i]; maxBand = i }
        assertTrue("a pure 1 kHz tone must produce noticeable spectrum energy (max=$maxVal)", maxVal > 0.35f)
        // 1 kHz is around band index 22..30 on the 30 Hz..18 kHz log scale.
        assertTrue("dominant band ($maxBand) should sit in the 0.6-1.6 kHz region", maxBand in 18..32)

        // Silence produces a much quieter spectrum than the tone.
        val engineQuiet = EngineCore(fs, 2048)
        engineQuiet.setParams(Modes.paramsFor(ModeId.ORIGINAL))
        render(engineQuiet, FloatArray(frames), FloatArray(frames), frames)
        val quietSpec = FloatArray(EngineCore.SPECTRUM_BANDS)
        engineQuiet.copySpectrum(quietSpec)
        assertTrue("quiet spectrum must be lower than tone spectrum", quietSpec.max() < maxVal - 0.15f)
    }

    @Test
    fun sourcesReflectActiveSpatialLayersAndMoveOverTime() {
        val source = Array(EngineCore.MAX_VIS) { LayerVis() }

        // Original/bypass: no spatial source.
        val bypass = EngineCore(fs, 2048)
        bypass.setParams(Modes.paramsFor(ModeId.ORIGINAL))
        render(bypass, sineLeftOnly(fs / 2).first, sineLeftOnly(fs / 2).second, fs / 2)
        assertEquals("bypass exposes no spatial source", 0, bypass.copySources(source))

        // 16D multilayer: four independent moving sources.
        val multi = EngineCore(fs, 2048)
        multi.setParams(Modes.paramsFor(ModeId.MULTILAYER_16D))
        val (l, r) = sineLeftOnly(fs)
        render(multi, l, r, fs / 4)
        val first = Array(EngineCore.MAX_VIS) { LayerVis() }
        val count = multi.copySources(first)
        assertEquals("16D exposes 4 spatial layers", 4, count)
        assertTrue("all layers are 16D", (0 until count).all { first[it].type == EffectType.LAYER_16D })
        assertTrue("all azimuths/elevations/distances finite",
            (0 until count).all { first[it].azimuthRad.isFinite() && first[it].elevation.isFinite() && first[it].distance in 0f..1f }
        )
        // Advance 1.5 s: the fast layer (0.31 Hz) must have moved significantly.
        val (l2, r2) = sineLeftOnly((fs * 1.5).toInt())
        render(multi, l2, r2, l2.size)
        val later = Array(EngineCore.MAX_VIS) { LayerVis() }
        multi.copySources(later)
        var moved = 0f
        for (i in 0 until count) moved = max(moved, abs(later[i].azimuthRad - first[i].azimuthRad))
        assertTrue("sources move over time (max azimuth delta=$moved)", moved > 0.15f)

        // Immersive exposes one pseudo-source; calibration stays within bounds.
        val imm = EngineCore(fs, 2048)
        imm.setParams(Modes.paramsFor(ModeId.IMMERSIVE_360))
        render(imm, l, r, fs / 2)
        assertEquals(1, imm.copySources(source))
        assertEquals(EffectType.IMMERSIVE, source[0].type)
    }

    @Test
    fun conflictDetectorDoesNotFlagBuiltInModesAsRisky() {
        for (spec in Modes.all) {
            val conflicts = ConflictDetector.analyze(spec.layers)
            val risky = conflicts.filter { it.severity != Conflict.Severity.INFO }
            assertTrue(
                "built-in mode ${spec.id} should not trigger non-info conflicts: ${risky.map { it.code }}",
                risky.isEmpty(),
            )
        }
        assertFalse("there is at least one built-in mode", Modes.all.isEmpty())
    }
}
