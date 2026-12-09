package com.nendo.argosy.data.sync

import com.nendo.argosy.data.sync.platform.SigilSaveHandler

/**
 * Which paths a save clear may never delete: a storage volume or its Android, Android/data,
 * package and package files folders; a Sigil save root, its anchor folder, or a card or volume
 * directly inside it; and [sigilRoot], the save root of the game being cleared, or any folder
 * above it.
 */
object SaveClearGuard {

    fun refuses(path: String, sigilRoot: String?, isDirectory: (String) -> Boolean): Boolean {
        val trimmed = path.trimEnd('/')
        return trimmed.isEmpty() ||
            STRUCTURAL.matches(trimmed) ||
            SigilSaveHandler.isProtectedSavePath(trimmed) ||
            SigilSaveHandler.holdsSaveRoot(trimmed, isDirectory) ||
            sigilRoot?.let { atOrAbove(trimmed, it.trimEnd('/')) } == true
    }

    private fun atOrAbove(path: String, root: String): Boolean = root == path || root.startsWith("$path/")

    private const val VOLUME = "(?:/storage/emulated/\\d+|/storage/self/primary|/sdcard|/storage/[^/]+)"

    private val STRUCTURAL = Regex(
        "^(?:/storage|/storage/emulated|$VOLUME(?:/Android(?:/(?:data|obb|media)(?:/[^/]+(?:/files)?)?)?)?)$"
    )
}
