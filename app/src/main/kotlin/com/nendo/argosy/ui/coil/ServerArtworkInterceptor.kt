package com.nendo.argosy.ui.coil

import coil.intercept.Interceptor
import coil.request.ImageResult
import com.nendo.argosy.util.ServerAddresses

/**
 * Loads a server's artwork from the address in use, and stores it under the server's primary address
 * whichever one it came from. [serverOf] gives the addresses of the server a url belongs to and the
 * one in use, or null for a url to leave alone.
 */
class ServerArtworkInterceptor(
    private val serverOf: (url: String) -> Pair<ServerAddresses, String>?
) : Interceptor {

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val url = chain.request.data as? String ?: return chain.proceed(chain.request)
        val (addresses, address) = serverOf(url)?.takeIf { it.first.second != null } ?: return chain.proceed(chain.request)
        val live = addresses.moved(url, address) ?: return chain.proceed(chain.request)
        val request = chain.request.newBuilder()
            .data(live)
            .diskCacheKey(chain.request.diskCacheKey ?: addresses.moved(url, addresses.primary))
            .build()
        return chain.proceed(request)
    }
}
