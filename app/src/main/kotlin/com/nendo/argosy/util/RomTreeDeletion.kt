package com.nendo.argosy.util

import com.nendo.argosy.data.emulator.NativeBuildApp
import com.nendo.argosy.data.emulator.PeanutsNative
import com.nendo.argosy.data.emulator.isNativeBuildFile
import com.nendo.argosy.data.platform.PlatformDefinitions
import java.io.File

fun isPeanutsBuildFile(file: File): Boolean = isNativeBuildFile(file)

/**
 * Whether a delete on a [platformSlug] game leaves its native builds (`.nup`) on disk by default:
 * always on Switch, where a `.nup` is only ever a Peanuts Native build. A Switch 2 game keeps them
 * only when Banana Native is its emulator, which the caller decides.
 */
fun keepsNativeBuildsByDefault(platformSlug: String): Boolean =
    PlatformDefinitions.getCanonicalSlug(platformSlug) == PeanutsNative.PLATFORM_SLUG

/**
 * Whether a delete on a game of [platformSlug] resolved to [resolvedEmulatorId] leaves its native
 * builds on disk.
 */
fun keepsNativeBuilds(platformSlug: String, resolvedEmulatorId: String?): Boolean {
    if (keepsNativeBuildsByDefault(platformSlug)) return true
    val app = NativeBuildApp.forPlatform(platformSlug) ?: return false
    return resolvedEmulatorId == app.emulatorId
}

/**
 * Deletes this rom file or folder tree of a [platformSlug] game. With [keepNativeBuilds] it leaves
 * every native build (`.nup`) and the folders that hold one. True when nothing else remains.
 */
fun File.deleteRomTree(
    platformSlug: String,
    keepNativeBuilds: Boolean = keepsNativeBuildsByDefault(platformSlug)
): Boolean {
    if (keepNativeBuilds && isNativeBuildFile(this)) return true
    if (!isDirectory) return delete() || !exists()
    var cleared = true
    listFiles()?.forEach { child -> if (!child.deleteRomTree(platformSlug, keepNativeBuilds)) cleared = false }
        ?: return false
    if (listFiles().isNullOrEmpty()) return delete() && cleared
    return cleared
}
