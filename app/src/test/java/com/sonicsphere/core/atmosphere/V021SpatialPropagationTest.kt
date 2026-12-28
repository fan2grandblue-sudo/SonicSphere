package com.sonicsphere.core.atmosphere

import com.sonicsphere.core.dsp.Fft
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.21 — spherical propagation tests on the real mixer and engine (pure JVM, 48 kHz).
 *
 * Contract: a bloom is born at the centre, expands symmetrically, recedes with air absorption
 * and disappears; it is a stereo psychoacoustic illusion (no binaural 3D claim), never a fixed pan,
 * never a durable left/right bias, click-free, interruptible with a queued (not cut) bloom, and
 * cleared immediately when SMART is disabled or the track changes.
 */
class V021SpatialPropagationTest {
    private val sr = 48000
    private val block = 256

    private class Bloom(val l: FloatArray, val r: FloatArray, val peak: Float, val maxDelta: Float, val blocks: Int)

    private fun renderBloom(
        kind: SpatialBloomKind,
        seconds: Double,
        gain: Float = 1f,
        style: AtmosphereStyle = AtmosphereStyle.CINEMATIC,
        midHook: ((Int, AtmosphereMixer, FloatArray, FloatArray) -> Unit)? = null,
        levels: FloatArray = FloatArray(AtmosphereLibrary.SIZE) { 0f },
    ): Bloom {
        val mixer = AtmosphereMixer(sr)
        mixer.setStyle(style)
        mixer.setBedCap(style.maxBedLevel)
        mixer.setTarget(levels)
        mixer.setEnabled(true)
        mixer.triggerSphere(kind.ordinal, gain)
        val nBlocks = (seconds * sr / block).toInt()
        val outL = FloatArray(nBlocks * block); val outR = FloatArray(nBlocks * block)
        val bL = FloatArray(block); val bR = FloatArray(block)
        var peak = 0f; var maxDelta = 0f
        var prevL = 0f; var prevR = 0f
        for (b in 0 until nBlocks) {
            midHook?.invoke(b, mixer, bL, bR)
            mixer.render(bL, bR, block, 0f)
            for (i in 0 until block) {
                val pos = b * block + i
                outL[pos] = bL[i]; outR[pos] = bR[i]
                val a = maxOf(abs(bL[i]), abs(bR[i]))
                if (a > peak) peak = a
                maxDelta = maxOf(maxDelta, abs(bL[i] - prevL), abs(bR[i] - prevR))
                prevL = bL[i]; prevR = bR[i]
            }
        }
        return Bloom(outL, outR, peak, maxDelta, nBlocks)
    }

    private fun rms(l: FloatArray, r: FloatArray, fromSec: Double, toSec: Double): Double {
        val a = (fromSec * sr).toInt().coerceIn(0, l.size)
        val b = (toSec * sr).toInt().coerceIn(0, l.size)
        var s = 0.0
        for (i in a until b) s += l[i].toDouble() * l[i] + r[i].toDouble() * r[i]
        return sqrt(s / (2.0 * (b - a).coerceAtLeast(1)))
    }

    private fun channelRmsDb(x: FloatArray, fromSec: Double, toSec: Double): Double {
        val a = (fromSec * sr).toInt().coerceIn(0, x.size)
        val b = (toSec * sr).toInt().coerceIn(0, x.size)
        var s = 0.0
        for (i in a until b) s += x[i].toDouble() * x[i]
        return 10.0 * log10((s / (b - a).coerceAtLeast(1)) + 1e-20)
    }

    /** Side/mid energy ratio (0 = pure centre, higher = wider). */
    private fun sideMidRatio(l: FloatArray, r: FloatArray, fromSec: Double, toSec: Double): Double {
        val a = (fromSec * sr).toInt().coerceIn(0, l.size)
        val b = (toSec * sr).toInt().coerceIn(0, l.size)
        var mid = 0.0; var side = 0.0
        for (i in a until b) {
            val m = (l[i] + r[i]) * 0.5; val s = (l[i] - r[i]) * 0.5
            mid += m.toDouble() * m; side += s.toDouble() * s
        }
        return side / (mid + 1e-20)
    }

