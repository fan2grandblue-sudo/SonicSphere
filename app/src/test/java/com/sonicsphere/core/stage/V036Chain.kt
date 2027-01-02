package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.smart.SmartEngine
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max

/** v0.35 A/B chain: runs v0.30, v0.32, v0.33, v0.34 or v0.35 through the real EngineCore path. */
class V036ChainOut(
    val outL: FloatArray, val outR: FloatArray,
    val revDb: DoubleArray, val az: DoubleArray, val azHigh: DoubleArray, val azAir: DoubleArray,
    val orbitMix: DoubleArray, val wideMix: DoubleArray, val airMix: DoubleArray, val sideDb: DoubleArray,
    val width: DoubleArray, val dist: DoubleArray, val air: DoubleArray, val refl: DoubleArray, val elev: DoubleArray,
    val limiterGrMax: Double, val limiterGrMean: Double, val limiterGrActivePct: Double,
    val stagePeakMax: Double, val preLimiterPeakMax: Double,
    val wetGuardMinDb: Double, val wetGuardActivePct: Double, val wetGuardMaxReductionDb: Double,
    val restLimMeanDb: Double, val restLimMaxRedDb: Double, val restLimActivePct: Double, val restLimGatedPct: Double,
    val wetTexMin: Double, val wetHighMin: Double, val wetVoiceMin: Double,
    val bassGuardMinDb: Double, val bassGuardActivePct: Double, val bassGuardMaxReductionDb: Double,
    val voiceBandDeltaMeanDb: Double, val voiceBandDeltaMinDb: Double, val bassBandDeltaMeanDb: Double,
    val voiceRawDeltaMeanDb: Double, val voiceRawDeltaMinDb: Double,
    val voiceConfMean: Double, val midWetScaleMean: Double, val dryGainMean: Double,
    val balanceCorrectionMeanDb: Double, val balanceCorrectionMaxAbsDb: Double,
    val balanceQuietPct: Double, val balanceActivePct: Double,
    val wetBalanceMeanDb: Double, val engineBiasMeanDb: Double,
    val layerVoiceBiasMeanDb: Double, val layerHighBiasMeanDb: Double, val layerTextureBiasMeanDb: Double,
    val preLimiterLowPeakMax: Double, val preLimiterRestPeakMax: Double,
    // ---- v0.34 extras (zero/default for v0.30–v0.33)
    val finalBiasMeanDb: Double = 0.0, val finalBiasAbsMeanDb: Double = 0.0, val inputBalanceMeanDb: Double = 0.0,
    val biasLowMeanDb: Double = 0.0, val biasHighMeanDb: Double = 0.0,
    val corrLowMaxAbsDb: Double = 0.0, val corrHighMaxAbsDb: Double = 0.0,
    val finalCorrActivePct: Double = 0.0, val finalQuietPct: Double = 0.0,
    val voiceMotionScaleMin: Double = 1.0,
    val anticipationMean: Double = 0.0, val anticipationTicks: Int = 0,
    val lookaheadPreanalysisTicks: Int = 0, val lookaheadStreamTicks: Int = 0, val lookaheadNoneTicks: Int = 0,
    val roles: List<String> = emptyList(), val trajectories: List<String> = emptyList(),
    val gestures: List<String>, val ticks: Int, val usableTicks: Int,
    val scoreLoadedTicks: Int, val scoreInSyncTicks: Int,
    // ---- v0.35 extras (defaults for v0.30..v0.34)
    val truePeakGuardActivePct: Double = 0.0, val truePeakGuardMaxRedDb: Double = 0.0,
    val voiceAgcMinDb: Double = 0.0, val voiceAgcMaxDb: Double = 0.0,
    val balResidualLowMeanDb: Double = 0.0, val balResidualHighMeanDb: Double = 0.0,
    // ---- v0.37 extras (defaults for v0.30..v0.36)
    val lowLimiterActivePct: Double = 0.0, val lowLimiterMaxRedDb: Double = 0.0, val lowLimiterMeanDb: Double = 0.0,
    // ---- v0.38 extras (defaults for v0.30..v0.37)
    val tpGuardTouchedPct: Double = 0.0, val balanceGateMin: Double = 1.0, val balanceGateMean: Double = 1.0,
    val itdVoiceUsMean: Double = 0.0, val itdVoiceUsMax: Double = 0.0,
    // ---- v0.39 extras (defaults for v0.30..v0.38)
    val balanceMoveMean: Double = 0.0,
    // ---- v0.40 extras (defaults for v0.30..v0.39)
    val sidePanScaleMean: Double = 1.0, val sourcePanDbMean: Double = 0.0,
)

object V036Chain {
    enum class Version { V30, V32, V33, V34, V35, V36, V37, V38, V39, V40, V41, V42 }
    const val TICK_MS = 64L
    const val BLOCK = 256

