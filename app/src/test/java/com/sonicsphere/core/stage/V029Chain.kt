package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.smart.SmartEngine
import kotlin.math.max
import kotlin.math.min

/** Full v0.29 chain output (SmartEngine tick → EngineCore render with the engine look-ahead limiter). */
class ChainOut(
    val outL: FloatArray, val outR: FloatArray,
    /** Reverb level relative to the bass-free send (applied, dB; -60 = off) for BOTH versions. */
    val revDb: DoubleArray,
    /** v0.29: real wet gain incl. ReverbUnit gain (dB, -120 = silent). v0.28: same as revDb. */
    val revWetDb: DoubleArray,
    val neutral: BooleanArray, val veto: BooleanArray, val trim: BooleanArray,
    val limiterGrMax: Double, val stagePeakMax: Double,
    val moments: List<String>, val sections: List<String>, val transitions: List<String>, val gestures: List<String>,
    val az: DoubleArray, val sideDb: DoubleArray, val orbitMix: DoubleArray, val wideMix: DoubleArray,
    val revTailHeldTicks: Int,
    val ticks: Int, val usableTicks: Int,
)

class TickStats(
    val revDropouts: Int,
    val revMinDb: Double,
    val revMaxDb: Double,
    val revRecoveryMs: Int,
    val neutralPct: Double,
    val trimPct: Double,
    val vetoPct: Double,
    val usablePct: Double,
)

object V029Chain {
    const val TICK_MS = 64L
    const val WARMUP_TICKS = 40 // 2.56 s: start-up ramp excluded from the reverb metrics

