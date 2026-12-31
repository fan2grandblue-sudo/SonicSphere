package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * v0.34 — measurable distortion / nonlinearity bench (stage only, static directive, JVM 48 kHz).
 * Pure tone or two-tone pair played through MusicSpatialStageV030 / V032 / V033 / V034 with a fixed
 * directive (no movement, no reverb, no engine limiter). Any guard / limiter / servo modulation
 * adds harmonics and sidebands; reported: THD, THD+N, IMD, sample peak, 4× oversampled TP estimate.
 * Not a certified distortion meter, no listening claim.
 */
class V034DistortionTest {
    private val sr = 48000
    private val block = 256
    private val names = arrayOf("v030", "v032", "v033", "v034")

    private fun runStage(version: Int, l: FloatArray, r: FloatArray, az: Float = 0.35f): Pair<FloatArray, FloatArray> {
        val n = min(l.size, r.size)
        val outL = l.copyOf(n); val outR = r.copyOf(n)
        val bl = FloatArray(block); val br = FloatArray(block)
        val stage30 = if (version == 0) MusicSpatialStageV030(sr) else null
        val stage32 = if (version == 1) MusicSpatialStageV032(sr) else null
        val stage33 = if (version == 2) MusicSpatialStageV033(sr) else null
        val stage34 = if (version == 3) MusicSpatialStageV034(sr) else null
        val d34 = SpatialDirectiveV034(
            style = AtmosphereStyle.CINEMATIC, active = true, orbitMix = 0.80f, wideMix = 0.48f, airMix = 0.24f,
            azimuth = az, azimuthHigh = -az, azimuthAir = az, distance = 0.60f, elevation = 0.15f,
            width = 0.88f, air = 0.70f, reflections = 0.70f, reverbDb = -60f, bassTrimDb = 0f, sideBoostDb = 5.0f,
            protectVoice = true,
        )
        val d33 = SpatialDirectiveV033(
            style = AtmosphereStyle.CINEMATIC, active = true, orbitMix = 0.80f, wideMix = 0.48f, airMix = 0.24f,
            azimuth = az, azimuthHigh = -az, azimuthAir = az, distance = 0.60f, elevation = 0.15f,
            width = 0.88f, air = 0.70f, reflections = 0.70f, reverbDb = -60f, bassTrimDb = 0f, sideBoostDb = 5.0f,
            protectVoice = true,
        )
        val d32 = SpatialDirectiveV032(
            style = AtmosphereStyle.CINEMATIC, active = true, orbitMix = 0.80f, wideMix = 0.48f, airMix = 0.24f,
            azimuth = az, azimuthHigh = -az, azimuthAir = az, distance = 0.60f, elevation = 0.15f,
            width = 0.88f, air = 0.70f, reflections = 0.70f, reverbDb = -60f, bassTrimDb = 0f, sideBoostDb = 5.0f,
        )
        val d30 = SpatialDirectiveV030(
            style = AtmosphereStyle.CINEMATIC, active = true, orbitMix = 0.80f, wideMix = 0.48f, airMix = 0.24f,
            azimuth = az, azimuthHigh = -az, azimuthAir = az, distance = 0.60f, elevation = 0.15f,
            width = 0.88f, air = 0.70f, reflections = 0.70f, reverbDb = -60f, bassTrimDb = 0f, sideBoostDb = 5.0f,
        )
        var pos = 0
        while (pos + block <= n) {
            System.arraycopy(l, pos, bl, 0, block); System.arraycopy(r, pos, br, 0, block)
            when (version) {
                0 -> stage30!!.process(bl, br, block, d30)
                1 -> stage32!!.process(bl, br, block, d32)
                2 -> stage33!!.process(bl, br, block, d33)
                else -> stage34!!.process(bl, br, block, d34)
            }
            System.arraycopy(bl, 0, outL, pos, block); System.arraycopy(br, 0, outR, pos, block)
            pos += block
        }
        return outL to outR
    }

