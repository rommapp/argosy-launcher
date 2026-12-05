package com.nendo.argosy.ui.common

import com.nendo.argosy.domain.model.RaTileContent
import com.nendo.argosy.ui.components.RaBrowseEntry
import com.nendo.argosy.ui.components.RaTileStatus

/**
 * The game details page a RetroAchievements tile opens, on its achievement list with
 * [achievementRaId] focused, or the first row when it is null.
 */
data class RaAchievementTarget(val gameId: Long, val achievementRaId: Long?)

/**
 * The badges the tile's shelf draws, unlocked first. The account tile shows its recent unlocks; a
 * tracked game shows its latest unlock and then what is still locked.
 */
val RaTileContent?.shelfEntries: List<RaBrowseEntry>
    get() = when (this) {
        null -> emptyList()
        is RaTileContent.Account -> recentUnlocks.map { RaBrowseEntry.Unlocked(it) }
        is RaTileContent.TrackedGame ->
            listOfNotNull(latestUnlock).map { RaBrowseEntry.Unlocked(it) } +
                nextLocked.map { RaBrowseEntry.Locked(it) }
    }

val RaTileContent.groundGameId: Long?
    get() = when (this) {
        is RaTileContent.Account -> latestUnlock?.gameId
        is RaTileContent.TrackedGame -> gameId
    }

/**
 * Where the tile's achievements action leads: the newest unlock's game on the account tile, the
 * tracked game on a following tile, focused on that unlock. Null for an account with no unlocks.
 */
val RaTileContent.achievementsTarget: RaAchievementTarget?
    get() = when (this) {
        is RaTileContent.Account -> latestUnlock?.let { RaAchievementTarget(it.gameId, it.raId) }
        is RaTileContent.TrackedGame -> RaAchievementTarget(gameId, latestUnlock?.raId)
    }

/**
 * Where a tap on the [index]th shelf badge leads: that badge's game, focused on that badge.
 */
fun RaTileContent.badgeTarget(index: Int): RaAchievementTarget? {
    val entry = shelfEntries.getOrNull(index) ?: return null
    return when (this) {
        is RaTileContent.Account -> (entry as? RaBrowseEntry.Unlocked)?.let {
            RaAchievementTarget(it.unlock.gameId, it.raId)
        }
        is RaTileContent.TrackedGame -> RaAchievementTarget(gameId, entry.raId)
    }
}

fun RaTileContent?.toGridStatus(): RaTileStatus = when (this) {
    null -> RaTileStatus()
    is RaTileContent.Account -> RaTileStatus(
        signedIn = true,
        latestUnlockGame = latestUnlock?.gameTitle
    )
    is RaTileContent.TrackedGame -> RaTileStatus(
        signedIn = true,
        tracksGame = true,
        gameTitle = gameTitle,
        earned = unlocks,
        total = total,
        latestUnlockGame = latestUnlock?.gameTitle
    )
}
