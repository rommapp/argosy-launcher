package com.nendo.argosy.data.steam.cloud

import `in`.dragonbra.javasteam.protobufs.steamclient.Enums.ECloudStoragePersistState
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipInputStream

internal sealed interface PayloadCopy {
    data class Copied(val bytes: Long) : PayloadCopy
    data object EmptyArchive : PayloadCopy
    data object ExtraEntries : PayloadCopy
}

internal object SteamCloudEntries {
    private val ROOT_TOKEN = Regex("^%[^%]+%")

    fun isLive(state: ECloudStoragePersistState?): Boolean =
        state == ECloudStoragePersistState.k_ECloudStoragePersistStatePersisted

    fun prefixAt(prefixes: List<String>, index: Int): String = prefixes.getOrNull(index).orEmpty()

    fun rpcFilename(prefix: String, filename: String): String {
        val trimmedPrefix = prefix.trimEnd('/')
        return if (trimmedPrefix.isEmpty()) filename else "$trimmedPrefix/${filename.trimStart('/')}"
    }

    fun entryName(prefix: String, filename: String): String {
        val trimmedPrefix = prefix.trimEnd('/')
        val relative = filename.trimStart('/')
        if (trimmedPrefix.isEmpty()) {
            val token = ROOT_TOKEN.find(relative)?.value ?: return relative
            return token + relative.removePrefix(token).trimStart('/')
        }
        return if (trimmedPrefix.endsWith('%')) trimmedPrefix + relative else "$trimmedPrefix/$relative"
    }

    fun plan(listing: SteamCloudListing): List<SteamCloudEntry> = listing.files
        .filter { it.live }
        .map { file ->
            val prefix = prefixAt(listing.pathPrefixes, file.pathPrefixIndex)
            SteamCloudEntry(
                rpcFilename = rpcFilename(prefix, file.filename),
                entryName = entryName(prefix, file.filename),
                timestampMillis = file.timestampMillis
            )
        }

    fun copyPayload(input: InputStream, zippedTransfer: Boolean, out: OutputStream): PayloadCopy {
        if (!zippedTransfer) return PayloadCopy.Copied(input.copyTo(out))
        val zip = ZipInputStream(input)
        zip.nextEntry ?: return PayloadCopy.EmptyArchive
        val bytes = zip.copyTo(out)
        return if (zip.nextEntry != null) PayloadCopy.ExtraEntries else PayloadCopy.Copied(bytes)
    }
}
