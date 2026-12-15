package com.nendo.argosy.data.sync.platform

import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.zip.ZipFile
import java.io.File

/**
 * The names PokeDaisy gives a game's battery save, as its RomArchive.saveNames and
 * SavesLocation.resolve choose them (PokeDaisy 1.7.1).
 */
object PokeDaisySaveNames {

    const val EMULATOR_ID = "pokedaisy"

    private val ROM_EXTENSIONS = setOf("gba", "agb", "bin", "gb", "gbc", "nds")
    private val SAVE_EXTENSIONS = listOf("sav", "srm")
    private const val MIN_ROM_BYTES = 512L
    private const val MAX_ROM_BYTES = 512L * 1024 * 1024

    private data class Entry(val name: String, val size: Long) {
        val extension: String get() = name.substringAfterLast('.', "").lowercase()
    }

    /**
     * The save stems PokeDaisy tries for [rom], in its order. For a zip or 7z: the stem of the rom
     * it plays from inside, the archive's stem with a trailing rom extension dropped, then the
     * archive's stem.
     */
    fun candidates(rom: File): List<String> {
        val stem = rom.name.substringBeforeLast('.')
        if (archiveEntries(rom) == null) return listOf(stem)
        val inner = romEntry(rom)?.name?.substringAfterLast('/')?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
        val trimmed = stem.takeIf { it.substringAfterLast('.', "").lowercase() in ROM_EXTENSIONS }?.substringBeforeLast('.')
        return listOfNotNull(inner, trimmed, stem).distinct()
    }

    /**
     * The stem PokeDaisy saves [rom] under, given the file names [present] in its save folder: the
     * first candidate with a .sav or .srm there, else the first candidate.
     */
    fun stemFor(rom: File, present: Collection<String>): String {
        val names = present.mapTo(HashSet()) { it.lowercase() }
        val stems = candidates(rom)
        return stems.firstOrNull { stem -> SAVE_EXTENSIONS.any { "$stem.$it".lowercase() in names } } ?: stems.first()
    }

    private fun archiveEntries(rom: File): (() -> List<Entry>)? = when (rom.extension.lowercase()) {
        "zip" -> {
            {
                ZipFile.builder().setFile(rom).get().use { zip ->
                    zip.entries.toList().filter { !it.isDirectory }.map { Entry(it.name, it.size) }
                }
            }
        }
        "7z" -> {
            {
                SevenZFile.builder().setFile(rom).get().use { sevenZ ->
                    sevenZ.entries.filter { !it.isDirectory && it.hasStream() }.map { Entry(it.name, it.size) }
                }
            }
        }
        else -> null
    }

    private fun romEntry(rom: File): Entry? = runCatching {
        archiveEntries(rom)?.invoke().orEmpty()
            .filter { entry ->
                entry.extension in ROM_EXTENSIONS &&
                    !entry.name.substringAfterLast('/').startsWith(".") &&
                    !entry.name.startsWith("__MACOSX/") &&
                    entry.size in MIN_ROM_BYTES..MAX_ROM_BYTES
            }
            .maxWithOrNull(
                compareBy<Entry>({ it.extension == "gba" }, { it.extension == "gb" || it.extension == "gbc" }, { it.size })
            )
    }.getOrNull()
}
