package com.sonicsphere.core.engine

/** Output route types exposed by Android (no device model is ever guessed). */
enum class OutputRoute(val label: String) {
    SPEAKER("Haut-parleur intégré"),
    WIRED("Casque / filaire"),
    BLUETOOTH("Bluetooth"),
    USB("USB"),
    UNKNOWN("Inconnue"),
}
