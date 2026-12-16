package com.nendo.argosy.data.emulator

import com.nendo.argosy.util.Logger
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.File
import java.util.zip.ZipFile

/**
 * The ScummVM target a ROM launches as, with the engine when its `.scummvm` file names one
 * (`scumm:tentacle`). ScummVM names the game's saves after [target].
 */
data class ScummvmGame(val engine: String?, val target: String) {

    companion object {
        private const val TAG = "ScummvmGame"
        private const val EXTENSION = "scummvm"

        /**
         * The target in the `.scummvm` file that is [romFile], sits in it or sits beside it, or
         * the lowercased ROM name when there is no such file.
         */
        fun of(romFile: File): ScummvmGame? {
            if (isStub(romFile)) return read(romFile)
            val archived = when (romFile.extension.lowercase()) {
                "zip" -> readZip(romFile)
                "7z" -> read7z(romFile)
                else -> null
            }
            val found = archived
                ?: stubIn(romFile.takeIf { it.isDirectory }, romFile)?.let { return read(it) }
                ?: stubIn(romFile.parentFile, romFile)?.let { return read(it) }
            return found ?: (if (romFile.isDirectory) romFile.name else romFile.nameWithoutExtension)
                .lowercase()
                .takeIf { it.isNotBlank() }
                ?.let { ScummvmGame(null, it) }
        }

        internal fun parse(content: String): ScummvmGame? {
            val line = content.trim().lineSequence().first().trim()
            val target = line.substringAfter(':').trim().takeIf { it.isNotEmpty() } ?: return null
            return ScummvmGame(line.substringBefore(':', "").trim().lowercase().ifEmpty { null }, target)
        }

        private fun isStub(file: File): Boolean = file.extension.equals(EXTENSION, ignoreCase = true)

        private fun stubIn(dir: File?, romFile: File): File? {
            val stubs = dir?.listFiles()?.filter { isStub(it) && it.isFile }?.sortedBy { it.name }.orEmpty()
            val romName = if (romFile.isDirectory) romFile.name else romFile.nameWithoutExtension
            return stubs.firstOrNull { it.nameWithoutExtension.equals(romName, ignoreCase = true) }
                ?: stubs.firstOrNull()?.takeUnless { romFile.extension.lowercase() in setOf("zip", "7z") }
        }

        private fun read(file: File): ScummvmGame? = attempt(file) { parse(file.readText()) }

        private fun readZip(file: File): ScummvmGame? = attempt(file) {
            ZipFile(file).use { zip ->
                zip.entries().asSequence()
                    .firstOrNull { !it.isDirectory && it.name.endsWith(".$EXTENSION", ignoreCase = true) }
                    ?.let { entry -> parse(zip.getInputStream(entry).bufferedReader().readText()) }
            }
        }

        private fun read7z(file: File): ScummvmGame? = attempt(file) {
            SevenZFile.builder().setFile(file).get().use { archive ->
                generateSequence { archive.nextEntry }
                    .firstOrNull { !it.isDirectory && it.name.endsWith(".$EXTENSION", ignoreCase = true) }
                    ?.let { entry -> parse(archive.getInputStream(entry).bufferedReader().readText()) }
            }
        }

        private fun attempt(file: File, read: () -> ScummvmGame?): ScummvmGame? = try {
            read()
        } catch (e: Exception) {
            Logger.warn(TAG, "[ScummVM] Failed to read the game ID from ${file.name}", e)
            null
        }
    }
}
