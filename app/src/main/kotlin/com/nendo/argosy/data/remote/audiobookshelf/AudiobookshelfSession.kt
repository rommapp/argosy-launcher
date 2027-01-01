package com.nendo.argosy.data.remote.audiobookshelf

import com.nendo.argosy.data.preferences.AudiobookshelfPreferencesRepository
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
 * Makes calls as the signed-in account and renews its token when the server stops accepting it.
 */
@Singleton
class AudiobookshelfSession @Inject constructor(
    private val preferences: AudiobookshelfPreferencesRepository,
    private val api: AudiobookshelfApiClient
) {
    private val renewal = Mutex()

    suspend fun itemCount(): Result<Int> {
        val libraries = call(api::libraryIds).getOrElse { return Result.failure(it) }
        val counts = libraries.map { id ->
            call { server, token -> api.itemCount(server, token, id) }.getOrElse { return Result.failure(it) }
        }
        return Result.success(counts.sum())
    }

    /**
     * Ends the sign-in on the server when it can be reached, and on this device either way.
     */
    suspend fun signOut() {
        val prefs = preferences.preferences.first()
        preferences.clearAccount()
        val server = prefs.serverUrl ?: return
        prefs.refreshToken?.let { api.logout(server, it) }
    }

    private suspend fun <T> call(block: suspend (serverUrl: String, accessToken: String) -> Result<T>): Result<T> {
        val prefs = preferences.preferences.first()
        val server = prefs.serverUrl
        val token = prefs.accessToken
        if (server.isNullOrBlank() || token.isNullOrBlank()) return Result.failure(AudiobookshelfSignedOutException())
        val answer = block(server, token)
        if (!answer.exceptionOrNull().isUnauthorized()) return answer
        val renewed = renewedToken(server, token).getOrElse { return Result.failure(it) }
        return block(server, renewed)
    }

    private suspend fun renewedToken(server: String, refused: String): Result<String> = renewal.withLock {
        val prefs = preferences.preferences.first()
        val current = prefs.accessToken
        if (prefs.serverUrl != server || current.isNullOrBlank()) {
            return Result.failure(AudiobookshelfSignedOutException())
        }
        if (current != refused) return Result.success(current)
        val refreshToken = prefs.refreshToken ?: return endSignIn()
        api.refresh(server, refreshToken).fold(
            onSuccess = { account ->
                preferences.setAccount(
                    username = account.username.ifBlank { prefs.username.orEmpty() },
                    accessToken = account.accessToken,
                    refreshToken = account.refreshToken ?: refreshToken
                )
                Logger.info(TAG, "Token renewed")
                Result.success(account.accessToken)
            },
            onFailure = { if (it.isUnauthorized()) endSignIn() else Result.failure(it) }
        )
    }

    private suspend fun endSignIn(): Result<String> {
        Logger.warn(TAG, "The server ended this sign-in")
        preferences.clearAccount()
        return Result.failure(AudiobookshelfSignedOutException())
    }

    private fun Throwable?.isUnauthorized(): Boolean =
        this is AudiobookshelfHttpException && code == HTTP_UNAUTHORIZED
}
