package com.nendo.argosy.util

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URI

enum class AddressCheck { SAME_SERVER, OTHER_SERVER, NO_ANSWER }

sealed interface AddressPick {
    data class Found(val address: String) : AddressPick
    data object DifferentServer : AddressPick
    data object Unreachable : AddressPick
}

/**
 * The addresses one server is reached at. [primary] is the one the player signed in with, and
 * everything stored about the server is filed under it. [second] is another way to the same server.
 */
data class ServerAddresses(val primary: String, val second: String? = null) {

    /**
     * The addresses in the order they are tried, one on the home network before the others.
     */
    val inOrder: List<String>
        get() = listOfNotNull(primary, second?.takeIf { it.isNotBlank() }).distinct().sortedByDescending(::isOnHomeNetwork)

    /**
     * The first address in order where [check] finds the server. Once a later address has answered,
     * an earlier one gets [HEAD_START_MS] more.
     */
    suspend fun pick(check: suspend (String) -> AddressCheck): AddressPick = coroutineScope {
        val results = inOrder.map { address ->
            async {
                when (check(address)) {
                    AddressCheck.SAME_SERVER -> AddressPick.Found(address)
                    AddressCheck.OTHER_SERVER -> AddressPick.DifferentServer
                    AddressCheck.NO_ANSWER -> AddressPick.Unreachable
                }
            }
        }
        val preferred = results.first()
        val fallback = results.last()
        val first = select {
            preferred.onAwait { it }
            fallback.onAwait { other ->
                if (other is AddressPick.Found) withTimeoutOrNull(HEAD_START_MS) { preferred.await() } ?: other else preferred.await()
            }
        }
        val pick = first as? AddressPick.Found
            ?: fallback.await().takeIf { it is AddressPick.Found || first is AddressPick.Unreachable }
            ?: first
        results.forEach { it.cancel() }
        pick
    }

    /**
     * [url] with the address it starts with replaced by [target], or null when it starts with none.
     */
    fun moved(url: String, target: String): String? =
        inOrder.firstOrNull { url.startsWith("$it/") }?.let { target + url.removePrefix(it) }

    companion object {
        const val HEAD_START_MS = 2_000L
        private val HOME_SUFFIXES = listOf(".local", ".lan", ".home", ".home.arpa", ".internal")
        private val PRIVATE_IPV4 = Regex("""^(10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)[\d.]+$""")

        fun isOnHomeNetwork(address: String): Boolean {
            val host = runCatching { URI(ServerAddress.withDefaultScheme(address)).host }.getOrNull()?.lowercase() ?: return false
            return PRIVATE_IPV4.matches(host) || '.' !in host && ':' !in host || HOME_SUFFIXES.any { host.endsWith(it) }
        }
    }
}
