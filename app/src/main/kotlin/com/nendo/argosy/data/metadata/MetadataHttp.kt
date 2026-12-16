package com.nendo.argosy.data.metadata

import com.nendo.argosy.BuildConfig
import com.nendo.argosy.data.remote.ssl.PinnedHostTrust.withPinnedHostTrust
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

internal data class HttpReply(val code: Int, val body: String)

internal object MetadataHttp {
    private const val TIMEOUT_SECONDS = 20L

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .withPinnedHostTrust()
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header("User-Agent", "Argosy/${BuildConfig.VERSION_NAME}")
                        .build()
                )
            }
            .build()
    }

    suspend fun execute(request: Request): HttpReply? = withContext(Dispatchers.IO) {
        try {
            client.newCall(request).execute().use { response ->
                HttpReply(response.code, response.body?.string().orEmpty())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            null
        }
    }
}
