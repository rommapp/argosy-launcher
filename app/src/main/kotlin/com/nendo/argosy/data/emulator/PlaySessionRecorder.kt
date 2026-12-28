package com.nendo.argosy.data.emulator

import android.app.Application
import android.os.Build
import android.provider.Settings
import com.nendo.argosy.core.event.GameUpdateBus
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PlaySessionDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameRunEntity
import com.nendo.argosy.data.local.entity.PlaySessionEntity
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.repository.GameUserOverlayWriter
import com.nendo.argosy.data.social.SocialRepository
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.SafeCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A session that is over. [closedAt] is when Argosy closed it, which for a recovered session is
 * later than its game stopped. One that can't earn achievements has [asksForAchievements] false.
 */
data class FinishedSession(
    val gameId: Long,
    val emulatorPackage: String,
    val startTime: Instant,
    val closedAt: Instant,
    val asksForAchievements: Boolean = true
)

enum class SessionRecord { RECORDED, NOT_MEASURED, ALREADY_RECORDED, FAILED }

/**
 * Writes a finished session to the play history and sends it on. A session whose play time could
 * not be measured gets no history row, only a [GameRunEntity] saying the game was open. Never
 * throws, so the caller's save work goes on whatever happens here.
 */
@Singleton
class PlaySessionRecorder @Inject constructor(
    private val application: Application,
    private val gameDao: GameDao,
    private val playSessionDao: PlaySessionDao,
    private val overlayWriter: GameUserOverlayWriter,
    private val gameUpdateBus: GameUpdateBus,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val recapFactsRecorder: SessionRecapFactsRecorder,
    private val socialRepository: dagger.Lazy<SocialRepository>
) {
    private val scope = SafeCoroutineScope(Dispatchers.IO, TAG)

    fun onSessionStarted(gameId: Long, emulatorPackage: String, startTime: Instant) =
        recapFactsRecorder.onSessionStarted(scope, gameId, emulatorPackage, startTime)

    suspend fun record(session: FinishedSession, playTime: PlayTime?): SessionRecord {
        val gameId = session.gameId
        return try {
            if (playSessionDao.existsByGameAndStart(gameId, session.startTime)) {
                Logger.debug(TAG, "[SaveSync] SESSION gameId=$gameId | Play session already recorded for startTime=${session.startTime}, skipping duplicate")
                return SessionRecord.ALREADY_RECORDED
            }
            val game = gameDao.getById(gameId)
            val prefs = syncPreferencesRepository.preferences.first()
            val deviceId = Settings.Secure.getString(application.contentResolver, Settings.Secure.ANDROID_ID) ?: ""
            if (playTime == null || playTime.endOf(session.startTime).plusMillis(CLOSING_MS).isBefore(session.closedAt)) {
                playSessionDao.insertRun(runOf(session, game, prefs, deviceId))
            }
            if (playTime == null) {
                Logger.info(TAG, "[SaveSync] SESSION gameId=$gameId | Play time not measured, no play session recorded | emulator=${session.emulatorPackage}")
                return SessionRecord.NOT_MEASURED
            }
            insertSession(session, playTime, game, prefs, deviceId)
            SessionRecord.RECORDED
        } catch (e: Exception) {
            Logger.error(TAG, "[SaveSync] SESSION gameId=$gameId | Failed to create play session entity", e)
            SessionRecord.FAILED
        }
    }

    suspend fun addPlayTime(gameId: Long, activeMs: Long) {
        val seconds = activeMs / 1000
        val minutes = ((seconds + 30) / 60).toInt()
        if (minutes <= 0) {
            Logger.debug(TAG, "Session too short to record: ${seconds}s")
            return
        }

        overlayWriter.addPlayTime(gameId, minutes)
        gameDao.getById(gameId)?.let { updatedGame ->
            gameUpdateBus.emit(GameUpdateBus.GameUpdate(gameId = gameId, playTimeMinutes = updatedGame.playTimeMinutes))
        }
        Logger.debug(TAG, "Added $minutes minutes of active play time for game $gameId (${seconds}s)")
    }

    private suspend fun insertSession(
        session: FinishedSession,
        playTime: PlayTime,
        game: GameEntity?,
        prefs: SyncPreferences,
        deviceId: String
    ) {
        val endTime = playTime.endOf(session.startTime)
        val facts = recapFactsRecorder.factsFor(game, session.emulatorPackage, session.startTime, endTime)
        val sessionId = playSessionDao.insert(
            PlaySessionEntity(
                userId = prefs.socialUserId,
                ownerUserId = prefs.rommUserId,
                gameId = session.gameId,
                igdbId = game?.igdbId,
                gameTitle = game?.title ?: "Unknown",
                platformSlug = game?.platformSlug ?: UNKNOWN_PLATFORM,
                startTime = session.startTime,
                endTime = endTime,
                continued = false,
                deviceId = deviceId,
                deviceManufacturer = Build.MANUFACTURER.orEmpty(),
                deviceModel = Build.MODEL.orEmpty(),
                activePlayMs = playTime.activeMs,
                standbyMs = playTime.standbyMs,
                raGameId = facts.raGameId,
                richPresence = facts.richPresence,
                richPresenceAt = facts.richPresenceAt,
                playTimeMeasured = playTime.measured
            )
        )
        if (session.asksForAchievements) {
            recapFactsRecorder.onSessionRecorded(
                scope, sessionId, session.gameId, session.emulatorPackage, facts, session.startTime, endTime
            )
        }
        Logger.info(
            TAG,
            "[SaveSync] SESSION gameId=${session.gameId} | Play session recorded | activePlayMs=${playTime.activeMs}, " +
                "standbyMs=${playTime.standbyMs}, measured=${playTime.measured}"
        )
        socialRepository.get().syncPlaySessions()
    }

    private fun runOf(session: FinishedSession, game: GameEntity?, prefs: SyncPreferences, deviceId: String) =
        GameRunEntity(
            gameId = session.gameId,
            startTime = session.startTime,
            endTime = session.closedAt,
            ownerUserId = prefs.rommUserId,
            deviceId = deviceId,
            igdbId = game?.igdbId,
            platformSlug = game?.platformSlug ?: UNKNOWN_PLATFORM
        )

    private companion object {
        const val TAG = "PlaySessionRecorder"
        const val UNKNOWN_PLATFORM = "unknown"
        const val CLOSING_MS = 2_000L
    }
}
