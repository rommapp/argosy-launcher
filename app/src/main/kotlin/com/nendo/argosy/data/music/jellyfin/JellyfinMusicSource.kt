package com.nendo.argosy.data.music.jellyfin

import com.nendo.argosy.data.music.library.MusicLibrarySource
import com.nendo.argosy.data.preferences.JellyfinPreferences
import com.nendo.argosy.data.preferences.JellyfinPreferencesRepository
import com.nendo.argosy.data.remote.jellyfin.COLLECTION_TYPE_MUSIC
import com.nendo.argosy.data.remote.jellyfin.ITEM_TYPE_AUDIO
import com.nendo.argosy.data.remote.jellyfin.ITEM_TYPE_MUSIC_ALBUM
import com.nendo.argosy.data.remote.jellyfin.ITEM_TYPE_MUSIC_ARTIST
import com.nendo.argosy.data.remote.jellyfin.ITEM_TYPE_PLAYLIST
import com.nendo.argosy.data.remote.jellyfin.JellyfinApiClient
import com.nendo.argosy.data.remote.jellyfin.JellyfinApiFactory
import com.nendo.argosy.data.remote.jellyfin.JellyfinConnectionManager
import com.nendo.argosy.data.remote.jellyfin.JellyfinConnectionState
import com.nendo.argosy.data.remote.jellyfin.JellyfinCreatePlaylistRequest
import com.nendo.argosy.data.remote.jellyfin.JellyfinItem
import com.nendo.argosy.data.remote.jellyfin.JellyfinResult
import com.nendo.argosy.data.remote.jellyfin.MEDIA_TYPE_AUDIO
import com.nendo.argosy.domain.model.MusicAlbum
import com.nendo.argosy.domain.model.MusicArt
import com.nendo.argosy.domain.model.MusicArtist
import com.nendo.argosy.domain.model.MusicPlaylist
import com.nendo.argosy.domain.model.MusicSourceKind
import com.nendo.argosy.domain.model.MusicTrack
import com.nendo.argosy.domain.model.MusicTrackSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private const val PAGE_SIZE = 500
private const val COVER_WIDTH = 600
private const val PRESENCE_TTL_MS = 60_000L
private const val COVER_CACHE_PREFIX = "jellyfin:cover:"
private const val ARTIST_CACHE_PREFIX = "jellyfin:artist:"
private const val CONTENT_TYPES = "$ITEM_TYPE_MUSIC_ALBUM,$ITEM_TYPE_AUDIO"

class JellyfinNotSignedInException : IllegalStateException("Jellyfin is not signed in")

/**
 * Jellyfin as a Music source, read from the signed-in user's music libraries only. Configured means
 * signed in with at least one music library holding an album or a track. An unreachable server keeps
 * the last answer for the same account, and an account never answered for counts as configured.
 * Every playlist the user can see is writable; a write the server refuses fails as any other
 * server error, since signing in again cannot grant a Jellyfin account more rights.
 */
