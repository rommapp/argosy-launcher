package com.nendo.argosy.domain.usecase.recap

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PlaySessionDao
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.preferences.AppPreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.social.PrivateGameFinder
import com.nendo.argosy.data.social.uploader.PlaySessionPullScheduler
import com.nendo.argosy.domain.model.PreLaunchRecap
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

/**
 * Decides whether a recap is due, from the stored session facts and the two recap settings. Reads
 * the settings once per call. A monthly digest still unshown waits for the pull of the other
 * devices' sessions, bounded by [PlaySessionPullScheduler.RECAP_PULL_TIMEOUT_MS], before the stored
 * sessions are checked. Never contacts RetroAchievements.
 */
class RecapGate @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    private val appPreferencesRepository: AppPreferencesRepository,
    private val privateGameFinder: PrivateGameFinder,
    private val playSessionDao: PlaySessionDao,
    private val gameDao: GameDao,
    private val playSessionPullScheduler: PlaySessionPullScheduler
) {
    suspend fun preLaunchRecap(gameId: Long, now: Instant = Instant.now()): PreLaunchRecap? {
        val prefs = preferencesRepository.userPreferences.first()
        if (!prefs.app.preLaunchRecapsEnabled) return null
        val baseline = prefs.app.preLaunchRecapBaseline
            ?: now.also { appPreferencesRepository.setPreLaunchRecapBaseline(it) }
        val game = gameDao.getById(gameId) ?: return null
        val ownerUserId = prefs.sync.rommUserId
        val lastSession = playSessionDao.getLatestForGameAndOwner(gameId, ownerUserId)
            ?.takeIf { playSessionDao.getLatestRunEndAfter(gameId, ownerUserId, it.endTime) == null }
        return RecapEligibility.preLaunchRecapFor(
            gameRaId = game.effectiveRaId ?: game.raId,
            lastSession = lastSession,
            now = now,
            enabled = prefs.app.preLaunchRecapsEnabled,
            notBefore = baseline,
            hasSteamAchievements = game.source == GameSource.STEAM && game.achievementCount > 0
        )
    }

    suspend fun monthlyDigestDue(
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault()
    ): YearMonth? {
        val prefs = preferencesRepository.userPreferences.first()
        if (prefs.app.lastMonthlyRecapShown == null) {
            appPreferencesRepository.setLastMonthlyRecapShown(RecapEligibility.digestMonthAt(now, zone))
            return null
        }
        val candidate = RecapEligibility.monthlyDigestDue(
            now = now,
            zone = zone,
            lastShownMonth = prefs.app.lastMonthlyRecapShown,
            hadSessionsLastMonth = true,
            enabled = prefs.app.monthlyRecapEnabled
        ) ?: return null
        playSessionPullScheduler.pullForRecap()
        val window = RecapEligibility.monthWindow(candidate, zone)
        val hidden = privateGameFinder.privatePlay()
        val hadSessions = playSessionDao.hasSessionsForOwnerInRange(
            prefs.sync.rommUserId,
            window.start,
            window.end,
            hidden.igdbIds,
            hidden.gameIds
        )
        return candidate.takeIf { hadSessions }
    }

    suspend fun markDigestShown(month: YearMonth) {
        appPreferencesRepository.setLastMonthlyRecapShown(month)
    }
}
