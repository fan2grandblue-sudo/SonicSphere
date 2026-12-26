package com.sonicsphere.core.engine

import com.sonicsphere.core.dsp.LoudnessMode
import com.sonicsphere.core.dsp.LoudnessSettings
import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** v0.7.2 visualisation data: real engine buffers, background gating, bypass and six styles. */
class VisualizationDataTest {

    private val sr = 48000

    private fun render(engine: EngineCore, frames: Int, amp: Float = 0.3f, freq: Float = 440f) {
        val n = frames.coerceAtMost(2048)
        val block = 256
        var pos = 0
        while (pos < frames) {
            val bn = minOf(block, frames - pos)
            val bl = FloatArray(bn) { (amp * sin(2.0 * PI * freq * (pos + it) / sr)).toFloat() }
            val br = bl.copyOf()
            val ol = FloatArray(bn); val or = FloatArray(bn)
            engine.render(bl, br, ol, or, bn)
            pos += bn
        }
        if (n == 0) throw IllegalStateException()
    }

    @Test
    fun spectrumAndWaveformComeFromTheRealOutput() {
        val e = EngineCore(sr)
        e.setParams(EngineParams(bypass = true))
        render(e, sr / 2)
        val spec = FloatArray(EngineCore.SPECTRUM_BANDS)
        e.copySpectrum(spec)
        assertTrue("spectrum sequence must advance", e.spectrumSeq > 0)
        assertTrue("spectrum must contain real energy", spec.maxOf { it } > 0.05f)
        assertTrue("all spectrum bins must be in 0..1", spec.all { it.isFinite() && it in 0f..1f })
        val wave = FloatArray(EngineCore.WAVE_POINTS)
        e.copyWaveform(wave)
        assertTrue("waveform sequence must advance", e.waveSeq > 0)
        assertTrue("waveform must contain real samples", wave.maxOf { abs(it) } > 0.05f)
        assertTrue(wave.all { it.isFinite() && it in -1f..1f })
    }

    @Test
    fun silenceProducesZeroEnergy() {
        val e = EngineCore(sr)
        e.setParams(EngineParams(bypass = true))
        render(e, sr / 2, amp = 0f)
        val spec = FloatArray(EngineCore.SPECTRUM_BANDS)
        e.copySpectrum(spec)
        assertTrue("silence spectrum must be flat", spec.all { it <= 1e-4f })
        val wave = FloatArray(EngineCore.WAVE_POINTS)
        e.copyWaveform(wave)
        assertTrue("silence waveform must be flat", wave.all { abs(it) <= 1e-5f })
    }

    @Test
    fun backgroundSkipsFftAndWaveformWork() {
        val e = EngineCore(sr)
        e.visualizerActive = false
        e.setParams(EngineParams(bypass = true))
        render(e, sr)
        assertEquals("no spectrum analysis while hidden", 0L, e.spectrumSeq)
        assertEquals("no waveform publication while hidden", 0L, e.waveSeq)
        val spec = FloatArray(EngineCore.SPECTRUM_BANDS)
        e.copySpectrum(spec)
        assertTrue(spec.all { it == 0f })
        // Back on screen: real data resumes.
        e.visualizerActive = true
        render(e, sr)
        assertTrue(e.spectrumSeq > 0 && e.waveSeq > 0)
    }

    @Test
    fun bypassStillFeedsVisualisationsWhenVolumeOrNormalisationIsActive() {
        val e = EngineCore(sr)
        e.setParams(EngineParams(bypass = true))
        e.setVolume(70, false)
        e.setLoudness(LoudnessSettings(mode = LoudnessMode.TRACK, targetLufs = -16f))
        render(e, sr)
        assertTrue(e.telemetry.bypassBlend >= 0.995f)
        assertTrue(e.telemetry.bypassThroughLimiter)
        val spec = FloatArray(EngineCore.SPECTRUM_BANDS)
        e.copySpectrum(spec)
        assertTrue("visualizations must react to the real bypassed stream", spec.maxOf { it } > 0.05f)
        val wave = FloatArray(EngineCore.WAVE_POINTS)
        e.copyWaveform(wave)
        assertTrue(wave.maxOf { abs(it) } > 0.02f)
    }

    @Test
    fun spatialSourcesMatchActiveLayersAndStayFinite() {
        val e = EngineCore(sr)
        e.setParams(Modes.paramsFor(ModeId.ORBIT_8D))
        render(e, sr)
        val vis = Array(8) { LayerVis() }
        val count = e.copySources(vis)
        assertTrue("sources must be published for spatial layers", count > 0)
        for (i in 0 until count) {
            assertTrue(vis[i].azimuthRad.isFinite())
            assertTrue(vis[i].elevation.isFinite())
            assertTrue(vis[i].distance.isFinite())
            assertTrue(vis[i].mix.isFinite())
        }
        // Reset clears published sources (empty state).
        e.reset()
        assertEquals(0, e.copySources(vis))
    }

    @Test
    fun allSixVisualizerKeysAndStateFieldsAreExposedToHtml() {
        val state = com.sonicsphere.service.HubState(
            volumePercent = 130, volumeMuted = false, volumeGainDb = 2.3f,
            normMode = "TRACK", normEnabled = true, normTargetLufs = -15f, normGainDb = 1.2f,
            normMeasuredLufs = -17.4f, normSource = "metadata",
        )
        val json = com.sonicsphere.ui.buildPlasmaStateJson(state, emptyList())
        val o = org.json.JSONObject(json)
        assertEquals(130, o.getInt("volumePercent"))
        assertEquals(2.3, o.getDouble("volumeGainDb"), 0.001)
        assertEquals("TRACK", o.getString("normMode"))
        assertTrue(o.getBoolean("normEnabled"))
        assertEquals(-15.0, o.getDouble("normTargetLufs"), 0.001)
        assertEquals(-17.4, o.getDouble("normMeasuredLufs"), 0.001)
        assertEquals("metadata", o.getString("normSource"))
        for ((style, key) in mapOf("plasma" to "sonic_core", "particles" to "particles", "bars" to "spectrum", "rings" to "orbital", "waveform" to "waveform", "neural" to "neural")) {
            assertEquals(key, com.sonicsphere.ui.PlasmaControl.visualKey(style))
            assertNotNull(key)
        }
    }
}
