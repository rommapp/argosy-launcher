package com.nendo.argosy.data.metadata

import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.model.LocalMetadataState

internal class FakeLocalMetadataStore(games: List<GameEntity> = emptyList()) : LocalMetadataStore {
    val games = games.associateBy { it.id }.toMutableMap()
    val hashWrites = mutableListOf<Long>()
    val metadataWrites = mutableListOf<Pair<Long, LocalMetadataUpdate>>()
    val replacingWrites = mutableListOf<Long>()
    val artWrites = mutableListOf<Pair<Long, LocalArt>>()
    val stateWrites = mutableListOf<Pair<Long, LocalMetadataState>>()
    val requeued = mutableListOf<List<LocalMetadataState>>()

    val writtenGameIds: Set<Long>
        get() = (hashWrites + metadataWrites.map { it.first } + artWrites.map { it.first } + stateWrites.map { it.first }).toSet()

    override suspend fun pendingIds(): List<Long> =
        games.values.filter { it.source == GameSource.LOCAL_ONLY && it.metadataState == LocalMetadataState.PENDING }
            .map { it.id }.sorted()

    override suspend fun rematchIds(): List<Long> =
        games.values.filter {
            it.source == GameSource.LOCAL_ONLY && it.hasFileOnDisk && it.metadataState != LocalMetadataState.MANUAL
        }.map { it.id }.sorted()

    override suspend fun game(gameId: Long): GameEntity? = games[gameId]

    override suspend fun requeue(states: List<LocalMetadataState>) {
        requeued += states
        games.replaceAll { _, game ->
            val requeue = game.source == GameSource.LOCAL_ONLY && game.hasFileOnDisk && game.metadataState in states
            if (requeue) game.copy(metadataState = LocalMetadataState.PENDING) else game
        }
    }

    override suspend fun writeHashes(gameId: Long, hashes: RomHashes) {
        hashWrites += gameId
    }

    override suspend fun writeMetadata(gameId: Long, update: LocalMetadataUpdate, replace: Boolean) {
        metadataWrites += gameId to update
        if (replace) replacingWrites += gameId
    }

    override suspend fun writeArt(gameId: Long, title: String, art: LocalArt) {
        artWrites += gameId to art
    }

    override suspend fun setState(gameId: Long, state: LocalMetadataState) {
        stateWrites += gameId to state
        games[gameId]?.let { games[gameId] = it.copy(metadataState = state) }
    }

    override suspend fun markManual(gameId: Long) {
        setState(gameId, LocalMetadataState.MANUAL)
    }
}

internal class FakeIgdbClient(
    var search: ProviderResult<List<IgdbGame>> = ProviderResult.NotFound,
    var details: ProviderResult<IgdbGame> = ProviderResult.NotFound,
    var searchByQuery: Map<String, ProviderResult<List<IgdbGame>>> = emptyMap()
) : IgdbClient {
    val queries = mutableListOf<String>()

    override suspend fun searchGames(
        credentials: IgdbCredentials,
        query: String,
        igdbPlatformId: Int?
    ): ProviderResult<List<IgdbGame>> {
        queries += query
        return searchByQuery[query] ?: search
    }

    override suspend fun game(credentials: IgdbCredentials, igdbId: Long): ProviderResult<IgdbGame> = details
}

internal class FakeHasheousClient(var result: ProviderResult<HasheousMatch> = ProviderResult.NotFound) : HasheousClient {
    override suspend fun lookup(hashes: RomHashes): ProviderResult<HasheousMatch> = result
}

internal class FakeRetroAchievementsLookup : RetroAchievementsLookup {
    override suspend fun gameIdForMd5(md5: String): ProviderResult<Long> = ProviderResult.NotFound
    override suspend fun gameArt(apiKey: String, raGameId: Long): ProviderResult<RaGameArt> = ProviderResult.NotFound
}

internal class FakeThumbnailProbe(var result: ProviderResult<Unit> = ProviderResult.NotFound) : ThumbnailProbe {
    override suspend fun exists(url: String): ProviderResult<Unit> = result
}

internal fun localGame(
    id: Long,
    title: String = "Chrono Trigger",
    source: GameSource = GameSource.LOCAL_ONLY,
    state: LocalMetadataState? = LocalMetadataState.PENDING,
    platformSlug: String = "snes",
    localPath: String? = "/nonexistent/roms/snes/Chrono Trigger (USA).sfc",
    hasFileOnDisk: Boolean = true
) = GameEntity(
    id = id,
    platformId = -1001,
    platformSlug = platformSlug,
    title = title,
    sortTitle = title.lowercase(),
    localPath = localPath,
    rommId = if (source == GameSource.LOCAL_ONLY) null else id,
    igdbId = null,
    source = source,
    hasFileOnDisk = hasFileOnDisk,
    metadataState = state
)

internal val IGDB_SETTINGS = MetadataProviderSettings(
    hasheousEnabled = true,
    libretroThumbnailsEnabled = false,
    igdb = IgdbCredentials("client", "secret"),
    raWebApiKey = null
)
