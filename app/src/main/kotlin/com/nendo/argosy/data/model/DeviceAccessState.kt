package com.nendo.argosy.data.model

/**
 * How much of the device Argosy can reach. [APP_DATA] is other apps' Android/data folders without
 * control over the system.
 */
enum class AccessLevel {
    STANDARD,
    APP_DATA,
    ROOT
}

data class DeviceAccessState(
    val level: AccessLevel = AccessLevel.STANDARD,
    val isHomeApp: Boolean = false
) {
    val hasRoot: Boolean get() = level == AccessLevel.ROOT
}
