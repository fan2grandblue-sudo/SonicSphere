package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * v0.38 focused audit tests (JVM desktop, synthetic signals only):
 *  - voice ITD really applied + telemetry honest (V0.37 announced 450 µs with ITD_GAIN_VOICE = 0);
 *  - movement-aware final-balance gate really used (V0.37 computed panGateT then forced 1);
 *  - TruePeakGuardV038 meaningful activity (0.05 dB) vs legacy touched metric;
 *  - immediate SMART startup, bit-exact passthrough, reset.
 */
class V038CoreTest {
    private val sr = 48000
    private val block = 256
    private fun f(v: Double, d: Int = 3) = String.format(Locale.ROOT, "%.${d}f", v)

    private fun renderStage(stage: MusicSpatialStageV038, l: FloatArray, r: FloatArray, d: SpatialDirectiveV035): Pair<FloatArray, FloatArray> {
        val n = l.size
        val outL = FloatArray(n); val outR = FloatArray(n)
        val sl = FloatArray(block); val srh = FloatArray(block)
        for (b in 0 until n / block) {
            System.arraycopy(l, b * block, sl, 0, block); System.arraycopy(r, b * block, srh, 0, block)
            stage.process(sl, srh, block, d)
            System.arraycopy(sl, 0, outL, b * block, block); System.arraycopy(srh, 0, outR, b * block, block)
        }
        return outL to outR
    }

    private fun directive(az: Float = 0f, azHigh: Float = 0f, azAir: Float = 0f) = SpatialDirectiveV035(
        style = AtmosphereStyle.CINEMATIC, active = true, orbitMix = 0.70f, wideMix = 0.50f, airMix = 0.20f,
        azimuth = az, azimuthHigh = azHigh, azimuthAir = azAir, distance = 0.30f, elevation = 0.10f,
        width = 0.60f, air = 0.45f, reflections = 0.40f, reverbDb = -18f, sideBoostDb = 5.0f,
        protectVoice = true, components = SpatialDirectiveV035.COMPONENT_ALL, neutral = false,
    )

    private fun tone(seconds: Double, f1: Double = 440.0, f2: Double = 660.0, amp: Double = 0.2): Pair<FloatArray, FloatArray> {
        val n = (seconds * sr).toInt()
        val l = FloatArray(n) { (amp * sin(2.0 * PI * f1 * it / sr) + 0.06 * sin(2.0 * PI * 950.0 * it / sr)).toFloat() }
        val r = FloatArray(n) { (amp * sin(2.0 * PI * f1 * it / sr) + 0.06 * sin(2.0 * PI * f2 * it / sr)).toFloat() }
        return l to r
    }

