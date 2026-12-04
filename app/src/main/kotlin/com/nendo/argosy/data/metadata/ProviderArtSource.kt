package com.nendo.argosy.data.metadata

import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.ArtProvider
import com.nendo.argosy.data.model.ArtSlot
import com.nendo.argosy.data.model.ServerArt
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Art picker options from IGDB, RetroAchievements and libretro-thumbnails for any game, RomM's
 * included. A provider without credentials, switched off, or failing contributes nothing.
 */
@Singleton
class ProviderArtSource @Inject constructor(
    private val store: LocalMetadataStore,
    private val igdb: IgdbClient,
    private val retroAchievements: RetroAchievementsLookup,
    private val thumbnailProbe: ThumbnailProbe,
    private val settingsSource: MetadataProviderSettingsSource
) {
    suspend fun artFor(gameId: Long, slot: ArtSlot): List<ServerArt> {
        if (slot != ArtSlot.COVER && slot != ArtSlot.BACKGROUND) return emptyList()
        val game = store.game(gameId) ?: return emptyList()
        val settings = settingsSource.read()
        return (igdbArt(game, slot, settings) + raArt(game, slot, settings) + libretroArt(game, slot, settings))
            .distinctBy { it.url }
    }

    private suspend fun igdbArt(game: GameEntity, slot: ArtSlot, settings: MetadataProviderSettings): List<ServerArt> {
        val credentials = settings.igdb ?: return emptyList()
        val igdbId = game.igdbId ?: return emptyList()
        val details = (igdb.game(credentials, igdbId) as? ProviderResult.Found)?.value ?: return emptyList()
        val urls = when (slot) {
            ArtSlot.COVER -> listOfNotNull(details.coverUrl)
            else -> details.artworkUrls + details.screenshotUrls
        }
        return urls.map { ServerArt(it, ArtProvider.IGDB) }
    }

    private suspend fun raArt(game: GameEntity, slot: ArtSlot, settings: MetadataProviderSettings): List<ServerArt> {
        val apiKey = settings.raWebApiKey ?: return emptyList()
        val raId = game.effectiveRaId ?: return emptyList()
        val art = (retroAchievements.gameArt(apiKey, raId) as? ProviderResult.Found)?.value ?: return emptyList()
        val urls = when (slot) {
            ArtSlot.COVER -> listOfNotNull(art.boxArtUrl)
            else -> listOfNotNull(art.titleUrl, art.inGameUrl)
        }
        return urls.map { ServerArt(it, ArtProvider.RETROACHIEVEMENTS) }
    }

    private suspend fun libretroArt(game: GameEntity, slot: ArtSlot, settings: MetadataProviderSettings): List<ServerArt> {
        if (!settings.libretroThumbnailsEnabled) return emptyList()
        val kinds = when (slot) {
            ArtSlot.COVER -> listOf(LibretroThumbnailKind.BOXART)
            else -> listOf(LibretroThumbnailKind.TITLE, LibretroThumbnailKind.SNAP)
        }
        val names = listOfNotNull(
            game.rommFileName?.substringBeforeLast('.'),
            game.localPath?.let { File(it).nameWithoutExtension },
            game.title
        ).distinct()
        val urls = names.flatMap { name ->
            kinds.mapNotNull { kind -> LibretroThumbnails.url(game.platformSlug, name, kind) }
        }.distinct()
        return urls.filter { thumbnailProbe.exists(it) is ProviderResult.Found }
            .map { ServerArt(it, ArtProvider.LIBRETRO_THUMBNAILS) }
    }
}
