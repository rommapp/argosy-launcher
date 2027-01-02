package com.nendo.argosy.data.remote.audiobookshelf

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import com.nendo.argosy.data.local.dao.AudiobookDao
import com.nendo.argosy.data.local.dao.AudiobookServerDao
import com.nendo.argosy.data.local.entity.AudiobookServerEntity
import com.nendo.argosy.util.AddressCheck
import com.nendo.argosy.util.AddressPick
import com.nendo.argosy.util.KeyedMutex
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.SafeCoroutineScope
import com.nendo.argosy.util.ServerAddresses
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "AudiobookshelfRoutes"
private const val LOOK_AGAIN_MS = 15_000L
private const val PROOF_BOOKS = 5

/**
 * Only other servers answer at a server's addresses on this network.
 */
class AudiobookshelfOutOfReachException : IOException("Out of reach")

val AudiobookServerEntity.addresses: ServerAddresses get() = ServerAddresses(address, secondAddress)

/**
 * Picks the address each Audiobookshelf server is reached at on the network in use. A server with
 * two is recognised by the covers of its books, which it shows without a sign-in.
 */
@Singleton
class AudiobookshelfRoutes internal constructor(
    private val servers: AudiobookServerDao,
    private val books: AudiobookDao,
    private val api: AudiobookshelfApiClient,
    networks: Flow<Unit>,
    scope: CoroutineScope,
    private val clock: () -> Long
) {
    @Inject
    constructor(
        servers: AudiobookServerDao,
        books: AudiobookDao,
        api: AudiobookshelfApiClient,
        @ApplicationContext context: Context
    ) : this(
        servers, books, api, networkChanges(context), SafeCoroutineScope(Dispatchers.IO, TAG), System::currentTimeMillis
    )

    private class Route(
        val addresses: ServerAddresses,
        val address: String?,
        val isFound: Boolean,
        val checkedAt: Long
    )

    private val routes = ConcurrentHashMap<String, Route>()
    private val searches = KeyedMutex()
    private val network = AtomicInteger()

    init {
        scope.launch {
            val changes = networks.map { network.incrementAndGet() }.onStart { emit(network.get()) }
            combine(withTwoAddresses(), changes) { known, _ -> known }.collectLatest { known ->
                routes.clear()
                known.forEach { server -> launch { addressOf(server) } }
            }
        }
    }

    private fun withTwoAddresses(): Flow<List<AudiobookServerEntity>> = servers.observeAll()
        .map { all -> all.filter { it.secondAddress != null } }
        .distinctUntilChanged { old, new -> old.map { it.id to it.addresses } == new.map { it.id to it.addresses } }

    /**
     * Where to reach [server] now, which is its primary address while nothing answers. Null when only
     * other servers answer at its addresses.
     */
    suspend fun addressOf(server: AudiobookServerEntity): String? {
        if (server.secondAddress == null) return server.address
        return searches[server.id].withLock { known(server) ?: search(server) }.address
    }

    private fun known(server: AudiobookServerEntity): Route? = routes[server.id]
        ?.takeIf { it.addresses == server.addresses && (it.isFound || clock() - it.checkedAt < LOOK_AGAIN_MS) }

    private suspend fun search(server: AudiobookServerEntity): Route {
        val before = network.get()
        val pick = server.addresses.pick { check(server, it) }
        val address = when (pick) {
            is AddressPick.Found -> pick.address
            AddressPick.Unreachable -> server.address
            AddressPick.DifferentServer -> null
        }
        if (pick !is AddressPick.Found) Logger.info(TAG, "No address leads to the server: ${pick::class.simpleName}")
        val route = Route(server.addresses, address, pick is AddressPick.Found, clock())
        if (network.get() == before) routes[server.id] = route
        return route
    }

    /**
     * Another address for [server] after [lost] stopped answering, or null when there is none.
     */
    suspend fun otherThan(server: AudiobookServerEntity, lost: String): String? {
        if (server.secondAddress == null) return null
        routes[server.id]?.takeIf { it.address == lost }?.let { routes.remove(server.id, it) }
        return addressOf(server).takeIf { it != lost }
    }

    /**
     * Looks for [server] again, whatever is known about its addresses.
     */
    suspend fun lookAgain(server: AudiobookServerEntity): String? {
        routes.remove(server.id)
        return addressOf(server)
    }

    /**
     * Whether [address] is known to lead to another server than [server], or the covers that would
     * tell aren't there.
     */
    suspend fun leadsElsewhere(server: AudiobookServerEntity, address: String): Boolean {
        if (proofBooks(server).isEmpty()) return false
        val there = check(server, address)
        val proof = if (there == AddressCheck.NO_ANSWER) check(server, server.address) else there
        return proof == AddressCheck.OTHER_SERVER
    }

    /**
     * The server that is stored under another address and that [address] leads to as well.
     */
    suspend fun knownServerAt(address: String): AudiobookServerEntity? = servers.getAll()
        .filter { it.address != address && (it.secondAddress == null || it.secondAddress == address) }
        .firstOrNull { check(it, address) == AddressCheck.SAME_SERVER }

    /**
     * The server whose [ServerAddresses.primary] address [url] is under, with the address in use.
     * Null for a server with one address and for any other url.
     */
    fun liveServerOf(url: String): Pair<ServerAddresses, String>? = routes.values
        .firstOrNull { url.startsWith("${it.addresses.primary}/") }
        ?.let { it.addresses to (it.address ?: it.addresses.primary) }

    private suspend fun check(server: AudiobookServerEntity, address: String): AddressCheck {
        if (!api.answersAt(address)) return AddressCheck.NO_ANSWER
        val proofs = proofBooks(server)
        val isSame = if (proofs.isEmpty()) address == server.address else proofs.any { api.showsCover(address, it) }
        return if (isSame) AddressCheck.SAME_SERVER else AddressCheck.OTHER_SERVER
    }

    private suspend fun proofBooks(server: AudiobookServerEntity): List<String> =
        books.getLatestItemIds(server.id, PROOF_BOOKS)
}

private fun networkChanges(context: Context): Flow<Unit> = callbackFlow {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            trySend(Unit)
        }
    }
    manager.registerDefaultNetworkCallback(callback)
    awaitClose { manager.unregisterNetworkCallback(callback) }
}