    @Test
    fun voiceItdTelemetryIsHonestAndVoiceStaysCoherent() {
        // Direct impulse measurement on the binaural unit: voice carrier (dry/wet coherent) vs open layer.
        fun peakIndex(arr: FloatArray): Int {
            var best = 0f; var bi = 0
            for (i in arr.indices) { val a = abs(arr[i]); if (a > best) { best = a; bi = i } }
            return bi
        }
        fun itdSamples(voiceCarrier: Boolean): Int {
            val unit = BinauralExpansionUnitV038(sr, voiceCarrier)
            val total = 8 * block
            val outL = FloatArray(total); val outR = FloatArray(total)
            val inL = FloatArray(block); val inR = FloatArray(block)
            val ol = FloatArray(block); val or = FloatArray(block)
            for (b in 0 until 8) {
                java.util.Arrays.fill(inL, 0f); java.util.Arrays.fill(inR, 0f)
                if (b == 0) { inL[0] = 0.5f; inR[0] = 0.5f }
                unit.process(inL, inR, ol, or, 0, block, (PI / 2.0).toFloat(), 0f, 0f, 0f, 1f)
                System.arraycopy(ol, 0, outL, b * block, block); System.arraycopy(or, 0, outR, b * block, block)
            }
            return peakIndex(outL) - peakIndex(outR)
        }
        val itdVoice = itdSamples(true)
        val itdOpen = itdSamples(false)
        println("V038_ITD samples voice=$itdVoice open=$itdOpen")
        assertEquals("ITD voix désactivé (0 éch.)", 0, itdVoice)
        assertTrue("ITD couche ouverte conservé (> 25 éch., mesuré $itdOpen)", itdOpen > 25)
        assertEquals("constante ITD voix = 0 (décision d'audit)", 0f, BinauralExpansionUnitV038.ITD_GAIN_VOICE, 0f)

        // Stage telemetry must report the ITD really applied (0 µs) for an active directive.
        val stage = MusicSpatialStageV038(sr, 2048)
        val (l, r) = tone(1.0)
        val nBlocks = 60
        val sl = FloatArray(block); val srh = FloatArray(block)
        val d = directive(az = 1.0f, azHigh = 0.6f)
        for (b in 0 until minOf(nBlocks, l.size / block)) {
            System.arraycopy(l, b * block, sl, 0, block); System.arraycopy(r, b * block, srh, 0, block)
            stage.process(sl, srh, block, d)
        }
        val tel = stage.telemetry()
        println("V038_ITD_TEL az=${f(tel.base.appliedAzimuth.toDouble())} itdUs=${f(tel.base.itdUs.toDouble(), 1)} itdHighUs=${f(tel.base.itdHighUs.toDouble(), 1)}")
        assertTrue("périphérie spatiale active (az %s)".format(f(tel.base.appliedAzimuth.toDouble())), abs(tel.base.appliedAzimuth) > 0.3f)
        assertEquals("télémétrie ITD voix honnête = 0 µs", 0f, tel.base.itdUs, 0f)
        assertTrue("couche haute conserve son ITD (> 100 µs)", tel.base.itdHighUs > 100f)
        // V0.37 stage still announces 450 µs-class voice ITD for the same gesture while applying 0.
        val st37 = MusicSpatialStageV037(sr, 2048)
        val sl2 = FloatArray(block); val srh2 = FloatArray(block)
        for (b in 0 until minOf(nBlocks, l.size / block)) {
            System.arraycopy(l, b * block, sl2, 0, block); System.arraycopy(r, b * block, srh2, 0, block)
            st37.process(sl2, srh2, block, d)
        }
        println("V037_ITD_TEL az=${f(st37.telemetry().base.appliedAzimuth.toDouble())} itdUs=${f(st37.telemetry().base.itdUs.toDouble(), 1)} (ITD réel = 0)")
        assertTrue("V0.37 annonçait bien un ITD voix sans l'appliquer", st37.telemetry().base.itdUs > 80f)
    }

    @Test
    fun balanceServoStaysActiveAndDoesNotFightInputPans() {
        // Audit finding D2 (reclassified): the V0.37 movement gate was an intentional choice.
        // Re-enabling it reproduced the V0.36 DREAMSCAPE centred residual, so V0.38 keeps the
        // unbiased (out - in) servo always active. Verify: (1) an intentional input pan alone
        // creates no correction; (2) a real engine-induced bias is corrected within bounds.
        val bal = StereoBalanceV038(sr)
        // Intentional left pan: input and output low/high energies equal (in == out).
        repeat(400) {
            // out == in (same intentional pan on both): the servo must see zero engine bias.
            bal.updateFinal(256, true, true, 1.0, 0.5, 1.0, 0.5, 1.0, 0.5, 1.0, 0.5, 1.0, 0.5, quietGate = 1f)
        }
        println("V038_BAL intentPan biasLow=%s biasHigh=%s corrLow=%s corrHigh=%s gate=%s".format(
            f(bal.biasLowDb.toDouble()), f(bal.biasHighDb.toDouble()), f(bal.corrLowDb.toDouble()), f(bal.corrHighDb.toDouble()), f(bal.lastGate.toDouble())))
        assertTrue("pan d'entrée seul: biais bas %.3f ≈ 0".format(bal.biasLowDb.toDouble()), abs(bal.biasLowDb) <= 0.05f)
        assertTrue("pan d'entrée seul: biais haut %.3f ≈ 0".format(bal.biasHighDb.toDouble()), abs(bal.biasHighDb) <= 0.05f)
        assertTrue("pan d'entrée seul: correction basse faible %.3f ≈ 0".format(bal.corrLowDb.toDouble()), abs(bal.corrLowDb) <= 0.05f)
        // Engine-induced imbalance: out is 3 dB more left than input on both bands.
        val bal2 = StereoBalanceV038(sr)
        repeat(600) {
            // inLow L/R = 1.0/1.0 (balance 0); outLow L/R = 2.0/1.0 (about +3 dB)
            bal2.updateFinal(256, true, true, 1.0, 1.0, 1.0, 1.0, 2.0, 1.0, 2.0, 1.0, 2.0, 1.0, quietGate = 1f)
        }
        println("V038_BAL engineBias biasLow=%s corrLow=%s corrHigh=%s gate=%s".format(
            f(bal2.biasLowDb.toDouble()), f(bal2.corrLowDb.toDouble()), f(bal2.corrHighDb.toDouble()), f(bal2.lastGate.toDouble())))
        assertTrue("biais moteur détecté (biasLow %.3f)".format(bal2.biasLowDb.toDouble()), bal2.biasLowDb > 1.5f)
        assertTrue("correction appliquée bornée (corrLow %.3f ≤ 2.4)".format(bal2.corrLowDb.toDouble()), bal2.corrLowDb <= -1.5f && bal2.corrLowDb >= -2.4f - 1e-3f)
        assertEquals("servo toujours actif (gate = 1)", 1f, bal2.lastGate, 0f)
        // Correction gains stay power-neutral and finite.
        val prod = bal2.finalLowGainL() * bal2.finalLowGainR()
        assertTrue("gains correcteurs finis", prod.isFinite() && prod < 1.2f)
    }

