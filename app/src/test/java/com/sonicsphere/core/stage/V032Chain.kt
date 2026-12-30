package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.smart.SmartEngine
import kotlin.math.log10
import kotlin.math.max

/** v0.32 A/B chain: runs v0.30, v0.31 or v0.32 through the real EngineCore path. */
class V032ChainOut(
    val outL: FloatArray, val outR: FloatArray,
    val revDb: DoubleArray, val az: DoubleArray, val azHigh: DoubleArray, val azAir: DoubleArray,
    val orbitMix: DoubleArray, val wideMix: DoubleArray, val airMix: DoubleArray, val sideDb: DoubleArray,
    val limiterGrMax: Double, val limiterGrMean: Double, val limiterGrActivePct: Double,
    val stagePeakMax: Double, val preLimiterPeakMax: Double,
    val wetGuardMinDb: Double, val wetGuardActivePct: Double, val wetGuardMaxReductionDb: Double,
    val restLimMeanDb: Double, val restLimMaxRedDb: Double, val restLimActivePct: Double,
    val wetTexMin: Double, val wetHighMin: Double, val wetVoiceMin: Double,
    val bassGuardMinDb: Double, val bassGuardActivePct: Double, val bassGuardMaxReductionDb: Double,
    val voiceBandDeltaMeanDb: Double, val voiceBandDeltaMinDb: Double, val bassBandDeltaMeanDb: Double,
    val voiceRawDeltaMeanDb: Double, val voiceRawDeltaMinDb: Double,
    val voiceConfMean: Double, val midWetScaleMean: Double, val dryGainMean: Double,
    val gestures: List<String>, val ticks: Int, val usableTicks: Int,
    val states: List<MusicStateV030> = emptyList(),
)

object V032Chain {
    enum class Version { V30, V31, V32 }
    const val TICK_MS = 64L
    const val BLOCK = 256