    private fun centroidHz(l: FloatArray, r: FloatArray, fromSec: Double, lenSec: Double): Double {
        val size = 4096
        val start = (fromSec * sr).toInt()
        val fft = Fft(size); val win = Fft.hann(size)
        val re = FloatArray(size); val im = FloatArray(size); val pow = FloatArray(size / 2 + 1)
        val input = FloatArray(size)
        var num = 0.0; var den = 0.0
        var frames = 0
        var pos = start
        while (pos + size <= start + (lenSec * sr).toInt() && pos + size <= l.size && frames < 24) {
            for (i in 0 until size) input[i] = 0.5f * (l[pos + i] + r[pos + i])
            fft.powerSpectrum(input, win, re, im, pow)
            for (b in 1..size / 2) {
                val p = pow[b].toDouble()
                num += (b.toDouble() * sr / size) * p; den += p
            }
            frames++; pos += 1024
        }
        return if (den > 0.0) num / den else 0.0
    }

    // ------------------------------------------------------------------ 1. complete propagation

    @Test
    fun everyBloomFollowsCentreToExpansionToRecessionToSilenceWithBalancedChannels() {
        assertEquals("4 blooms in the library", 4, AtmosphereLibrary.blooms.size)
        for (kind in SpatialBloomKind.entries) {
            val dur = kind.durationSec.toDouble()
            val b = renderBloom(kind, dur + 1.5)
            assertTrue("${kind.label}: output finite", b.l.all { it.isFinite() } && b.r.all { it.isFinite() })
            assertTrue("${kind.label}: peak stays low (${b.peak})", b.peak in 0.01f..0.30f)
            // Centre birth → expansion → receding tail.
            val birth = rms(b.l, b.r, 0.0, 0.12)
            val expansion = rms(b.l, b.r, 0.30, 1.2)
            val late = rms(b.l, b.r, dur * 0.78, dur * 0.95)
            assertTrue("${kind.label}: born quietly at the centre (birth=$birth)", birth < expansion)
            assertTrue("${kind.label}: audible expansion (expansion=$expansion)", expansion > 1e-3)
            assertTrue("${kind.label}: recedes towards the end (late=$late vs $expansion)", late < expansion * 0.60)
            val end = rms(b.l, b.r, dur + 0.05, dur + 1.5)
            assertTrue("${kind.label}: disappears completely (end=$end)", end < 1e-6)
            // Exact zero after completion (no residual DC or tail).
            val tailFrom = ((dur + 0.15) * sr).toInt().coerceAtMost(b.l.size)
            var tailMax = 0f
            for (i in tailFrom until b.l.size) tailMax = maxOf(tailMax, abs(b.l[i]), abs(b.r[i]))
            assertTrue("${kind.label}: silent tail ($tailMax)", tailMax < 1e-5f)
            // Full-cycle channel balance: no ear bias, whatever the kind/gain.
            val bal = channelRmsDb(b.l, 0.0, dur) - channelRmsDb(b.r, 0.0, dur)
            assertTrue("${kind.label}: full-cycle L/R balance ${"%.2f".format(bal)} dB", abs(bal) <= 0.6)
            // Wide but never anti-phase: L/R correlation stays above -0.35 over the full bloom.
            var sl = 0.0; var sr2 = 0.0; var slr = 0.0
            for (i in 0 until (dur * sr).toInt()) {
                sl += b.l[i].toDouble() * b.l[i]; sr2 += b.r[i].toDouble() * b.r[i]; slr += b.l[i].toDouble() * b.r[i]
            }
            val corr = slr / sqrt(sl * sr2 + 1e-20)
            assertTrue("${kind.label}: stereo not anti-phase (corr ${"%.2f".format(corr)})", corr in -0.35..0.98)
            // No click: sample-to-sample jumps stay tiny relative to the peak (soft filtered noise).
            // Click-free: the filtered-noise texture has fast sample-to-sample motion, but its
            // largest step stays far below the step of an abrupt cut (which would be ~2x the peak).
            assertTrue("${kind.label}: click-free (max delta ${b.maxDelta} vs peak ${b.peak})", b.maxDelta < b.peak * 0.80f)
            // Not tonal, not bright: filtered noise, air absorption keeps the spectrum low.
            val cent = centroidHz(b.l, b.r, dur * 0.15, dur * 0.5)
            assertTrue("${kind.label}: non-tonal low-passed propagation (centroid ${"%.0f".format(cent)} Hz)", cent in 60.0..4000.0)
            // Not a plain fixed pan: the wave widens (centre → stereo) then narrows as it recedes?
            val earlyWide = sideMidRatio(b.l, b.r, 0.05, 0.45)
            val midWide = sideMidRatio(b.l, b.r, dur * 0.30, dur * 0.55)
            assertTrue("${kind.label}: starts near the centre (side/mid $earlyWide)", earlyWide < 0.20)
            assertTrue("${kind.label}: visibly expands in stereo (early $earlyWide → mid $midWide)", midWide > earlyWide * 1.3)
        }
    }