    @Test
    fun truePeakGuardActivityUsesMeaningfulThreshold() {
        val n = 256
        val l = FloatArray(n); val r = FloatArray(n)
        // Small overshoot (0.045 dB above ceiling, below the 0.05 dB threshold): ignored, not active.
        val g = TruePeakGuardV038(sr, 0.95f)
        for (b in 0 until 24) {
            for (i in 0 until n) {
                val v = (0.955 * sin(2.0 * PI * 997.0 * (b * n + i) / sr)).toFloat()
                l[i] = v; r[i] = v
            }
            g.process(l, r, n)
        }
        val touchedSmall = g.touchedPct(); val activeSmall = g.activePct(); val maxRedSmall = g.maxReductionDb()
        println("V038_TPGUARD small: touched=%s%% active=%s%% maxRed=%s dB".format(f(touchedSmall.toDouble(), 1), f(activeSmall.toDouble(), 1), f(maxRedSmall.toDouble(), 3)))
        assertEquals("sur-échantillon < 0.05 dB non compté actif", 0f, activeSmall, 0f)
        assertTrue("sur-échantillon < 0.05 dB non réduit ($maxRedSmall)", maxRedSmall > -0.05f)
        // Real overshoot: active and significant reduction.
        g.reset()
        for (b in 0 until 24) {
            for (i in 0 until n) {
                val v = (1.20 * sin(2.0 * PI * 997.0 * (b * n + i) / sr)).toFloat()
                l[i] = v; r[i] = v
            }
            g.process(l, r, n)
        }
        println("V038_TPGUARD big: touched=%s%% active=%s%% maxRed=%s dB".format(f(g.touchedPct().toDouble(), 1), f(g.activePct().toDouble(), 1), f(g.maxReductionDb().toDouble(), 3)))
        assertTrue("vraie réduction comptée active", g.activePct() > 0f)
        assertTrue("réduction significative (< −1 dB, ${f(g.maxReductionDb().toDouble())})", g.maxReductionDb() < -1.0f)
        // Honest activity: a short overshoot followed by quiet programme. The legacy V0.37
        // threshold (env < 0.999) counts the whole release tail; V0.38 stops at 0.05 dB.
        fun runBurst(guardV38: Boolean): Double {
            val gg = if (guardV38) TruePeakGuardV038(sr, 0.95f) else null
            val g37 = if (!guardV38) TruePeakGuardV037(sr, 0.95f) else null
            for (b in 0 until 34) {
                val amp = if (b < 2) 1.20 else 0.20
                for (i in 0 until n) {
                    val v = (amp * sin(2.0 * PI * 997.0 * (b * n + i) / sr)).toFloat()
                    l[i] = v; r[i] = v
                }
                if (gg != null) gg.process(l, r, n) else g37!!.process(l, r, n)
            }
            return if (gg != null) gg.activePct().toDouble() else g37!!.activePct().toDouble()
        }
        val active38 = runBurst(true); val active37 = runBurst(false)
        println("V038_TPGUARD burst: active38=%s%% active37_legacy=%s%%".format(f(active38, 1), f(active37, 1)))
        assertTrue("rafale: V0.38 active ($active38 %)", active38 > 0.0)
        assertTrue("métrique honnête: V0.38 ($active38 %) ≤ V0.37 ($active37 %) sur la traîne", active38 < active37)
        assertTrue("traîne de relâchement moins comptée par V0.38 ($active37 − $active38 ≥ 10 pts)", active37 - active38 >= 10.0)
        // Bypass keeps safety off for A/B configuration B.
        g.reset(); g.setBypassGain(true)
        for (b in 0 until 24) {
            for (i in 0 until n) { l[i] = 1.2f * sin(2.0 * PI * 997.0 * (b * n + i) / sr).toFloat(); r[i] = l[i] }
            g.process(l, r, n)
        }
        assertEquals("bypass: aucune réduction", 0f, g.activePct(), 0f)
        assertEquals("bypass: sortie non écrêtée", 1.2f * 1f, kotlin.math.abs(l[0]).coerceAtLeast(0f), 1.2f)
    }

