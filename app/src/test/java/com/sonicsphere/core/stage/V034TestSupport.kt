package com.sonicsphere.core.stage

/**
 * v0.34 — shared helpers: the signal-level measures and balance/spatial signals of
 * [V033TestSupport] are reused unchanged so that v0.33 and v0.34 are compared with the exact
 * same estimators. No listening claim.
 */
object V034TestSupport {
    const val SR = V033TestSupport.SR
    val materials = V033TestSupport.materials
    fun material(name: String): Pair<FloatArray, FloatArray> = V033TestSupport.material(name)
    fun bandStats(l: FloatArray, r: FloatArray, lo: Double, hi: Double) = V033TestSupport.bandStats(l, r, lo, hi)
    fun crestDb(l: FloatArray, r: FloatArray) = V033TestSupport.crestDb(l, r)
    fun truePeak(l: FloatArray, r: FloatArray) = V033TestSupport.truePeak(l, r)
    fun panSignal(l: FloatArray, r: FloatArray, skipS: Double = 0.75, winS: Double = 0.05, hopS: Double = 0.025) =
        V033TestSupport.panSignal(l, r, skipS, winS, hopS)
    fun widthSignal(l: FloatArray, r: FloatArray, skipS: Double = 0.75, winS: Double = 0.05, hopS: Double = 0.025) =
        V033TestSupport.widthSignal(l, r, skipS, winS, hopS)
    fun balanceError(inL: FloatArray, inR: FloatArray, outL: FloatArray, outR: FloatArray, skipS: Double = 1.0, windowS: Double = 1.0) =
        V033TestSupport.balanceError(inL, inR, outL, outR, skipS, windowS)
    fun balanceSeconds(l: FloatArray, r: FloatArray, skipS: Double = 1.0, windowS: Double = 1.0) =
        V033TestSupport.balanceSeconds(l, r, skipS, windowS)
    fun balanceSignals() = V033TestSupport.balanceSignals()
}
