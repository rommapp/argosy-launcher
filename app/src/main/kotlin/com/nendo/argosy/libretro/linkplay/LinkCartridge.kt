package com.nendo.argosy.libretro.linkplay

import com.nendo.argosy.data.emulator.ArchiveRomNaming
import com.nendo.argosy.util.Logger
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile

/**
 * Which cartridges can be linked. Games on the HuC3 chip read the device's own clock, so two devices
 * can't keep them in step.
 */
object LinkCartridge {
    private const val TAG = "LinkCartridge"
    private const val TYPE_AT = 0x147
    private const val HUC3 = 0xFE

    /**
     * Whether [rom], or the game packed in it, can be linked on [core]. False when it can't be read.
     */
    fun canLink(rom: File, core: LinkCore): Boolean = try {
        rom.isFile && (core != LinkCore.GAMBATTE || typeOf(rom).let { it != null && it != HUC3 })
    } catch (e: Exception) {
        Logger.warn(TAG, "couldn't read ${rom.name}: ${e.message}")
        false
    }

    private fun typeOf(rom: File): Int? {
        if (!rom.extension.equals("zip", ignoreCase = true)) return rom.inputStream().use(::readType)
        return ZipFile(rom).use { zip -> ArchiveRomNaming.primaryZipEntry(zip)?.let { zip.getInputStream(it).use(::readType) } }
    }

    private fun readType(input: InputStream): Int? {
        val header = ByteArray(TYPE_AT + 1)
        var read = 0
        while (read < header.size) {
            val count = input.read(header, read, header.size - read)
            if (count < 0) return null
            read += count
        }
        return header[TYPE_AT].toInt() and 0xFF
    }
}
