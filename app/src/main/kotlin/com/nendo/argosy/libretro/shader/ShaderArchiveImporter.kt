package com.nendo.argosy.libretro.shader

import java.io.File
import java.util.zip.ZipInputStream

/**
 * Unpacks a zip of shader files into a folder. Entries that would land outside the folder are
 * refused, and nothing appears at the target until every entry has been written.
 */
object ShaderArchiveImporter {

    private const val MAX_ENTRIES = 20_000
    private const val MAX_TOTAL_BYTES = 512L * 1024 * 1024

    fun unpack(archive: File, target: File) {
        val staging = File(target.parentFile, ".${target.name}.unpacking")
        staging.deleteRecursively()
        staging.mkdirs()
        val stagingRoot = staging.canonicalFile
        try {
            var entries = 0
            var total = 0L
            ZipInputStream(archive.inputStream().buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entries++
                    if (entries > MAX_ENTRIES) throw IllegalStateException("Archive has more than $MAX_ENTRIES entries")
                    val destination = File(staging, entry.name.replace('\\', '/')).canonicalFile
                    if (!destination.path.startsWith(stagingRoot.path + File.separator)) {
                        throw IllegalStateException("Archive entry escapes the target folder: ${entry.name}")
                    }
                    if (entry.isDirectory) {
                        destination.mkdirs()
                        continue
                    }
                    destination.parentFile?.mkdirs()
                    destination.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = zip.read(buffer)
                            if (read < 0) break
                            total += read
                            if (total > MAX_TOTAL_BYTES) throw IllegalStateException("Archive unpacks past $MAX_TOTAL_BYTES bytes")
                            output.write(buffer, 0, read)
                        }
                    }
                }
            }
            if (!staging.renameTo(target)) throw IllegalStateException("Cannot move unpacked shaders into ${target.name}")
        } finally {
            if (staging.exists()) staging.deleteRecursively()
        }
    }
}
