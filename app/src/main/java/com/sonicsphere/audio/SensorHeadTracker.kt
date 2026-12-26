package com.sonicsphere.audio

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Orientation approximation based on Android's rotation vector sensors.
 *
 * IMPORTANT: this does not measure the user's head. It measures the device
 * orientation and derives a world-frame rotation (yaw around the vertical axis,
 * pitch around the horizontal axis perpendicular to the reference gaze), so the
 * spatial scene can follow the phone when it is held like a "window" in front
 * of the listener. All processing is local; no camera or network is used.
 */
class SensorHeadTracker(
    context: Context,
    private val onSample: (yawDeg: Float, pitchDeg: Float, dtSec: Float) -> Unit,
) {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val sensor: Sensor? = pickSensor(sensorManager)
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var listening = false

    /** Latest filtered device orientation (world frame), used for recentring. */
    private var qRef: FloatArray? = null
    private var lastEventNanos = 0L
    private val qNow = FloatArray(4)
    private val qRel = FloatArray(4)
    private val forward = FloatArray(3)
    private val rightAxis = FloatArray(3)
    private val upAxis = floatArrayOf(0f, 0f, 1f)
    @Volatile private var recenterRequested = false

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR && event.sensor.type != Sensor.TYPE_GAME_ROTATION_VECTOR) return
            val v = event.values
            // Rotation vector: x, y, z, (w), (accuracy). Rebuild the quaternion.
            val qx = v[0]; val qy = v[1]; val qz = v[2]
            val qw = if (v.size >= 4) v[3] else sqrt((1f - qx * qx - qy * qy - qz * qz).coerceAtLeast(0f))
            qNow[0] = qx; qNow[1] = qy; qNow[2] = qz; qNow[3] = qw
            val ref = qRef
            if (ref == null) {
                qRef = qNow.copyOf()
                lastEventNanos = event.timestamp
                onSample(0f, 0f, 0f)
                return
            }
            val dt = if (lastEventNanos == 0L) 0.02f else ((event.timestamp - lastEventNanos) / 1_000_000_000.0).toFloat()
            lastEventNanos = event.timestamp
            if (recenterRequested) {
                recenterRequested = false
                qRef = qNow.copyOf()
                onSample(0f, 0f, dt)
                return
            }
            // World-frame relative rotation: qRel = qNow * conjugate(qRef).
            val ax = -ref[0]; val ay = -ref[1]; val az = -ref[2]; val aw = ref[3]
            val x1 = qNow[0]; val y1 = qNow[1]; val z1 = qNow[2]; val w1 = qNow[3]
            qRel[0] = w1 * ax + x1 * aw + y1 * az - z1 * ay
            qRel[1] = w1 * ay - x1 * az + y1 * aw + z1 * ax
            qRel[2] = w1 * az + x1 * ay - y1 * ax + z1 * aw
            qRel[3] = w1 * aw - x1 * ax - y1 * ay - z1 * az
            val rel = qRel
            val sinHalf = sqrt(rel[0] * rel[0] + rel[1] * rel[1] + rel[2] * rel[2]).coerceAtMost(1f)
            if (sinHalf < 1e-4f) {
                onSample(0f, 0f, dt)
                return
            }
            val angle = 2f * atan2(sinHalf, rel[3])
            val inv = 1f / sinHalf
            val ux = rel[0] * inv; val uy = rel[1] * inv; val uz = rel[2] * inv

            // Reference gaze = device -Z axis (out of the screen, away from the user) in world coordinates.
            rotateVector(ref, 0f, 0f, -1f, forward)
            // Horizontal right axis = cross(forward, up); if the device is flat, use reference +X.
            rightAxis[0] = forward[1] * upAxis[2] - forward[2] * upAxis[1]
            rightAxis[1] = forward[2] * upAxis[0] - forward[0] * upAxis[2]
            rightAxis[2] = forward[0] * upAxis[1] - forward[1] * upAxis[0]
            val rLen = sqrt(rightAxis[0] * rightAxis[0] + rightAxis[1] * rightAxis[1] + rightAxis[2] * rightAxis[2])
            if (rLen < 0.2f) {
                rotateVector(ref, 1f, 0f, 0f, rightAxis)
                val l2 = sqrt(rightAxis[0] * rightAxis[0] + rightAxis[1] * rightAxis[1] + rightAxis[2] * rightAxis[2]).coerceAtLeast(1e-4f)
                rightAxis[0] /= l2; rightAxis[1] /= l2; rightAxis[2] /= l2
            } else {
                rightAxis[0] /= rLen; rightAxis[1] /= rLen; rightAxis[2] /= rLen
            }

            val yawRad = angle * (ux * upAxis[0] + uy * upAxis[1] + uz * upAxis[2])
            val pitchRad = angle * (ux * rightAxis[0] + uy * rightAxis[1] + uz * rightAxis[2])
            val toDeg = 180f / Math.PI.toFloat()
            onSample(yawRad * toDeg, pitchRad * toDeg, dt)
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    /** Rotates vector (x, y, z) by quaternion q = (x, y, z, w). */
    private fun rotateVector(q: FloatArray, x: Float, y: Float, z: Float, out: FloatArray) {
        val qx = q[0]; val qy = q[1]; val qz = q[2]; val qw = q[3]
        // t = 2 * cross(q.xyz, v)
        val tx = 2f * (qy * z - qz * y)
        val ty = 2f * (qz * x - qx * z)
        val tz = 2f * (qx * y - qy * x)
        out[0] = x + qw * tx + (qy * tz - qz * ty)
        out[1] = y + qw * ty + (qz * tx - qx * tz)
        out[2] = z + qw * tz + (qx * ty - qy * tx)
    }

    val isAvailable: Boolean get() = sensor != null

    fun start() {
        val sm = sensorManager ?: return
        val s = sensor ?: return
        if (listening) return
        val ht = HandlerThread("sonic-head-sensor").also { it.start() }
        thread = ht
        val h = Handler(ht.looper)
        handler = h
        qRef = null
        lastEventNanos = 0L
        recenterRequested = false
        try {
            listening = sm.registerListener(listener, s, SensorManager.SENSOR_DELAY_GAME, h)
        } catch (_: Throwable) {
            listening = false
        }
    }

    fun stop() {
        try { if (listening) sensorManager?.unregisterListener(listener) } catch (_: Throwable) {}
        listening = false
        qRef = null
        lastEventNanos = 0L
        try { thread?.quitSafely() } catch (_: Throwable) {}
        thread = null
        handler = null
    }

    /** Re-anchors the reference orientation on the next sensor sample. */
    fun recenter() {
        recenterRequested = true
    }

    companion object {
        private fun pickSensor(sm: SensorManager?): Sensor? {
            if (sm == null) return null
            return try {
                sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
                    ?: sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            } catch (_: Throwable) {
                null
            }
        }

        /** Human-readable sensor status, or null when no rotation sensor exists. */
        fun describe(context: Context): String? {
            val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return null
            val s = pickSensor(sm) ?: return null
            val kind = if (s.type == Sensor.TYPE_ROTATION_VECTOR) "vecteur de rotation (accéléromètre + gyroscope + magnétomètre)"
            else "rotation sans magnétomètre (accéléromètre + gyroscope)"
            return "Capteur disponible : $kind, matériel."
        }
    }
}
