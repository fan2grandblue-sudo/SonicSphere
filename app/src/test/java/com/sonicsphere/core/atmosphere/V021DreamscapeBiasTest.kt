package com.sonicsphere.core.atmosphere

import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.21 — DREAMSCAPE right-ear bias regression.
 *
 * v0.20 applied (1) a plain stereo rotation to the music and (2) an amplitude pan to the bed.
 * Both moved energy from left to right on correlated material during the first half-cycle of
 * the slow 0.045 Hz motion: measured on the real excerpts the DREAMSCAPE balance leaned right
 * by up to 1.75 dB. These tests pin the v0.21 corrections: the orbit now cross-feeds a delayed
 * copy of the other channel (energy neutral) and the bed motion only breathes the stereo width.
 */
class V021DreamscapeBiasTest {
    private val sr = 24000
    private val block = 256

    private fun balanceDb(l: FloatArray, r: FloatArray): Double {
        var sl = 0.0; var sR = 0.0
        for (i in l.indices) { sl += l[i].toDouble() * l[i]; sR += r[i].toDouble() * r[i] }
        return 10.0 * log10((sl + 1e-20) / (sR + 1e-20))
    }

    private fun correlation(l: FloatArray, r: FloatArray): Double {
        var sl = 0.0; var sR = 0.0; var slr = 0.0
        for (i in l.indices) { sl += l[i].toDouble() * l[i]; sR += r[i].toDouble() * r[i]; slr += l[i].toDouble() * r[i] }
        return slr / sqrt(sl * sR + 1e-20)
    }

    /** Correlated "music-like" stereo: R is mostly L plus an independent part. */
    private fun correlatedPair(seconds: Double, leftHeavy: Float = 1f, rightHeavy: Float = 1f): Pair<FloatArray, FloatArray> {
        val n = (seconds * sr).toInt()
        val l = FloatArray(n); val r = FloatArray(n)
        var seed = 0x1234ABCDL
        fun rnd(): Double { seed = seed * 6364136223846793005L + 1442695040888963407L; return ((seed ushr 33).toInt() / 1073741824.0) - 1.0 }
        for (i in 0 until n) {
            val t = i.toDouble() / sr
            val common = 0.30 * sin(2 * PI * 146.8 * t) * (0.6 + 0.4 * sin(2 * PI * 0.11 * t)) +
                0.22 * sin(2 * PI * 220.0 * t + 0.5) + 0.14 * sin(2 * PI * 587.3 * t + 1.1) + 0.10 * rnd()
            val ownL = 0.12 * rnd(); val ownR = 0.12 * rnd()
            l[i] = ((common + ownL) * leftHeavy).toFloat()
            r[i] = ((common * 0.85 + ownR) * rightHeavy).toFloat()
        }
        return Pair(l, r)
    }

    @Test
    fun dreamscapeSourceOrbitIsEnergyNeutralOnCorrelatedAndMonoMaterial() {
        // 12 s = the first half-cycle of the 0.045 Hz motion, where the old rotation leaned right.
        val cases = listOf(
            Triple("correlated", 1f, 1f),
            Triple("right-heavy source", 0.8f, 1f),
            Triple("left-heavy source", 1f, 0.8f),
        )
        for ((label, lh, rh) in cases) {
            val (srcL, srcR) = correlatedPair(12.0, lh, rh)
            val inBal = balanceDb(srcL, srcR); val inCorr = correlation(srcL, srcR)
            val mixer = AtmosphereMixer(sr)
            mixer.setStyle(AtmosphereStyle.DREAMSCAPE)
            mixer.setBedCap(AtmosphereStyle.DREAMSCAPE.maxBedLevel)
            mixer.setTarget(FloatArray(AtmosphereLibrary.SIZE).apply { this[1] = 0.08f })
            mixer.setEnabled(true)
            val l = srcL.copyOf(); val r = srcR.copyOf()
            var b = 0
            while (b * block < l.size) {
                val n = minOf(block, l.size - b * block)
                val bl = l.copyOfRange(b * block, b * block + n); val br = r.copyOfRange(b * block, b * block + n)
                mixer.applySourceCharacter(bl, br, n)
                System.arraycopy(bl, 0, l, b * block, n); System.arraycopy(br, 0, r, b * block, n)
                b++
            }
            val outBal = balanceDb(l, r)
            val outCorr = correlation(l, r)
            assertTrue("$label: orbit really active (corr $inCorr -> $outCorr)", kotlin.math.abs(outCorr - inCorr) > 3e-4)
            // A centred source stays centred and any stereo source keeps its own balance direction:
            // the old plain rotation reached ~-3 dB on correlated material.
            assertTrue("$label: no durable ear bias (in $inBal dB, out $outBal dB)", kotlin.math.abs(outBal - inBal) <= 0.25)
            assertTrue("$label: stereo image stays coherent (corr ${"%.2f".format(outCorr)})", outCorr in 0.25..0.99)

            // Mono material must stay exactly centred (old rotation produced zero shift only by luck; pan produced bias).
            val m = srcL.copyOf(); val m2 = srcL.copyOf()
            val mm = AtmosphereMixer(sr)
            mm.setStyle(AtmosphereStyle.DREAMSCAPE); mm.setBedCap(AtmosphereStyle.DREAMSCAPE.maxBedLevel)
            mm.setTarget(FloatArray(AtmosphereLibrary.SIZE).apply { this[1] = 0.08f }); mm.setEnabled(true)
            b = 0
            while (b * block < m.size) {
                val n = minOf(block, m.size - b * block)
                val bl = m.copyOfRange(b * block, b * block + n); val br = m2.copyOfRange(b * block, b * block + n)
                mm.applySourceCharacter(bl, br, n)
                System.arraycopy(bl, 0, m, b * block, n); System.arraycopy(br, 0, m2, b * block, n)
                b++
            }
            assertTrue("$label semantics: mono stays centred (${"%.3f".format(balanceDb(m, m2))} dB)", kotlin.math.abs(balanceDb(m, m2)) <= 0.01)
        }
    }

