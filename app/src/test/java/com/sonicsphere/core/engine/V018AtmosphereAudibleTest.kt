package com.sonicsphere.core.engine

import com.sonicsphere.core.atmosphere.AtmosphereLibrary
import com.sonicsphere.core.atmosphere.AtmosphereMixer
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
 * v0.18: the atmosphere bus must be audible on loud music, must not clip, must stay centred,
 * must play real one-shot "bruitages" and must fully release when disabled.
 */
class V018AtmosphereAudibleTest {
    companion object { const val SR = 48000; const val BLOCK = 256 }

    private fun music(n: Int, amp: Float = 0.95f): Pair<FloatArray, FloatArray> {
        val l = FloatArray(n) { i -> (amp * (0.6 * sin(2.0 * PI * 440.0 * i / SR) + 0.4 * sin(2.0 * PI * 220.0 * i / SR))).toFloat() }
        val r = FloatArray(n) { i -> (amp * (0.6 * sin(2.0 * PI * 550.0 * i / SR) + 0.4 * sin(2.0 * PI * 220.0 * i / SR))).toFloat() }
        return Pair(l, r)
    }

    private fun render(engine: EngineCore, l: FloatArray, r: FloatArray, from: Int, blocks: Int): Pair<FloatArray, FloatArray> {
        val outL = FloatArray(blocks * BLOCK); val outR = FloatArray(blocks * BLOCK)
        val iL = FloatArray(BLOCK); val iR = FloatArray(BLOCK); val oL = FloatArray(BLOCK); val oR = FloatArray(BLOCK)
        for (b in 0 until blocks) {
            val p = from + b * BLOCK
            System.arraycopy(l, p, iL, 0, BLOCK); System.arraycopy(r, p, iR, 0, BLOCK)
            engine.render(iL, iR, oL, oR, BLOCK)
            System.arraycopy(oL, 0, outL, b * BLOCK, BLOCK); System.arraycopy(oR, 0, outR, b * BLOCK, BLOCK)
        }
        return Pair(outL, outR)
    }

    private fun rms(a: FloatArray, from: Int, to: Int): Double {
        var s = 0.0; for (i in from until to) s += a[i].toDouble() * a[i]
        return sqrt(s / (to - from))
    }

    private fun peak(a: FloatArray, from: Int = 0, to: Int = a.size): Float {
        var p = 0f; for (i in from until to) { val v = abs(a[i]); if (v > p) p = v }; return p
    }

    /** Director-style target levels (one soft low texture + one very quiet air layer). */
    private val levels = floatArrayOf(0.10f, 0.06f, 0.05f, 0.04f)

    @Test
    fun atmosphereIsAudibleOnLoudMusicWithoutClipping() {
        val blocksTail = 500 // ~2.7 s
        val total = (blocksTail + 100) * BLOCK
        val (l, r) = music(total)
        // Reference: same loud music without atmosphere.
        val ref = EngineCore(SR); ref.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        val (baseL, baseR) = render(ref, l, r, 0, blocksTail + 100)
        val hot = EngineCore(SR); hot.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        hot.setAtmosphere(true, levels)
        val (outL, outR) = render(hot, l, r, 0, blocksTail + 100)

        val from = 100 * BLOCK
        var diffSqL = 0.0; var diffSqR = 0.0; var peakSum = 0f; var musicPeak = 0f
        for (i in from until outL.size) {
            val dl = outL[i] - baseL[i]; val dr = outR[i] - baseR[i]
            diffSqL += dl.toDouble() * dl; diffSqR += dr.toDouble() * dr
            peakSum = maxOf(peakSum, abs(outL[i]), abs(outR[i]))
            musicPeak = maxOf(musicPeak, abs(baseL[i]), abs(baseR[i]))
        }
        val n = outL.size - from
        val bedRmsL = sqrt(diffSqL / n); val bedRmsR = sqrt(diffSqR / n)
        val bedRms = 20.0 * log10((bedRmsL + bedRmsR) / 2.0 + 1e-12)
        // Before v0.18 the bed was muted (headroom = 0.97 - musicPeak ~ 0): 0 dB of contribution.
        assertTrue("Music reference is loud (peak=$musicPeak)", musicPeak > 0.8f)
        assertTrue("Atmosphere bed must be audible on loud music (rms=$bedRms dBFS, L=${bedRmsL}, R=${bedRmsR})", bedRms > -42.0)
        assertTrue("Bed contribution must not be only an artefact (rms=$bedRms)", bedRmsL > 2e-3 && bedRmsR > 2e-3)
        val bal = 20.0 * log10((bedRmsR + 1e-12) / (bedRmsL + 1e-12))
        assertTrue("Atmosphere contribution must stay centred (bias=${bal} dB)", abs(bal) < 1.0)
        assertTrue("music + atmosphere must stay below 0.985 (peak=$peakSum)", peakSum <= 0.9855f)
        assertTrue("atmosphere bus still enabled", hot.atmosphereMixerEnabled)
    }

