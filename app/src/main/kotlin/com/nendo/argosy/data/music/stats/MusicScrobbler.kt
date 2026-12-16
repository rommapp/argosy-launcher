package com.nendo.argosy.data.music.stats

import com.nendo.argosy.data.music.jellyfin.JellyfinScrobbler
import com.nendo.argosy.data.music.navidrome.NavidromeScrobbler
import com.nendo.argosy.domain.model.MusicSourceKind
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reports listens of one source's tracks back to its server. [submitCounted] queues a counted listen
 * and sends it when the server can be reached; [nowPlaying] is a live hint a source may ignore.
 */
interface MusicScrobbler {
    val source: MusicSourceKind

    fun nowPlaying(sourceTrackId: String) = Unit

    suspend fun submitCounted(ownerKey: Long, listenId: Long)
}

@Singleton
class MusicScrobblers @Inject constructor(
    navidrome: NavidromeScrobbler,
    jellyfin: JellyfinScrobbler
) {
    private val all: List<MusicScrobbler> = listOf(navidrome, jellyfin)

    fun of(sourceToken: String): MusicScrobbler? = all.firstOrNull { it.source.token == sourceToken }
}
