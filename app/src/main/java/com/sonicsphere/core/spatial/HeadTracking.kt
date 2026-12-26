package com.sonicsphere.core.spatial

import kotlin.math.abs

/**
 * How the spatial scene follows the listener.
 *
 * Honest terminology:
 *  - [SIMULATED] does not track anything: the selected mode moves the scene (4D/8D/16D).
 *  - [PHONE_SENSOR] uses the phone's rotation-vector sensors as an APPROXIMATION of
 *    the listener's orientation. Phone sensors do not measure the head: the phone
 *    must be held or worn in front of the face for the effect to be meaningful.
 *  - [CAMERA] and [NATIVE_DEVICE] are listed for transparency but are NOT available.
 */
enum class HeadTrackingMethod(val key: String, val label: String, val summary: String) {
    SIMULATED(
        "simulated", "Spatialisation simulée",
        "Aucun capteur : la scène est animée par le mode spatial (4D, 8D, 16D). Rien ne suit vos mouvements.",
    ),
    PHONE_SENSOR(
        "phone_sensor", "Capteurs du téléphone (approximation)",
        "Le vecteur de rotation Android sert d'approximation de l'orientation. Ce n'est pas un suivi de la tête : tenez le téléphone devant vous comme si votre visage était son écran.",
    ),
    CAMERA(
        "camera", "Caméra frontale (non disponible)",
        "L'estimation de pose de la tête par la caméra n'est pas implémentée dans cette version. La caméra n'est jamais activée.",
    ),
    NATIVE_DEVICE(
        "native_device", "Périphérique natif (non disponible)",
        "Aucun casque ou périphérique à suivi de tête intégré n'est pris en charge dans cette version.",
    );

    companion object {
        fun fromKey(key: String?): HeadTrackingMethod = entries.firstOrNull { it.key == key } ?: SIMULATED
    }
}

/** Availability of one method on the current device, with the reason. */
data class HeadMethodStatus(
    val method: HeadTrackingMethod,
    val available: Boolean,
    val detail: String,
)

data class HeadTrackingConfig(
    val enabled: Boolean = false,
    val method: HeadTrackingMethod = HeadTrackingMethod.SIMULATED,
    val sensitivity: Float = 1f,
)

/** Smoothed orientation offset (degrees) relative to the recentred reference. */
data class HeadPose(val yawDeg: Float = 0f, val pitchDeg: Float = 0f)

/**
 * Pure JVM conditioning of raw orientation samples: dead zone, sensitivity,
 * clamping, one-pole smoothing and recentring. Kept free of Android types so
 * it is covered by JVM unit tests.
 *
 * Sign convention: positive yaw = listener turned left (counter-clockwise seen
 * from above); positive pitch = listener looked up.
 */
class HeadTrackingProcessor {
    @Volatile var yawDeg: Float = 0f
        private set
    @Volatile var pitchDeg: Float = 0f
        private set

    private var refYawDeg: Float = 0f
    private var refPitchDeg: Float = 0f
    private var hasReference: Boolean = false
    private var targetYaw: Float = 0f
    private var targetPitch: Float = 0f

    /** Feeds one raw orientation sample (absolute degrees) taken [dtSec] after the previous one. */
    fun process(rawYawDeg: Float, rawPitchDeg: Float, dtSec: Float) {
        if (!rawYawDeg.isFinite() || !rawPitchDeg.isFinite()) return
        if (!hasReference) {
            refYawDeg = wrapDeg(rawYawDeg)
            refPitchDeg = rawPitchDeg
            hasReference = true
        }
        val dYaw = wrapDeg(rawYawDeg - refYawDeg)
        val dPitch = rawPitchDeg - refPitchDeg
        val dt = dtSec.coerceIn(0.001f, 0.25f)
        // One-pole smoothing: alpha rises with dt so the time constant stays ~90 ms.
        val alpha = (dt / (SMOOTHING_TAU_SEC + dt)).coerceIn(0.01f, 1f)
        val kYaw = applyDeadZone(dYaw, DEAD_ZONE_DEG)
        // Recentre: positive raw yaw means the device turned left; the scene must turn right.
        val kPitch = applyDeadZone(dPitch, DEAD_ZONE_DEG)
        targetYaw = clamp(kYaw * sensitivity, -MAX_YAW_DEG, MAX_YAW_DEG)
        targetPitch = clamp(kPitch * sensitivity, -MAX_PITCH_DEG, MAX_PITCH_DEG)
        yawDeg += (targetYaw - yawDeg) * alpha
        pitchDeg += (targetPitch - pitchDeg) * alpha
    }

