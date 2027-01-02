package com.nendo.argosy.data.remote.audiobookshelf

import com.nendo.argosy.util.KeyedMutex
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "AudiobookshelfSession"
private const val HTTP_UNAUTHORIZED = 401

/**
 * No account is signed in, or the server ended its sign-in.
 */
class AudiobookshelfSignedOutException : IOException("Signed out")

/**
 * Makes calls as the account of a server and renews its token when the server stops accepting it.
 */
@Singleton
class AudiobookshelfSession @Inject constructor(
    private val servers: AudiobookshelfServerStore,
    private val api: AudiobookshelfApiClient,
    private val routes: AudiobookshelfRoutes
) {
    private val renewals = KeyedMutex()

    /**
     * How many items a server has, over all its libraries.
     */
    suspend fun itemCount(serverId: String): Result<Int> {
        val libraries = call(serverId, api::libraries).getOrElse { return Result.failure(it) }
        val counts = libraries.mapNotNull { it.id }.map { id ->
            call(serverId) { address, token -> api.itemCount(address, token, id) }
                .getOrElse { return Result.failure(it) }
        }
        return Result.success(counts.sum())
    }

    /**
     * Ends a sign-in on the server when it can be reached, and on this device either way.
     */
    suspend fun signOut(serverId: String) {
        val account = servers.account(serverId) ?: return
        servers.signOut(serverId)
        endOnServer(account)
    }

    /**
     * Tells the server that [account] is signed out. Nothing changes on this device.
     */
    suspend fun endOnServer(account: AudiobookshelfServerAccount) {
        val refreshToken = account.tokens?.refresh ?: return
        routes.addressOf(account.server)?.let { api.logout(it, refreshToken) }
    }

    suspend fun <T> call(
        serverId: String,
        block: suspend (serverUrl: String, accessToken: String) -> Result<T>
    ): Result<T> {
        val server = servers.account(serverId)?.server ?: return signedOut()
        val address = routes.addressOf(server) ?: return Result.failure(AudiobookshelfOutOfReachException())
        val answer = callAt(address, serverId, block)
        if (!answer.exceptionOrNull().isOutOfReach()) return answer
        val other = routes.otherThan(server, address) ?: return answer
        return callAt(other, serverId, block)
    }

    private suspend fun <T> callAt(
        address: String,
        serverId: String,
        block: suspend (serverUrl: String, accessToken: String) -> Result<T>
    ): Result<T> {
        val tokens = servers.account(serverId)?.tokens ?: return signedOut()
        val answer = block(address, tokens.access)
        if (!answer.exceptionOrNull().isUnauthorized()) return answer
        val renewed = renew(serverId, tokens.access)
        return block(address, renewed.getOrElse { return Result.failure(it) })
    }

    suspend fun accessToken(serverId: String): String? = servers.account(serverId)?.tokens?.access

    /**
     * A token to use after the server refused [refused], or null when there is none.
     */
    suspend fun renewedAccessToken(serverId: String, refused: String): String? = renew(serverId, refused).getOrNull()

    private suspend fun renew(serverId: String, refused: String): Result<String> = renewals[serverId].withLock {
        withContext(NonCancellable) { renewedToken(serverId, refused) }
    }

    private suspend fun renewedToken(serverId: String, refused: String): Result<String> {
        val account = servers.account(serverId) ?: return signedOut()
        val tokens = account.tokens ?: return signedOut()
        if (tokens.access != refused) return Result.success(tokens.access)
        val refreshToken = tokens.refresh
        if (refreshToken == null) {
            servers.endSignIn(serverId, tokens)
            return signedOut()
        }
        val address = routes.addressOf(account.server) ?: return Result.failure(AudiobookshelfOutOfReachException())
        val answer = api.refresh(address, refreshToken)
        val renewed = answer.getOrElse { error ->
            if (!error.isUnauthorized()) return Result.failure(error)
            Logger.warn(TAG, "The server ended this sign-in")
            servers.endSignIn(serverId, tokens)
            return signedOut()
        }
        servers.renew(serverId, tokens, renewed)
        Logger.info(TAG, "Token renewed")
        return Result.success(renewed.accessToken)
    }

    private fun <T> signedOut(): Result<T> = Result.failure(AudiobookshelfSignedOutException())

    private fun Throwable?.isUnauthorized(): Boolean =
        this is AudiobookshelfHttpException && code == HTTP_UNAUTHORIZED

    private fun Throwable?.isOutOfReach(): Boolean =
        this is IOException && this !is AudiobookshelfHttpException && this !is AudiobookshelfSignedOutException
}
