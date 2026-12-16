package com.nendo.argosy.data.metadata

import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MetadataProviderSettingsSource @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository
) {
    suspend fun read(): MetadataProviderSettings = preferencesRepository.userPreferences.first().toProviderSettings()

    companion object {
        fun UserPreferences.toProviderSettings(): MetadataProviderSettings {
            val clientId = metadataProviders.igdbClientId?.trim()?.takeIf { it.isNotEmpty() }
            val secret = metadataProviders.igdbClientSecret?.trim()?.takeIf { it.isNotEmpty() }
            return MetadataProviderSettings(
                hasheousEnabled = metadataProviders.hasheousEnabled,
                libretroThumbnailsEnabled = metadataProviders.libretroThumbnailsEnabled,
                igdb = if (clientId != null && secret != null) IgdbCredentials(clientId, secret) else null,
                raWebApiKey = sync.raWebApiKey?.trim()?.takeIf { it.isNotEmpty() }
            )
        }
    }
}