    @Test
    fun dreamscapeStandaloneBedNeverLeansToTheRightEar() {
        // First 12 s of the bed (old amplitude pan: -0.38 dB) and full 22.2 s cycle.
        for (seconds in listOf(3.0, 12.0, 22.22)) {
            val mixer = AtmosphereMixer(sr)
            mixer.setStyle(AtmosphereStyle.DREAMSCAPE); mixer.setBedCap(AtmosphereStyle.DREAMSCAPE.maxBedLevel)
            val levels = FloatArray(AtmosphereLibrary.SIZE)
            for (id in listOf("organic_breath", "air_sheen", "ethereal_choir", "night_haze", "nocturnal_pad")) levels[AtmosphereLibrary.indexOf(id)] = 0.14f
            mixer.setTarget(levels); mixer.setEnabled(true)
            val blocks = (seconds * sr / block).toInt()
            val oL = FloatArray(block); val oR = FloatArray(block)
            val allL = FloatArray(blocks * block); val allR = FloatArray(blocks * block)
            for (b in 0 until blocks) {
                mixer.render(oL, oR, block, -14f)
                System.arraycopy(oL, 0, allL, b * block, block); System.arraycopy(oR, 0, allR, b * block, block)
            }
            val bal = balanceDb(allL, allR)
            assertTrue("DREAMSCAPE bed ${seconds}s: no durable ear bias (${"%.2f".format(bal)} dB)", kotlin.math.abs(bal) <= 0.12)
        }
    }

    @Test
    fun dreamscapeOnRealOrchestraKeepsTheSourceBalance() {
        val url = javaClass.classLoader!!.getResource("v021/audio/dynamic_orchestra.wav") ?: error("missing excerpt")
        var l = FloatArray(0); var r = FloatArray(0)
        DataInputStream(BufferedInputStream(FileInputStream(File(url.toURI())))).use { inp ->
            val h = ByteArray(12); inp.readFully(h)
            while (true) {
                val id = ByteArray(4); if (inp.read(id) < 4) break
                val size = Integer.reverseBytes(inp.readInt())
                if (String(id) == "data") {
                    val raw = ByteArray(size); inp.readFully(raw)
                    val frames = raw.size / 4; l = FloatArray(frames); r = FloatArray(frames)
                    for (i in 0 until frames) {
                        l[i] = ((raw[4 * i].toInt() and 0xFF) or (raw[4 * i + 1].toInt() shl 8)).toShort() / 32768f
                        r[i] = ((raw[4 * i + 2].toInt() and 0xFF) or (raw[4 * i + 3].toInt() shl 8)).toShort() / 32768f
                    }
                    break
                } else { var k = size.toLong(); while (k > 0) k -= inp.skip(k).coerceAtLeast(1) }
            }
        }
        val n = l.size / block
        for ((style, ids) in listOf(
            AtmosphereStyle.DREAMSCAPE to listOf("organic_breath", "air_sheen", "ethereal_choir", "night_haze", "nocturnal_pad"),
            AtmosphereStyle.CINEMATIC to listOf("sub_drone", "distant_choir"),
        )) {
            val engine = EngineCore(sr)
            engine.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
            val levels = FloatArray(AtmosphereLibrary.SIZE)
            for (id in ids) levels[AtmosphereLibrary.indexOf(id)] = 0.13f
            val ol = FloatArray(n * block); val or = FloatArray(n * block)
            val iL = FloatArray(block); val iR = FloatArray(block); val a = FloatArray(block); val b = FloatArray(block)
            for (bi in 0 until n) {
                if (bi == 0 || bi % 24 == 0) engine.setAtmosphere(true, levels, style.maxBedLevel, style)
                System.arraycopy(l, bi * block, iL, 0, block); System.arraycopy(r, bi * block, iR, 0, block)
                engine.render(iL, iR, a, b, block)
                System.arraycopy(a, 0, ol, bi * block, block); System.arraycopy(b, 0, or, bi * block, block)
            }
            val srcBal = balanceDb(l, r); val outBal = balanceDb(ol, or)
            assertTrue("${style.displayName} on real orchestra: no durable ear bias (source $srcBal -> out $outBal dB)", kotlin.math.abs(outBal - srcBal) <= 0.5)
        }
    }
}
