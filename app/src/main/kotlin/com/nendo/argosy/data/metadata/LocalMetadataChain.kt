package com.nendo.argosy.data.metadata

import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.model.LocalMetadataState
import com.nendo.argosy.data.scanner.RomTitles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Identifies one local game and writes what the providers know about it: hashes, then Hasheous,
 * RetroAchievements, the title id resolver and an IGDB name search, with libretro-thumbnails
 * box art when IGDB gave no cover. Every network answer is gathered before anything but the
 * hashes is written, so a network failure writes no metadata and leaves the game
 * [LocalMetadataState.PENDING].
 */
@Singleton
class LocalMetadataChain internal constructor(
    private val store: LocalMetadataStore,
    private val hasheous: HasheousClient,
    private val igdb: IgdbClient,
    private val retroAchievements: RetroAchievementsLookup,
    private val thumbnailProbe: ThumbnailProbe,
    private val titleIdResolver: TitleIdResolver,
    private val fileDispatcher: CoroutineDispatcher
) {
    @Inject constructor(
        store: LocalMetadataStore,
        hasheous: HasheousClient,
        igdb: IgdbClient,
        retroAchievements: RetroAchievementsLookup,
        thumbnailProbe: ThumbnailProbe,
        titleIdResolver: TitleIdResolver
    ) : this(store, hasheous, igdb, retroAchievements, thumbnailProbe, titleIdResolver, Dispatchers.IO)

    private class NetworkFailure : Exception()

    /**
     * Runs the chain for [gameId] and returns the state it stored, or null when the game is not
     * one the chain may write. Every field this run found replaces the stored one; a field it did
     * not find keeps its stored value. With [rematch] a game that was matched before and finds no
     * match now keeps its data and state untouched, and a game that stays unmatched takes its
     * title from the cleaned file name.
     */
    suspend fun enrich(
        gameId: Long,
        settings: MetadataProviderSettings,
        rematch: Boolean = false
    ): LocalMetadataState? {
        val game = store.game(gameId) ?: return null
        if (!game.isChainWritable()) return null
        return try {
            identify(game, settings, rematch)
        } catch (e: NetworkFailure) {
            game.metadataState.takeIf { rematch && it in MATCHED } ?: LocalMetadataState.PENDING
        }
    }

    private suspend fun identify(
        game: GameEntity,
        settings: MetadataProviderSettings,
        rematch: Boolean
    ): LocalMetadataState {
        val file = game.localPath?.let(::File)
        val route = withContext(fileDispatcher) { RomFingerprint.routeFor(game.platformSlug, file) }
        val hashes = withContext(fileDispatcher) { RomFingerprint.hashesFor(route, file) }
        hashes?.let { store.writeHashes(game.id, it) }

        val hashMatch = hashes?.takeIf { settings.hasheousEnabled }?.let { lookupHasheous(it) }
        val raId = hashMatch?.raId ?: raIdByHash(game, route, hashes, settings)
        var state: LocalMetadataState? =
            if (hashMatch != null || raId != null) LocalMetadataState.MATCHED_HASH else null

        var igdbId = hashMatch?.igdbId
        if (igdbId == null && route == IdentificationRoute.DISC_OR_MODERN) {
            igdbId = resolveTitleId(game)
            if (igdbId != null && state == null) state = LocalMetadataState.MATCHED_TITLE_ID
        }

        val credentials = settings.igdb
        val details: IgdbGame? = when {
            credentials == null -> null
            igdbId != null -> gameDetails(credentials, igdbId)
            else -> searchByName(
                credentials,
                hashMatch?.name?.let { RomTitles.clean(it) } ?: nameQuery(game, file),
                game.platformSlug
            )
        }
        if (igdbId == null && details != null) {
            igdbId = details.id
            if (state == null) state = LocalMetadataState.MATCHED_NAME
        }

        val thumbnail = if (details?.coverUrl == null) thumbnailFor(game, file, hashMatch, settings) else null

        val update = (details?.let(LocalMetadataUpdate::fromIgdb) ?: LocalMetadataUpdate(
            title = hashMatch?.name?.let { RomTitles.clean(it) }
        )).copy(
            igdbId = igdbId,
            raId = raId,
            hasheousId = hashMatch?.hasheousId
        )
        val art = details?.let(LocalArt::fromIgdb) ?: LocalArt()
        val finalArt = if (thumbnail != null && art.coverUrls.isEmpty()) art.copy(coverUrls = listOf(thumbnail)) else art
        val finalState = state ?: LocalMetadataState.NO_MATCH

        val previous = game.metadataState
        if (rematch && finalState == LocalMetadataState.NO_MATCH && previous != null && previous in MATCHED) {
            return previous
        }
        val written = if (rematch && finalState == LocalMetadataState.NO_MATCH) {
            update.copy(title = nameQuery(game, file))
        } else {
            update
        }
        store.writeMetadata(game.id, written, replace = false)
        store.writeArt(game.id, written.title ?: game.title, finalArt)
        store.setState(game.id, finalState)
        return finalState
    }

    private suspend fun lookupHasheous(hashes: RomHashes): HasheousMatch? = when (val result = hasheous.lookup(hashes)) {
        is ProviderResult.Found -> result.value
        ProviderResult.NotFound, ProviderResult.Unauthorized -> null
        ProviderResult.NetworkError -> throw NetworkFailure()
    }

    private suspend fun raIdByHash(
        game: GameEntity,
        route: IdentificationRoute,
        hashes: RomHashes?,
        settings: MetadataProviderSettings
    ): Long? {
        if (settings.raWebApiKey == null || route != IdentificationRoute.CARTRIDGE) return null
        if (!RaWholeFileHash.applies(game.platformSlug)) return null
        val md5 = hashes?.md5 ?: return null
        return when (val result = retroAchievements.gameIdForMd5(md5)) {
            is ProviderResult.Found -> result.value
            ProviderResult.NotFound, ProviderResult.Unauthorized -> null
            ProviderResult.NetworkError -> throw NetworkFailure()
        }
    }

    private suspend fun resolveTitleId(game: GameEntity): Long? {
        val titleId = game.titleId?.takeIf { it.isNotBlank() } ?: return null
        return try {
            titleIdResolver.resolve(game.platformSlug, titleId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw NetworkFailure()
        }
    }

    private suspend fun searchByName(credentials: IgdbCredentials, query: String, platformSlug: String): IgdbGame? {
        val compact = query.filterNot { it.isWhitespace() }
        return searchOnce(credentials, query, platformSlug)
            ?: compact.takeIf { it.length < query.trim().length }?.let { searchOnce(credentials, it, platformSlug) }
    }

    private suspend fun searchOnce(credentials: IgdbCredentials, query: String, platformSlug: String): IgdbGame? =
        when (val result = igdb.searchGames(credentials, query, IgdbPlatforms.idFor(platformSlug))) {
            is ProviderResult.Found -> TitleMatching.bestMatch(query, result.value)
            ProviderResult.NotFound, ProviderResult.Unauthorized -> null
            ProviderResult.NetworkError -> throw NetworkFailure()
        }

    private suspend fun gameDetails(credentials: IgdbCredentials, igdbId: Long): IgdbGame? =
        when (val result = igdb.game(credentials, igdbId)) {
            is ProviderResult.Found -> result.value
            ProviderResult.NotFound, ProviderResult.Unauthorized -> null
            ProviderResult.NetworkError -> throw NetworkFailure()
        }

    private suspend fun thumbnailFor(
        game: GameEntity,
        file: File?,
        hashMatch: HasheousMatch?,
        settings: MetadataProviderSettings
    ): String? {
        if (!settings.libretroThumbnailsEnabled) return null
        val name = hashMatch?.signatureName ?: file?.nameWithoutExtension ?: return null
        val url = LibretroThumbnails.url(game.platformSlug, name, LibretroThumbnailKind.BOXART) ?: return null
        return when (thumbnailProbe.exists(url)) {
            is ProviderResult.Found -> url
            ProviderResult.NotFound, ProviderResult.Unauthorized -> null
            ProviderResult.NetworkError -> throw NetworkFailure()
        }
    }

    private fun nameQuery(game: GameEntity, file: File?): String =
        RomTitles.clean(file?.nameWithoutExtension ?: game.title, game.platformSlug)

    companion object {
        private val MATCHED = setOf(
            LocalMetadataState.MATCHED_HASH,
            LocalMetadataState.MATCHED_TITLE_ID,
            LocalMetadataState.MATCHED_NAME
        )

        fun GameEntity.isChainWritable(): Boolean =
            source == GameSource.LOCAL_ONLY && metadataState != LocalMetadataState.MANUAL
    }
}

object TitleMatching {
    private val LEADING_ARTICLE = Regex("^(the|a|an)\\s+")
    private val TRAILING_ARTICLE = Regex(",\\s*(the|a|an)$")
    private val WORD_SEPARATOR = Regex("[^\\p{L}\\p{N}]+")
    private const val MIN_PREFIX_WORDS = 4

    private fun words(title: String): List<String> =
        title.lowercase()
            .replace("&", " and ")
            .trim()
            .replace(TRAILING_ARTICLE, "")
            .trim()
            .replace(LEADING_ARTICLE, "")
            .split(WORD_SEPARATOR)
            .filter { it.isNotEmpty() }

    fun normalize(title: String): String = words(title).joinToString("")

    /**
     * The candidate whose title or alternative name matches [query], tried in order: the same
     * normalized text, then the same words in any order, then a title that extends the other by
     * whole words from a shorter side of at least four words. The last rule accepts only when
     * exactly one candidate qualifies. Null when nothing matches.
     */
    fun bestMatch(query: String, candidates: List<IgdbGame>): IgdbGame? {
        val wanted = words(query)
        if (wanted.isEmpty()) return null
        val joined = wanted.joinToString("")
        val sorted = wanted.sorted()
        return firstByTitles(candidates) { it.joinToString("") == joined }
            ?: firstByTitles(candidates) { it.sorted() == sorted }
            ?: candidates.filter { candidate -> candidate.titles().any { extendsByWords(wanted, words(it)) } }
                .singleOrNull()
    }

    private fun IgdbGame.titles(): List<String> = listOf(name) + alternativeNames

    private fun firstByTitles(candidates: List<IgdbGame>, accept: (List<String>) -> Boolean): IgdbGame? =
        candidates.firstOrNull { accept(words(it.name)) }
            ?: candidates.firstOrNull { candidate -> candidate.alternativeNames.any { accept(words(it)) } }

    private fun extendsByWords(a: List<String>, b: List<String>): Boolean {
        val (shorter, longer) = if (a.size <= b.size) a to b else b to a
        return shorter.size >= MIN_PREFIX_WORDS &&
            shorter.size < longer.size &&
            longer.subList(0, shorter.size) == shorter
    }
}
