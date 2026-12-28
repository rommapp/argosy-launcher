package com.nendo.argosy.data.wallpaper

import android.graphics.Bitmap
import com.nendo.argosy.data.emulator.ActiveSession
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.emulator.RichPresenceCapture
import com.nendo.argosy.data.emulator.background.RunningGames
import com.nendo.argosy.data.emulator.background.TaskSnapshot
import com.nendo.argosy.data.model.EarnedTrophy
import com.nendo.argosy.data.model.TrophyProgress
import com.nendo.argosy.data.repository.GameAchievements
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.MIN_DISPLAY_MS
import com.nendo.argosy.data.repository.PlayStatsRepository
import com.nendo.argosy.data.repository.SteamAchievementsRepository
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

private const val TAG = "InGameLockScreen"
private const val MAX_BADGES = 3
private const val BADGE_PIXELS = 128
private const val LOGO_PIXELS_WIDTH = 900
private const val LOGO_PIXELS_HEIGHT = 430
private const val SLEEP_SHOT_SLACK_MS = 1_500L
private const val WINDOW_SHOT_SLACK_MS = 5_000L
private const val MS_PER_MINUTE = 60_000L
internal val SHOT_WAITS_MS = listOf(400L, 800L, 1_600L)

/**
 * Everything the in-game lock screen shows: the game's art at launch, and its last picture, play
 * time, fact and earned trophies once the device sleeps.
 */
class InGameLockScreen @Inject constructor(
    private val gameRepository: GameRepository,
    private val playStatsRepository: PlayStatsRepository,
    private val achievements: GameAchievements,
    private val steamAchievements: SteamAchievementsRepository,
    private val richPresence: RichPresenceCapture,
    private val tracker: PlaySessionTracker,
    private val runningGames: dagger.Lazy<RunningGames>,
    private val images: LockScreenImages,
    private val copy: LockScreenCopy
) {

    internal suspend fun artOf(gameId: Long, width: Int, height: Int): InGameArt? {
        val game = gameRepository.getById(gameId) ?: return null
        val paths = gameRepository.getArt(gameId)
        val art = listOfNotNull(paths.backgroundPath, paths.coverPath)
            .firstNotNullOfOrNull { images.load(it, width, height) }
        if (art == null) {
            Logger.debug(TAG, "artOf: no art could be loaded | gameId=$gameId")
            return null
        }
        return InGameArt(
            gameId = gameId,
            title = game.title,
            art = art,
            logo = paths.logoPath?.let { images.load(it, LOGO_PIXELS_WIDTH, LOGO_PIXELS_HEIGHT) },
            layout = InGameLayout(width, height),
            earnedBefore = achievements.earnedKeys(gameId)
        )
    }

    internal suspend fun asksSteam(gameId: Long): Boolean = steamAchievements.isDue(gameId)

    internal suspend fun readSteam(gameId: Long): Boolean = steamAchievements.refresh(gameId) != null

    internal suspend fun detailsOf(session: ActiveSession, art: InGameArt): InGameDetails {
        val now = Instant.now()
        val activeMs = tracker.playTimeSoFar(session)?.activeMs ?: 0L
        val fresh = achievements.newlyEarned(art.gameId, art.earnedBefore, session.startTime)
        val badges = loadBadges(fresh)
        val trophies = achievements.progress(session.gameId)?.let { rowOf(it, fresh.size, badges) }
        val showsFact = art.layout.fitsFactWithTrophies || trophies == null
        val fact = LockScreenFactPicker.pick(
            trophy = fresh.firstOrNull()?.title.takeIf { badges.isEmpty() },
            place = placeOf(session, now),
            earlier = playStatsRepository.sessionsOfGame(session.gameId)
                .map { PastPlay(it.startTime, it.endTime, it.activePlayMs) },
            session = SessionSoFar(session.startTime, now, activeMs),
            playedBeforeMs = (gameRepository.getById(session.gameId)?.playTimeMinutes ?: 0) * MS_PER_MINUTE,
            zone = ZoneId.systemDefault(),
            uncountedPlayEnd = playStatsRepository.uncountedPlayEnd(session.gameId)
        )
        return InGameDetails(
            time = copy.sessionTime(activeMs).takeIf { activeMs >= MIN_DISPLAY_MS },
            fact = fact?.takeIf { showsFact }?.let(copy::fact),
            trophies = trophies
        )
    }

    private fun rowOf(progress: TrophyProgress, fresh: Int, badges: List<Bitmap>): TrophyRow = TrophyRow(
        earned = copy.trophiesEarned(progress.earned),
        total = copy.trophiesInAll(progress.total),
        fresh = if (fresh > 0) copy.newTrophies(fresh) else null,
        part = progress.earned.toFloat() / progress.total,
        freshPart = fresh.toFloat() / progress.total,
        badges = badges
    )

    internal suspend fun shotOf(session: ActiveSession, sleptAtMillis: Long, layout: InGameLayout): Bitmap? {
        var latest: TaskSnapshot? = null
        for (wait in SHOT_WAITS_MS) {
            delay(wait)
            latest = snapshotOf(session) ?: continue
            if (latest.takenAtMillis >= sleptAtMillis - SLEEP_SHOT_SLACK_MS) break
        }
        val snapshot = latest?.takeIf { it.takenAtMillis >= session.startTime.toEpochMilli() }
        Logger.debug(
            TAG,
            "shotOf: gameId=${session.gameId} found=${latest != null} used=${snapshot != null} " +
                "takenBeforeSleepMs=${latest?.let { sleptAtMillis - it.takenAtMillis }}"
        )
        return snapshot?.let { images.load(pathOf(it), layout.width, layout.height) }
    }

    private suspend fun snapshotOf(session: ActiveSession): TaskSnapshot? {
        val games = runningGames.get()
        val app = games.refresh().firstOrNull {
            it.packageName == session.emulatorPackage && it.game?.gameId == session.gameId
        } ?: return null
        return games.state.value.snapshots[app.taskId]
    }

    private fun pathOf(snapshot: TaskSnapshot): String =
        snapshot.screen?.takeIf { it.takenAtMillis >= snapshot.takenAtMillis - WINDOW_SHOT_SLACK_MS }?.path ?: snapshot.path

    private suspend fun loadBadges(trophies: List<EarnedTrophy>): List<Bitmap> {
        val badges = mutableListOf<Bitmap>()
        for (path in trophies.mapNotNull { it.badgePath }) {
            if (badges.size == MAX_BADGES) break
            images.load(path, BADGE_PIXELS, BADGE_PIXELS)?.let(badges::add)
        }
        return badges
    }

    private fun placeOf(session: ActiveSession, now: Instant): String? {
        if (session.emulatorPackage != EmulatorRegistry.BUILTIN_PACKAGE) return null
        return richPresence.peek(session.startTime, now)?.message?.replace('\n', ' ')
    }
}
