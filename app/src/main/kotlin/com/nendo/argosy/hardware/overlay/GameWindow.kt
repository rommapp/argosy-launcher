package com.nendo.argosy.hardware.overlay

import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.launcher.GameNativeLauncher

private const val BUILTIN_GAME_WINDOW = "libretro.slot.LibretroSlot"
private const val GAMENATIVE_SCANOUT_LAYER = "gndrm-scanout"

/**
 * Matches the SurfaceFlinger window or layer name of a game run by [emulatorPackage]. GameNative
 * also presents through its own `gndrm-scanout` layer.
 */
fun gameWindowMatcher(emulatorPackage: String): (String) -> Boolean = when (emulatorPackage) {
    EmulatorRegistry.BUILTIN_PACKAGE -> { window -> BUILTIN_GAME_WINDOW in window }
    GameNativeLauncher.packageName -> { window ->
        window.startsWith("$emulatorPackage/") || window == GAMENATIVE_SCANOUT_LAYER
    }
    else -> { window -> window.startsWith("$emulatorPackage/") }
}