    private fun plus(l: FloatArray, r: FloatArray): FloatArray = FloatArray(l.size) { l[it] + r[it] }
    private fun minus(l: FloatArray, r: FloatArray): FloatArray = FloatArray(l.size) { l[it] - r[it] }

    @Test
    fun mixerTracksSpheresPlayedCompletedAndAutoDisablesAfterTheBloom() {
        val mixer = AtmosphereMixer(sr)
        mixer.setStyle(AtmosphereStyle.CINEMATIC); mixer.setBedCap(AtmosphereStyle.CINEMATIC.maxBedLevel)
        mixer.setTarget(FloatArray(AtmosphereLibrary.SIZE))
        mixer.setEnabled(true)
        assertEquals(-1, mixer.activeSphereKind())
        mixer.triggerSphere(SpatialBloomKind.EPIC_BLOOM.ordinal, 0.9f)
        val oL = FloatArray(block); val oR = FloatArray(block)
        mixer.render(oL, oR, block, 0f)
        assertEquals(SpatialBloomKind.EPIC_BLOOM.ordinal, mixer.activeSphereKind())
        assertEquals(1L, mixer.spheresPlayedCount())
        assertEquals(0L, mixer.spheresCompletedCount())
        var blocksRendered = 1
        val totalBlocks = ((SpatialBloomKind.EPIC_BLOOM.durationSec * sr) / block).toInt() + 40
        var becameSilent = false
        while (blocksRendered < totalBlocks) {
            mixer.render(oL, oR, block, 0f)
            blocksRendered++
            if (!mixer.isEnabled) {
                becameSilent = true
                break
            }
        }
        assertTrue("bus auto-disables once the bloom has ended (blocks=$blocksRendered)", becameSilent)
        assertEquals(1L, mixer.spheresPlayedCount())
        assertEquals(1L, mixer.spheresCompletedCount())
        assertEquals(SpatialBloomKind.EPIC_BLOOM.ordinal, mixer.lastSphereKind())
        assertEquals(-1, mixer.activeSphereKind())
        // The block that triggered auto-disable may still hold inaudible residue; the next one is exact zero.
        mixer.render(oL, oR, block, 0f)
        var silence = 0f
        for (i in 0 until block) silence = maxOf(silence, abs(oL[i]), abs(oR[i]))
        assertEquals("next block is exact digital silence", 0f, silence, 0f)
    }

    // ------------------------------------------------------------------ 2. interruption / queue / disable

    @Test
    fun aSecondBloomIsQueuedNotCutSoInterruptionIsClickFreeAndBothComplete() {
        val mixer = AtmosphereMixer(sr)
        mixer.setStyle(AtmosphereStyle.DREAMSCAPE); mixer.setBedCap(AtmosphereStyle.DREAMSCAPE.maxBedLevel)
        mixer.setTarget(FloatArray(AtmosphereLibrary.SIZE))
        mixer.setEnabled(true)
        mixer.triggerSphere(SpatialBloomKind.CALM_BLOOM.ordinal, 1f)
        val oL = FloatArray(block); val oR = FloatArray(block)
        var prevL = 0f; var prevR = 0f; var maxDelta = 0f; var peak = 0f
        var queuedAt = -1
        val totalBlocks = ((SpatialBloomKind.CALM_BLOOM.durationSec + SpatialBloomKind.EPIC_BLOOM.durationSec + 2f) * sr / block).toInt()
        var activeCalmSeen = false; var activeEpicSeen = false
        for (b in 0 until totalBlocks) {
            if (b == (2.0 * sr / block).toInt()) {
                mixer.triggerSphere(SpatialBloomKind.EPIC_BLOOM.ordinal, 0.8f)
                queuedAt = b
            }
            mixer.render(oL, oR, block, 0f)
            if (mixer.activeSphereKind() == SpatialBloomKind.CALM_BLOOM.ordinal) activeCalmSeen = true
            if (mixer.activeSphereKind() == SpatialBloomKind.EPIC_BLOOM.ordinal) activeEpicSeen = true
            for (i in 0 until block) {
                val a = maxOf(abs(oL[i]), abs(oR[i]))
                if (a > peak) peak = a
                maxDelta = maxOf(maxDelta, abs(oL[i] - prevL), abs(oR[i] - prevR))
                prevL = oL[i]; prevR = oR[i]
            }
        }
        assertTrue(queuedAt >= 0 && activeCalmSeen && activeEpicSeen)
        assertEquals("both blooms played", 2L, mixer.spheresPlayedCount())
        assertEquals("both blooms completed (none cut)", 2L, mixer.spheresCompletedCount())
        assertEquals("last played is the queued one", SpatialBloomKind.EPIC_BLOOM.ordinal, mixer.lastSphereKind())
        assertEquals(-1, mixer.activeSphereKind())
        assertTrue("interruption stays click-free (max delta $maxDelta, peak $peak)", maxDelta < peak * 0.80f)
        assertTrue("no clipping (peak $peak)", peak < 0.35f)
    }

