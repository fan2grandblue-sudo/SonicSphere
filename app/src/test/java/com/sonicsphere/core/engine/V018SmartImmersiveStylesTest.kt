package com.sonicsphere.core.engine

import com.sonicsphere.core.atmosphere.AtmosphereConductor
import com.sonicsphere.core.atmosphere.AtmosphereCue
import com.sonicsphere.core.atmosphere.AtmosphereLibrary
import com.sonicsphere.core.atmosphere.AtmosphereMixer
import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.18: the three SMART Immersive modes (Artistic Atmosphere styles Director / Cinematic /
 * Dreamscape) must be operational from the director plan to the engine output:
 * distinct texture budgets, distinct audible bed levels, and real events only where allowed.
 */
class V018SmartImmersiveStylesTest {
    companion object { const val SR = 48000; const val BLOCK = 256 }

    private fun cue(transition: Boolean) = AtmosphereCue(
        valence = 0.8f, arousal = 0.6f, energy = 0.6f, confidence = 0.9f,
        atmosphere = "WARM", transition = transition, section = "VERSE",
        silence = false, clipping = false, voiceAnchor = false, timestampMs = 20_000L,
    )

    /** Runs the conductor long enough (about 14 s of SMART ticks) for its bed to reach full level. */
    private fun planAfterRise(style: AtmosphereStyle) =
        AtmosphereConductor().let { c ->
            var t = 20_000L
            var p = c.update(cue(transition = false), style)
            repeat(14 * 4) { t += 250L; p = c.update(cue(transition = false).copy(timestampMs = t), style) }
            p
        }

    @Test
    fun threeStylesAreDistinctOperationalModes() {
        val plans = AtmosphereStyle.entries.associateWith { style -> planAfterRise(style) }
        val director = plans.getValue(AtmosphereStyle.DIRECTOR)
        val cinematic = plans.getValue(AtmosphereStyle.CINEMATIC)
        val dreamscape = plans.getValue(AtmosphereStyle.DREAMSCAPE)
        // Texture budgets: 1 / 2 / 3.
        assertEquals(1, director.targets.size)
        assertEquals(2, cinematic.targets.size)
        assertEquals(3, dreamscape.targets.size)
        // Style ceiling respected.
        for ((style, p) in plans) {
            assertTrue("${style.label} targets non-empty", p.targets.isNotEmpty())
            assertTrue("${style.label} target count <= ${style.maxTextures}", p.targets.size <= style.maxTextures)
            // Mixer-level check: the whole bed stays under the style ceiling and is audible.
            val mixer = AtmosphereMixer(SR)
            mixer.setBedCap(style.maxBedLevel)
            val mTarget = FloatArray(AtmosphereLibrary.SIZE)
            for (t in p.targets) {
                val idx = AtmosphereLibrary.textures.indexOfFirst { it.id == t.id }
                if (idx >= 0) mTarget[idx] = t.level
            }
            mixer.setTarget(mTarget); mixer.setEnabled(true)
            val moL = FloatArray(BLOCK); val moR = FloatArray(BLOCK)
            var capPeak = 0f
            repeat(400) { capPeak = maxOf(capPeak, mixer.render(moL, moR, BLOCK, 0.95f)) }
            assertTrue("${style.label} bed peak $capPeak exceeds style ceiling ${style.maxBedLevel}", capPeak <= style.maxBedLevel + 1e-4f)
            assertTrue("${style.label} bed must be audible at mixer level ($capPeak)", capPeak > 0.01f)
            assertTrue("${style.label} peak ${p.peakLevel} <= ${style.maxBedLevel}", p.peakLevel <= style.maxBedLevel + 1e-4f)
        }
        assertTrue("Dreamscape bed must be louder than Cinematic", dreamscape.peakLevel > cinematic.peakLevel + 1e-3f)
        assertTrue("Cinematic bed must be louder than Director", cinematic.peakLevel > director.peakLevel + 1e-3f)
        // Events on a detected transition: Director never, Cinematic and Dreamscape yes.
        for (style in AtmosphereStyle.entries) {
            val live = AtmosphereConductor().update(cue(transition = true), style)
            if (style.allowsEvents) assertTrue("${style.label} must fire an event on a transition", live.eventPending)
            else assertFalse("${style.label} must not fire events", live.eventPending)
        }
    }

