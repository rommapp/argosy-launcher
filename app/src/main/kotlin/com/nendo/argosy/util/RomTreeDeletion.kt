package com.nendo.argosy.util

import java.io.File

/**
 * A file Argosy never deletes while removing a game's rom: a Peanuts Native build (`.nup`), which
 * plays the game after its dump is gone.
 */
fun isKeptBesideRom(file: File): Boolean = file.extension.equals(PEANUTS_BUILD_EXTENSION, ignoreCase = true)

/**
 * Deletes this rom file or folder tree, leaving every file [isKeptBesideRom] accepts and the
 * folders that hold one. True when nothing else remains.
 */
fun File.deleteRomTree(): Boolean {
    if (isKeptBesideRom(this)) return true
    if (!isDirectory) return delete() || !exists()
    var cleared = true
    listFiles()?.forEach { child -> if (!child.deleteRomTree()) cleared = false } ?: return false
    if (listFiles().isNullOrEmpty()) return delete() && cleared
    return cleared
}

private const val PEANUTS_BUILD_EXTENSION = "nup"
