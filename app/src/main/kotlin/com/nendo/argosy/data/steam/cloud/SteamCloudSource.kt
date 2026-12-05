package com.nendo.argosy.data.steam.cloud

import `in`.dragonbra.javasteam.steam.handlers.steamcloud.AppFileChangeList
import `in`.dragonbra.javasteam.steam.handlers.steamcloud.FileDownloadInfo
import `in`.dragonbra.javasteam.steam.handlers.steamcloud.SteamCloud
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.future.await
import kotlinx.coroutines.withTimeout
import java.util.concurrent.CompletableFuture

internal interface SteamCloudSource {
    suspend fun listFiles(appId: Int, sinceChangeNumber: Long): SteamCloudListing
    suspend fun downloadInfo(appId: Int, filename: String): SteamCloudDownload
}

internal class SteamCloudRpcException(val call: String, cause: Throwable) :
    Exception("Steam Cloud $call failed", cause)

internal class JavaSteamCloudSource(private val cloud: SteamCloud) : SteamCloudSource {

    override suspend fun listFiles(appId: Int, sinceChangeNumber: Long): SteamCloudListing =
        rpc(CALL_LIST) { cloud.getAppFileListChange(appId, sinceChangeNumber) }.toListing()

    override suspend fun downloadInfo(appId: Int, filename: String): SteamCloudDownload =
        rpc(CALL_DOWNLOAD) { cloud.clientFileDownload(appId, filename) }.toDownload()

    private suspend fun <T> rpc(call: String, request: () -> CompletableFuture<T>): T = try {
        withTimeout(RPC_TIMEOUT_MS) { request().await() }
    } catch (e: TimeoutCancellationException) {
        throw SteamCloudRpcException(call, e)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw SteamCloudRpcException(call, e)
    }

    private fun AppFileChangeList.toListing() = SteamCloudListing(
        changeNumber = currentChangeNumber,
        pathPrefixes = pathPrefixes.toList(),
        files = files.map { file ->
            SteamCloudFile(
                filename = file.filename,
                pathPrefixIndex = file.pathPrefixIndex,
                live = SteamCloudEntries.isLive(file.persistState),
                timestampMillis = file.timestamp.time
            )
        }
    )

    private fun FileDownloadInfo.toDownload() = SteamCloudDownload(
        urlHost = urlHost,
        urlPath = urlPath,
        useHttps = useHttps,
        headers = requestHeaders.map { it.name to it.value },
        fileSize = fileSize,
        rawFileSize = rawFileSize,
        encrypted = encrypted
    )

    private companion object {
        const val RPC_TIMEOUT_MS = 60_000L
        const val CALL_LIST = "getAppFileListChange"
        const val CALL_DOWNLOAD = "clientFileDownload"
    }
}