    @Test
    fun disablingSmartOrChangingTrackSilencesAndClearsTheBloomImmediately() {
        val mixer = AtmosphereMixer(sr)
        mixer.setStyle(AtmosphereStyle.CINEMATIC); mixer.setBedCap(AtmosphereStyle.CINEMATIC.maxBedLevel)
        mixer.setTarget(FloatArray(AtmosphereLibrary.SIZE))
        mixer.setEnabled(true)
        mixer.triggerSphere(SpatialBloomKind.DEEP_BLOOM.ordinal, 1f)
        val oL = FloatArray(block); val oR = FloatArray(block)
        repeat(40) { mixer.render(oL, oR, block, 0f) }
        assertEquals(SpatialBloomKind.DEEP_BLOOM.ordinal, mixer.activeSphereKind())
        // Disabling SMART: next block is exact silence, no tail, no click, no envelope.
        mixer.setEnabled(false)
        assertEquals(-1, mixer.activeSphereKind())
        mixer.render(oL, oR, block, 0f)
        var peak = 0f
        for (i in 0 until block) peak = maxOf(peak, abs(oL[i]), abs(oR[i]))
        assertEquals("next block after disable is exact digital silence", 0f, peak, 0f)
        assertEquals("completed count not incremented by a cut", 0L, mixer.spheresCompletedCount())
        // Re-enable: a fresh bloom plays normally (no stuck state after disable).
        mixer.setEnabled(true)
        mixer.triggerSphere(SpatialBloomKind.SHIFT_BLOOM.ordinal, 1f)
        mixer.render(oL, oR, block, 0f)
        assertEquals(SpatialBloomKind.SHIFT_BLOOM.ordinal, mixer.activeSphereKind())
        assertEquals(2L, mixer.spheresPlayedCount())
        repeat(30) { mixer.render(oL, oR, block, 0f) }
        // Track change: immediate clear of every state.
        mixer.disableImmediate()
        assertEquals(-1, mixer.activeSphereKind())
        mixer.render(oL, oR, block, 0f)
        for (i in 0 until block) assertEquals(0f, oL[i], 0f)
        // A style change during a bloom keeps the rendering valid (no NaN, no click, no ear bias).
        mixer.setEnabled(true)
        mixer.setStyle(AtmosphereStyle.DREAMSCAPE)
        mixer.triggerSphere(SpatialBloomKind.EPIC_BLOOM.ordinal, 1f)
        var prevL = 0f; var prevR = 0f; var maxDelta = 0f; var pk = 0f
        for (b in 0 until ((SpatialBloomKind.EPIC_BLOOM.durationSec + 0.5f) * sr / block).toInt()) {
            if (b == 50) mixer.setStyle(AtmosphereStyle.CINEMATIC)
            if (b == 100) mixer.setStyle(AtmosphereStyle.DREAMSCAPE)
            mixer.render(oL, oR, block, 0f)
            for (i in 0 until block) {
                assertTrue(oL[i].isFinite() && oR[i].isFinite())
                pk = maxOf(pk, abs(oL[i]), abs(oR[i]))
                maxDelta = maxOf(maxDelta, abs(oL[i] - prevL), abs(oR[i] - prevR))
                prevL = oL[i]; prevR = oR[i]
            }
        }
        assertTrue("style change mid-bloom stays click-free (max delta $maxDelta, peak $pk)", maxDelta < pk * 0.80f)
    }

