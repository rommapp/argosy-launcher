package com.nendo.argosy.ui.coil

import coil.intercept.Interceptor
import coil.request.ImageResult
import com.nendo.argosy.data.remote.jellyfin.JellyfinConnectionManager

/**
 * Loads Jellyfin artwork from the address in use, and stores it under the server's primary address
 * whichever one it came from.
 */
class JellyfinArtworkInterceptor(
    private val connectionManager: JellyfinConnectionManager
) : Interceptor {

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val url = chain.request.data as? String ?: return chain.proceed(chain.request)
        val addresses = connectionManager.addresses?.takeIf { it.second != null } ?: return chain.proceed(chain.request)
        val live = addresses.moved(url, connectionManager.getBaseUrl()) ?: return chain.proceed(chain.request)
        val request = chain.request.newBuilder()
            .data(live)
            .diskCacheKey(chain.request.diskCacheKey ?: addresses.moved(url, addresses.primary))
            .build()
        return chain.proceed(request)
    }
}
