package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.smart.SmartEngine
import kotlin.math.max
import kotlin.math.min

/** v0.31 A/B chain: runs v0.30 or v0.31 through the real EngineCore path. */
class V031ChainOut(
    val outL: FloatArray, val outR: FloatArray,
    val revDb: DoubleArray, val az: DoubleArray, val azHigh: DoubleArray, val azAir: DoubleArray,
    val orbitMix: DoubleArray, val wideMix: DoubleArray, val airMix: DoubleArray, val sideDb: DoubleArray,
    val limiterGrMax: Double, val stagePeakMax: Double, val preLimiterPeakMax: Double,
    val wetGuardMinDb: Double, val wetGuardActivePct: Double, val bassGuardMinDb: Double, val bassGuardActivePct: Double,
    val voiceBandDeltaMeanDb: Double, val voiceBandDeltaMinDb: Double, val bassBandDeltaMeanDb: Double,
    val gestures: List<String>, val ticks: Int, val usableTicks: Int,
    val states: List<MusicStateV030> = emptyList(),
)

object V031Chain {
    enum class Version { V30, V31 }
    const val TICK_MS = 64L
    const val BLOCK = 256

    fun run(
        version: Version, style: AtmosphereStyle, inpL: FloatArray, inpR: FloatArray,
        score: SpatialScoreV030? = null,
    ): V031ChainOut {
        val sr = V029TestSupport.SR
        val block = BLOCK
        val smart = SmartEngine(
            sr, enableSpatialV030 = version == Version.V30, enableSpatialV031 = version == Version.V31,
        )
        smart.updateConfig(smart.config.copy(aiEnabled = false, atmosphereEnabled = true, atmosphereStyle = style))
        if (score != null) {
            if (version == Version.V31) smart.loadSpatialScoreV031(score, score.trackKey)
            else smart.loadSpatialScoreV030(score, score.trackKey)
        }
        val engine = EngineCore(sr)
        engine.setParams(EngineParams(layers = emptyList(), bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        val blocks = min(inpL.size, inpR.size) / block
        val total = blocks * block
        val outL = FloatArray(total); val outR = FloatArray(total)
        val iL = FloatArray(block); val iR = FloatArray(block); val oL = FloatArray(block); val oR = FloatArray(block)
        val t0 = 1000L; var nextTick = t0
        val rev = ArrayList<Double>(); val az = ArrayList<Double>(); val azH = ArrayList<Double>(); val azA = ArrayList<Double>()
        val orb = ArrayList<Double>(); val wid = ArrayList<Double>(); val air = ArrayList<Double>(); val side = ArrayList<Double>()
        val gestures = ArrayList<String>(); val states = ArrayList<MusicStateV030>()
        var grMax = 0.0; var peakMax = 0.0; var prePeakMax = 0.0; var ticks = 0; var usable = 0
        var wetMin = 0.0; var wetActive = 0; var bassMin = 0.0; var bassActive = 0
        var voiceSum = 0.0; var voiceMin = 0.0; var bassDeltaSum = 0.0
        for (b in 0 until blocks) {
            val tNow = t0 + b.toLong() * block * 1000L / sr
            val pos = b * block
            if (tNow >= nextTick) {
                ticks++
                val playbackPosMs = if (score != null) tNow else -1L
                smart.tick(nextTick, playbackPosMs, score != null)
                if (version == Version.V31) {
                    val d = smart.spatialDirectiveV031
                    engine.setMusicSpatialV031(d)
                    val tel = engine.musicSpatialTelemetryV031()
                    smart.spatialTelemetryV031 = tel
                    rev.add(tel.appliedReverbDb.toDouble()); gestures.add(d.gesture)
                    az.add(tel.appliedAzimuth.toDouble()); azH.add(tel.appliedAzimuthHigh.toDouble()); azA.add(tel.appliedAzimuthAir.toDouble())
                    orb.add(tel.appliedOrbitMix.toDouble()); wid.add(tel.appliedWideMix.toDouble()); air.add(tel.appliedAirMix.toDouble()); side.add(tel.appliedSideBoostDb.toDouble())
                    peakMax = max(peakMax, tel.outPeak.toDouble())
                    prePeakMax = max(prePeakMax, tel.preLimiterPeak.toDouble())
                    if (tel.wetGuardGainDb < wetMin) wetMin = tel.wetGuardGainDb.toDouble()
                    if (tel.wetGuardGainDb < -0.05f) wetActive++
                    val bdb = if (tel.bassGuardGainDb > 1e-6f) 20.0 * kotlin.math.log10(tel.bassGuardGainDb.toDouble()) else -120.0
                    if (bdb < bassMin) bassMin = bdb
                    if (bdb < -0.05) bassActive++
                    voiceSum += tel.bodyDeltaDb; bassDeltaSum += tel.bassBandDeltaDb
                    if (tel.bodyDeltaDb < voiceMin) voiceMin = tel.bodyDeltaDb.toDouble()
                    val ms = smart.spatialSystem31.intelligence.lastState
                    if (ms.usable) usable++
                    states.add(ms)
                } else {
                    val d = smart.spatialDirectiveV030
                    engine.setMusicSpatialV030(d)
                    val tel = engine.musicSpatialTelemetryV030()
                    smart.spatialTelemetryV030 = tel
                    rev.add(tel.appliedReverbDb.toDouble()); gestures.add(d.gesture)
                    az.add(tel.appliedAzimuth.toDouble()); azH.add(tel.appliedAzimuthHigh.toDouble()); azA.add(tel.appliedAzimuthAir.toDouble())
                    orb.add(tel.appliedOrbitMix.toDouble()); wid.add(tel.appliedWideMix.toDouble()); air.add(tel.appliedAirMix.toDouble()); side.add(tel.appliedSideBoostDb.toDouble())
                    peakMax = max(peakMax, tel.outPeak.toDouble()); prePeakMax = max(prePeakMax, tel.outPeak.toDouble())
                    voiceSum += tel.bodyDeltaDb; bassDeltaSum += tel.bassBandDeltaDb
                    if (tel.bodyDeltaDb < voiceMin) voiceMin = tel.bodyDeltaDb.toDouble()
                    val ms = smart.spatialSystem30.intelligence.lastState
                    if (ms.usable) usable++
                    states.add(ms)
                }
                nextTick += TICK_MS
            }
            System.arraycopy(inpL, pos, iL, 0, block); System.arraycopy(inpR, pos, iR, 0, block)
            smart.analyze(iL, iR, block)
            engine.render(iL, iR, oL, oR, block)
            grMax = max(grMax, engine.telemetry.limiterGrDb.toDouble())
            System.arraycopy(oL, 0, outL, pos, block); System.arraycopy(oR, 0, outR, pos, block)
        }
        smart.musicAi.close()
        val dt = ticks.coerceAtLeast(1)
        return V031ChainOut(
            outL, outR, rev.toDoubleArray(), az.toDoubleArray(), azH.toDoubleArray(), azA.toDoubleArray(),
            orb.toDoubleArray(), wid.toDoubleArray(), air.toDoubleArray(), side.toDoubleArray(),
            grMax, peakMax, prePeakMax, wetMin, 100.0 * wetActive / dt, bassMin, 100.0 * bassActive / dt,
            voiceSum / dt, voiceMin, bassDeltaSum / dt, gestures, ticks, usable, states,
        )
    }
}
