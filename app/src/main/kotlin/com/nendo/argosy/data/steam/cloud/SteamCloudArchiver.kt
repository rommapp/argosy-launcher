package com.nendo.argosy.data.steam.cloud

import android.util.Log
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private const val TAG = "SteamCloudArchiver"

internal class SteamCloudArchiver(
    private val source: SteamCloudSource,
    private val http: OkHttpClient
) {

    private sealed interface WriteOutcome {
        data class Written(val bytes: Long) : WriteOutcome
        data class Failed(val failure: SteamCloudFailure) : WriteOutcome
    }

    suspend fun changeNumber(appId: Int): SteamCloudChangeNumberResult = try {
        SteamCloudChangeNumberResult.Current(source.listFiles(appId, FULL_LISTING).changeNumber)
    } catch (e: SteamCloudRpcException) {
        Log.w(TAG, "Change number for app $appId unavailable", e)
        SteamCloudFailure.RpcFailed(e.call)
    }

    suspend fun archive(appId: Int, target: File): SteamCloudArchiveResult {
        val listing = try {
            source.listFiles(appId, FULL_LISTING)
        } catch (e: SteamCloudRpcException) {
            Log.w(TAG, "File list for app $appId unavailable", e)
            return SteamCloudFailure.RpcFailed(e.call)
        }
        val entries = SteamCloudEntries.plan(listing)
        if (entries.isEmpty()) return SteamCloudArchiveResult.NothingToBackUp(listing.changeNumber)

        val temp = File(target.parentFile, "${target.name}$PART_SUFFIX")
        try {
            val outcome = try {
                writeArchive(appId, entries, temp)
            } catch (e: IOException) {
                WriteOutcome.Failed(SteamCloudFailure.WriteFailed(e.message))
            }
            return when (outcome) {
                is WriteOutcome.Failed -> outcome.failure
                is WriteOutcome.Written -> if (temp.renameTo(target)) {
                    SteamCloudArchiveResult.Archived(listing.changeNumber, entries.size, outcome.bytes)
                } else {
                    SteamCloudFailure.WriteFailed("Could not move ${temp.name} to ${target.name}")
                }
            }
        } finally {
            temp.delete()
        }
    }

    private suspend fun writeArchive(appId: Int, entries: List<SteamCloudEntry>, temp: File): WriteOutcome {
        temp.parentFile?.mkdirs()
        var total = 0L
        ZipOutputStream(temp.outputStream().buffered()).use { zip ->
            for (entry in entries) {
                when (val outcome = appendEntry(appId, entry, zip)) {
                    is WriteOutcome.Failed -> return outcome
                    is WriteOutcome.Written -> total += outcome.bytes
                }
            }
        }
        return WriteOutcome.Written(total)
    }

    private suspend fun appendEntry(appId: Int, entry: SteamCloudEntry, zip: ZipOutputStream): WriteOutcome {
        val download = try {
            source.downloadInfo(appId, entry.rpcFilename)
        } catch (e: SteamCloudRpcException) {
            Log.w(TAG, "Download info for ${entry.rpcFilename} unavailable", e)
            return WriteOutcome.Failed(SteamCloudFailure.RpcFailed(e.call))
        }
        if (download.encrypted) {
            return WriteOutcome.Failed(SteamCloudFailure.EncryptedFile(entry.entryName))
        }
        val url = download.url.takeIf { download.urlHost.isNotEmpty() }?.toHttpUrlOrNull()
            ?: return downloadFailed(entry, SteamCloudDownloadError.NO_URL)
        val request = Request.Builder()
            .url(url)
            .apply { download.headers.forEach { (name, value) -> addHeader(name, value) } }
            .build()

        return try {
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "Download of ${entry.rpcFilename} returned HTTP ${response.code}")
                    return downloadFailed(entry, SteamCloudDownloadError.HTTP_STATUS)
                }
                val body = response.body ?: return downloadFailed(entry, SteamCloudDownloadError.EMPTY_BODY)
                zip.putNextEntry(ZipEntry(entry.entryName).apply { time = entry.timestampMillis })
                when (val copy = SteamCloudEntries.copyPayload(body.byteStream(), download.zippedTransfer, zip)) {
                    PayloadCopy.EmptyArchive -> downloadFailed(entry, SteamCloudDownloadError.EMPTY_ARCHIVE)
                    PayloadCopy.ExtraEntries -> downloadFailed(entry, SteamCloudDownloadError.EXTRA_ARCHIVE_ENTRIES)
                    is PayloadCopy.Copied -> if (copy.bytes == download.rawFileSize.toLong()) {
                        zip.closeEntry()
                        WriteOutcome.Written(copy.bytes)
                    } else {
                        Log.w(TAG, "${entry.rpcFilename}: ${copy.bytes} bytes, expected ${download.rawFileSize}")
                        downloadFailed(entry, SteamCloudDownloadError.SIZE_MISMATCH)
                    }
                }
            }
        } catch (e: IOException) {
            Log.w(TAG, "Download of ${entry.rpcFilename} failed", e)
            downloadFailed(entry, SteamCloudDownloadError.TRANSFER)
        }
    }

    private fun downloadFailed(entry: SteamCloudEntry, error: SteamCloudDownloadError): WriteOutcome =
        WriteOutcome.Failed(SteamCloudFailure.DownloadFailed(entry.entryName, error))

    private companion object {
        const val FULL_LISTING = 0L
        const val PART_SUFFIX = ".part"
    }
}
