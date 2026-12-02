package com.nendo.argosy.util

import com.nendo.argosy.data.emulator.PeanutsNative
import com.nendo.argosy.data.platform.PlatformDefinitions
import java.io.File

fun isPeanutsBuildFile(file: File): Boolean = file.extension.equals(PEANUTS_BUILD_EXTENSION, ignoreCase = true)

private fun isKeptBesideRom(file: File, platformSlug: String): Boolean =
    PlatformDefinitions.getCanonicalSlug(platformSlug) == PeanutsNative.PLATFORM_SLUG && isPeanutsBuildFile(file)

/**
 * Deletes this rom file or folder tree of a [platformSlug] game. On Switch it leaves every Peanuts
 * Native build (`.nup`) and the folders that hold one. True when nothing else remains.
 */
fun File.deleteRomTree(platformSlug: String): Boolean {
    if (isKeptBesideRom(this, platformSlug)) return true
    if (!isDirectory) return delete() || !exists()
    var cleared = true
    listFiles()?.forEach { child -> if (!child.deleteRomTree(platformSlug)) cleared = false } ?: return false
    if (listFiles().isNullOrEmpty()) return delete() && cleared
    return cleared
}

private const val PEANUTS_BUILD_EXTENSION = "nup"