    var sensitivity: Float = 1f
        set(value) {
            field = value.coerceIn(MIN_SENSITIVITY, MAX_SENSITIVITY)
        }

    /** Re-anchors the reference on the next sample and softens the pose to centre. */
    fun recenter() {
        hasReference = false
        refYawDeg = 0f
        refPitchDeg = 0f
        targetYaw = 0f
        targetPitch = 0f
        yawDeg = 0f
        pitchDeg = 0f
    }

    /** Drops the reference and the pose (tracking stopped or method changed). */
    fun reset() {
        recenter()
    }

    companion object {
        const val MIN_SENSITIVITY = 0.3f
        const val MAX_SENSITIVITY = 2.5f
        const val DEAD_ZONE_DEG = 0.6f
        const val MAX_YAW_DEG = 75f
        const val MAX_PITCH_DEG = 35f
        const val SMOOTHING_TAU_SEC = 0.09f

        private fun clamp(v: Float, lo: Float, hi: Float): Float = if (v < lo) lo else if (v > hi) hi else v

        private fun applyDeadZone(value: Float, zone: Float): Float =
            if (abs(value) <= zone) 0f else value - if (value > 0f) zone else -zone

        /** Wraps an angle difference to (-180, 180]. */
        fun wrapDeg(deg: Float): Float {
            var d = deg % 360f
            if (d > 180f) d -= 360f
            if (d <= -180f) d += 360f
            return d
        }
    }
}

/** Method availability and selection, independent of Android. */
object HeadTracking {
    /**
     * Builds the method list for a device. [rotationSensorDetail] is null when
     * no rotation-vector sensor exists.
     */
    fun methods(rotationSensorDetail: String?): List<HeadMethodStatus> = listOf(
        HeadMethodStatus(HeadTrackingMethod.SIMULATED, true, "Toujours disponible : aucun capteur requis."),
        HeadMethodStatus(
            HeadTrackingMethod.PHONE_SENSOR,
            rotationSensorDetail != null,
            rotationSensorDetail ?: "Aucun capteur d'orientation (vecteur de rotation) sur cet appareil.",
        ),
        HeadMethodStatus(
            HeadTrackingMethod.CAMERA, false,
            "Non implémenté dans cette version : la caméra n'est jamais ouverte.",
        ),
        HeadMethodStatus(
            HeadTrackingMethod.NATIVE_DEVICE, false,
            "Non pris en charge : aucun protocole de périphérique à suivi de tête n'est intégré.",
        ),
    )

    fun isAvailable(method: HeadTrackingMethod, rotationSensorDetail: String?): Boolean =
        method == HeadTrackingMethod.SIMULATED ||
            (method == HeadTrackingMethod.PHONE_SENSOR && rotationSensorDetail != null)

    /** What really drives the scene for [config] on a device with [rotationSensorDetail]. */
    fun effectiveMethod(config: HeadTrackingConfig, rotationSensorDetail: String?): HeadTrackingMethod {
        if (!config.enabled) return HeadTrackingMethod.SIMULATED
        return if (isAvailable(config.method, rotationSensorDetail)) config.method else HeadTrackingMethod.SIMULATED
    }
}