    private fun tonePower(l: FloatArray, r: FloatArray, start: Int, len: Int, f: Double): Double {
        var reL = 0.0; var imL = 0.0; var reR = 0.0; var imR = 0.0
        val w = 2.0 * PI * f / sr
        for (i in 0 until len) {
            val c = cos(w * i); val s = sin(w * i)
            val a = l[start + i].toDouble(); val b = r[start + i].toDouble()
            reL += a * c; imL += a * s; reR += b * c; imR += b * s
        }
        return (reL * reL + imL * imL + reR * reR + imR * imR) * 2.0 / (len.toDouble() * len)
    }

    private fun totalPower(l: FloatArray, r: FloatArray, start: Int, len: Int): Double {
        var s = 0.0
        for (i in 0 until len) { val a = l[start + i].toDouble(); val b = r[start + i].toDouble(); s += a * a + b * b }
        return s / len
    }

    private fun db(v: Double): Double = 10.0 * log10(max(v, 1e-30))

    @Test
    fun measurableDistortionAcrossVersions() {
        val n = (5.0 * sr).toInt()
        val start = 2 * sr
        val len = 3 * sr
        val rows = ArrayList<String>()
        fun f(v: Double, d: Int = 2) = String.format(Locale.ROOT, "%.${d}f", v)
        fun sine(amp: Double, f0: Double): FloatArray = FloatArray(n) { (amp * sin(2.0 * PI * f0 * it / sr)).toFloat() }
        fun twoTone(amp: Double, f1: Double, f2: Double): FloatArray = FloatArray(n) {
            (amp * sin(2.0 * PI * f1 * it / sr) + amp * sin(2.0 * PI * f2 * it / sr)).toFloat()
        }
        data class Case(val test: String, val inputMode: String, val amp: Double, val f1: Double, val f2: Double, val sig: FloatArray, val hot: Boolean)
        val cases = listOf(
            Case("sine_440", "mono 440 Hz sine", 0.35, 440.0, 0.0, sine(0.35, 440.0), false),
            Case("sine_440_hot", "mono 440 Hz sine", 0.90, 440.0, 0.0, sine(0.90, 440.0), true),
            Case("sine_440_xhot", "mono 440 Hz sine", 0.98, 440.0, 0.0, sine(0.98, 440.0), true),
            Case("two_tone_1k_1k35", "mono 1.00 + 1.35 kHz", 0.30, 1000.0, 1350.0, twoTone(0.30, 1000.0, 1350.0), false),
            Case("two_tone_1k_1k35_hot", "mono 1.00 + 1.35 kHz", 0.42, 1000.0, 1350.0, twoTone(0.42, 1000.0, 1350.0), true),
            Case("two_tone_80_1k", "mono 80 Hz + 1 kHz (bass + voice)", 0.30, 80.0, 1000.0, twoTone(0.30, 80.0, 1000.0), false),
            Case("two_tone_80_1k_hot", "mono 80 Hz + 1 kHz (bass + voice)", 0.45, 80.0, 1000.0, twoTone(0.45, 80.0, 1000.0), true),
        )
        for (c in cases) {
            for (v in 0..3) {
                val (ol, or) = runStage(v, c.sig.copyOf(), c.sig.copyOf())
                val tot = totalPower(ol, or, start, len)
                val p1 = tonePower(ol, or, start, len, c.f1)
                val p2 = if (c.f2 > 0.0) tonePower(ol, or, start, len, c.f2) else 0.0
                val fund = p1 + p2
                val thd = if (c.f2 == 0.0) {
                    var h = 0.0
                    for (k in 2..10) h += tonePower(ol, or, start, len, c.f1 * k)
                    db(h / max(p1, 1e-30))
                } else 0.0
                val thdn = db((tot - fund) / max(fund, 1e-30))
                val imd = if (c.f2 > 0.0) {
                    val products = doubleArrayOf(
                        abs(2.0 * c.f1 - c.f2), abs(2.0 * c.f2 - c.f1),
                        c.f1 + c.f2, c.f2 - c.f1,
                        abs(3.0 * c.f1 - 2.0 * c.f2), abs(3.0 * c.f2 - 2.0 * c.f1),
                    )
                    var ip = 0.0
                    for (f in products) if (f > 1.0) ip += tonePower(ol, or, start, len, f)
                    db(ip / max(fund, 1e-30))
                } else 0.0
                var peak = 0.0
                for (i in start until start + len) peak = max(peak, max(abs(ol[i]).toDouble(), abs(or[i]).toDouble()))
                val tp = V034TestSupport.truePeak(ol, or)
                rows += listOf(c.test, names[v], c.inputMode, f(c.amp), f(c.f1, 1), f(c.f2, 1), f(thd), f(thdn), f(imd), f(peak, 4), f(tp, 4)).joinToString(",")
            }
        }
        val outDir = File(V029TestSupport.repoRoot(), "docs/measurements/v034"); outDir.mkdirs()
        File(outDir, "distortion_v034.csv").writeText(
            "test,version,input_mode,amplitude,f1_hz,f2_hz,thd_db,thdn_db,imd_db,out_peak,true_peak_est\n" + rows.joinToString("\n") + "\n",
        )
        assertEquals("7 cases × 4 versions", 28, rows.size)
        val parsed = rows.map { it.split(",") }.associateBy { "${it[0]}/${it[1]}" }
        fun g(test: String, v: String, k: Int) = parsed["$test/$v"]!![k].toDouble()
        for (c in cases) {
            val row = parsed["${c.test}/v034"]!!
            assertTrue("${c.test}: finite v0.34 distortion metrics", row.subList(6, 9).all { it.toDouble().isFinite() })
            assertTrue("${c.test}: v0.34 output finite peak (${row[9]})", row[9].toDouble().isFinite() && row[9].toDouble() < 4.0)
            assertTrue("${c.test}: v0.34 finite true-peak estimate", row[10].toDouble().isFinite())
            if (c.f2 == 0.0) {
                val thd = g(c.test, "v034", 6)
                assertTrue("${c.test}: v0.34 THD %.2f dB ≤ -60".format(thd), thd <= -60.0)
                assertTrue("${c.test}: v0.34 THD %.2f ≤ v0.33 %.2f + 1.0 dB".format(thd, g(c.test, "v033", 6)), thd <= g(c.test, "v033", 6) + 1.0)
            } else {
                val imd = g(c.test, "v034", 8)
                assertTrue("${c.test}: v0.34 IMD %.2f dB ≤ -55".format(imd), imd <= -55.0)
                assertTrue("${c.test}: v0.34 IMD %.2f ≤ v0.33 %.2f + 1.0 dB".format(imd, g(c.test, "v033", 8)), imd <= g(c.test, "v033", 8) + 1.0)
            }
            if (c.test == "two_tone_80_1k_hot") {
                assertTrue("${c.test}: v0.34 IMD %.2f within 8 dB of v0.30 %.2f".format(g(c.test, "v034", 8), g(c.test, "v030", 8)),
                    g(c.test, "v034", 8) <= g(c.test, "v030", 8) + 8.0)
            }
        }
        fun worstImd(v: String) = cases.filter { it.f2 > 0.0 }.maxOf { g(it.test, v, 8) }
        assertTrue("v0.34 worst IMD %.2f ≤ v0.33 worst %.2f + 1.5 dB".format(worstImd("v034"), worstImd("v033")), worstImd("v034") <= worstImd("v033") + 1.5)
        for (c in cases.filter { !it.hot }) {
            val row = parsed["${c.test}/v034"]!!
            if (c.f2 == 0.0) assertTrue("${c.test}/v034: THD ≤ -50", row[6].toDouble() <= -50.0)
            else assertTrue("${c.test}/v034: IMD ≤ -50", row[8].toDouble() <= -50.0)
        }
    }
}
