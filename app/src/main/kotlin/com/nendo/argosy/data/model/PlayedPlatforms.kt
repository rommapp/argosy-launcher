package com.nendo.argosy.data.model

import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.local.entity.PlaySessionEntity
import java.time.Instant

data class PlayedPlatform(val key: String, val slug: String, val name: String)

data class PlayedPlatformTotal(
    val platform: PlayedPlatform,
    val activeMs: Long,
    val sessionCount: Int,
    val lastPlayed: Instant
)

/**
 * The library platform each played game belongs to. Several platforms can share one slug, such as
 * a folder of hacks beside the originals. A game that left the library counts toward the platform
 * whose folder carries the slug itself.
 */
class PlayedPlatforms(platforms: List<PlatformEntity>, private val platformIdByGame: Map<Long, Long>) {

    private val byId = platforms.associateBy { it.id }
    private val mainBySlug = mainPlatformBySlug(platforms)

    fun of(gameId: Long, slug: String): PlayedPlatform {
        val platform = platformIdByGame[gameId]?.let(byId::get) ?: mainBySlug[slug]
        return PlayedPlatform(
            key = platform?.let { "platform:${it.id}" } ?: slug,
            slug = platform?.slug ?: slug,
            name = platform?.name ?: slug
        )
    }

    fun totals(sessions: List<PlaySessionEntity>, minActiveMs: Long): List<PlayedPlatformTotal> =
        sessions.groupBy { of(it.gameId, it.platformSlug) }
            .map { (platform, played) ->
                PlayedPlatformTotal(
                    platform = platform,
                    activeMs = played.sumOf { it.activePlayMs },
                    sessionCount = played.size,
                    lastPlayed = played.maxOf { it.startTime }
                )
            }
            .filter { it.activeMs >= minActiveMs }
            .sortedByDescending { it.activeMs }
}

fun mainPlatformBySlug(platforms: List<PlatformEntity>): Map<String, PlatformEntity> =
    platforms.groupBy { it.slug }.mapValues { (slug, sharing) ->
        sharing.firstOrNull { it.fsSlug == null || it.fsSlug.equals(slug, ignoreCase = true) } ?: sharing.first()
    }
