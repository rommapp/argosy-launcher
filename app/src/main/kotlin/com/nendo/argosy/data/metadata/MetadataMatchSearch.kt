package com.nendo.argosy.data.metadata

import com.nendo.argosy.data.model.GameSource
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MetadataMatchSearch @Inject constructor(
    private val store: LocalMetadataStore,
    private val igdb: IgdbClient,
    private val settingsSource: MetadataProviderSettingsSource
) {
    /**
     * IGDB games matching [query] on [gameId]'s platform. [MetadataSearchResult.NotConfigured]
     * covers missing credentials and credentials Twitch refuses; a blank query or no hit is an
     * empty [MetadataSearchResult.Found].
     */
    suspend fun search(gameId: Long, query: String): MetadataSearchResult {
        val credentials = settingsSource.read().igdb ?: return MetadataSearchResult.NotConfigured
        val game = store.game(gameId) ?: return MetadataSearchResult.Failed
        return when (val result = igdb.searchGames(credentials, query, IgdbPlatforms.idFor(game.platformSlug))) {
            is ProviderResult.Found -> MetadataSearchResult.Found(
                result.value.map { MetadataMatchCandidate(it.id, it.name, it.releaseYear, it.coverUrl) }
            )
            ProviderResult.NotFound -> MetadataSearchResult.Found(emptyList())
            ProviderResult.Unauthorized -> MetadataSearchResult.NotConfigured
            ProviderResult.NetworkError -> MetadataSearchResult.Failed
        }
    }

    /**
     * Writes IGDB game [igdbId] onto local game [gameId] and marks it
     * [com.nendo.argosy.data.model.LocalMetadataState.MANUAL], so the chain never rewrites it.
     * A game RomM owns is never written and reports [MetadataApplyResult.Failed].
     */
    suspend fun applyMatch(gameId: Long, igdbId: Long): MetadataApplyResult {
        val credentials = settingsSource.read().igdb ?: return MetadataApplyResult.NotConfigured
        val game = store.game(gameId)?.takeIf { it.source == GameSource.LOCAL_ONLY }
            ?: return MetadataApplyResult.Failed
        val details = when (val result = igdb.game(credentials, igdbId)) {
            is ProviderResult.Found -> result.value
            ProviderResult.Unauthorized -> return MetadataApplyResult.NotConfigured
            ProviderResult.NotFound, ProviderResult.NetworkError -> return MetadataApplyResult.Failed
        }
        store.markManual(game.id)
        store.writeMetadata(game.id, LocalMetadataUpdate.fromIgdb(details), replace = true)
        store.writeArt(game.id, details.name, LocalArt.fromIgdb(details))
        return MetadataApplyResult.Applied
    }
}
