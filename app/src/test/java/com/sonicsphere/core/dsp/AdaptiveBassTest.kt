package com.sonicsphere.core.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

/** Unit tests for the Adaptive Bass processor (dynamic low shelf driven by the low-band energy share). */
class AdaptiveBassTest {
    private val fs = 48000
    private val block = 256

    private fun signal(frames: Int, bassFreq: Float, bassAmp: Float, midFreq: Float, midAmp: Float): FloatArray =
        FloatArray(frames) { i ->
            val t = i.toDouble() / fs
            (bassAmp * sin(2 * PI * bassFreq * t) + midAmp * sin(2 * PI * midFreq * t)).toFloat()
        }

    private fun lowBandEnergy(x: FloatArray, cutoffHz: Float = 150f): Double {
        val f = Biquad()
        f.set(FilterType.LOWPASS, fs, cutoffHz, 0.7071f, 0f)
        var acc = 0.0
        for (v in x) {
            val y = f.process(v).toDouble()
            acc += y * y
        }
        return acc
    }

    private fun process(unit: AdaptiveBass, l: FloatArray, r: FloatArray): Pair<FloatArray, FloatArray> {
        val outL = l.copyOf()
        val outR = r.copyOf()
        var pos = 0
        while (pos < outL.size) {
            val bn = minOf(block, outL.size - pos)
            val bl = outL.copyOfRange(pos, pos + bn)
            val br = outR.copyOfRange(pos, pos + bn)
            unit.process(bl, br, bn, fs)
            System.arraycopy(bl, 0, outL, pos, bn)
            System.arraycopy(br, 0, outR, pos, bn)
            pos += bn
        }
        return Pair(outL, outR)
    }

    @Test
    fun boostsBassPoorProgramProgressively() {
        val unit = AdaptiveBass()
        unit.maxBoostDb = 6f
        unit.targetShare = 0.35f

        // 150 ms only: the boost must be progressive, not a step.
        val head = signal(fs * 3 / 20, 80f, 0.02f, 1000f, 0.30f)
        process(unit, head, head)
        val after150 = unit.currentBoostDb
        assertTrue("boost must start progressively (after 150 ms: $after150 dB)", after150 > 0.1f && after150 < 4.0f)

        // 4 s: the shelf is almost fully open and really raises the low band.
        val dry = signal(fs * 4, 80f, 0.02f, 1000f, 0.30f)
        val (wetL, wetR) = process(unit, dry, dry)
        val after4s = unit.currentBoostDb
        assertTrue("bass-poor program must open the shelf (got $after4s dB)", after4s > 5.0f)
        assertTrue("boost must stay bounded by maxBoost (got $after4s dB)", after4s <= 6.01f)
        assertTrue("output must stay finite", wetL.all { it.isFinite() } && wetR.all { it.isFinite() })
        val ratio = lowBandEnergy(wetL) / lowBandEnergy(dry)
        assertTrue("low band must be clearly boosted (energy ratio=$ratio)", ratio > 1.3)
    }

    @Test
    fun leavesBassHeavyProgramAlone() {
        val unit = AdaptiveBass()
        unit.maxBoostDb = 6f
        unit.targetShare = 0.35f
        val dry = signal(fs * 3, 80f, 0.45f, 1000f, 0.06f)
        val (wetL, _) = process(unit, dry, dry)
        val boost = unit.currentBoostDb
        assertTrue("bass-heavy program must not be boosted (got $boost dB)", boost < 0.6f)
        val ratio = lowBandEnergy(wetL) / lowBandEnergy(dry)
        assertTrue("spectrum must stay essentially unchanged (ratio=$ratio)", ratio < 1.15)
    }

    @Test
    fun silenceDoesNotBoostAndResetClearsState() {
        val unit = AdaptiveBass()
        unit.maxBoostDb = 6f
        val zeros = FloatArray(fs / 2)
        val (zl, zr) = process(unit, zeros, zeros)
        assertTrue(zl.all { it == 0f } && zr.all { it == 0f })
        assertEquals(0f, unit.currentBoostDb, 1e-6f)

        val poor = signal(fs * 2, 80f, 0.01f, 1000f, 0.25f)
        process(unit, poor, poor)
        assertTrue("unit must have adapted before reset", unit.currentBoostDb > 1f)
        unit.reset()
        assertEquals(0f, unit.currentBoostDb, 1e-6f)
    }

    @Test
    fun maxBoostIsClampedToNineDb() {
        val unit = AdaptiveBass()
        unit.maxBoostDb = 50f
        unit.targetShare = 0.35f
        val poor = signal(fs * 6, 80f, 0.01f, 1000f, 0.12f)
        process(unit, poor, poor)
        val boost = unit.currentBoostDb
        assertTrue("boost must be clamped to 9 dB (got $boost)", boost > 7.5f && boost <= 9.01f)
    }
}