    private fun music(n: Int): Pair<FloatArray, FloatArray> {
        val l = FloatArray(n) { i -> (0.95 * (0.6 * sin(2.0 * PI * 440.0 * i / SR) + 0.4 * sin(2.0 * PI * 220.0 * i / SR))).toFloat() }
        val r = FloatArray(n) { i -> (0.95 * (0.6 * sin(2.0 * PI * 550.0 * i / SR) + 0.4 * sin(2.0 * PI * 220.0 * i / SR))).toFloat() }
        return Pair(l, r)
    }

    private fun render(engine: EngineCore, l: FloatArray, r: FloatArray): Pair<FloatArray, FloatArray> {
        val blocks = l.size / BLOCK
        val outL = FloatArray(blocks * BLOCK); val outR = FloatArray(blocks * BLOCK)
        val iL = FloatArray(BLOCK); val iR = FloatArray(BLOCK); val oL = FloatArray(BLOCK); val oR = FloatArray(BLOCK)
        for (b in 0 until blocks) {
            System.arraycopy(l, b * BLOCK, iL, 0, BLOCK); System.arraycopy(r, b * BLOCK, iR, 0, BLOCK)
            engine.render(iL, iR, oL, oR, BLOCK)
            System.arraycopy(oL, 0, outL, b * BLOCK, BLOCK); System.arraycopy(oR, 0, outR, b * BLOCK, BLOCK)
        }
        return Pair(outL, outR)
    }

    private fun rms(a: FloatArray, from: Int, to: Int): Double {
        var s = 0.0; for (i in from until to) s += a[i].toDouble() * a[i]
        return sqrt(s / (to - from))
    }

    @Test
    fun threeStylesProduceThreeDistinctAudibleBedsWithoutClipping() {
        val n = 3 * SR
        val (l, r) = music(n)
        val ref = EngineCore(SR); ref.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        val (baseL, baseR) = render(ref, l, r)
        val bedDb = LinkedHashMap<AtmosphereStyle, Double>()
        for (style in AtmosphereStyle.entries) {
            val plan = planAfterRise(style)
            val levels = FloatArray(AtmosphereLibrary.SIZE)
            for (t in plan.targets) {
                val idx = AtmosphereLibrary.textures.indexOfFirst { it.id == t.id }
                if (idx >= 0) levels[idx] = t.level
            }
            val e = EngineCore(SR); e.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
            e.setAtmosphere(true, levels, plan.maxBedLevel)
            val (outL, outR) = render(e, l, r)
            val from = SR // after the 0.8 s crossfade
            var sum = 0.0; var peak = 0f; var bedPeak = 0f
            for (i in from until outL.size) {
                val dl = outL[i] - baseL[i]; val dr = outR[i] - baseR[i]
                sum += (dl.toDouble() * dl + dr.toDouble() * dr) * 0.5
                peak = maxOf(peak, kotlin.math.abs(outL[i]), kotlin.math.abs(outR[i]))
                bedPeak = maxOf(bedPeak, kotlin.math.abs(dl), kotlin.math.abs(dr))
            }
            val db = 20.0 * log10(sqrt(sum / (outL.size - from)) + 1e-12)
            bedDb[style] = db
            println("V018 style ${style.label}: targets=${plan.targets.size} peakLevel=${plan.peakLevel} bedRms=${"%.1f".format(db)} dBFS bedPeak=$bedPeak cap=${plan.maxBedLevel}")
            assertTrue("${style.label} bed must be audible (rms=$db dBFS)", db > -42.0)
            assertTrue("${style.label} music + bed must stay below 0.985 (peak=$peak)", peak <= 0.9855f)
            if (style.allowsEvents) {
                // The engine can play a real event for this mode.
                val before = e.atmosphereMixerEnabled
                e.triggerAtmosphereEvent()
                val (evL, evR) = render(e, l, r)
                var diff = 0f
                for (i in 0 until evL.size) diff = maxOf(diff, kotlin.math.abs(evL[i] - outL[i]), kotlin.math.abs(evR[i] - outR[i]))
                assertTrue("${style.label} event must be rendered (diff=$diff, bus=$before)", diff > 0.003f)
            }
        }
        val d = bedDb.getValue(AtmosphereStyle.DIRECTOR)
        val c = bedDb.getValue(AtmosphereStyle.CINEMATIC)
        val s = bedDb.getValue(AtmosphereStyle.DREAMSCAPE)
        assertTrue("Dreamscape ($s dB) must be louder than Cinematic ($c dB)", s > c + 0.5)
        assertTrue("Cinematic ($c dB) must be louder than Director ($d dB)", c > d + 0.5)
    }
}
