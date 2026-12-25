package com.nendo.argosy.data.sync.platform

import com.nendo.argosy.util.Logger
import com.nendo.sigil.Sigil
import com.nendo.sigil.SigilException
import com.nendo.sigil.SigilResult
import java.io.File
import java.util.concurrent.ConcurrentHashMap

internal class GenesisSaveMemory(
    private val read: (File) -> SigilResult = { Sigil.extractOrThrow(it.absolutePath, GENESIS_SLUG) }
) {
    private data class Rom(val path: String, val size: Long, val modified: Long)

    private val known = ConcurrentHashMap<Rom, SigilResult>()

    fun addTo(identity: SigilResult, rom: File?): SigilResult {
        val header = rom?.let(::headerOf) ?: return identity
        return identity.copy(
            platformSlug = GENESIS_SLUG,
            genesisRamType = header.genesisRamType,
            genesisRamStart = header.genesisRamStart,
            genesisRamEnd = header.genesisRamEnd
        )
    }

    private fun headerOf(file: File): SigilResult? {
        if (!file.isFile) return null
        val rom = Rom(file.path, file.length(), file.lastModified())
        known[rom]?.let { return it }
        return try {
            read(file).also { known[rom] = it }
        } catch (e: SigilException) {
            Logger.info(TAG, "[SaveSync] SIGIL | no save memory read from ${file.name}: ${e.message}")
            null
        }
    }

    private companion object {
        const val TAG = "GenesisSaveMemory"
        const val GENESIS_SLUG = "genesis"
    }
}
