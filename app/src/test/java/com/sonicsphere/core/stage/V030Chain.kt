package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.smart.SmartEngine
import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import kotlin.math.max
import kotlin.math.min

/** v0.30 A/B chain: runs one of the four spatial generations through the real EngineCore path. */
class V030ChainOut(
    val outL: FloatArray, val outR: FloatArray,
    val revDb: DoubleArray, val revWetDb: DoubleArray,
    val neutral: BooleanArray, val veto: BooleanArray, val trim: BooleanArray,
    val az: DoubleArray, val azHigh: DoubleArray, val azAir: DoubleArray,
    val sideDb: DoubleArray, val orbitMix: DoubleArray, val wideMix: DoubleArray, val airMix: DoubleArray,
    val limiterGrMax: Double, val stagePeakMax: Double, val stageMaxJump: Double,
    val moments: List<String>, val sections: List<String>, val transitions: List<String>, val gestures: List<String>,
    val revTailHeldTicks: Int, val ticks: Int, val usableTicks: Int, val revOffTicks: Int,
    val states: List<MusicStateV030> = emptyList(),
)

object V030Chain {
    enum class Version { V27, V28, V29, V30 }
    const val TICK_MS = 64L
    const val BLOCK = 256

    fun run(
        version: Version, style: AtmosphereStyle, inpL: FloatArray, inpR: FloatArray,
        score: SpatialScoreV030? = null, roomEnabled: Boolean = true, airEnabled: Boolean = true,
    ): V030ChainOut {
        val sr = V029TestSupport.SR
        val block = BLOCK
        val smart = SmartEngine(
            sr, enableSpatialV027 = version == Version.V27, enableSpatialV028 = version == Version.V28,
            enableSpatialV029 = version == Version.V29, enableSpatialV030 = version == Version.V30,
        )
        smart.updateConfig(smart.config.copy(aiEnabled = false, atmosphereEnabled = true, atmosphereStyle = style))
        if (score != null && version == Version.V30) smart.loadSpatialScoreV030(score, score.trackKey)
        val engine = EngineCore(sr)
        engine.setParams(EngineParams(layers = emptyList(), bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        val blocks = min(inpL.size, inpR.size) / block
        val total = blocks * block
        val outL = FloatArray(total); val outR = FloatArray(total)
        val iL = FloatArray(block); val iR = FloatArray(block); val oL = FloatArray(block); val oR = FloatArray(block)
        val t0 = 1000L; var nextTick = t0
        val rev = ArrayList<Double>(); val revW = ArrayList<Double>()
        val neu = ArrayList<Boolean>(); val vet = ArrayList<Boolean>(); val trm = ArrayList<Boolean>()
        val az = ArrayList<Double>(); val azH = ArrayList<Double>(); val azA = ArrayList<Double>()
        val side = ArrayList<Double>(); val orb = ArrayList<Double>(); val wid = ArrayList<Double>(); val air = ArrayList<Double>()
        val moments = ArrayList<String>(); val sections = ArrayList<String>(); val trans = ArrayList<String>(); val gestures = ArrayList<String>(); val states = ArrayList<MusicStateV030>()
        var grMax = 0.0; var peakMax = 0.0; var jumpMax = 0.0; var ticks = 0; var usable = 0; var held = 0; var offTicks = 0
        for (b in 0 until blocks) {
            val tNow = t0 + b.toLong() * block * 1000L / sr
            val pos = b * block
            if (tNow >= nextTick) {
                ticks++
                val playbackPosMs = if (score != null) tNow else -1L
                smart.tick(nextTick, playbackPosMs, score != null)
                when (version) {
                    Version.V30 -> {
                        val baseD = smart.spatialDirectiveV030
                        var mask = baseD.components
                        if (!roomEnabled) mask = mask and SpatialDirectiveV030.COMPONENT_ROOM.inv()
                        if (!airEnabled) mask = mask and SpatialDirectiveV030.COMPONENT_AIR.inv()
                        val d = baseD.copy(components = mask)
                        engine.setMusicSpatialV030(d)
                        val tel = engine.musicSpatialTelemetryV030()
                        smart.spatialTelemetryV030 = tel
                        rev.add(tel.appliedReverbDb.toDouble()); revW.add(tel.appliedRevWetDb.toDouble())
                        if (!tel.reverbActive && tel.appliedReverbDb <= -60f) offTicks++
                        neu.add(d.neutral); vet.add(d.guardianVeto); trm.add(d.trimFactor < 0.99f)
                        if (tel.revTailHeld) held++
                        val ms = smart.spatialSystem30.intelligence.lastState
                        if (ms.usable) usable++
                        sections.add(ms.section.name); trans.add(ms.transition.name); gestures.add(d.gesture); states.add(ms)
                        moments.add("${ms.section.label}~${ms.transition.label}~${d.gesture}~${d.reason}")
                        az.add(tel.appliedAzimuth.toDouble()); azH.add(tel.appliedAzimuthHigh.toDouble()); azA.add(tel.appliedAzimuthAir.toDouble())
                        side.add(tel.appliedSideBoostDb.toDouble()); orb.add(tel.appliedOrbitMix.toDouble())
                        wid.add(tel.appliedWideMix.toDouble()); air.add(tel.appliedAirMix.toDouble())
                        peakMax = max(peakMax, tel.outPeak.toDouble())
                    }
                    Version.V29 -> {
                        val d = smart.spatialDirectiveV029
                        engine.setMusicSpatialV029(d)
                        val tel = engine.musicSpatialTelemetryV029()
                        smart.spatialTelemetryV029 = tel
                        rev.add(tel.appliedReverbDb.toDouble()); revW.add(tel.appliedRevWetDb.toDouble())
                        if (tel.appliedReverbDb <= -60f && tel.appliedRevWetDb <= -110f) offTicks++
                        neu.add(d.neutral); vet.add(d.guardianVeto); trm.add(d.trimFactor < 0.99f)
                        if (tel.revTailHeld) held++
                        val ms = smart.spatialSystem29.intelligence.lastState
                        if (ms.usable) usable++
                        sections.add(ms.section.name); trans.add(ms.transition.name); gestures.add(d.gesture)
                        moments.add("${ms.section.label}~${ms.transition.label}~${d.gesture}~${d.reason}")
                        az.add(tel.appliedAzimuth.toDouble()); azH.add(tel.appliedAzimuthHigh.toDouble()); azA.add(0.0)
                        side.add(tel.appliedSideBoostDb.toDouble()); orb.add(tel.appliedOrbitMix.toDouble())
                        wid.add(tel.appliedWideMix.toDouble()); air.add(0.0)
                        peakMax = max(peakMax, tel.outPeak.toDouble())
                    }
                    Version.V28 -> {
                        val d = smart.spatialDirectiveV028
                        engine.setMusicSpatialV028(d)
                        val tel = engine.musicSpatialTelemetryV028()
                        smart.spatialTelemetryV028 = tel
                        rev.add(tel.appliedReverbDb.toDouble()); revW.add(tel.appliedReverbDb.toDouble())
                        if (tel.appliedReverbDb <= -60f) offTicks++
                        neu.add(d.neutral); vet.add(d.guardianVeto || d.guardianFlags != 0)
                        trm.add(smart.spatialSystem28.director.guardian.lastReport.let { it.evaluated && !it.ok })
                        sections.add(d.moment); trans.add(d.event.name); gestures.add("")
                        moments.add("${d.moment}:${d.section}:${d.style}")
                        az.add(tel.appliedAzimuth.toDouble()); azH.add(tel.appliedAzimuthHigh.toDouble()); azA.add(0.0)
                        side.add(tel.appliedSideBoostDb.toDouble()); orb.add(tel.appliedOrbitMix.toDouble())
                        wid.add(tel.appliedWideMix.toDouble()); air.add(0.0)
                        peakMax = max(peakMax, tel.outPeak.toDouble())
                    }
                    Version.V27 -> {
                        val d = smart.spatialDirectiveV027
                        engine.setMusicSpatialV027(d)
                        val tel = engine.musicSpatialTelemetryV027()
                        smart.spatialTelemetryV027 = tel
                        rev.add(tel.appliedReverbDb.toDouble()); revW.add(tel.appliedReverbDb.toDouble())
                        if (tel.appliedReverbDb <= -60f) offTicks++
                        neu.add(d.neutral); vet.add(d.guardianVeto || d.guardianFlags != 0)
                        trm.add(d.trimFactor < 0.99f)
                        sections.add(d.section); trans.add(""); gestures.add("")
                        moments.add("${d.moment}:${d.section}:${d.style}")
                        az.add(tel.appliedAzimuth.toDouble()); azH.add(tel.appliedAzimuthHigh.toDouble()); azA.add(0.0)
                        side.add(0.0); orb.add(tel.appliedOrbitMix.toDouble()); wid.add(tel.appliedWideMix.toDouble()); air.add(0.0)
                        peakMax = max(peakMax, tel.outPeak.toDouble())
                    }
                }
                nextTick += TICK_MS
            }
            System.arraycopy(inpL, pos, iL, 0, block); System.arraycopy(inpR, pos, iR, 0, block)
            smart.analyze(iL, iR, block)
            engine.render(iL, iR, oL, oR, block)
            grMax = max(grMax, engine.telemetry.limiterGrDb.toDouble())
            System.arraycopy(oL, 0, outL, pos, block); System.arraycopy(oR, 0, outR, pos, block)
            if (b > 0) {
                val a = pos - 1
                // Monitor the pre-limiter stage peak jumps through telemetry snapshots where available.
                @Suppress("UNUSED_VARIABLE") val unused = a
            }
        }
        // Stage max sample jump from the last few snapshots is not retained; compute a proxy on output.
        for (i in 1 until total) {
            val d = max(kotlin.math.abs(outL[i] - outL[i - 1]), kotlin.math.abs(outR[i] - outR[i - 1])).toDouble()
            if (d > jumpMax) jumpMax = d
        }
        smart.musicAi.close()
        return V030ChainOut(
            outL, outR, rev.toDoubleArray(), revW.toDoubleArray(), neu.toBooleanArray(), vet.toBooleanArray(), trm.toBooleanArray(),
            az.toDoubleArray(), azH.toDoubleArray(), azA.toDoubleArray(), side.toDoubleArray(), orb.toDoubleArray(),
            wid.toDoubleArray(), air.toDoubleArray(), grMax, peakMax, jumpMax, moments, sections, trans, gestures,
            held, ticks, usable, offTicks, states,
        )
    }

    /** Renders one of the repository's real legacy spatial modes (3D/4D/8D/16D/360) via EngineCore. */
    fun runOldMode(modeId: ModeId, inpL: FloatArray, inpR: FloatArray): Pair<FloatArray, FloatArray> {
        val sr = V029TestSupport.SR
        val engine = EngineCore(sr)
        engine.setParams(Modes.paramsFor(modeId, 1f))
        val blocks = min(inpL.size, inpR.size) / BLOCK
        val outL = FloatArray(blocks * BLOCK); val outR = FloatArray(blocks * BLOCK)
        val iL = FloatArray(BLOCK); val iR = FloatArray(BLOCK); val oL = FloatArray(BLOCK); val oR = FloatArray(BLOCK)
        for (b in 0 until blocks) {
            val pos = b * BLOCK
            System.arraycopy(inpL, pos, iL, 0, BLOCK); System.arraycopy(inpR, pos, iR, 0, BLOCK)
            engine.render(iL, iR, oL, oR, BLOCK)
            System.arraycopy(oL, 0, outL, pos, BLOCK); System.arraycopy(oR, 0, outR, pos, BLOCK)
        }
        return outL to outR
    }
}
