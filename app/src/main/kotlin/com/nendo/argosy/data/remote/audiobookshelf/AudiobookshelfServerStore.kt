package com.nendo.argosy.data.remote.audiobookshelf

import com.nendo.argosy.data.local.dao.AudiobookServerDao
import com.nendo.argosy.data.local.entity.AudiobookServerEntity
import com.nendo.argosy.data.preferences.AudiobookshelfPreferencesRepository
import com.nendo.argosy.data.preferences.AudiobookshelfTokens
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class AudiobookshelfServerAccount(
    val server: AudiobookServerEntity,
    val tokens: AudiobookshelfTokens?
) {
    val isSignedIn: Boolean get() = tokens != null

    override fun toString(): String = "AudiobookshelfServerAccount(isSignedIn=$isSignedIn)"
}

/**
 * The Audiobookshelf servers on this device and their logins. Every account on a server has an id of
 * its own, which its books and progress are stored under, and signing in to it again finds the same id.
 */
@Singleton
class AudiobookshelfServerStore @Inject constructor(
    private val dao: AudiobookServerDao,
    private val preferences: AudiobookshelfPreferencesRepository
) {
    private val changes = Mutex()

    /**
     * Every server, in the order they were added.
     */
    val accounts: Flow<List<AudiobookshelfServerAccount>> =
        combine(dao.observeAll(), preferences.tokens) { servers, tokens ->
            servers.map { AudiobookshelfServerAccount(it, tokens[it.id]) }
        }

    suspend fun account(serverId: String): AudiobookshelfServerAccount? =
        dao.get(serverId)?.let { AudiobookshelfServerAccount(it, preferences.tokens.first()[serverId]) }

    /**
     * Adds the server at [address] to sign in to, and returns its id. One there already that nobody is
     * signed in to is used again.
     */
    suspend fun add(address: String): String = changes.withLock {
        val signedIn = preferences.tokens.first().keys
        val waiting = dao.getAll().firstOrNull { it.address == address && it.id !in signedIn }
        (waiting ?: newServer(address, username = null).also { dao.upsert(it) }).id
    }

    /**
     * Signs in to a server and returns the id of the account, which is another one than [serverId]
     * when that belongs to somebody else. Null when the server is gone.
     */
    suspend fun signIn(serverId: String, account: AudiobookshelfAccount): String? = changes.withLock {
        val asked = dao.get(serverId) ?: return@withLock null
        val known = dao.getAll().firstOrNull { it.address == asked.address && it.username == account.username }
        val server = known
            ?: asked.takeIf { it.username == null }
            ?: newServer(asked.address, account.username)
                .copy(version = asked.version, secondAddress = asked.secondAddress)
        if (server.id != asked.id && asked.username == null) dao.delete(asked.id)
        dao.upsert(server.copy(username = account.username, needsSignIn = false))
        preferences.setTokens(server.id, AudiobookshelfTokens(account.accessToken, account.refreshToken))
        server.id
    }

    suspend fun signOut(serverId: String) = changes.withLock {
        preferences.removeTokens(serverId)
        dao.setNeedsSignIn(serverId, false)
    }

    suspend fun remove(serverId: String) = changes.withLock {
        preferences.removeTokens(serverId)
        dao.delete(serverId)
    }

    suspend fun renew(serverId: String, refused: AudiobookshelfTokens, account: AudiobookshelfAccount) {
        val renewed = AudiobookshelfTokens(account.accessToken, account.refreshToken ?: refused.refresh)
        preferences.renewTokens(serverId, refused, renewed)
        if (account.username.isNotBlank()) dao.setUsername(serverId, account.username)
    }

    /**
     * Marks the server as needing a sign-in when it refused [refused] for good. Nothing it holds is removed.
     */
    suspend fun endSignIn(serverId: String, refused: AudiobookshelfTokens) = changes.withLock {
        if (preferences.removeRefusedTokens(serverId, refused)) dao.setNeedsSignIn(serverId, true)
    }

    /**
     * Keeps another way to the same server, or only its first address with null.
     */
    suspend fun setSecondAddress(serverId: String, address: String?) = changes.withLock {
        dao.setSecondAddress(serverId, address?.takeIf { it != dao.get(serverId)?.address })
    }

    suspend fun setVersion(address: String, version: String?) {
        if (version != null) dao.setVersion(address, version)
    }

    private suspend fun newServer(address: String, username: String?) = AudiobookServerEntity(
        id = UUID.randomUUID().toString(),
        address = address,
        username = username,
        version = null,
        needsSignIn = false,
        addedAt = latest()
    )

    private suspend fun latest(): Instant {
        val now = Instant.ofEpochMilli(System.currentTimeMillis())
        val newest = dao.getAll().maxOfOrNull { it.addedAt } ?: return now
        return maxOf(now, newest.plusMillis(1))
    }
}
