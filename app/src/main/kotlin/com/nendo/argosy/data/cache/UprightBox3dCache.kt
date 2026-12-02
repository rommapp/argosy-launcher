package com.nendo.argosy.data.cache

import com.nendo.argosy.util.Logger
import java.io.File
import java.io.IOException

private const val TAG = "UprightBox3d"
private const val UPRIGHT_TAG = ".upright-"
private const val FLAT_TAG = ".flat-"
private const val UPRIGHT_EXTENSION = ".png"
private const val TEMP_EXTENSION = ".tmp"
private const val KEY_VERSION = "v1"
private const val LOCK_STRIPES = 32

private val redrawLocks = Array(LOCK_STRIPES) { Any() }

internal enum class UprightBox3dSiblingKind { UPRIGHT, FLAT, TEMP }

internal class UprightBox3dSibling(val sourceName: String, val key: String, val kind: UprightBox3dSiblingKind)

internal fun uprightBox3dKey(length: Long, lastModified: Long): String = "$KEY_VERSION-$length-$lastModified"

internal fun uprightBox3dName(sourceName: String, key: String): String =
    "$sourceName$UPRIGHT_TAG$key$UPRIGHT_EXTENSION"

internal fun flatBox3dMarkerName(sourceName: String, key: String): String = "$sourceName$FLAT_TAG$key"

internal fun parseUprightBox3dSibling(name: String): UprightBox3dSibling? {
    val temp = name.endsWith(TEMP_EXTENSION)
    val bare = name.removeSuffix(TEMP_EXTENSION)
    val uprightAt = bare.lastIndexOf(UPRIGHT_TAG)
    if (uprightAt > 0 && bare.endsWith(UPRIGHT_EXTENSION)) {
        val key = bare.substring(uprightAt + UPRIGHT_TAG.length, bare.length - UPRIGHT_EXTENSION.length)
        val kind = if (temp) UprightBox3dSiblingKind.TEMP else UprightBox3dSiblingKind.UPRIGHT
        return UprightBox3dSibling(bare.substring(0, uprightAt), key, kind)
    }
    val flatAt = bare.lastIndexOf(FLAT_TAG)
    if (flatAt > 0 && !temp) {
        return UprightBox3dSibling(
            bare.substring(0, flatAt),
            bare.substring(flatAt + FLAT_TAG.length),
            UprightBox3dSiblingKind.FLAT
        )
    }
    return null
}

internal fun isFlatBox3dMarker(name: String): Boolean =
    parseUprightBox3dSibling(name)?.kind == UprightBox3dSiblingKind.FLAT

internal fun UprightBox3dSibling.isStaleFor(source: ArtCacheFile?): Boolean =
    kind == UprightBox3dSiblingKind.TEMP || source == null ||
        key != uprightBox3dKey(source.length, source.lastModified)

fun uprightBox3dFile(source: File): File = resolveUprightBox3d(source, ::redrawUprightBox3d)

internal fun resolveUprightBox3d(
    source: File,
    redraw: (source: File, target: File) -> UprightBox3dRedraw
): File {
    val dir = source.parentFile ?: return source
    val length = source.length()
    if (length <= 0L) return source
    val key = uprightBox3dKey(length, source.lastModified())
    val upright = File(dir, uprightBox3dName(source.name, key))
    val flat = File(dir, flatBox3dMarkerName(source.name, key))
    if (upright.exists()) return upright
    if (flat.exists()) return source
    synchronized(redrawLocks[Math.floorMod(source.path.hashCode(), LOCK_STRIPES)]) {
        if (upright.exists()) return upright
        if (flat.exists()) return source
        val temp = File(dir, upright.name + TEMP_EXTENSION)
        val outcome = try {
            redraw(source, temp)
        } catch (e: IOException) {
            Logger.warn(TAG, "Could not redraw ${source.name}: ${e.message}")
            UprightBox3dRedraw.FAILED
        }
        val resolved = when (outcome) {
            UprightBox3dRedraw.UPRIGHT -> if (temp.renameTo(upright)) upright else source
            UprightBox3dRedraw.FLAT -> {
                recordFlat(flat)
                source
            }
            UprightBox3dRedraw.FAILED -> source
        }
        temp.delete()
        return resolved
    }
}

private fun recordFlat(marker: File) {
    try {
        marker.createNewFile()
    } catch (e: IOException) {
        Logger.warn(TAG, "Could not record ${marker.name}: ${e.message}")
    }
}