@Singleton
class JellyfinMusicSource @Inject constructor(
    private val preferences: JellyfinPreferencesRepository,
    private val connectionManager: JellyfinConnectionManager,
    private val apiClient: JellyfinApiClient
) : MusicLibrarySource {

    override val kind: MusicSourceKind = MusicSourceKind.JELLYFIN

    private val presenceLock = Mutex()

    @Volatile
    private var presence: MusicPresence? = null

    override val catalogChanges: Flow<Unit> = connectionManager.connectionState
        .map { it is JellyfinConnectionState.Connected }
        .distinctUntilChanged()
        .drop(1)
        .filter { it }
        .onEach { presence = null }
        .map { }

    override suspend fun isConfigured(): Boolean {
        val prefs = preferences.preferences.first()
        if (!prefs.isSignedIn) return false
        return musicPresence(prefs.accountKey()).hasMusic
    }

    override suspend fun albums(): Result<List<MusicAlbum>> = withMusicViews { userId, views ->
        views.flatMap { pagedItems(userId, it, ITEM_TYPE_MUSIC_ALBUM) }
            .distinctBy { it.id }
            .map { it.toMusicAlbum(cover(it)) }
    }

    override suspend fun artists(): Result<List<MusicArtist>> = withMusicViews { userId, views ->
        views.flatMap { pagedItems(userId, it, ITEM_TYPE_MUSIC_ARTIST) }
            .distinctBy { it.id }
            .map { it.toMusicArtist(artistPhoto(it)) }
    }

    override suspend fun playlists(): Result<List<MusicPlaylist>> = withUser { userId ->
        pagedItems(userId, null, ITEM_TYPE_PLAYLIST)
            .filter { it.mediaType == MEDIA_TYPE_AUDIO }
            .map { it.toMusicPlaylist(cover(it)) }
    }

    override suspend fun albumTracks(albumId: String): Result<List<MusicTrack>> = withUser { userId ->
        pagedItems(userId, albumId, ITEM_TYPE_AUDIO).inAlbumOrder().map { it.toMusicTrack(cover(it)) }
    }

    override suspend fun playlistTracks(playlistId: String): Result<List<MusicTrack>> = withUser { userId ->
        audioEntries(userId, playlistId).map { it.toMusicTrack(cover(it)) }
    }

    override suspend fun addToPlaylist(playlistId: String, trackIds: List<String>): Result<Unit> =
        withUser { userId ->
            if (trackIds.isNotEmpty()) apiClient.addToPlaylist(playlistId, trackIds, userId).orThrow()
        }

    override suspend fun createPlaylist(name: String, trackIds: List<String>): Result<MusicPlaylist> =
        withUser { userId ->
            val created = apiClient.createPlaylist(JellyfinCreatePlaylistRequest(name, trackIds, userId))
                .orThrow()
            MusicPlaylist(
                key = jellyfinKey("playlist", created.id),
                source = kind,
                id = created.id,
                name = name,
                trackCount = trackIds.size,
                durationSec = 0,
                art = null,
                writable = true
            )
        }

    override suspend fun renamePlaylist(playlistId: String, name: String): Result<Unit> =
        withUser { apiClient.renamePlaylist(playlistId, name).orThrow() }

    override suspend fun deletePlaylist(playlistId: String): Result<Unit> =
        withUser { apiClient.deleteItem(playlistId).orThrow() }

    override suspend fun removeFromPlaylist(playlistId: String, entryIndex: Int, trackId: String): Result<Unit> =
        withUser { userId ->
            val entry = audioEntries(userId, playlistId).getOrNull(entryIndex)?.takeIf { it.id == trackId }
                ?: throw IOException("Playlist entry $entryIndex no longer holds the track")
            val entryId = entry.playlistItemId?.takeIf { it.isNotBlank() }
                ?: throw IOException("Playlist entry $entryIndex has no entry id")
            apiClient.removeFromPlaylist(playlistId, listOf(entryId)).orThrow()
        }

    override suspend fun streamSource(track: MusicTrack): MusicTrackSource.Remote? {
        if (track.source != kind) return null
        val prefs = preferences.preferences.first()
        val token = prefs.accessToken?.takeIf { it.isNotBlank() } ?: return null
        val baseUrl = apiClient.baseUrl.takeIf { it.isNotBlank() } ?: return null
        val authorization = JellyfinApiFactory.buildAuthorizationHeader(
            deviceId = connectionManager.getDeviceId() ?: prefs.deviceId.orEmpty(),
            deviceName = connectionManager.getDeviceName(),
            token = token
        )
        return MusicTrackSource.Remote(
            url = "$baseUrl/Audio/${track.id}/stream?static=true",
            headers = mapOf(AUTHORIZATION_HEADER to authorization)
        )
    }

    private suspend fun musicPresence(account: String): MusicPresence = presenceLock.withLock {
        val now = System.currentTimeMillis()
        val cached = presence?.takeIf { it.account == account && it.viewIds != null }
        if (cached != null && now - cached.checkedAt < PRESENCE_TTL_MS) return@withLock cached
        val checked = checkPresence(account, now)
        val kept = if (checked.viewIds == null && cached != null) cached else checked
        presence = kept
        kept
    }

    private suspend fun checkPresence(account: String, now: Long): MusicPresence {
        val unknown = MusicPresence(account, viewIds = null, hasMusic = true, checkedAt = now)
        val userId = apiClient.currentUserId() ?: return unknown
        val views = when (val result = apiClient.getUserViews(userId)) {
            is JellyfinResult.Success -> result.data.items
            is JellyfinResult.Error -> return unknown
        }
        val musicViews = views.filter { it.collectionType == COLLECTION_TYPE_MUSIC }.map { it.id }
        val filled = musicViews.filter { view -> hasContent(userId, view) ?: return unknown }
        return MusicPresence(account, viewIds = filled, hasMusic = filled.isNotEmpty(), checkedAt = now)
    }

    private suspend fun hasContent(userId: String, viewId: String): Boolean? {
        val params = apiClient.buildItemQueryParams(
            userId = userId,
            parentId = viewId,
            includeItemTypes = CONTENT_TYPES,
            limit = 1,
            fields = JellyfinApiClient.MUSIC_FIELDS
        )
        return when (val result = apiClient.getItems(params)) {
            is JellyfinResult.Success -> result.data.items.isNotEmpty() || (result.data.totalRecordCount ?: 0) > 0
            is JellyfinResult.Error -> null
        }
    }

    private suspend fun pagedItems(userId: String, parentId: String?, itemType: String): List<JellyfinItem> {
        val items = LinkedHashMap<String, JellyfinItem>()
        var startIndex = 0
        while (true) {
            val params = apiClient.buildItemQueryParams(
                userId = userId,
                parentId = parentId,
                includeItemTypes = itemType,
                startIndex = startIndex,
                limit = PAGE_SIZE,
                fields = JellyfinApiClient.MUSIC_FIELDS
            )
            val page = apiClient.getItems(params).orThrow().items
            val before = items.size
            page.forEach { items.putIfAbsent(it.id, it) }
            if (page.size < PAGE_SIZE || items.size == before) break
            startIndex += page.size
        }
        return items.values.toList()
    }

    private suspend fun audioEntries(userId: String, playlistId: String): List<JellyfinItem> =
        apiClient.getPlaylistItems(playlistId, userId).orThrow().items
            .filter { it.type == ITEM_TYPE_AUDIO }

    private suspend fun <T> withUser(block: suspend (userId: String) -> T): Result<T> {
        if (!preferences.preferences.first().isSignedIn) return Result.failure(JellyfinNotSignedInException())
        val userId = apiClient.currentUserId() ?: return Result.failure(JellyfinNotSignedInException())
        return runCatchingIo { block(userId) }
    }

    private suspend fun <T> withMusicViews(block: suspend (userId: String, views: List<String>) -> T): Result<T> {
        val prefs = preferences.preferences.first()
        if (!prefs.isSignedIn) return Result.failure(JellyfinNotSignedInException())
        val userId = apiClient.currentUserId() ?: return Result.failure(JellyfinNotSignedInException())
        val views = musicPresence(prefs.accountKey()).viewIds
            ?: return Result.failure(IOException("Jellyfin music libraries unavailable"))
        return runCatchingIo { block(userId, views) }
    }

    private suspend fun <T> runCatchingIo(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun <T> JellyfinResult<T>.orThrow(): T = when (this) {
        is JellyfinResult.Success -> data
        is JellyfinResult.Error -> throw IOException(message)
    }

    private fun cover(item: JellyfinItem): MusicArt? {
        val ownTag = item.primaryImageTag?.takeIf { it.isNotBlank() }
        val albumId = item.albumId?.takeIf { it.isNotBlank() }
        val albumTag = item.albumPrimaryImageTag?.takeIf { it.isNotBlank() }
        val (imageId, tag) = when {
            ownTag != null -> item.id to ownTag
            albumId != null && albumTag != null -> albumId to albumTag
            else -> return null
        }
        return MusicArt.Remote(
            url = apiClient.buildImageUrl(imageId, tag = tag, maxWidth = COVER_WIDTH),
            cacheKey = "$COVER_CACHE_PREFIX$imageId:$tag"
        )
    }

    private fun artistPhoto(item: JellyfinItem): MusicArt? {
        val tag = item.primaryImageTag?.takeIf { it.isNotBlank() } ?: return null
        return MusicArt.Remote(
            url = apiClient.buildImageUrl(item.id, tag = tag, maxWidth = COVER_WIDTH),
            cacheKey = "$ARTIST_CACHE_PREFIX${item.id}:$tag"
        )
    }

    private fun JellyfinPreferences.accountKey(): String = "${userId.orEmpty()}@${serverUrl.orEmpty()}"

    private class MusicPresence(
        val account: String,
        val viewIds: List<String>?,
        val hasMusic: Boolean,
        val checkedAt: Long
    )

    private companion object {
        const val AUTHORIZATION_HEADER = "Authorization"
    }
}
