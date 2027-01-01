package com.nendo.argosy.data.download

import com.nendo.argosy.data.download.transfer.DownloadRetryPolicy
import com.nendo.argosy.data.remote.romm.ConvertedCopy
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import java.io.IOException

private const val MOST_FAILED_TRIES = 30

internal class ServerConversion(
    private val connectivity: DownloadConnectivity,
    private val retryPolicy: DownloadRetryPolicy = DownloadRetryPolicy(),
    private val ask: suspend (rommId: Long, fileName: String, format: String) -> ConvertedCopy
) {
    suspend fun await(
        rommId: Long,
        fileName: String,
        format: String,
        onState: suspend (DownloadState) -> Unit
    ): ConvertedCopy.Ready? {
        var failedTries = 0
        while (true) {
            if (!connectivity.availability().first()) {
                onState(DownloadState.WAITING_FOR_NETWORK)
                connectivity.availability().first { it }
            }
            when (val copy = ask(rommId, fileName, format)) {
                is ConvertedCopy.Ready -> return copy
                ConvertedCopy.Unavailable -> return null
                is ConvertedCopy.Converting -> {
                    failedTries = 0
                    onState(DownloadState.CONVERTING)
                    delay(retryPolicy.delayMillis(0, copy.retryAfter))
                }
                is ConvertedCopy.Unreachable -> {
                    if (failedTries >= MOST_FAILED_TRIES) throw IOException(copy.message)
                    onState(DownloadState.RETRYING)
                    delay(retryPolicy.delayMillis(failedTries))
                    failedTries++
                }
            }
        }
    }
}
