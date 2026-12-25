package com.sonicsphere.core.dsp

import com.sonicsphere.core.smart.SignalAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Unit tests for Auto EQ (bounded spectral balance correction) and the analyzer's 10-band measurement. */
class AutoEqTest {
    private val base = floatArrayOf(-8f, -9f, -10f, -11f, -12f, -13f, -15f, -18f, -22f, -27f)

    @Test
    fun flatSpectrumProducesNoCorrection() {
        val flat = FloatArray(10) { -10f }
        val g = AutoEq.compute(flat, valid = true)
        assertTrue("flat spectrum must not be corrected", g.all { abs(it) < 1e-4f })
        assertFalse(AutoEq.hasCorrection(g))
        assertTrue(AutoEq.describe(g).contains("aucune correction"))
    }

    @Test
    fun bumpIsCutAndDipIsLiftedWithinBounds() {
        val bump = base.copyOf()
        bump[5] += 12f
        val g = AutoEq.compute(bump, true)
        assertTrue("band 5 (1 kHz) bump must be cut: ${g[5]}", g[5] < -1.0f)
        assertTrue("band 5 cut must dominate its neighbours: ${g[4]}, ${g[6]}", g[5] < g[4] && g[5] < g[6])
        assertTrue("corrections must be bounded", g.all { abs(it) <= AutoEq.MAX_CORRECTION_DB + 1e-4f })
        assertEquals("average correction must stay neutral", 0f, g.average().toFloat(), 0.3f)

        val dip = base.copyOf()
        dip[2] -= 14f
        val gd = AutoEq.compute(dip, true)
        assertTrue("band 2 (125 Hz) dip must be lifted: ${gd[2]}", gd[2] > 0.6f)
        assertTrue("band 2 lift must dominate its neighbours: ${gd[1]}, ${gd[3]}", gd[2] > gd[1] && gd[2] > gd[3])
        assertTrue("corrections must be bounded", gd.all { abs(it) <= AutoEq.MAX_CORRECTION_DB + 1e-4f })
        assertTrue(AutoEq.hasCorrection(gd))
        val text = AutoEq.describe(gd)
        assertTrue("description lists frequency and dB: $text", text.contains("Hz") && text.contains("dB"))
    }

    @Test
    fun silenceInvalidAndNonFiniteInputsAreIgnored() {
        assertTrue(AutoEq.compute(FloatArray(10) { -90f }, true).all { it == 0f })
        assertTrue(AutoEq.compute(FloatArray(10) { -10f }, false).all { it == 0f })
        val nan = FloatArray(10) { -10f }
        nan[3] = Float.NaN
        assertTrue(AutoEq.compute(nan, true).all { it == 0f })
        assertTrue(AutoEq.compute(FloatArray(3), true).all { it == 0f })
        assertTrue(AutoEq.compute(FloatArray(10) { -10f }, true, maxCorrectionDb = 0f).all { it == 0f })
    }

    private fun analyze(signal: FloatArray): SignalAnalyzer {
        val a = SignalAnalyzer(48000)
        var pos = 0
        while (pos < signal.size) {
            val bn = minOf(2048, signal.size - pos)
            val bl = signal.copyOfRange(pos, pos + bn)
            a.analyze(bl, bl.copyOf(), bn)
            pos += bn
        }
        return a
    }

    @Test
    fun analyzerMeasuresTenOctaveBands() {
        val n = 48000
        val tone = FloatArray(n) { (0.4 * sin(2 * PI * 1000 * it / 48000.0)).toFloat() }
        val m = analyze(tone).current()
        assertTrue("analyzer must be valid", m.valid)
        assertEquals(10, m.bandShareDb.size)
        val maxIdx = m.bandShareDb.indices.maxByOrNull { m.bandShareDb[it] }
        assertEquals("1 kHz sine must dominate the 1 kHz band (index 5)", 5, maxIdx)
        assertTrue("dominant band share must be high: ${m.bandShareDb[5]}", m.bandShareDb[5] > -6f)
        assertTrue(
            "other bands must stay far below: ${m.bandShareDb.toList()}",
            m.bandShareDb.filterIndexed { i, _ -> i != 5 }.all { it < -20f },
        )

        val low = FloatArray(n) { i ->
            (0.4 * sin(2 * PI * 80 * i / 48000.0) + 0.02 * sin(2 * PI * 1000 * i / 48000.0)).toFloat()
        }
        val ml = analyze(low).current()
        assertEquals("80 Hz must dominate the 62 Hz band (index 1)", 1, ml.bandShareDb.indices.maxByOrNull { ml.bandShareDb[it] })
        assertTrue("80 Hz band must exceed 1 kHz band by 15 dB", ml.bandShareDb[1] > ml.bandShareDb[5] + 15f)

        // Digital silence yields the -90 dB floor, which Auto EQ ignores.
        val silent = analyze(FloatArray(n)).current()
        assertTrue(silent.bandShareDb.all { it <= -60f })
        assertTrue(AutoEq.compute(silent.bandShareDb, silent.valid).all { it == 0f })
    }
}
