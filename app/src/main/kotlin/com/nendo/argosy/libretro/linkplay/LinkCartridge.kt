package com.nendo.argosy.libretro.linkplay

import com.nendo.argosy.data.download.ZipExtractor
import com.nendo.argosy.data.emulator.ArchiveRomNaming
import com.nendo.argosy.util.Logger
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile

/**
 * Which cartridges can be linked. Games on the HuC3 chip read the device's own clock, so two devices
 * can't keep them in step.
 */
object LinkCartridge {
    private const val TAG = "LinkCartridge"
    private const val LOGO_AT = 0x104
    private val LOGO = byteArrayOf(0xCE.toByte(), 0xED.toByte(), 0x66, 0x66)
    private const val TYPE_AT = 0x147
    private const val HUC3 = 0xFE

    /**
     * Whether [rom], or the game a launch would unpack from it, can be linked on [core]. False for
     * anything that can't be read as a game.
     */
    fun canLink(rom: File, core: LinkCore): Boolean = try {
        rom.isFile && (core != LinkCore.GAMBATTE || headerOf(rom)?.let(::isLinkable) == true)
    } catch (e: Exception) {
        Logger.warn(TAG, "couldn't read ${rom.name}: ${e.message}")
        false
    }

    private fun isLinkable(header: ByteArray): Boolean =
        header.copyOfRange(LOGO_AT, LOGO_AT + LOGO.size).contentEquals(LOGO) && header[TYPE_AT].toInt() and 0xFF != HUC3

    private fun headerOf(rom: File): ByteArray? = when {
        ZipExtractor.isZipFile(rom) -> ZipFile(rom).use { zip ->
            ArchiveRomNaming.primaryZipEntry(zip)?.let { zip.getInputStream(it).use(::readHeader) }
        }
        ZipExtractor.isSevenZFile(rom) -> SevenZFile.builder().setFile(rom).get().use { archive ->
            generateSequence { archive.nextEntry }.firstOrNull { ArchiveRomNaming.isUsableEntry(it.name, it.isDirectory) }
                ?.let { archive.getInputStream(it).use(::readHeader) }
        }
        else -> rom.inputStream().use(::readHeader)
    }

    private fun readHeader(input: InputStream): ByteArray? {
        val header = ByteArray(TYPE_AT + 1)
        var read = 0
        while (read < header.size) {
            val count = input.read(header, read, header.size - read)
            if (count < 0) return null
            read += count
        }
        return header
    }
}