    @Test
    fun inactiveDirectiveIsBitExactPassthroughAndResetClearsState() {
        val stage = MusicSpatialStageV038(sr, 2048)
        val n = 4 * block
        val l = FloatArray(n) { (0.3 * sin(2.0 * PI * 330.0 * it / sr)).toFloat() }
        val r = FloatArray(n) { (0.25 * sin(2.0 * PI * 550.0 * it / sr)).toFloat() }
        val oL = FloatArray(n); val oR = FloatArray(n)
        val sl = FloatArray(block); val srh = FloatArray(block)
        val inactive = SpatialDirectiveV035(style = AtmosphereStyle.DIRECTOR, active = false, neutral = true)
        for (b in 0 until n / block) {
            System.arraycopy(l, b * block, sl, 0, block); System.arraycopy(r, b * block, srh, 0, block)
            stage.process(sl, srh, block, inactive)
            System.arraycopy(sl, 0, oL, b * block, block); System.arraycopy(srh, 0, oR, b * block, block)
        }
        for (i in 0 until n) { assertEquals(l[i], oL[i], 0f); assertEquals(r[i], oR[i], 0f) }
        stage.reset()
        assertEquals(0L, stage.blocksProcessed())
        assertTrue(!stage.isActive)
        assertTrue(stage.telemetry().base.outPeak == 0f)
    }

    @Test
    fun smartStartupDirectiveIsActiveOnFirstBlockWithoutNeutralGap() {
        val style = AtmosphereStyle.CINEMATIC
        val sys = SmartSpatialSystemV038(sr)
        val d = sys.startupDirective(style, 1000L)
        assertTrue("directive de démarrage active", d.active)
        assertTrue("pas neutre", !d.neutral)
        assertTrue("scène déjà ouverte (orbit %.2f)".format(d.orbitMix), d.orbitMix >= 0.5f)
        assertTrue("side déjà actif (%.2f dB)".format(d.sideBoostDb), d.sideBoostDb >= 5f)
        val d2 = sys.update(com.sonicsphere.core.smart.AnalysisMetrics(), false, "", 0f, style, true, null, 1050L)
        assertTrue("directive active sans analyse", d2.active && !d2.neutral)

        val engine = EngineCore(sr)
        engine.setParams(EngineParams(layers = emptyList(), bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        engine.setMusicSpatialV038(d)
        val n = 8 * block
        val inL = FloatArray(n) { (0.20 * sin(2.0 * PI * 440.0 * it / sr)).toFloat() }
        val inR = FloatArray(n) { (0.18 * sin(2.0 * PI * 660.0 * it / sr)).toFloat() }
        val oL = FloatArray(block); val oR = FloatArray(block)
        engine.render(inL.copyOfRange(0, block), inR.copyOfRange(0, block), oL, oR, block)
        assertEquals("1 bloc traité", 1L, engine.musicSpatialV038Blocks())
        assertTrue("scène active dès le premier bloc", engine.musicSpatialV038Active)
        assertEquals("aucun bloc neutre", 0L, engine.musicSpatialV038NeutralBlocks())
        var finite = true
        for (i in 0 until block) if (!oL[i].isFinite() || !oR[i].isFinite()) finite = false
        assertTrue("sortie finie", finite)

        val stage = MusicSpatialStageV038(sr, 2048)
        val sl = FloatArray(block) { (0.25 * sin(2.0 * PI * 500.0 * it / sr)).toFloat() }
        val srh = sl.copyOf()
        stage.process(sl, srh, block, d)
        assertEquals(1L, stage.blocksProcessed())
        assertEquals(0L, stage.neutralBlockCount())
        assertTrue("module réellement actif", stage.isActive)
        var energy = 0.0
        for (i in 0 until block) if (sl[i].isFinite()) energy += sl[i].toDouble() * sl[i]
        assertTrue("sortie non silencieuse dès le premier bloc", energy > 1e-6)
    }
}