    @Test
    fun eventIsRenderedAudibleCentredAndEndsCleanly() {
        val total = 5 * SR
        val (l, r) = music(total)
        val ref = EngineCore(SR); ref.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        val (baseL, baseR) = render(ref, l, r, 0, total / BLOCK)
        val e = EngineCore(SR); e.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        // Bed silenced (zero targets) so only the event contributes to the difference.
        e.setAtmosphere(true, FloatArray(AtmosphereLibrary.SIZE))
        // Warm up 0.2 s then fire the event.
        render(e, l, r, 0, 40)
        e.triggerAtmosphereEvent()
        val (evL, evR) = render(e, l, r, 40 * BLOCK, total / BLOCK - 40)
        val offset = 40 * BLOCK
        var peakDiff = 0f; var tailDiff = 0f; var evPeak = 0f; var peakSum = 0f
        var sqL = 0.0; var sqR = 0.0
        val tailStart = SR * 3
        for (i in 0 until evL.size) {
            val dl = evL[i] - baseL[offset + i]; val dr = evR[i] - baseR[offset + i]
            if (i < tailStart) {
                peakDiff = maxOf(peakDiff, abs(dl), abs(dr)); evPeak = maxOf(evPeak, abs(evL[i]), abs(evR[i]))
                sqL += dl.toDouble() * dl; sqR += dr.toDouble() * dr
            } else {
                tailDiff = maxOf(tailDiff, abs(dl), abs(dr))
            }
            peakSum = maxOf(peakSum, abs(evL[i]), abs(evR[i]))
        }
        assertTrue("Event must be audible (peak contribution=$peakDiff)", peakDiff > 0.005f)
        assertTrue("Event level stays bounded (output peak=$evPeak)", evPeak <= 0.9855f)
        assertTrue("music + event stays below 0.985 (peak=$peakSum)", peakSum <= 0.9855f)
        val bal = 20.0 * log10((sqrt(sqR) + 1e-12) / (sqrt(sqL) + 1e-12))
        assertTrue("Event must stay centred (bias=$bal dB)", abs(bal) < 0.5)
        assertTrue("Event must end (residual after 3 s = $tailDiff)", tailDiff < 2e-3f)
    }

    @Test
    fun mixerEventOneShotAndAutoDisable() {
        val mixer = AtmosphereMixer(SR)
        val outL = FloatArray(BLOCK); val outR = FloatArray(BLOCK)
        val zero = FloatArray(AtmosphereLibrary.SIZE)
        mixer.setTarget(zero); mixer.setEnabled(true)
        mixer.triggerEvent()
        var peakEv = 0f; var maxStep = 0f; var prevL = 0f
        val blocks = (4.0 * SR / BLOCK).toInt()
        for (b in 0 until blocks) {
            val p = mixer.render(outL, outR, BLOCK, 0.95f)
            peakEv = maxOf(peakEv, p)
            for (i in 0 until BLOCK) {
                maxStep = maxOf(maxStep, abs(outL[i] - prevL))
                assertEquals("Event is centred L=R", outL[i], outR[i], 0f)
                prevL = outL[i]
            }
        }
        assertEquals("Exactly one event played", 1L, mixer.eventsPlayed)
        assertTrue("Event is clearly audible (peak=$peakEv)", peakEv > 0.08f)
        assertTrue("Event stays below hard cap (peak=$peakEv)", peakEv <= 0.35f + 1e-4f)
        // 0.02 covers the natural slope of the 2.6 kHz partial; a click at block start would be > 0.05.
        assertTrue("No click in the event (maxStep=$maxStep)", maxStep < 0.02f)
        assertFalse("Mixer auto-disables after the event (nothing left to render)", mixer.isEnabled)
    }

    @Test
    fun disablingFadesOutAndAutoDisables() {
        val mixer = AtmosphereMixer(SR)
        val outL = FloatArray(BLOCK); val outR = FloatArray(BLOCK)
        val target = FloatArray(AtmosphereLibrary.SIZE) { 0.10f }
        mixer.setTarget(target); mixer.setEnabled(true)
        repeat(400) { mixer.render(outL, outR, BLOCK, 0.9f) }
        assertTrue("Bed is active before disable", mixer.render(outL, outR, BLOCK, 0.9f) > 0.02f)
        mixer.setTarget(FloatArray(AtmosphereLibrary.SIZE))
        var lastPeak = 0f
        repeat((6.0 * SR / BLOCK).toInt()) { b -> lastPeak = mixer.render(outL, outR, BLOCK, 0.9f) }
        assertFalse("Mixer releases itself after a clean fade-out", mixer.isEnabled)
        assertTrue("Fade-out ends silent (last block peak=$lastPeak)", lastPeak < 1e-3f)
        val silent = mixer.render(outL, outR, BLOCK, 0.9f)
        assertEquals(0f, silent, 0f)
    }
}