    /** Samples the V030/V031/V032 stage headroom peak once per block (no allocation). */
    private fun preLimiterPeak(v: Version, engine: EngineCore): Double = when (v) {
        Version.V30 -> engine.musicSpatialV030LastOutPeak().toDouble()
        Version.V31 -> engine.musicSpatialV031LastOutPeak().toDouble()
        Version.V32 -> engine.musicSpatialV032LastPreLimiterPeak().toDouble()
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    fun run(
        version: Version, style: AtmosphereStyle, inpL: FloatArray, inpR: FloatArray,
        score: SpatialScoreV030? = null,
    ): V032ChainOut {
        val sr = V029TestSupport.SR
        val block = BLOCK
        val smart = SmartEngine(
            sr,
            enableSpatialV030 = version == Version.V30,
            enableSpatialV031 = version == Version.V31,
            enableSpatialV032 = version == Version.V32,
        )
        smart.updateConfig(smart.config.copy(aiEnabled = false, atmosphereEnabled = true, atmosphereStyle = style))
        if (score != null) {
            when (version) {
                Version.V30 -> smart.loadSpatialScoreV030(score, score.trackKey)
                Version.V31 -> smart.loadSpatialScoreV031(score, score.trackKey)
                Version.V32 -> smart.loadSpatialScoreV032(score, score.trackKey)
            }
        }
        val engine = EngineCore(sr)
        engine.setParams(EngineParams(layers = emptyList(), bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        val blocks = minOf(inpL.size, inpR.size) / block
        val total = blocks * block
        val outL = FloatArray(total); val outR = FloatArray(total)
        val iL = FloatArray(block); val iR = FloatArray(block); val oL = FloatArray(block); val oR = FloatArray(block)
        val t0 = 1000L; var nextTick = t0
        val rev = ArrayList<Double>(); val az = ArrayList<Double>(); val azH = ArrayList<Double>(); val azA = ArrayList<Double>()
        val orb = ArrayList<Double>(); val wid = ArrayList<Double>(); val air = ArrayList<Double>(); val side = ArrayList<Double>()
        val gestures = ArrayList<String>(); val states = ArrayList<MusicStateV030>()
        var grMax = 0.0; var grSum = 0.0; var grActive = 0
        var stagePeakMax = 0.0; var prePeakMax = 0.0
        var ticks = 0; var usable = 0
        var wetMin = 0.0; var wetActivePct = 0.0; var wetMaxRed = 0.0
        var restLimMean = 0.0; var restLimMaxRed = 0.0; var restLimActivePct = 0.0
        var wetTexMin = 1.0; var wetHighMin = 1.0; var wetVoiceMin = 1.0
        var bassMin = 0.0; var bassActivePct = 0.0; var bassMaxRed = 0.0
        var voiceSum = 0.0; var voiceMin = 0.0; var bassDeltaSum = 0.0
        var voiceRawSum = 0.0; var voiceRawMin = 0.0
        var confSum = 0.0; var midScaleSum = 0.0; var dryGainSum = 0.0
        for (b in 0 until blocks) {
            val tNow = t0 + b.toLong() * block * 1000L / sr
            val pos = b * block
            if (tNow >= nextTick) {
                ticks++
                val playbackPosMs = if (score != null) tNow else -1L
                smart.tick(nextTick, playbackPosMs, score != null)
                when (version) {
                    Version.V30 -> {
                        val d = smart.spatialDirectiveV030
                        engine.setMusicSpatialV030(d)
                        val tel = engine.musicSpatialTelemetryV030()
                        smart.spatialTelemetryV030 = tel
                        rev.add(tel.appliedReverbDb.toDouble()); gestures.add(d.gesture)
                        az.add(tel.appliedAzimuth.toDouble()); azH.add(tel.appliedAzimuthHigh.toDouble()); azA.add(tel.appliedAzimuthAir.toDouble())
                        orb.add(tel.appliedOrbitMix.toDouble()); wid.add(tel.appliedWideMix.toDouble()); air.add(tel.appliedAirMix.toDouble()); side.add(tel.appliedSideBoostDb.toDouble())
                        stagePeakMax = max(stagePeakMax, tel.outPeak.toDouble())
                        voiceSum += tel.bodyDeltaDb; bassDeltaSum += tel.bassBandDeltaDb
                        if (tel.bodyDeltaDb < voiceMin) voiceMin = tel.bodyDeltaDb.toDouble()
                        dryGainSum += tel.appliedDryGain
                        val ms = smart.spatialSystem30.intelligence.lastState
                        if (ms.usable) usable++
                        states.add(ms)
                    }
                    Version.V31 -> {
                        val d = smart.spatialDirectiveV031
                        engine.setMusicSpatialV031(d)
                        val tel = engine.musicSpatialTelemetryV031()
                        smart.spatialTelemetryV031 = tel
                        rev.add(tel.appliedReverbDb.toDouble()); gestures.add(d.gesture)
                        az.add(tel.appliedAzimuth.toDouble()); azH.add(tel.appliedAzimuthHigh.toDouble()); azA.add(tel.appliedAzimuthAir.toDouble())
                        orb.add(tel.appliedOrbitMix.toDouble()); wid.add(tel.appliedWideMix.toDouble()); air.add(tel.appliedAirMix.toDouble()); side.add(tel.appliedSideBoostDb.toDouble())
                        stagePeakMax = max(stagePeakMax, tel.outPeak.toDouble())
                        if (tel.wetGuardGainDb < wetMin) wetMin = tel.wetGuardGainDb.toDouble()
                        val bdb = if (tel.bassGuardGainDb > 1e-6f) 20.0 * log10(tel.bassGuardGainDb.toDouble()) else 0.0
                        if (bdb < bassMin) bassMin = bdb
                        voiceSum += tel.bodyDeltaDb; bassDeltaSum += tel.bassBandDeltaDb
                        if (tel.bodyDeltaDb < voiceMin) voiceMin = tel.bodyDeltaDb.toDouble()
                        dryGainSum += tel.appliedDryGain
                        if (tel.blocks > 0L) {
                            wetActivePct = max(wetActivePct, 100.0 * tel.wetGuardActiveBlocks / tel.blocks)
                            bassActivePct = max(bassActivePct, 100.0 * tel.bassGuardActiveBlocks / tel.blocks)
                            wetMaxRed = minOf(wetMaxRed, tel.wetGuardMaxReductionDb.toDouble())
                            bassMaxRed = minOf(bassMaxRed, tel.bassGuardMaxReductionDb.toDouble())
                        }
                        val ms = smart.spatialSystem31.intelligence.lastState
                        if (ms.usable) usable++
                        states.add(ms)
                    }
                    Version.V32 -> {
                        val d = smart.spatialDirectiveV032
                        engine.setMusicSpatialV032(d)
                        val tel = engine.musicSpatialTelemetryV032()
                        smart.spatialTelemetryV032 = tel
                        rev.add(tel.appliedReverbDb.toDouble()); gestures.add(d.gesture)
                        az.add(tel.appliedAzimuth.toDouble()); azH.add(tel.appliedAzimuthHigh.toDouble()); azA.add(tel.appliedAzimuthAir.toDouble())
                        orb.add(tel.appliedOrbitMix.toDouble()); wid.add(tel.appliedWideMix.toDouble()); air.add(tel.appliedAirMix.toDouble()); side.add(tel.appliedSideBoostDb.toDouble())
                        stagePeakMax = max(stagePeakMax, tel.outPeak.toDouble())
                        if (tel.wetGuardGainDb < wetMin) wetMin = tel.wetGuardGainDb.toDouble()
                        val bdb = if (tel.bassGuardGainDb > 1e-6f) 20.0 * log10(tel.bassGuardGainDb.toDouble()) else 0.0
                        if (bdb < bassMin) bassMin = bdb
                        voiceSum += tel.bodyDeltaDb; bassDeltaSum += tel.bassBandDeltaDb
                        voiceRawSum += tel.voiceBandRawDeltaDb
                        if (tel.bodyDeltaDb < voiceMin) voiceMin = tel.bodyDeltaDb.toDouble()
                        if (tel.voiceBandRawDeltaDb < voiceRawMin) voiceRawMin = tel.voiceBandRawDeltaDb.toDouble()
                        confSum += tel.voiceConfidence; midScaleSum += tel.midWetScale; dryGainSum += tel.appliedDryGain
                        if (tel.blocks > 0L) {
                            wetActivePct = max(wetActivePct, 100.0 * tel.wetGuardActiveBlocks / tel.blocks)
                            bassActivePct = max(bassActivePct, 100.0 * tel.bassGuardActiveBlocks / tel.blocks)
                            wetMaxRed = minOf(wetMaxRed, tel.wetGuardMaxReductionDb.toDouble())
                            bassMaxRed = minOf(bassMaxRed, tel.bassGuardMaxReductionDb.toDouble())
                        }
                        restLimMean = tel.restLimiterMeanDb.toDouble()
                        restLimMaxRed = minOf(restLimMaxRed, tel.restLimiterMaxReductionDb.toDouble())
                        restLimActivePct = tel.restLimiterActivePct.toDouble()
                        wetTexMin = minOf(wetTexMin, tel.appliedTextureWetTrim.toDouble())
                        wetHighMin = minOf(wetHighMin, tel.appliedHighWetTrim.toDouble())
                        wetVoiceMin = minOf(wetVoiceMin, tel.appliedVoiceWetTrim.toDouble())
                        val ms = smart.spatialSystem32.intelligence.lastState
                        if (ms.usable) usable++
                        states.add(ms)
                    }
                }
                nextTick += TICK_MS
            }
            System.arraycopy(inpL, pos, iL, 0, block); System.arraycopy(inpR, pos, iR, 0, block)
            smart.analyze(iL, iR, block)
            engine.render(iL, iR, oL, oR, block)
            val gr = engine.telemetry.limiterGrDb.toDouble()
            if (gr > grMax) grMax = gr
            grSum += gr
            if (gr > 0.05) grActive++
            val pp = preLimiterPeak(version, engine)
            if (pp > prePeakMax) prePeakMax = pp
            System.arraycopy(oL, 0, outL, pos, block); System.arraycopy(oR, 0, outR, pos, block)
        }
        smart.musicAi.close()
        val dt = ticks.coerceAtLeast(1)
        val db = blocks.coerceAtLeast(1)
        return V032ChainOut(
            outL, outR, rev.toDoubleArray(), az.toDoubleArray(), azH.toDoubleArray(), azA.toDoubleArray(),
            orb.toDoubleArray(), wid.toDoubleArray(), air.toDoubleArray(), side.toDoubleArray(),
            grMax, grSum / db, 100.0 * grActive / db, stagePeakMax, prePeakMax,
            wetMin, wetActivePct, wetMaxRed, restLimMean, restLimMaxRed, restLimActivePct,
            wetTexMin, wetHighMin, wetVoiceMin,
            bassMin, bassActivePct, bassMaxRed,
            voiceSum / dt, voiceMin, bassDeltaSum / dt,
            voiceRawSum / dt, voiceRawMin, confSum / dt, midScaleSum / dt, dryGainSum / dt,
            gestures, ticks, usable, states,
        )
    }
}
