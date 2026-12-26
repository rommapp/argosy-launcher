package com.nendo.argosy.data.repository

import com.nendo.argosy.core.event.AchievementUpdateBus
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.SteamAchievementDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.SteamAchievementEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.model.TrophyProgress
import com.nendo.argosy.data.social.PrivatePlay
import com.nendo.argosy.data.steam.SteamAuthManager
import com.nendo.argosy.data.steam.achievements.SteamAchievement
import com.nendo.argosy.data.steam.achievements.SteamAchievementReader
import com.nendo.argosy.data.steam.achievements.steamLanguageOf
import com.nendo.argosy.domain.model.SessionUnlock
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.SafeCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "SteamAchievements"
private const val RECHECK_MS = 5 * 60 * 1000L
private const val COUNTS_RECHECK_MS = 60 * 60 * 1000L
private const val MS_PER_SECOND = 1_000L

/**
 * The signed-in Steam account's achievements for games added from Steam. Rows belong to that
 * account, and per-game counts are written to the game.
 */
@Singleton
class SteamAchievementsRepository @Inject constructor(
    private val steamAchievementDao: SteamAchievementDao,
    private val gameDao: GameDao,
    private val reader: SteamAchievementReader,
    private val steamAuthManager: SteamAuthManager,
    private val updateBus: AchievementUpdateBus
) {
    private val scope = SafeCoroutineScope(Dispatchers.IO, TAG)

    @Volatile
    private var countsReadAt = 0L

    suspend fun cached(gameId: Long): List<SteamAchievementEntity> {
        val account = steamAuthManager.getActiveAccount() ?: return emptyList()
        return steamAchievementDao.getForGame(gameId, account.steamId)
    }

    suspend fun progress(gameId: Long): TrophyProgress? {
        val game = steamGame(gameId) ?: return null
        if (game.achievementCount <= 0) return null
        return TrophyProgress(earned = game.earnedAchievementCount, total = game.achievementCount)
    }

    /**
     * The stored unlocks from [start] up to but not including [end], oldest first, of [gameId] or
     * of every Steam game when it is null.
     */
    suspend fun unlocksBetween(
        start: Instant,
        end: Instant,
        gameId: Long? = null,
        hidden: PrivatePlay = PrivatePlay()
    ): List<SessionUnlock> {
        val account = steamAuthManager.getActiveAccount() ?: return emptyList()
        return steamAchievementDao
            .getUnlocksBetween(
                account.steamId, start.toEpochMilli(), end.toEpochMilli(), gameId, hidden.igdbIds, hidden.gameIds
            )
            .map { row ->
                SessionUnlock(
                    badgeId = "steam:${row.gameId}:${row.apiName}",
                    title = row.title,
                    points = null,
                    badgePath = row.iconUrl.orEmpty(),
                    isHardcore = false,
                    unlockedAt = Instant.ofEpochMilli(row.unlockedAt),
                    description = row.description,
                    type = null,
                    gameTitle = row.gameTitle.takeIf { gameId == null }
                )
            }
    }

    /**
     * True for a Steam game of the signed-in account whose achievements were last read from Steam
     * five minutes ago or longer.
     */
    suspend fun isDue(gameId: Long, now: Long = System.currentTimeMillis()): Boolean {
        val game = steamGame(gameId) ?: return false
        return steamAuthManager.getActiveAccount() != null && isDue(game, now)
    }

    /**
     * Reads [gameId]'s achievements from Steam and stores them. Null, with nothing changed, for a
     * game that is not from Steam and when Steam gave no answer.
     */
    suspend fun refresh(gameId: Long): TrophyProgress? {
        val game = steamGame(gameId) ?: return null
        val appId = appIdOf(game) ?: return null
        val account = steamAuthManager.getActiveAccount() ?: return null
        val achievements = reader.achievements(appId, steamLanguageOf(Locale.getDefault())) ?: return null
        if (steamAuthManager.getActiveAccount()?.steamId != account.steamId) return null

        val progress = TrophyProgress(earned = achievements.count { it.isUnlocked }, total = achievements.size)
        steamAchievementDao.replaceForGame(gameId, account.steamId, achievements.map { rowOf(it, gameId, account.steamId) })
        steamAchievementDao.setCounts(gameId, total = progress.total, earned = progress.earned)
        gameDao.updateAchievementsFetchedAt(gameId, System.currentTimeMillis())
        updateBus.emit(AchievementUpdateBus.AchievementUpdate(gameId, progress.total, progress.earned))
        Logger.info(TAG, "refresh: gameId=$gameId appId=$appId earned=${progress.earned}/${progress.total}")
        return progress
    }

    /**
     * Reads the earned and total counts of every Steam game in the background, and the full list of
     * each game whose earned count rose. Runs at most once an hour unless [force] is set.
     */
    fun requestCounts(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - countsReadAt < COUNTS_RECHECK_MS) return
        countsReadAt = now
        scope.launch {
            if (!refreshCounts()) countsReadAt = 0L
        }
    }

    internal suspend fun refreshCounts(): Boolean {
        val games = gameDao.getBySource(GameSource.STEAM)
            .mapNotNull { game -> appIdOf(game)?.let { it to game } }
            .toMap()
        if (games.isEmpty()) return true
        val counts = reader.progress(games.keys.toList()) ?: return false
        val now = System.currentTimeMillis()
        var changed = 0
        val withNewUnlocks = mutableListOf<Long>()
        for ((appId, count) in counts) {
            val game = gameDao.getById(games.getValue(appId).id) ?: continue
            val isSame = game.achievementCount == count.total && game.earnedAchievementCount == count.unlocked
            if (isSame || !isDue(game, now)) continue
            steamAchievementDao.setCounts(game.id, total = count.total, earned = count.unlocked)
            changed++
            if (game.achievementCount > 0 && count.unlocked > game.earnedAchievementCount) withNewUnlocks += game.id
        }
        withNewUnlocks.forEach { refresh(it) }
        Logger.info(TAG, "refreshCounts: ${counts.size} of ${games.size} games have achievements, $changed changed")
        return true
    }

    private suspend fun steamGame(gameId: Long): GameEntity? =
        gameDao.getById(gameId)?.takeIf { it.source == GameSource.STEAM }

    private fun appIdOf(game: GameEntity): Int? =
        game.steamAppId?.takeIf { it in 1..Int.MAX_VALUE.toLong() }?.toInt()

    private fun isDue(game: GameEntity, now: Long): Boolean =
        game.achievementsFetchedAt?.let { now - it >= RECHECK_MS } ?: true

    private fun rowOf(achievement: SteamAchievement, gameId: Long, steamId: Long) = SteamAchievementEntity(
        gameId = gameId,
        steamId = steamId,
        apiName = achievement.apiName,
        title = achievement.title,
        description = achievement.description,
        isSecret = achievement.isSecret,
        iconUrl = achievement.iconUrl,
        iconLockedUrl = achievement.iconLockedUrl,
        globalPercent = achievement.globalPercent,
        isUnlocked = achievement.isUnlocked,
        unlockedAt = achievement.unlockedAtSeconds?.let { it * MS_PER_SECOND }
    )
}
