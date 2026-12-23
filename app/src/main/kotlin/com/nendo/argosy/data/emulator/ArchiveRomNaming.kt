package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.download.ZipExtractor
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import org.apache.commons.compress.archivers.sevenz.SevenZFile

/**
 * Names the built-in emulator ends up launching when a single-file archive is extracted.
 *
 * Extraction launches the archive's first usable entry, so saves are named after that entry
 * rather than the archive. Save detection has to agree with extraction on which entry wins,
 * so both sides resolve it here. Covers zip and 7z, the two formats extractSingleFileArchive
 * handles, and sniffs magic bytes rather than trusting the extension.
 */
object ArchiveRomNaming {
    fun isUsableEntry(name: String, isDirectory: Boolean): Boolean =
        !isDirectory && !name.startsWith("._")

    fun isUsableEntry(entry: ZipEntry): Boolean = isUsableEntry(entry.name, entry.isDirectory)

    fun primaryZipEntry(zip: ZipFile): ZipEntry? =
        zip.entries().toList().firstOrNull { isUsableEntry(it) }

    fun launchFileName(entryName: String): String = File(entryName).name

    fun launchBaseName(archive: File): String? = launchedEntry(archive)?.let { File(it).nameWithoutExtension }

    private fun launchedEntry(archive: File): String? {
        if (!archive.isFile) return null
        return when {
            ZipExtractor.isZipFile(archive) -> firstZipEntryName(archive)
            ZipExtractor.isSevenZFile(archive) -> firstSevenZEntryName(archive)
            else -> null
        }?.let(::launchFileName)
    }

    /**
     * The file name [emulatorId] names its saves for [rom] after. For the built-in player that is
     * the entry of an archive it extracts, or the first disc of a playlist it opens by disc, which
     * is every playlist but those of a game registered as [isMultiDisc]. Else the file itself.
     */
    fun contentName(rom: File, platformSlug: String, emulatorId: String?, isMultiDisc: Boolean): String {
        if (emulatorId != EmulatorRegistry.BUILTIN_ID) return rom.name
        if (!isMultiDisc) M3uManager.discOpenedAlone(rom)?.let { return it.name }
        val isExtracted = ZipExtractor.isArchiveFile(rom) && !ZipExtractor.usesZipAsRomFormat(platformSlug)
        return (if (isExtracted) launchedEntry(rom) else null) ?: rom.name
    }

    /**
     * The base name the built-in core writes saves and states under, from [contentName].
     */
    fun liveBaseName(rom: File, platformSlug: String, isMultiDisc: Boolean): String =
        File(contentName(rom, platformSlug, EmulatorRegistry.BUILTIN_ID, isMultiDisc)).nameWithoutExtension

    /**
     * Every base name a state for [rom] may already sit under: the live name first, then the
     * file's own name for states written before the two were told apart.
     */
    fun candidateBaseNames(rom: File, platformSlug: String, isMultiDisc: Boolean): List<String> =
        listOf(liveBaseName(rom, platformSlug, isMultiDisc), rom.nameWithoutExtension).distinct()

    private fun firstZipEntryName(archive: File): String? =
        try {
            ZipFile(archive).use { primaryZipEntry(it)?.name }
        } catch (_: Exception) {
            null
        }

    private fun firstSevenZEntryName(archive: File): String? =
        try {
            SevenZFile.builder().setFile(archive).get().use { sevenZ ->
                var entry = sevenZ.nextEntry
                var found: String? = null
                while (entry != null && found == null) {
                    if (isUsableEntry(entry.name, entry.isDirectory)) found = entry.name
                    entry = sevenZ.nextEntry
                }
                found
            }
        } catch (_: Exception) {
            null
        }
}
