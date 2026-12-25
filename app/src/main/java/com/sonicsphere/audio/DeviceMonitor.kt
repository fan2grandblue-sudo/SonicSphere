package com.sonicsphere.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import com.sonicsphere.core.engine.OutputRoute

/**
 * Watches the audio outputs exposed by Android and maps them to a coarse
 * [OutputRoute]. Android never reveals a reliable "headphone model": the
 * monitor only reports the device type and, when the platform provides it, the
 * product name.
 *
 * Priority when several outputs exist: wired > USB > Bluetooth > built-in.
 */
class DeviceMonitor(
    context: Context,
    private val onRouteChanged: (OutputRoute, String) -> Unit,
) {
    private val audioManager: AudioManager =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var started: Boolean = false

    @Volatile
    private var lastRoute: OutputRoute = OutputRoute.UNKNOWN

    @Volatile
    private var lastLabel: String = "Sortie inconnue"

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<AudioDeviceInfo>?) {
            refresh()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<AudioDeviceInfo>?) {
            refresh()
        }
    }

    /** Registers the device callback and emits the initial route asynchronously on the main thread. */
    fun start() {
        if (started) return
        started = true
        try {
            audioManager.registerAudioDeviceCallback(callback, mainHandler)
        } catch (_: Throwable) {
            // Device callbacks are best effort; currentRoute() still works on demand.
        }
        val (route, label) = compute()
        lastRoute = route
        lastLabel = label
        // Posted (not called inline) so callers can finish their own initialisation first.
        mainHandler.post {
            if (started) onRouteChanged(route, label)
        }
    }

    fun stop() {
        if (!started) return
        started = false
        try {
            audioManager.unregisterAudioDeviceCallback(callback)
        } catch (_: Throwable) {
        }
    }

    /** Last known route and label (never null; UNKNOWN / "Sortie inconnue" when nothing is reported). */
    fun currentRoute(): Pair<OutputRoute, String> = Pair(lastRoute, lastLabel)

    private fun refresh() {
        val (route, label) = compute()
        if (route != lastRoute || label != lastLabel) {
            lastRoute = route
            lastLabel = label
            if (started) {
                mainHandler.post { onRouteChanged(route, label) }
            }
        }
    }

    private fun compute(): Pair<OutputRoute, String> {
        val devices: Array<AudioDeviceInfo> = try {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) ?: emptyArray()
        } catch (_: Throwable) {
            emptyArray()
        }
        var wired: AudioDeviceInfo? = null
        var usb: AudioDeviceInfo? = null
        var bluetooth: AudioDeviceInfo? = null
        var builtIn: AudioDeviceInfo? = null
        for (d in devices) {
            when (routeOf(d)) {
                OutputRoute.WIRED -> if (wired == null) wired = d
                OutputRoute.USB -> if (usb == null) usb = d
                OutputRoute.BLUETOOTH -> if (bluetooth == null) bluetooth = d
                OutputRoute.SPEAKER -> if (builtIn == null) builtIn = d
                else -> {}
            }
        }
        val chosen = wired ?: usb ?: bluetooth ?: builtIn
            ?: return Pair(OutputRoute.UNKNOWN, "Sortie inconnue")
        return Pair(routeOf(chosen), labelOf(chosen))
    }

    companion object {
        /** Maps an Android output device type to a coarse route; unknown types return UNKNOWN. */
        fun routeOf(device: AudioDeviceInfo): OutputRoute {
            return when (device.type) {
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_BLE_HEADSET,
                AudioDeviceInfo.TYPE_BLE_SPEAKER,
                AudioDeviceInfo.TYPE_BLE_BROADCAST,
                -> OutputRoute.BLUETOOTH

                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                -> OutputRoute.WIRED

                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_USB_ACCESSORY,
                -> OutputRoute.USB

                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
                AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
                -> OutputRoute.SPEAKER

                else -> OutputRoute.UNKNOWN
            }
        }

        /** French label for an output device; appends the reported product name only when non-blank. */
        fun labelOf(device: AudioDeviceInfo): String {
            val base = when (device.type) {
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Écouteurs Bluetooth (A2DP)"
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Casque Bluetooth (SCO)"
                AudioDeviceInfo.TYPE_BLE_HEADSET -> "Écouteurs Bluetooth LE"
                AudioDeviceInfo.TYPE_BLE_SPEAKER -> "Enceinte Bluetooth LE"
                AudioDeviceInfo.TYPE_BLE_BROADCAST -> "Diffusion Bluetooth LE"
                AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Casque filaire avec micro"
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Casque filaire"
                AudioDeviceInfo.TYPE_USB_DEVICE -> "Sortie USB"
                AudioDeviceInfo.TYPE_USB_HEADSET -> "Casque USB"
                AudioDeviceInfo.TYPE_USB_ACCESSORY -> "Accessoire USB"
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Haut-parleur intégré"
                AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Écouteur interne"
                else -> "Sortie audio"
            }
            val product: String = try {
                device.productName?.toString()?.trim().orEmpty()
            } catch (_: Throwable) {
                ""
            }
            return if (product.isNotEmpty()) "$base — $product" else base
        }
    }
}
