package com.nendo.argosy.data.metadata

import com.nendo.argosy.data.download.ZipExtractor
import com.nendo.argosy.data.platform.PlatformDefinitions
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.File
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipFile

enum class IdentificationRoute { CARTRIDGE, ARCHIVE, DISC_OR_MODERN, NAME_ONLY }

object RomFingerprint {
    private const val BUFFER_BYTES = 1 shl 16
    private const val MAX_CARTRIDGE_BYTES = 512L * 1024 * 1024
    private val CARTRIDGE_TITLE_ID_PLATFORMS = setOf("gb", "gbc", "snes", "n64")
    private val ARCHIVE_EXTENSIONS = setOf("zip", "7z")
    private val DISC_EXTENSIONS = setOf(
        "iso", "chd", "cso", "zso", "cue", "gdi", "cdi", "pbp", "ccd", "mds", "toc", "rvz", "gcz",
        "wbfs", "wia", "ciso", "gcm", "nsp", "xci", "nsz", "xcz", "cia", "3ds", "cci", "cxi", "vpk",
        "pkg", "wud", "wux", "wua", "xiso", "ecm", "m3u"
    )

    /**
     * How a local file is identified. Disc and modern platforms (those Sigil reads a title id
     * from, cartridge platforms aside) and disc image formats skip hashing; arcade sets and
     * files over [MAX_CARTRIDGE_BYTES] go straight to a name search.
     */
    fun routeFor(platformSlug: String, file: File?): IdentificationRoute {
        val canonical = PlatformDefinitions.getCanonicalSlug(platformSlug)
        val extension = file?.extension?.lowercase().orEmpty()
        return when {
            file == null || !file.isFile -> IdentificationRoute.NAME_ONLY
            ZipExtractor.usesZipAsRomFormat(platformSlug) -> IdentificationRoute.NAME_ONLY
            PlatformDefinitions.hasTitleId(platformSlug) && canonical !in CARTRIDGE_TITLE_ID_PLATFORMS ->
                IdentificationRoute.DISC_OR_MODERN
            extension in DISC_EXTENSIONS -> IdentificationRoute.DISC_OR_MODERN
            extension in ARCHIVE_EXTENSIONS -> IdentificationRoute.ARCHIVE
            file.length() > MAX_CARTRIDGE_BYTES -> IdentificationRoute.NAME_ONLY
            else -> IdentificationRoute.CARTRIDGE
        }
    }

    fun hashFile(file: File): RomHashes {
        val crc = CRC32()
        val md5 = MessageDigest.getInstance("MD5")
        val sha1 = MessageDigest.getInstance("SHA-1")
        val buffer = ByteArray(BUFFER_BYTES)
        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                crc.update(buffer, 0, read)
                md5.update(buffer, 0, read)
                sha1.update(buffer, 0, read)
            }
        }
        return RomHashes(crc = crcHex(crc.value), md5 = md5.digest().toHex(), sha1 = sha1.digest().toHex())
    }

    /**
     * The CRC32 the archive index records for its largest file, read without decompressing it,
     * or null when the archive holds no file with a recorded CRC.
     */
    fun archiveCrc(file: File): String? = runCatching {
        when {
            ZipExtractor.isSevenZFile(file) -> SevenZFile.builder().setFile(file).get().use { sevenZ ->
                sevenZ.entries.filter { !it.isDirectory && it.hasCrc }.maxByOrNull { it.size }?.let { crcHex(it.crcValue) }
            }
            ZipExtractor.isZipFile(file) -> ZipFile(file).use { zip ->
                zip.entries().asSequence().filter { !it.isDirectory && it.crc >= 0 }.maxByOrNull { it.size }
                    ?.let { crcHex(it.crc) }
            }
            else -> null
        }
    }.getOrNull()

    /**
     * The hashes the metadata chain stores for [file] on [route]: every hash of a cartridge, the
     * recorded CRC of an archive's largest entry, nothing for any other route.
     */
    fun hashesFor(route: IdentificationRoute, file: File?): RomHashes? {
        if (file == null) return null
        return when (route) {
            IdentificationRoute.CARTRIDGE -> runCatching { hashFile(file) }.getOrNull()
            IdentificationRoute.ARCHIVE -> archiveCrc(file)?.let { RomHashes(crc = it) }
            IdentificationRoute.DISC_OR_MODERN, IdentificationRoute.NAME_ONLY -> null
        }?.takeUnless { it.isEmpty }
    }

    fun crcHex(value: Long): String = "%08x".format(value and 0xFFFFFFFFL)

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
