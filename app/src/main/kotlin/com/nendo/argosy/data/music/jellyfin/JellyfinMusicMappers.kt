package com.nendo.argosy.data.music.jellyfin

import com.nendo.argosy.data.remote.jellyfin.JellyfinItem
import com.nendo.argosy.data.remote.jellyfin.JellyfinNameId
import com.nendo.argosy.data.remote.jellyfin.TICKS_PER_SECOND
import com.nendo.argosy.domain.model.MusicAlbum
import com.nendo.argosy.domain.model.MusicArt
import com.nendo.argosy.domain.model.MusicArtist
import com.nendo.argosy.domain.model.MusicPlaylist
import com.nendo.argosy.domain.model.MusicSourceKind
import com.nendo.argosy.domain.model.MusicTrack
import com.nendo.argosy.domain.music.CreditSplitter
import com.nendo.argosy.domain.music.MusicKeys

private const val KEY_PREFIX = "jellyfin:"
private const val CREDIT_SEPARATOR = ", "

internal fun jellyfinKey(kind: String, id: String): String = "$KEY_PREFIX$kind:$id"

internal fun JellyfinItem.toMusicAlbum(art: MusicArt?): MusicAlbum {
    val albumArtistNames = albumArtists.names()
    val credit = albumArtistNames.joinToString(CREDIT_SEPARATOR).ifEmpty { null }
        ?: albumArtist?.takeIf { it.isNotBlank() }
    return MusicAlbum(
        key = MusicKeys.albumKey(MusicSourceKind.JELLYFIN.token, id),
        source = MusicSourceKind.JELLYFIN,
        id = id,
        title = name.orEmpty(),
        artist = credit,
        artistId = albumArtists.orEmpty().firstNotNullOfOrNull { it.id?.takeIf(String::isNotBlank) },
        year = productionYear?.takeIf { it > 0 },
        genre = genres.orEmpty().firstOrNull { it.isNotBlank() },
        trackCount = childCount ?: 0,
        durationSec = runTimeTicks.wholeSeconds() ?: 0,
        art = art,
        playCount = userData?.playCount ?: 0,
        downloaded = false,
        credits = albumArtistNames.ifEmpty { CreditSplitter.split(credit) }
    )
}

internal fun JellyfinItem.toMusicTrack(art: MusicArt?): MusicTrack = MusicTrack(
    key = MusicKeys.trackKey(MusicSourceKind.JELLYFIN.token, id),
    source = MusicSourceKind.JELLYFIN,
    id = id,
    title = name.orEmpty(),
    artist = artistItems.names().joinToString(CREDIT_SEPARATOR).ifEmpty { null }
        ?: albumArtist?.takeIf { it.isNotBlank() },
    album = album?.takeIf { it.isNotBlank() },
    albumId = albumId?.takeIf { it.isNotBlank() },
    trackNumber = indexNumber?.takeIf { it > 0 },
    durationSec = runTimeTicks.wholeSeconds(),
    year = productionYear?.takeIf { it > 0 },
    genre = genres.orEmpty().firstOrNull { it.isNotBlank() },
    art = art,
    downloadedPath = null
)

internal fun JellyfinItem.toMusicArtist(photo: MusicArt?): MusicArtist = MusicArtist(
    key = jellyfinKey("artist", id),
    source = MusicSourceKind.JELLYFIN,
    id = id,
    name = name.orEmpty(),
    albumCount = childCount ?: 0,
    photo = photo
)

internal fun JellyfinItem.toMusicPlaylist(art: MusicArt?): MusicPlaylist = MusicPlaylist(
    key = jellyfinKey("playlist", id),
    source = MusicSourceKind.JELLYFIN,
    id = id,
    name = name.orEmpty(),
    trackCount = childCount ?: 0,
    durationSec = runTimeTicks.wholeSeconds() ?: 0,
    art = art,
    writable = true
)

internal fun List<JellyfinItem>.inAlbumOrder(): List<JellyfinItem> =
    sortedWith(
        compareBy(
            { it.parentIndexNumber ?: Int.MAX_VALUE },
            { it.indexNumber ?: Int.MAX_VALUE },
            { it.name.orEmpty().lowercase() }
        )
    )

private fun List<JellyfinNameId>?.names(): List<String> =
    orEmpty().mapNotNull { it.name?.trim()?.takeIf(String::isNotEmpty) }

private fun Long?.wholeSeconds(): Int? = this?.takeIf { it > 0 }?.let { (it / TICKS_PER_SECOND).toInt() }