    private fun preLimiterPeak(v: Version, engine: EngineCore): Double = when (v) {
        Version.V30 -> engine.musicSpatialV030LastOutPeak().toDouble()
        Version.V32 -> engine.musicSpatialV032LastPreLimiterPeak().toDouble()
        Version.V33 -> engine.musicSpatialV033LastPreLimiterPeak().toDouble()
        Version.V34 -> engine.musicSpatialV034LastPreLimiterPeak().toDouble()
        Version.V35 -> engine.musicSpatialV035LastPreLimiterPeak().toDouble()
        Version.V36 -> engine.musicSpatialV036LastPreLimiterPeak().toDouble()
        Version.V37 -> engine.musicSpatialV037LastPreLimiterPeak().toDouble()
        Version.V38 -> engine.musicSpatialV038LastPreLimiterPeak().toDouble()
        Version.V39 -> engine.musicSpatialV039LastPreLimiterPeak().toDouble()
        Version.V40 -> engine.musicSpatialV040LastPreLimiterPeak().toDouble()
        Version.V41 -> engine.musicSpatialV041LastPreLimiterPeak().toDouble()
        Version.V42 -> engine.musicSpatialV042LastPreLimiterPeak().toDouble()
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    fun run(
        version: Version, style: AtmosphereStyle, inpL: FloatArray, inpR: FloatArray,
        score: SpatialScoreV030? = null, timeline: PredictiveTimelineV035? = null, alignV36: Int = TruePeakGuardV036.OUT_DELAY,
    ): V036ChainOut {
        val sr = V029TestSupport.SR
        val block = BLOCK
        val smart = SmartEngine(
            sr,
            enableSpatialV030 = version == Version.V30,
            enableSpatialV032 = version == Version.V32,
            enableSpatialV033 = version == Version.V33,
            enableSpatialV034 = version == Version.V34,
            enableSpatialV035 = version == Version.V35,
            enableSpatialV036 = version == Version.V36,
            enableSpatialV037 = version == Version.V37,
            enableSpatialV038 = version == Version.V38,
            enableSpatialV039 = version == Version.V39,
            enableSpatialV040 = version == Version.V40,
            enableSpatialV041 = version == Version.V41,
            enableSpatialV042 = version == Version.V42,
        )
        smart.updateConfig(smart.config.copy(aiEnabled = false, atmosphereEnabled = true, atmosphereStyle = style))
        if (score != null) {
            when (version) {
                Version.V30 -> smart.loadSpatialScoreV030(score, score.trackKey)
                Version.V32 -> smart.loadSpatialScoreV032(score, score.trackKey)
                Version.V33 -> smart.loadSpatialScoreV033(score, score.trackKey)
                Version.V34 -> smart.loadSpatialScoreV034(score, score.trackKey)
                Version.V35 -> smart.loadSpatialScoreV035(score, score.trackKey)
                Version.V36 -> smart.loadSpatialScoreV035(score, score.trackKey)
                Version.V37 -> smart.loadSpatialScoreV035(score, score.trackKey)
                Version.V38 -> smart.loadSpatialScoreV035(score, score.trackKey)
                Version.V39 -> smart.loadSpatialScoreV035(score, score.trackKey)
                Version.V40 -> smart.loadSpatialScoreV035(score, score.trackKey)
                Version.V41 -> smart.loadSpatialScoreV035(score, score.trackKey)
                Version.V42 -> smart.loadSpatialScoreV035(score, score.trackKey)
            }
        }
        if ((version == Version.V35 || version == Version.V36 || version == Version.V37 || version == Version.V38 || version == Version.V39 || version == Version.V40 || version == Version.V41 || version == Version.V42) && timeline != null) {
            smart.loadTimelineV035(timeline, score?.trackKey)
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
        val width = ArrayList<Double>(); val dist = ArrayList<Double>(); val airAmt = ArrayList<Double>(); val refl = ArrayList<Double>(); val elev = ArrayList<Double>()
        val gestures = ArrayList<String>()
        var grMax = 0.0; var grSum = 0.0; var grActive = 0
        var stagePeakMax = 0.0; var prePeakMax = 0.0
        var ticks = 0; var usable = 0; var scoreLoadedSeen = 0; var scoreInSyncSeen = 0
        var wetMin = 0.0; var wetActivePct = 0.0; var wetMaxRed = 0.0
        var restLimMean = 0.0; var restLimMaxRed = 0.0; var restLimActivePct = 0.0; var restLimGatedPct = 0.0
        var wetTexMin = 1.0; var wetHighMin = 1.0; var wetVoiceMin = 1.0
        var bassMin = 0.0; var bassActivePct = 0.0; var bassMaxRed = 0.0
        var voiceSum = 0.0; var voiceMin = 0.0; var bassDeltaSum = 0.0
        var voiceRawSum = 0.0; var voiceRawMin = 0.0
        var confSum = 0.0; var midScaleSum = 0.0; var dryGainSum = 0.0
        var balCorrSum = 0.0; var balCorrMaxAbs = 0.0; var balQuietPct = 0.0; var balActivePct = 0.0
        var wetBalSum = 0.0; var engineBiasSum = 0.0
        var layVoiceSum = 0.0; var layHighSum = 0.0; var layTexSum = 0.0
        var preLowPeakMax = 0.0; var preRestPeakMax = 0.0
        // v0.34 extras
        var finBiasSum = 0.0; var finBiasAbsSum = 0.0; var inBalSum = 0.0
        var biasLowSum = 0.0; var biasHighSum = 0.0
        var corrLowMaxAbs = 0.0; var corrHighMaxAbs = 0.0
        var finalCorrActivePct = 0.0; var finalQuietPct = 0.0; var vmsMin = 1.0
        var anticSum = 0.0; var anticTicks = 0
        var tpTouchedPct = 0.0; var gateMin = 1.0; var gateSum = 0.0; var itdSum = 0.0; var itdMax = 0.0
        var moveSum = 0.0
        var sidePanSum = 0.0; var srcPanSum = 0.0; var sidePanN = 0
        var laPre = 0; var laStream = 0; var laNone = 0
        val roles = LinkedHashSet<String>(); val trajectories = LinkedHashSet<String>()
        var v34Usable = 0
        var v35Usable = 0
        var tpGuardPct = 0.0; var tpGuardMaxRed = 0.0
        var agcMin = 0.0; var agcMax = 0.0
        var balResLowSum = 0.0; var balResHighSum = 0.0
        var lowLimActivePct = 0.0; var lowLimMaxRed = 0.0; var lowLimMean = 0.0

        fun consumeBase(tel: StageTelemetryV033, dGesture: String) {
            rev.add(tel.appliedReverbDb.toDouble()); gestures.add(dGesture)
            az.add(tel.appliedAzimuth.toDouble()); azH.add(tel.appliedAzimuthHigh.toDouble()); azA.add(tel.appliedAzimuthAir.toDouble())
            orb.add(tel.appliedOrbitMix.toDouble()); wid.add(tel.appliedWideMix.toDouble()); air.add(tel.appliedAirMix.toDouble()); side.add(tel.appliedSideBoostDb.toDouble())
            width.add(tel.appliedWidth.toDouble()); dist.add(tel.appliedDistance.toDouble()); airAmt.add(tel.appliedAir.toDouble()); refl.add(tel.appliedReflections.toDouble()); elev.add(tel.appliedElevation.toDouble())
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
            restLimMean = minOf(restLimMean, tel.restLimiterMeanDb.toDouble())
            restLimMaxRed = minOf(restLimMaxRed, tel.restLimiterMaxReductionDb.toDouble())
            restLimActivePct = max(restLimActivePct, tel.restLimiterActivePct.toDouble())
            restLimGatedPct = max(restLimGatedPct, tel.restLimiterGatedPct.toDouble())
            wetTexMin = minOf(wetTexMin, tel.appliedTextureWetTrim.toDouble())
            wetHighMin = minOf(wetHighMin, tel.appliedHighWetTrim.toDouble())
            wetVoiceMin = minOf(wetVoiceMin, tel.appliedVoiceWetTrim.toDouble())
            preLowPeakMax = max(preLowPeakMax, tel.preLimiterLowPeak.toDouble())
            preRestPeakMax = max(preRestPeakMax, tel.preLimiterRestPeak.toDouble())
            balCorrSum += tel.balanceCorrectionDb; balCorrMaxAbs = max(balCorrMaxAbs, abs(tel.balanceCorrectionDb).toDouble())
            balQuietPct = max(balQuietPct, tel.balanceQuietPct.toDouble()); balActivePct = max(balActivePct, tel.balanceActivePct.toDouble())
            wetBalSum += tel.wetBalanceDb; engineBiasSum += tel.engineBiasDb
            layVoiceSum += tel.layerVoiceBiasDb; layHighSum += tel.layerHighBiasDb; layTexSum += tel.layerTextureBiasDb
        }

        for (b in 0 until blocks) {
            val tNow = t0 + b.toLong() * block * 1000L / sr
            val pos = b * block
            if (tNow >= nextTick) {
                ticks++
                val playbackPosMs = if (score != null || timeline != null) (tNow - t0) else -1L
                smart.tick(nextTick, playbackPosMs, score != null || timeline != null)
                when (version) {
                    Version.V30 -> {
                        val d = smart.spatialDirectiveV030
                        engine.setMusicSpatialV030(d)
                        val tel = engine.musicSpatialTelemetryV030()
                        smart.spatialTelemetryV030 = tel
                        rev.add(tel.appliedReverbDb.toDouble()); gestures.add(d.gesture)
                        az.add(tel.appliedAzimuth.toDouble()); azH.add(tel.appliedAzimuthHigh.toDouble()); azA.add(tel.appliedAzimuthAir.toDouble())
                        orb.add(tel.appliedOrbitMix.toDouble()); wid.add(tel.appliedWideMix.toDouble()); air.add(tel.appliedAirMix.toDouble()); side.add(tel.appliedSideBoostDb.toDouble())
                        width.add(tel.appliedWidth.toDouble()); dist.add(tel.appliedDistance.toDouble()); airAmt.add(tel.appliedAir.toDouble()); refl.add(tel.appliedReflections.toDouble()); elev.add(tel.appliedElevation.toDouble())
                        stagePeakMax = max(stagePeakMax, tel.outPeak.toDouble())
                        voiceSum += tel.bodyDeltaDb; bassDeltaSum += tel.bassBandDeltaDb
                        if (tel.bodyDeltaDb < voiceMin) voiceMin = tel.bodyDeltaDb.toDouble()
                        dryGainSum += tel.appliedDryGain
                        usable++
                    }
                    Version.V32 -> {
                        val d = smart.spatialDirectiveV032
                        engine.setMusicSpatialV032(d)
                        val tel = engine.musicSpatialTelemetryV032()
                        smart.spatialTelemetryV032 = tel
                        rev.add(tel.appliedReverbDb.toDouble()); gestures.add(d.gesture)
                        az.add(tel.appliedAzimuth.toDouble()); azH.add(tel.appliedAzimuthHigh.toDouble()); azA.add(tel.appliedAzimuthAir.toDouble())
                        orb.add(tel.appliedOrbitMix.toDouble()); wid.add(tel.appliedWideMix.toDouble()); air.add(tel.appliedAirMix.toDouble()); side.add(tel.appliedSideBoostDb.toDouble())
                        width.add(tel.appliedWidth.toDouble()); dist.add(tel.appliedDistance.toDouble()); airAmt.add(tel.appliedAir.toDouble()); refl.add(tel.appliedReflections.toDouble()); elev.add(tel.appliedElevation.toDouble())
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
                        restLimMean = minOf(restLimMean, tel.restLimiterMeanDb.toDouble())
                        restLimMaxRed = minOf(restLimMaxRed, tel.restLimiterMaxReductionDb.toDouble())
                        restLimActivePct = max(restLimActivePct, tel.restLimiterActivePct.toDouble())
                        wetTexMin = minOf(wetTexMin, tel.appliedTextureWetTrim.toDouble())
                        wetHighMin = minOf(wetHighMin, tel.appliedHighWetTrim.toDouble())
                        wetVoiceMin = minOf(wetVoiceMin, tel.appliedVoiceWetTrim.toDouble())
                        preLowPeakMax = max(preLowPeakMax, tel.preLimiterLowPeak.toDouble())
                        preRestPeakMax = max(preRestPeakMax, tel.preLimiterRestPeak.toDouble())
                        usable++
                    }
                    Version.V33 -> {
                        val d = smart.spatialDirectiveV033
                        if (d.scoreLoaded) scoreLoadedSeen++
                        if (d.scoreInSync) scoreInSyncSeen++
                        engine.setMusicSpatialV033(d)
                        val tel = engine.musicSpatialTelemetryV033()
                        smart.spatialTelemetryV033 = tel
                        consumeBase(tel, d.gesture); usable++
                    }
                    Version.V34 -> {
                        val d = smart.spatialDirectiveV034
                        if (d.scoreLoaded) scoreLoadedSeen++
                        if (d.scoreInSync) scoreInSyncSeen++
                        engine.setMusicSpatialV034(d)
                        val tel = engine.musicSpatialTelemetryV034()
                        smart.spatialTelemetryV034 = tel
                        consumeBase(tel.base, d.gesture)
                        finBiasSum += tel.finalBalanceDb - tel.inputBalanceDb
                        finBiasAbsSum += abs(tel.finalBalanceDb - tel.inputBalanceDb).toDouble()
                        inBalSum += tel.inputBalanceDb
                        biasLowSum += tel.biasLowDb; biasHighSum += tel.biasHighDb
                        corrLowMaxAbs = max(corrLowMaxAbs, abs(tel.corrLowDb).toDouble())
                        corrHighMaxAbs = max(corrHighMaxAbs, abs(tel.corrHighDb).toDouble())
                        finalCorrActivePct = max(finalCorrActivePct, tel.finalCorrectionActivePct.toDouble())
                        finalQuietPct = max(finalQuietPct, tel.finalQuietPct.toDouble())
                        vmsMin = minOf(vmsMin, tel.voiceMotionScale.toDouble())
                        anticSum += d.anticipation; if (d.anticipationActive) anticTicks++
                        when (d.lookaheadSource) { "preanalysis" -> laPre++; "stream" -> laStream++; else -> laNone++ }
                        if (d.roleV034.isNotBlank()) roles.add(d.roleV034)
                        if (d.trajectory.isNotBlank()) trajectories.add(d.trajectory)
                        v34Usable++
                        usable++
                    }
                    Version.V37 -> {
                        val d = smart.spatialDirectiveV037
                        if (d.scoreLoaded) scoreLoadedSeen++
                        if (d.scoreInSync) scoreInSyncSeen++
                        engine.setMusicSpatialV037(d)
                        val tel = engine.musicSpatialTelemetryV037()
                        smart.spatialTelemetryV037 = tel
                        consumeBase(tel.base, d.gesture)
                        finBiasSum += tel.finalBalanceDb - tel.inputBalanceDb
                        finBiasAbsSum += abs(tel.finalBalanceDb - tel.inputBalanceDb).toDouble()
                        inBalSum += tel.inputBalanceDb
                        biasLowSum += tel.biasLowDb; biasHighSum += tel.biasHighDb
                        corrLowMaxAbs = max(corrLowMaxAbs, abs(tel.corrLowDb).toDouble())
                        corrHighMaxAbs = max(corrHighMaxAbs, abs(tel.corrHighDb).toDouble())
                        finalCorrActivePct = max(finalCorrActivePct, tel.finalCorrectionActivePct.toDouble())
                        finalQuietPct = max(finalQuietPct, tel.finalQuietPct.toDouble())
                        vmsMin = minOf(vmsMin, tel.voiceMotionScale.toDouble())
                        anticSum += d.anticipation; if (d.anticipationActive) anticTicks++
                        when (d.lookaheadSource) { "preanalysis" -> laPre++; "stream" -> laStream++; else -> laNone++ }
                        if (d.roleV034.isNotBlank()) roles.add(d.roleV034)
                        if (d.trajectory.isNotBlank()) trajectories.add(d.trajectory)
                        tpGuardPct = max(tpGuardPct, tel.truePeakGuardActivePct.toDouble())
                        tpGuardMaxRed = minOf(tpGuardMaxRed, tel.truePeakGuardMaxRedDb.toDouble())
                        agcMin = minOf(agcMin, tel.voiceLevelAgcDb.toDouble()); agcMax = max(agcMax, tel.voiceLevelAgcDb.toDouble())
                        balResLowSum += tel.balanceResidualLowDb; balResHighSum += tel.balanceResidualHighDb
                        lowLimActivePct = max(lowLimActivePct, engine.musicSpatialV037LowLimiterActivePct().toDouble())
                        lowLimMaxRed = minOf(lowLimMaxRed, engine.musicSpatialV037LowLimiterMaxRedDb().toDouble())
                        lowLimMean = engine.musicSpatialV037LowLimiterMeanDb().toDouble()
                        v35Usable++
                        usable++
                    }
                    Version.V38 -> {
                        val d = smart.spatialDirectiveV038
                        if (d.scoreLoaded) scoreLoadedSeen++
                        if (d.scoreInSync) scoreInSyncSeen++
                        engine.setMusicSpatialV038(d)
                        val tel = engine.musicSpatialTelemetryV038()
                        smart.spatialTelemetryV038 = tel
                        consumeBase(tel.base, d.gesture)
                        finBiasSum += tel.finalBalanceDb - tel.inputBalanceDb
                        finBiasAbsSum += abs(tel.finalBalanceDb - tel.inputBalanceDb).toDouble()
                        inBalSum += tel.inputBalanceDb
                        biasLowSum += tel.biasLowDb; biasHighSum += tel.biasHighDb
                        corrLowMaxAbs = max(corrLowMaxAbs, abs(tel.corrLowDb).toDouble())
                        corrHighMaxAbs = max(corrHighMaxAbs, abs(tel.corrHighDb).toDouble())
                        finalCorrActivePct = max(finalCorrActivePct, tel.finalCorrectionActivePct.toDouble())
                        finalQuietPct = max(finalQuietPct, tel.finalQuietPct.toDouble())
                        vmsMin = minOf(vmsMin, tel.voiceMotionScale.toDouble())
                        anticSum += d.anticipation; if (d.anticipationActive) anticTicks++
                        when (d.lookaheadSource) { "preanalysis" -> laPre++; "stream" -> laStream++; else -> laNone++ }
                        if (d.roleV034.isNotBlank()) roles.add(d.roleV034)
                        if (d.trajectory.isNotBlank()) trajectories.add(d.trajectory)
                        tpGuardPct = max(tpGuardPct, tel.truePeakGuardActivePct.toDouble())
                        tpGuardMaxRed = minOf(tpGuardMaxRed, tel.truePeakGuardMaxRedDb.toDouble())
                        agcMin = minOf(agcMin, tel.voiceLevelAgcDb.toDouble()); agcMax = max(agcMax, tel.voiceLevelAgcDb.toDouble())
                        balResLowSum += tel.balanceResidualLowDb; balResHighSum += tel.balanceResidualHighDb
                        lowLimActivePct = max(lowLimActivePct, engine.musicSpatialV038LowLimiterActivePct().toDouble())
                        lowLimMaxRed = minOf(lowLimMaxRed, engine.musicSpatialV038LowLimiterMaxRedDb().toDouble())
                        lowLimMean = engine.musicSpatialV038LowLimiterMeanDb().toDouble()
                        tpTouchedPct = max(tpTouchedPct, engine.musicSpatialV038TpGuardTouchedPct().toDouble())
                        val gate = engine.musicSpatialV038LastBalanceGate().toDouble()
                        gateMin = minOf(gateMin, gate); gateSum += gate
                        val itd = tel.base.itdUs.toDouble()
                        itdSum += itd; itdMax = max(itdMax, itd)
                        v35Usable++
                        usable++
                    }
                    Version.V39 -> {
                        val d = smart.spatialDirectiveV039
                        if (d.scoreLoaded) scoreLoadedSeen++
                        if (d.scoreInSync) scoreInSyncSeen++
                        engine.setMusicSpatialV039(d)
                        val tel = engine.musicSpatialTelemetryV039()
                        smart.spatialTelemetryV039 = tel
                        consumeBase(tel.base, d.gesture)
                        finBiasSum += tel.finalBalanceDb - tel.inputBalanceDb
                        finBiasAbsSum += abs(tel.finalBalanceDb - tel.inputBalanceDb).toDouble()
                        inBalSum += tel.inputBalanceDb
                        biasLowSum += tel.biasLowDb; biasHighSum += tel.biasHighDb
                        corrLowMaxAbs = max(corrLowMaxAbs, abs(tel.corrLowDb).toDouble())
                        corrHighMaxAbs = max(corrHighMaxAbs, abs(tel.corrHighDb).toDouble())
                        finalCorrActivePct = max(finalCorrActivePct, tel.finalCorrectionActivePct.toDouble())
                        finalQuietPct = max(finalQuietPct, tel.finalQuietPct.toDouble())
                        vmsMin = minOf(vmsMin, tel.voiceMotionScale.toDouble())
                        anticSum += d.anticipation; if (d.anticipationActive) anticTicks++
                        when (d.lookaheadSource) { "preanalysis" -> laPre++; "stream" -> laStream++; else -> laNone++ }
                        if (d.roleV034.isNotBlank()) roles.add(d.roleV034)
                        if (d.trajectory.isNotBlank()) trajectories.add(d.trajectory)
                        tpGuardPct = max(tpGuardPct, tel.truePeakGuardActivePct.toDouble())
                        tpGuardMaxRed = minOf(tpGuardMaxRed, tel.truePeakGuardMaxRedDb.toDouble())
                        agcMin = minOf(agcMin, tel.voiceLevelAgcDb.toDouble()); agcMax = max(agcMax, tel.voiceLevelAgcDb.toDouble())
                        balResLowSum += tel.balanceResidualLowDb; balResHighSum += tel.balanceResidualHighDb
                        lowLimActivePct = max(lowLimActivePct, engine.musicSpatialV039LowLimiterActivePct().toDouble())
                        lowLimMaxRed = minOf(lowLimMaxRed, engine.musicSpatialV039LowLimiterMaxRedDb().toDouble())
                        lowLimMean = engine.musicSpatialV039LowLimiterMeanDb().toDouble()
                        tpTouchedPct = max(tpTouchedPct, engine.musicSpatialV039TpGuardTouchedPct().toDouble())
                        val gate = engine.musicSpatialV039LastBalanceGate().toDouble()
                        gateMin = minOf(gateMin, gate); gateSum += gate
                        val itd = tel.base.itdUs.toDouble()
                        itdSum += itd; itdMax = max(itdMax, itd)
                        moveSum += engine.musicSpatialV039LastBalanceMove().toDouble()
                        v35Usable++
                        usable++
                    }
                    Version.V40, Version.V41, Version.V42 -> {
                        val is42 = version == Version.V42
                        val is41 = version == Version.V41
                        val d = smart.spatialDirectiveV040
                        if (d.scoreLoaded) scoreLoadedSeen++
                        if (d.scoreInSync) scoreInSyncSeen++
                        if (is42) engine.setMusicSpatialV042(d) else if (is41) engine.setMusicSpatialV041(d) else engine.setMusicSpatialV040(d)
                        val tel = if (is42) engine.musicSpatialTelemetryV042() else if (is41) engine.musicSpatialTelemetryV041() else engine.musicSpatialTelemetryV040()
                        smart.spatialTelemetryV040 = tel
                        consumeBase(tel.base, d.gesture)
                        finBiasSum += tel.finalBalanceDb - tel.inputBalanceDb
                        finBiasAbsSum += abs(tel.finalBalanceDb - tel.inputBalanceDb).toDouble()
                        inBalSum += tel.inputBalanceDb
                        biasLowSum += tel.biasLowDb; biasHighSum += tel.biasHighDb
                        corrLowMaxAbs = max(corrLowMaxAbs, abs(tel.corrLowDb).toDouble())
                        corrHighMaxAbs = max(corrHighMaxAbs, abs(tel.corrHighDb).toDouble())
                        finalCorrActivePct = max(finalCorrActivePct, tel.finalCorrectionActivePct.toDouble())
                        finalQuietPct = max(finalQuietPct, tel.finalQuietPct.toDouble())
                        vmsMin = minOf(vmsMin, tel.voiceMotionScale.toDouble())
                        anticSum += d.anticipation; if (d.anticipationActive) anticTicks++
                        when (d.lookaheadSource) { "preanalysis" -> laPre++; "stream" -> laStream++; else -> laNone++ }
                        if (d.roleV034.isNotBlank()) roles.add(d.roleV034)
                        if (d.trajectory.isNotBlank()) trajectories.add(d.trajectory)
                        tpGuardPct = max(tpGuardPct, tel.truePeakGuardActivePct.toDouble())
                        tpGuardMaxRed = minOf(tpGuardMaxRed, tel.truePeakGuardMaxRedDb.toDouble())
                        agcMin = minOf(agcMin, tel.voiceLevelAgcDb.toDouble()); agcMax = max(agcMax, tel.voiceLevelAgcDb.toDouble())
                        balResLowSum += tel.balanceResidualLowDb; balResHighSum += tel.balanceResidualHighDb
                        lowLimActivePct = max(lowLimActivePct, (if (is42) engine.musicSpatialV042LowLimiterActivePct() else if (is41) engine.musicSpatialV041LowLimiterActivePct() else engine.musicSpatialV040LowLimiterActivePct()).toDouble())
                        lowLimMaxRed = minOf(lowLimMaxRed, (if (is42) engine.musicSpatialV042LowLimiterMaxRedDb() else if (is41) engine.musicSpatialV041LowLimiterMaxRedDb() else engine.musicSpatialV040LowLimiterMaxRedDb()).toDouble())
                        lowLimMean = (if (is42) engine.musicSpatialV042LowLimiterMeanDb() else if (is41) engine.musicSpatialV041LowLimiterMeanDb() else engine.musicSpatialV040LowLimiterMeanDb()).toDouble()
                        tpTouchedPct = max(tpTouchedPct, (if (is42) engine.musicSpatialV042TpGuardTouchedPct() else if (is41) engine.musicSpatialV041TpGuardTouchedPct() else engine.musicSpatialV040TpGuardTouchedPct()).toDouble())
                        val gate = (if (is42) engine.musicSpatialV042LastBalanceGate() else if (is41) engine.musicSpatialV041LastBalanceGate() else engine.musicSpatialV040LastBalanceGate()).toDouble()
                        gateMin = minOf(gateMin, gate); gateSum += gate
                        val itd = tel.base.itdUs.toDouble()
                        itdSum += itd; itdMax = max(itdMax, itd)
                        moveSum += (if (is42) engine.musicSpatialV042LastBalanceMove() else if (is41) engine.musicSpatialV041LastBalanceMove() else engine.musicSpatialV040LastBalanceMove()).toDouble()
                        sidePanSum += (if (is42) engine.musicSpatialV042LastSidePanScale() else if (is41) engine.musicSpatialV041LastSidePanScale() else engine.musicSpatialV040LastSidePanScale()).toDouble()
                        srcPanSum += engine.musicSpatialV040LastSourcePanDb().toDouble()
                        sidePanN++
                        v35Usable++
                        usable++
                    }
                    Version.V35, Version.V36 -> {
                        val is36 = version == Version.V36
                        val d = smart.spatialDirectiveV035
                        if (d.scoreLoaded) scoreLoadedSeen++
                        if (d.scoreInSync) scoreInSyncSeen++
                        if (is36) {
                            engine.setMusicSpatialV036(d)
                            val tel = engine.musicSpatialTelemetryV036()
                            smart.spatialTelemetryV035 = tel
                            consumeBase(tel.base, d.gesture)
                            finBiasSum += tel.finalBalanceDb - tel.inputBalanceDb
                            finBiasAbsSum += abs(tel.finalBalanceDb - tel.inputBalanceDb).toDouble()
                            inBalSum += tel.inputBalanceDb
                            biasLowSum += tel.biasLowDb; biasHighSum += tel.biasHighDb
                            corrLowMaxAbs = max(corrLowMaxAbs, abs(tel.corrLowDb).toDouble())
                            corrHighMaxAbs = max(corrHighMaxAbs, abs(tel.corrHighDb).toDouble())
                            finalCorrActivePct = max(finalCorrActivePct, tel.finalCorrectionActivePct.toDouble())
                            finalQuietPct = max(finalQuietPct, tel.finalQuietPct.toDouble())
                            vmsMin = minOf(vmsMin, tel.voiceMotionScale.toDouble())
                            anticSum += d.anticipation; if (d.anticipationActive) anticTicks++
                            when (d.lookaheadSource) { "preanalysis" -> laPre++; "stream" -> laStream++; else -> laNone++ }
                            if (d.roleV034.isNotBlank()) roles.add(d.roleV034)
                            if (d.trajectory.isNotBlank()) trajectories.add(d.trajectory)
                            tpGuardPct = max(tpGuardPct, tel.truePeakGuardActivePct.toDouble())
                            tpGuardMaxRed = minOf(tpGuardMaxRed, tel.truePeakGuardMaxRedDb.toDouble())
                            agcMin = minOf(agcMin, tel.voiceLevelAgcDb.toDouble()); agcMax = max(agcMax, tel.voiceLevelAgcDb.toDouble())
                            balResLowSum += tel.balanceResidualLowDb; balResHighSum += tel.balanceResidualHighDb
                            v35Usable++
                            usable++
                        } else {
                            engine.setMusicSpatialV035(d)
                            val tel = engine.musicSpatialTelemetryV035()
                            smart.spatialTelemetryV035 = tel
                            consumeBase(tel.base, d.gesture)
                            finBiasSum += tel.finalBalanceDb - tel.inputBalanceDb
                            finBiasAbsSum += abs(tel.finalBalanceDb - tel.inputBalanceDb).toDouble()
                            inBalSum += tel.inputBalanceDb
                            biasLowSum += tel.biasLowDb; biasHighSum += tel.biasHighDb
                            corrLowMaxAbs = max(corrLowMaxAbs, abs(tel.corrLowDb).toDouble())
                            corrHighMaxAbs = max(corrHighMaxAbs, abs(tel.corrHighDb).toDouble())
                            finalCorrActivePct = max(finalCorrActivePct, tel.finalCorrectionActivePct.toDouble())
                            finalQuietPct = max(finalQuietPct, tel.finalQuietPct.toDouble())
                            vmsMin = minOf(vmsMin, tel.voiceMotionScale.toDouble())
                            anticSum += d.anticipation; if (d.anticipationActive) anticTicks++
                            when (d.lookaheadSource) { "preanalysis" -> laPre++; "stream" -> laStream++; else -> laNone++ }
                            if (d.roleV034.isNotBlank()) roles.add(d.roleV034)
                            if (d.trajectory.isNotBlank()) trajectories.add(d.trajectory)
                            tpGuardPct = max(tpGuardPct, tel.truePeakGuardActivePct.toDouble())
                            tpGuardMaxRed = minOf(tpGuardMaxRed, tel.truePeakGuardMaxRedDb.toDouble())
                            agcMin = minOf(agcMin, tel.voiceLevelAgcDb.toDouble()); agcMax = max(agcMax, tel.voiceLevelAgcDb.toDouble())
                            balResLowSum += tel.balanceResidualLowDb; balResHighSum += tel.balanceResidualHighDb
                            v35Usable++
                            usable++
                        }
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
        // v0.35 stage adds TruePeakGuardV035.OUT_DELAY = 135 samples of look-ahead latency on top
        // of the common engine limiter look-ahead. Align the recorded output to the input time
        // axis for content-comparison metrics (true peak, levels, voice gain per frame); the
        // latency itself is reported separately (2.81 ms at 48 kHz).
        if (version == Version.V35 || version == Version.V36 || version == Version.V37 || version == Version.V38 || version == Version.V39 || version == Version.V40 || version == Version.V41 || version == Version.V42) {
            // V0.36/V0.37 align the full chain latency: stage look-ahead (64) + true-peak guard (135)
            // + engine safety limiter look-ahead (64) = 263 samples. V0.35 keeps its historical
            // 135-sample alignment for comparability with the published V0.35 tables.
            val d = if (version == Version.V36 || version == Version.V37 || version == Version.V38 || version == Version.V39 || version == Version.V40 || version == Version.V41 || version == Version.V42) alignV36 else TruePeakGuardV035.OUT_DELAY
            if (total > d) {
                System.arraycopy(outL, d, outL, 0, total - d)
                System.arraycopy(outR, d, outR, 0, total - d)
                java.util.Arrays.fill(outL, total - d, total, 0f)
                java.util.Arrays.fill(outR, total - d, total, 0f)
            }
        }
        val dt = ticks.coerceAtLeast(1)
        val db = blocks.coerceAtLeast(1)
        val d34 = v34Usable.coerceAtLeast(1)
        val d35 = v35Usable.coerceAtLeast(1)
        val vFin = if (version == Version.V35 || version == Version.V36 || version == Version.V37 || version == Version.V38 || version == Version.V39 || version == Version.V40 || version == Version.V41 || version == Version.V42) v35Usable else v34Usable
        val dFin = vFin.coerceAtLeast(1)
        return V036ChainOut(
            outL, outR, rev.toDoubleArray(), az.toDoubleArray(), azH.toDoubleArray(), azA.toDoubleArray(),
            orb.toDoubleArray(), wid.toDoubleArray(), air.toDoubleArray(), side.toDoubleArray(),
            width.toDoubleArray(), dist.toDoubleArray(), airAmt.toDoubleArray(), refl.toDoubleArray(), elev.toDoubleArray(),
            grMax, grSum / db, 100.0 * grActive / db, stagePeakMax, prePeakMax,
            wetMin, wetActivePct, wetMaxRed, restLimMean, restLimMaxRed, restLimActivePct, restLimGatedPct,
            wetTexMin, wetHighMin, wetVoiceMin,
            bassMin, bassActivePct, bassMaxRed,
            voiceSum / dt, voiceMin, bassDeltaSum / dt,
            voiceRawSum / dt, voiceRawMin, confSum / dt, midScaleSum / dt, dryGainSum / dt,
            balCorrSum / dt, balCorrMaxAbs, balQuietPct, balActivePct,
            wetBalSum / dt, engineBiasSum / dt, layVoiceSum / dt, layHighSum / dt, layTexSum / dt,
            preLowPeakMax, preRestPeakMax,
            finBiasSum / dFin, finBiasAbsSum / dFin, inBalSum / dFin,
            biasLowSum / dFin, biasHighSum / dFin, corrLowMaxAbs, corrHighMaxAbs,
            finalCorrActivePct, finalQuietPct, vmsMin,
            if (vFin > 0) anticSum / vFin else 0.0, anticTicks, laPre, laStream, laNone,
            roles.toList(), trajectories.toList(),
            gestures, ticks, usable, scoreLoadedSeen, scoreInSyncSeen,
            tpGuardPct, tpGuardMaxRed, agcMin, agcMax, balResLowSum / d35, balResHighSum / d35,
            lowLimActivePct, lowLimMaxRed, lowLimMean,
            tpTouchedPct, gateMin, if (vFin > 0) gateSum / vFin else 1.0, if (vFin > 0) itdSum / vFin else 0.0, itdMax,
            if (vFin > 0) moveSum / vFin else 0.0,
            if (sidePanN > 0) sidePanSum / sidePanN else 1.0, if (sidePanN > 0) srcPanSum / sidePanN else 0.0,
        )
    }
}