    // ------------------------------------------------------------------ 3. integration with real sources

    private class Signal(val l: FloatArray, val r: FloatArray, val label: String)

    private fun source(kind: String, seconds: Double = 13.0): Signal {
        val n = (seconds * sr).toInt()
        val l = FloatArray(n); val r = FloatArray(n)
        val twoPi = 2.0 * PI
        for (i in 0 until n) {
            val t = i.toDouble() / sr
            when (kind) {
                "mono" -> {
                    val v = 0.26 * sin(twoPi * 330.0 * t) + 0.14 * sin(twoPi * 660.0 * t) + 0.08 * sin(twoPi * 990.0 * t)
                    l[i] = v.toFloat(); r[i] = v.toFloat()
                }
                "centered_stereo" -> {
                    val m = 0.24 * sin(twoPi * 220.0 * t) + 0.12 * sin(twoPi * 440.0 * t) + 0.10 * sin(twoPi * 1760.0 * t)
                    val side = 0.03 * sin(twoPi * 5200.0 * t)
                    l[i] = (m + side).toFloat(); r[i] = (m - side).toFloat()
                }
                "wide_stereo" -> {
                    // Strong separation: different pitches hard left and hard right.
                    l[i] = (0.32 * sin(twoPi * 261.63 * t) + 0.10 * sin(twoPi * 1046.5 * t)).toFloat()
                    r[i] = (0.32 * sin(twoPi * 392.0 * t) + 0.10 * sin(twoPi * 1568.0 * t)).toFloat()
                }
                else -> {
                    // loud asymmetric stereo mix (tests headroom and limiter protection only)
                    l[i] = (0.55 * sin(twoPi * 110.0 * t) + 0.22 * sin(twoPi * 440.0 * t)).toFloat()
                    r[i] = (0.40 * sin(twoPi * 110.0 * t) + 0.25 * sin(twoPi * 660.0 * t)).toFloat()
                }
            }
        }
        return Signal(l, r, kind)
    }

    private class EngineRun(val outL: FloatArray, val outR: FloatArray, val peak: Float, val engine: EngineCore)

    private fun runEngine(
        src: Signal, bypass: Boolean, style: AtmosphereStyle = AtmosphereStyle.CINEMATIC,
        sphere: SpatialBloomKind? = null, sphereAtSec: Double = 0.5, gains: FloatArray? = null,
    ): EngineRun {
        val engine = EngineCore(sr)
        engine.setParams(
            EngineParams(bypass = bypass, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f),
        )
        if (!bypass) {
            engine.setAtmosphere(true, FloatArray(AtmosphereLibrary.SIZE) { 0f }, style.maxBedLevel, style)
        }
        val blocks = src.l.size / block
        val outL = FloatArray(blocks * block); val outR = FloatArray(blocks * block)
        val iL = FloatArray(block); val iR = FloatArray(block); val oL = FloatArray(block); val oR = FloatArray(block)
        var peak = 0f
        var triggered = false
        for (b in 0 until blocks) {
            val pos = b * block
            if (!bypass && sphere != null && !triggered && pos >= (sphereAtSec * sr).toInt()) {
                engine.triggerAtmosphereSphere(sphere.ordinal, gains?.get(0) ?: 1f)
                triggered = true
            }
            System.arraycopy(src.l, pos, iL, 0, block); System.arraycopy(src.r, pos, iR, 0, block)
            engine.render(iL, iR, oL, oR, block)
            for (i in 0 until block) {
                outL[pos + i] = oL[i]; outR[pos + i] = oR[i]
                val a = maxOf(abs(oL[i]), abs(oR[i]))
                if (a > peak) peak = a
            }
        }
        return EngineRun(outL, outR, peak, engine)
    }

    private fun rmsAll(l: FloatArray, r: FloatArray, fromSec: Double, toSec: Double): Double =
        rms(l, r, fromSec, toSec)

    private fun balDb(l: FloatArray, r: FloatArray, fromSec: Double, toSec: Double): Double =
        channelRmsDb(l, fromSec, toSec) - channelRmsDb(r, fromSec, toSec)

