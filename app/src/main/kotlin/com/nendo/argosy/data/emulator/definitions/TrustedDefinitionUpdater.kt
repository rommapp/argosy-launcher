package com.nendo.argosy.data.emulator.definitions

import com.nendo.argosy.data.remote.ssl.PinnedHostTrust.withPinnedHostTrust
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

sealed interface TrustedDefinitionFetch {
    data object NotModified : TrustedDefinitionFetch

    data class Fetched(val bytes: ByteArray, val etag: String?) : TrustedDefinitionFetch {
        override fun equals(other: Any?): Boolean =
            other is Fetched && bytes.contentEquals(other.bytes) && etag == other.etag

        override fun hashCode(): Int = 31 * bytes.contentHashCode() + (etag?.hashCode() ?: 0)
    }

    data class Failed(val reason: String) : TrustedDefinitionFetch
}

enum class TrustedDefinitionRefresh {
    UNCHANGED,
    UPDATED,
    NEEDS_NEWER_APP,
    FAILED
}

@Singleton
class TrustedDefinitionUpdater internal constructor(
    private val store: TrustedDefinitionStore,
    private val repository: CustomEmulatorRepository,
    private val rescanInstalled: suspend () -> Unit = {},
    private val fetch: (file: TrustedFile, etag: String?) -> TrustedDefinitionFetch
) {
    @Inject
    constructor(
        store: TrustedDefinitionStore,
        repository: CustomEmulatorRepository,
        detector: com.nendo.argosy.data.emulator.EmulatorDetector
    ) : this(store, repository, { detector.detectEmulators() }, OkHttpDefinitionFetcher()::fetch)

    /**
     * Refreshes once the first local load has been published, and again every
     * [REFRESH_INTERVAL_MS] while [scope] lives.
     */
    fun start(scope: CoroutineScope): Job = scope.launch {
        repository.awaitFirstLoad()
        while (isActive) {
            refresh()
            delay(REFRESH_INTERVAL_MS)
        }
    }

    /**
     * Asks for each published file with its stored ETag. A changed file that loads without an
     * error replaces the downloaded copy. When any file changed, every tier is republished once and
     * the installed emulators are rescanned against it. The answer is the first of updated, failed,
     * needs a newer app and unchanged that any file gave.
     */
    suspend fun refresh(): TrustedDefinitionRefresh = withContext(Dispatchers.IO) {
        val outcomes = TrustedFile.entries.map(::refreshFile)
        if (TrustedDefinitionRefresh.UPDATED in outcomes) {
            repository.reloadTrusted()
            rescanInstalled()
        }
        REPORT_ORDER.first { it in outcomes }
    }

    private fun refreshFile(file: TrustedFile): TrustedDefinitionRefresh =
        when (val response = fetch(file, store.etag(file))) {
            TrustedDefinitionFetch.NotModified -> TrustedDefinitionRefresh.UNCHANGED
            is TrustedDefinitionFetch.Failed -> {
                Logger.warn(TAG, "Update of ${file.assetName} failed: ${response.reason}")
                TrustedDefinitionRefresh.FAILED
            }
            is TrustedDefinitionFetch.Fetched -> when (store.replaceDownloaded(file, response.bytes, response.etag)) {
                DownloadedReplacement.REPLACED -> TrustedDefinitionRefresh.UPDATED
                DownloadedReplacement.OLDER_THAN_BUNDLED -> TrustedDefinitionRefresh.UNCHANGED
                DownloadedReplacement.NEEDS_NEWER_APP -> TrustedDefinitionRefresh.NEEDS_NEWER_APP
                DownloadedReplacement.INVALID, DownloadedReplacement.WRITE_FAILED -> TrustedDefinitionRefresh.FAILED
            }
        }

    companion object {
        private const val TAG = "TrustedDefinitionUpdater"
        private const val SOURCE_DIR =
            "https://raw.githubusercontent.com/rommapp/argosy-launcher/main/app/src/main/assets"
        private val REPORT_ORDER = listOf(
            TrustedDefinitionRefresh.UPDATED,
            TrustedDefinitionRefresh.FAILED,
            TrustedDefinitionRefresh.NEEDS_NEWER_APP,
            TrustedDefinitionRefresh.UNCHANGED
        )

        fun sourceUrl(file: TrustedFile): String = "$SOURCE_DIR/${file.assetName}"
        const val REFRESH_INTERVAL_MS = 24L * 60L * 60L * 1000L
        const val MAX_BYTES = 4L * 1024L * 1024L
    }
}

private class OkHttpDefinitionFetcher {
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .withPinnedHostTrust()
            .connectTimeout(CONNECT_TIMEOUT_S, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_S, TimeUnit.SECONDS)
            .build()
    }

    fun fetch(file: TrustedFile, etag: String?): TrustedDefinitionFetch {
        val request = Request.Builder()
            .url(TrustedDefinitionUpdater.sourceUrl(file))
            .apply { if (!etag.isNullOrBlank()) header("If-None-Match", etag) }
            .get()
            .build()
        return runCatching {
            client.newCall(request).execute().use { response ->
                when {
                    response.code == HttpURLConnection.HTTP_NOT_MODIFIED -> TrustedDefinitionFetch.NotModified
                    !response.isSuccessful -> TrustedDefinitionFetch.Failed("HTTP ${response.code}")
                    else -> {
                        val body = response.body ?: return@use TrustedDefinitionFetch.Failed("empty body")
                        if (body.contentLength() > TrustedDefinitionUpdater.MAX_BYTES) {
                            return@use TrustedDefinitionFetch.Failed("body over ${TrustedDefinitionUpdater.MAX_BYTES} bytes")
                        }
                        val bytes = body.byteStream().use { it.readCapped(TrustedDefinitionUpdater.MAX_BYTES) }
                            ?: return@use TrustedDefinitionFetch.Failed("body over ${TrustedDefinitionUpdater.MAX_BYTES} bytes")
                        TrustedDefinitionFetch.Fetched(bytes, response.header("ETag"))
                    }
                }
            }
        }.getOrElse { TrustedDefinitionFetch.Failed(it.message ?: it.javaClass.simpleName) }
    }

    private fun InputStream.readCapped(limit: Long): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER_SIZE)
        var total = 0L
        while (true) {
            val read = read(buffer)
            if (read < 0) return out.toByteArray()
            total += read
            if (total > limit) return null
            out.write(buffer, 0, read)
        }
    }

    private companion object {
        const val CONNECT_TIMEOUT_S = 15L
        const val READ_TIMEOUT_S = 30L
        const val BUFFER_SIZE = 8192
    }
}
