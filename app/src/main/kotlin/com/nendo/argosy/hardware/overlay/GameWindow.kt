package com.nendo.argosy.hardware.overlay

import com.nendo.argosy.data.emulator.EmulatorRegistry

private const val BUILTIN_GAME_WINDOW = "libretro.slot.LibretroSlot"

/**
 * Matches the SurfaceFlinger window name of a game run by [emulatorPackage].
 */
fun gameWindowMatcher(emulatorPackage: String): (String) -> Boolean =
    if (emulatorPackage == EmulatorRegistry.BUILTIN_PACKAGE) {
        { window -> BUILTIN_GAME_WINDOW in window }
    } else {
        { window -> window.startsWith("$emulatorPackage/") }
    }