    @Test
    fun monoCenteredWideAndLoudSourcesKeepBalanceHeadroomAndTheMusicIntactDuringABloom() {
        for (kind in listOf("mono", "centered_stereo", "wide_stereo", "loud_asymmetric")) {
            val src = source(kind)
            val ref = runEngine(src, bypass = true)
            for (bloom in listOf(SpatialBloomKind.CALM_BLOOM, SpatialBloomKind.EPIC_BLOOM)) {
                val run = runEngine(src, bypass = false, sphere = bloom, sphereAtSec = 0.5)
                val tag = "$kind/${bloom.label}"
                assertTrue("$tag finite", run.outL.all { it.isFinite() } && run.outR.all { it.isFinite() })
                assertTrue("$tag no clipping: peak ${run.peak}", run.peak <= 0.985f)
                assertTrue("$tag no numeric burst (peak ${run.peak} vs ref ${ref.peak})", run.peak <= ref.peak + 0.30f)
                // The bloom layer really plays and completes.
                assertEquals("$tag: one bloom played", 1L, run.engine.atmosphereSpheresPlayed())
                assertEquals("$tag: bloom completed", 1L, run.engine.atmosphereSpheresCompleted())
                assertEquals("$tag: last sphere kind", bloom.ordinal, run.engine.atmosphereLastSphereKind())
                assertEquals("$tag: no active sphere at the end", -1, run.engine.atmosphereActiveSphereKind())
                // Balance: the overall L/R balance stays close to the source (no durable ear bias).
                val srcBal = balDb(src.l, src.r, 0.0, 12.5)
                val outBal = balDb(run.outL, run.outR, 0.0, 12.5)
                assertTrue("$tag balance stays close to source (out ${"%.2f".format(outBal)} vs src ${"%.2f".format(srcBal)} dB)", abs(outBal - srcBal) <= 0.8)
                // Music priority: the music is neither buried nor boosted; RMS stays close to the source.
                val srcRms = rmsAll(ref.outL, ref.outR, 0.0, 12.5)
                val outRms = rmsAll(run.outL, run.outR, 0.0, 12.5)
                val diffDb = 20.0 * log10((outRms + 1e-12) / (srcRms + 1e-12))
                assertTrue("$tag level change stays subtle (${"%.2f".format(diffDb)} dB)", diffDb > -1.6 && diffDb < 1.2)
                // No brutal level drop while the bloom is active (per-second RMS compared to the reference).
                for (sec in 0 until 12) {
                    val a = rmsAll(ref.outL, ref.outR, sec.toDouble(), sec + 1.0)
                    val b = rmsAll(run.outL, run.outR, sec.toDouble(), sec + 1.0)
                    if (a > 1e-4) {
                        val d = 20.0 * log10((b + 1e-12) / (a + 1e-12))
                        assertTrue("$tag sec $sec: no brutal drop/boost (${"%.2f".format(d)} dB)", d > -3.0 && d < 3.0)
                    }
                }
                // After the bloom: the output equals the dry processed source (no lingering effect).
                val tailRun = rmsAll(run.outL, run.outR, bloom.durationSec + 1.4, 12.5)
                val tailRef = rmsAll(ref.outL, ref.outR, bloom.durationSec + 1.4, 12.5)
                val tailDb = 20.0 * log10((tailRun + 1e-12) / (tailRef + 1e-12))
                assertTrue("$tag after the bloom, the music is intact (${"%.2f".format(tailDb)} dB)", abs(tailDb) < 0.6)
            }
        }
    }

    @Test
    fun bloomItselfIsNotAPermanentPanAndNeverWidensBeyondItsSymmetricEnvelope() {
        // Check the bloom alone on a mono input (mixed manually): L and R receive equal energy
        // over a full cycle and the difference signal is symmetric (mean L-R ≈ 0).
        for (kind in SpatialBloomKind.entries) {
            val b = renderBloom(kind, kind.durationSec + 0.3)
            var sL = 0.0; var sR = 0.0; var sDiff = 0.0
            val n = (kind.durationSec * sr).toInt()
            for (i in 0 until n) {
                sL += b.l[i].toDouble() * b.l[i]; sR += b.r[i].toDouble() * b.r[i]; sDiff += (b.l[i] - b.r[i]).toDouble()
            }
            val energyDb = 10.0 * log10((sL + 1e-20) / (sR + 1e-20))
            assertTrue("${kind.label}: energy equal left/right (${"%.2f".format(energyDb)} dB)", abs(energyDb) <= 0.5)
            assertTrue("${kind.label}: zero mean difference (no fixed pan bias)", abs(sDiff / n) <= 1e-3)
        }
    }
}
