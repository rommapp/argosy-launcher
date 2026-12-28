package com.nendo.argosy.data.social

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.remote.ra.RAGameVersion
import kotlinx.coroutines.flow.first
import javax.inject.Inject

private const val IDS_PER_QUERY = 100

/**
 * What play time, unlocks and awards leave out for the Private games. [gameIds] are local game
 * ids, for the games and sessions that have no IGDB id.
 */
data class PrivatePlay(
    val igdbIds: List<Long> = emptyList(),
    val gameIds: List<Long> = emptyList(),
    val raGameIds: Set<Long> = emptySet()
)

/**
 * Finds the library games that the stored Private marks are about.
 */
class PrivateGameFinder @Inject constructor(
    private val gameDao: GameDao,
    private val syncPreferencesRepository: SyncPreferencesRepository
) {
    suspend fun privatePlay(): PrivatePlay {
        val marks = syncPreferencesRepository.privateGameMarks().first()
        val games = privateGames(marks)
        return PrivatePlay(
            igdbIds = marks.igdbIds.map(Int::toLong),
            gameIds = if (marks.coversAllIds) games.map { it.id } else emptyList(),
            raGameIds = marks.raGameIds + games.mapNotNull { it.effectiveRaId }
        )
    }

    suspend fun privateGames(marks: PrivateGameMarks): List<GameEntity> = buildList {
        marks.igdbIds.map(Int::toLong).chunked(IDS_PER_QUERY).forEach { addAll(gameDao.getWithAnyId(igdbIds = it)) }
        marks.steamAppIds.chunked(IDS_PER_QUERY).forEach { addAll(gameDao.getWithAnyId(steamAppIds = it)) }
        marks.androidPackages.chunked(IDS_PER_QUERY).forEach { addAll(gameDao.getWithAnyId(packageNames = it)) }
        marks.raGameIds.flatMap(RAGameVersion::idsOf).chunked(IDS_PER_QUERY).forEach { addAll(gameDao.getWithAnyId(raIds = it)) }
    }.distinctBy { it.id }.filter(marks::isPrivate)

    suspend fun sharesIdWithVisibleGame(game: SocialGameKey, marks: PrivateGameMarks): Boolean {
        val sameIds = PrivateGameMarks(coversAllIds = true).with(game)
        return privateGames(sameIds).any { !marks.isPrivate(it) }
    }
}
