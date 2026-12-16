package com.nendo.argosy.ui.screens.setup

import com.nendo.argosy.data.metadata.IgdbCredentialResult
import com.nendo.argosy.data.metadata.IgdbCredentialVerifier
import com.nendo.argosy.data.preferences.MetadataProviderPreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.repository.RAWebApiKeyCheck
import com.nendo.argosy.data.repository.RAWebApiKeyRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * The metadata providers page: the typed IGDB credentials and RetroAchievements key, checked
 * against their services before they are stored.
 */
class SetupProvidersDelegate @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    private val providerPrefs: MetadataProviderPreferencesRepository,
    private val verifier: IgdbCredentialVerifier,
    private val raKeys: RAWebApiKeyRepository
) {
    private val _state = MutableStateFlow(SetupProvidersState())
    val state: StateFlow<SetupProvidersState> = _state.asStateFlow()

    internal var ioDispatcher: CoroutineDispatcher = Dispatchers.IO
    private lateinit var scope: CoroutineScope
    private var prefilled = false

    fun bind(scope: CoroutineScope) {
        this.scope = scope
    }

    fun enter() {
        if (prefilled) return
        prefilled = true
        scope.launch {
            val prefs = preferencesRepository.userPreferences.first()
            _state.update {
                it.copy(
                    igdbClientId = it.igdbClientId.ifEmpty { prefs.metadataProviders.igdbClientId.orEmpty() },
                    igdbSecret = it.igdbSecret.ifEmpty { prefs.metadataProviders.igdbClientSecret.orEmpty() },
                    raWebApiKey = it.raWebApiKey.ifEmpty { prefs.sync.raWebApiKey.orEmpty() }
                )
            }
        }
    }

    fun setValue(field: ProviderField, text: String) {
        _state.update {
            when (field) {
                ProviderField.IGDB_CLIENT_ID -> it.copy(igdbClientId = text, error = null)
                ProviderField.IGDB_SECRET -> it.copy(igdbSecret = text, error = null)
                ProviderField.RA_WEB_API_KEY -> it.copy(raWebApiKey = text, error = null)
            }
        }
    }

    /**
     * Checks and stores what the page holds. False, with [SetupProvidersState.error] set, when a
     * filled credential was refused or could not be checked; empty fields always pass.
     */
    suspend fun confirm(): Boolean {
        val typed = _state.value
        if (typed.checking) return false
        val clientId = typed.igdbClientId.trim()
        val secret = typed.igdbSecret.trim()
        val raKey = typed.raWebApiKey.trim()
        if (clientId.isEmpty() != secret.isEmpty()) return fail(ProvidersError.IGDB_INCOMPLETE)
        _state.update { it.copy(checking = true, error = null) }
        try {
            igdbError(clientId, secret)?.let { return fail(it) }
            raError(raKey)?.let { return fail(it) }
        } finally {
            _state.update { it.copy(checking = false) }
        }
        return true
    }

    private suspend fun igdbError(clientId: String, secret: String): ProvidersError? {
        if (clientId.isEmpty()) {
            providerPrefs.setIgdbCredentials(null, null)
            return null
        }
        return when (withContext(ioDispatcher) { verifier.verify(clientId, secret) }) {
            IgdbCredentialResult.Valid -> {
                providerPrefs.setIgdbCredentials(clientId, secret)
                null
            }
            IgdbCredentialResult.Invalid -> ProvidersError.IGDB_INVALID
            IgdbCredentialResult.NetworkError -> ProvidersError.IGDB_UNREACHABLE
        }
    }

    private suspend fun raError(raKey: String): ProvidersError? {
        val stored = raKeys.storedKey()
        if (raKey.isEmpty()) {
            if (stored != null) raKeys.clear()
            return null
        }
        if (raKey == stored) return null
        return when (withContext(ioDispatcher) { raKeys.validateAndSave(raKey) }) {
            RAWebApiKeyCheck.SAVED -> null
            RAWebApiKeyCheck.REJECTED, RAWebApiKeyCheck.EMPTY -> ProvidersError.RA_REJECTED
            RAWebApiKeyCheck.UNREACHABLE -> ProvidersError.RA_UNREACHABLE
        }
    }

    private fun fail(error: ProvidersError): Boolean {
        _state.update { it.copy(error = error) }
        return false
    }
}
