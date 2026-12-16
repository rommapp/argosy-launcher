package com.nendo.argosy.data.repository

import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.remote.ra.RAWebClient
import com.nendo.argosy.data.remote.ra.RAWebCredentials
import com.nendo.argosy.data.remote.ra.RAWebResult
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

enum class RAWebApiKeyCheck { SAVED, REJECTED, UNREACHABLE, EMPTY }

@Singleton
class RAWebApiKeyRepository @Inject constructor(
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val webClient: RAWebClient,
    private val keyHealth: RAWebKeyHealth
) {
    suspend fun storedKey(): String? =
        syncPreferencesRepository.preferences.first().raWebApiKey?.takeIf { it.isNotBlank() }

    suspend fun validateAndSave(candidate: String): RAWebApiKeyCheck {
        val key = candidate.trim()
        if (key.isEmpty()) return RAWebApiKeyCheck.EMPTY
        val username = syncPreferencesRepository.preferences.first().raUsername?.takeIf { it.isNotBlank() }
        val result = if (username != null) {
            webClient.userSummary(RAWebCredentials(username, key))
        } else {
            webClient.game(key, KEY_CHECK_GAME_ID)
        }
        keyHealth.record(key, result)
        return when (result) {
            is RAWebResult.Success -> {
                syncPreferencesRepository.setRAWebApiKey(key)
                webClient.clearCache()
                RAWebApiKeyCheck.SAVED
            }
            is RAWebResult.Rejected -> RAWebApiKeyCheck.REJECTED
            is RAWebResult.Failed -> RAWebApiKeyCheck.UNREACHABLE
        }
    }

    suspend fun clear() {
        syncPreferencesRepository.setRAWebApiKey(null)
        webClient.clearCache()
    }

    companion object {
        const val VISIBLE_SUFFIX_LENGTH = 4
        private const val KEY_CHECK_GAME_ID = 1L

        fun lastCharsOf(key: String?): String? =
            key?.trim()?.takeIf { it.length > VISIBLE_SUFFIX_LENGTH }?.takeLast(VISIBLE_SUFFIX_LENGTH)
    }
}
