package com.nendo.argosy.libretro

import java.io.File
import java.util.zip.ZipInputStream

private const val LIBRARY_EXTENSION = ".so"

internal object CoreArchive {

    /**
     * Writes the core in [zip] to [target], from any place in it. A library called [libraryName] wins
     * over one that goes by another name.
     */
    fun extract(zip: ZipInputStream, libraryName: String, target: File) {
        val seen = mutableListOf<String>()
        var isWritten = false
        while (true) {
            val entry = zip.nextEntry ?: break
            val name = entry.name.substringAfterLast('/')
            seen += name
            val isNamed = name == libraryName
            if (!isNamed && (isWritten || !name.endsWith(LIBRARY_EXTENSION))) continue
            target.outputStream().use { output -> zip.copyTo(output) }
            isWritten = true
            if (entry.size > 0 && target.length() != entry.size) {
                throw CoreDownloadException(
                    CoreDownloadFailure.Corrupted,
                    "Downloaded core is truncated: ${target.length()} of ${entry.size} bytes"
                )
            }
            if (isNamed) return
        }
        if (!isWritten) {
            throw CoreDownloadException(CoreDownloadFailure.Corrupted, "No $libraryName in the zip, only $seen")
        }
    }
}