    fun run(version28: Boolean, style: AtmosphereStyle, inpL: FloatArray, inpR: FloatArray, keepOut: Boolean = true): ChainOut {
        val sr = V029TestSupport.SR
        val block = 256
        val l = inpL; val r = inpR
        val smart = SmartEngine(sr, enableSpatialV028 = version28, enableSpatialV029 = !version28)
        smart.updateConfig(smart.config.copy(aiEnabled = false, atmosphereEnabled = true, atmosphereStyle = style))
        val engine = EngineCore(sr)
        engine.setParams(EngineParams(layers = emptyList(), bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        val blocks = min(l.size, r.size) / block
        val total = blocks * block
        val outL = FloatArray(total); val outR = FloatArray(total)
        val iL = FloatArray(block); val iR = FloatArray(block); val oL = FloatArray(block); val oR = FloatArray(block)
        val t0 = 1000L; var nextTick = t0
        val rev = ArrayList<Double>(); val revW = ArrayList<Double>()
        val neu = ArrayList<Boolean>(); val vet = ArrayList<Boolean>(); val trm = ArrayList<Boolean>()
        val moments = ArrayList<String>(); val sections = ArrayList<String>(); val trans = ArrayList<String>(); val gestures = ArrayList<String>()
        val az = ArrayList<Double>(); val side = ArrayList<Double>(); val orb = ArrayList<Double>(); val wid = ArrayList<Double>()
        var grMax = 0.0; var peakMax = 0.0; var ticks = 0; var usable = 0; var held = 0
        for (b in 0 until blocks) {
            val tNow = t0 + b.toLong() * block * 1000L / sr
            val pos = b * block
            if (tNow >= nextTick) {
                ticks++
                smart.tick(nextTick)
                if (version28) {
                    val d = smart.spatialDirectiveV028
                    engine.setMusicSpatialV028(d)
                    val tel = engine.musicSpatialTelemetryV028()
                    smart.spatialTelemetryV028 = tel
                    rev.add(tel.appliedReverbDb.toDouble()); revW.add(tel.appliedReverbDb.toDouble())
                    neu.add(d.neutral); vet.add(d.guardianVeto || d.guardianFlags != 0)
                    trm.add(smart.spatialSystem28.director.guardian.lastReport.let { it.evaluated && !it.ok })
                    moments.add("${d.moment}:${d.section}:${d.style}")
                    sections.add(d.section); trans.add(d.event.name); gestures.add("")
                    az.add(d.azimuth.toDouble()); side.add(d.sideBoostDb.toDouble()); orb.add(d.orbitMix.toDouble()); wid.add(d.wideMix.toDouble())
                } else {
                    val d = smart.spatialDirectiveV029
                    engine.setMusicSpatialV029(d)
                    val tel = engine.musicSpatialTelemetryV029()
                    smart.spatialTelemetryV029 = tel
                    rev.add(tel.appliedReverbDb.toDouble()); revW.add(tel.appliedRevWetDb.toDouble())
                    neu.add(d.neutral); vet.add(d.guardianVeto); trm.add(d.trimFactor < 0.99f)
                    if (tel.revTailHeld) held++
                    val ms = smart.spatialSystem29.intelligence.lastState
                    if (ms.usable) usable++
                    sections.add(ms.section.name); trans.add(ms.transition.name); gestures.add(d.gesture)
                    moments.add("${ms.section.label}~${ms.transition.label}~${d.gesture}~${d.moment}")
                    az.add(tel.appliedAzimuth.toDouble()); side.add(d.sideBoostDb.toDouble()); orb.add(tel.appliedOrbitMix.toDouble()); wid.add(tel.appliedWideMix.toDouble())
                }
                nextTick += TICK_MS
            }
            System.arraycopy(l, pos, iL, 0, block); System.arraycopy(r, pos, iR, 0, block)
            smart.analyze(iL, iR, block)
            engine.render(iL, iR, oL, oR, block)
            grMax = max(grMax, engine.telemetry.limiterGrDb.toDouble())
            if (!version28) peakMax = max(peakMax, engine.musicSpatialTelemetryV029().outPeak.toDouble())
            System.arraycopy(oL, 0, outL, pos, block); System.arraycopy(oR, 0, outR, pos, block)
        }
        smart.musicAi.close()
        return ChainOut(
            outL, outR, rev.toDoubleArray(), revW.toDoubleArray(), neu.toBooleanArray(), vet.toBooleanArray(), trm.toBooleanArray(),
            grMax, peakMax, moments, sections, trans, gestures, az.toDoubleArray(), side.toDoubleArray(), orb.toDoubleArray(), wid.toDoubleArray(),
            held, ticks, usable,
        )
    }

    /** Reverb stability metrics computed on the applied reverb request series (warm-up excluded). */
    fun tickStats(o: ChainOut, warmupTicks: Int = WARMUP_TICKS): TickStats {
        val n = o.revDb.size
        var dropouts = 0; var wasHigh = false; var inLow = false
        var lowStartMs = 0L; var recoveryMs = 0
        var revMin = 0.0; var revMax = -1e9
        for (k in warmupTicks until n) {
            val v = o.revDb[k]
            if (v < revMin) revMin = v
            if (v > revMax) revMax = v
            if (v > -30.0) {
                if (wasHigh && inLow) recoveryMs = max(recoveryMs, ((k - lowStartMs) * TICK_MS).toInt())
                wasHigh = true; inLow = false
            } else if (wasHigh && v < -45.0 && !inLow) {
                dropouts++; inLow = true; lowStartMs = k.toLong()
            }
        }
        if (inLow) recoveryMs = max(recoveryMs, ((n - lowStartMs) * TICK_MS).toInt())
        if (revMax < -1e8) revMax = 0.0
        val t = max(1, n)
        return TickStats(
            revDropouts = dropouts, revMinDb = revMin, revMaxDb = revMax, revRecoveryMs = recoveryMs,
            neutralPct = 100.0 * o.neutral.count { it } / t, trimPct = 100.0 * o.trim.count { it } / t,
            vetoPct = 100.0 * o.veto.count { it } / t, usablePct = 100.0 * o.usableTicks / t,
        )
    }

    /** Number of changes in a per-tick label series. */
    fun changes(series: List<String>): Int {
        var c = 0
        for (i in 1 until series.size) if (series[i] != series[i - 1]) c++
        return c
    }
}
