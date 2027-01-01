package com.nendo.argosy.data.remote.audiobookshelf

import com.nendo.argosy.data.local.dao.AudiobookServerDao
import com.nendo.argosy.data.local.entity.AudiobookServerEntity
import com.nendo.argosy.data.preferences.AudiobookshelfPreferencesRepository
import com.nendo.argosy.data.preferences.AudiobookshelfSingleSignIn
import com.nendo.argosy.data.preferences.AudiobookshelfTokens
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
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
    private val carrying = Mutex()

    @Volatile
    private var isCarriedOver = false

    val accounts: Flow<List<AudiobookshelfServerAccount>> = flow {
        carryOverSingleSignIn()
        emitAll(
            combine(dao.observeAll(), preferences.tokens) { servers, tokens ->
                servers.map { AudiobookshelfServerAccount(it, tokens[it.id]) }
            }
        )
    }

    /**
     * The server the settings page shows, which is the one added last.
     */
    val current: Flow<AudiobookshelfServerAccount?> = accounts.map { it.firstOrNull() }

    suspend fun account(serverId: String): AudiobookshelfServerAccount? {
        carryOverSingleSignIn()
        return dao.get(serverId)?.let { AudiobookshelfServerAccount(it, preferences.tokens.first()[serverId]) }
    }

    /**
     * Makes the server at [address] the current one, and signs out of the one before it.
     */
    suspend fun setCurrentAddress(address: String) = changes.withLock {
        val before = current.first()?.server
        if (before?.address == address) return@withLock
        if (before != null) release(before)
        val known = dao.getAll().firstOrNull { it.address == address }
        dao.upsert(known?.copy(addedAt = latest()) ?: newServer(address, username = null))
    }

    /**
     * Signs in to the current server. Another account on it gets a row of its own.
     */
    suspend fun signIn(account: AudiobookshelfAccount) = changes.withLock {
        val before = current.first()?.server ?: return@withLock
        val known = dao.getAll().firstOrNull { it.address == before.address && it.username == account.username }
        val server = known
            ?: before.takeIf { it.username == null }
            ?: newServer(before.address, account.username).copy(version = before.version)
        if (server.id != before.id) release(before)
        dao.upsert(
            server.copy(
                username = account.username,
                needsSignIn = false,
                addedAt = if (server.id == before.id) server.addedAt else latest()
            )
        )
        preferences.setTokens(server.id, AudiobookshelfTokens(account.accessToken, account.refreshToken))
    }

    suspend fun signOut(serverId: String) = changes.withLock {
        preferences.removeTokens(serverId)
        dao.setNeedsSignIn(serverId, false)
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

    suspend fun setVersion(address: String, version: String?) {
        if (version != null) dao.setVersion(address, version)
    }

    private suspend fun release(server: AudiobookServerEntity) {
        preferences.removeTokens(server.id)
        if (server.username == null) dao.delete(server.id) else dao.setNeedsSignIn(server.id, false)
    }

    private suspend fun carryOverSingleSignIn() {
        if (isCarriedOver) return
        carrying.withLock {
            if (isCarriedOver) return
            preferences.singleSignIn()?.let { preferences.carryOver(it, serverFor(it).id) }
            isCarriedOver = true
        }
    }

    private suspend fun serverFor(signIn: AudiobookshelfSingleSignIn): AudiobookServerEntity =
        dao.getAll().firstOrNull { it.address == signIn.address && it.username == signIn.username }
            ?: newServer(signIn.address, signIn.username).also { dao.upsert(it) }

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
