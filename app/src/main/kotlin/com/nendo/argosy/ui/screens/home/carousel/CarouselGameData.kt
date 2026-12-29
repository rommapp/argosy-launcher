package com.nendo.argosy.ui.screens.home.carousel

import com.nendo.argosy.domain.model.CarouselDataLevel
import com.nendo.argosy.domain.model.CompletionStatus
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.screens.home.HomeMediaUi
import com.nendo.argosy.ui.screens.home.HomeRowItem

/**
 * A game's ratings row. Every part is optional and the row is absent when [isEmpty].
 */
data class CarouselRatings(
    val communityPercent: Int? = null,
    val ownOutOfTen: Int? = null,
    val achievementsEarned: Int = 0,
    val achievementsTotal: Int = 0
) {
    val hasAchievements: Boolean get() = achievementsTotal > 0

    val isEmpty: Boolean get() = communityPercent == null && ownOutOfTen == null && !hasAchievements

    val achievementFraction: Float
        get() = if (hasAchievements) {
            (achievementsEarned.toFloat() / achievementsTotal).coerceIn(0f, 1f)
        } else {
            0f
        }
}

/**
 * A played game's play row. [lastPlayedAt] is epoch millis.
 */
data class CarouselPlay(
    val minutes: Int,
    val playCount: Int,
    val lastPlayedAt: Long?,
    val completion: CompletionStatus?
)

/**
 * What the carousel's data column says about the focused item. Only [title] is always present;
 * each other part is null or empty when the item has nothing for it.
 */
data class CarouselInfo(
    val key: String,
    val title: String,
    val facts: List<String> = emptyList(),
    val ratings: CarouselRatings = CarouselRatings(),
    val play: CarouselPlay? = null,
    val summary: String? = null
)

/**
 * The data column for [item] at [level]. Null for an item that is not a game or a title.
 */
fun carouselInfoFor(item: HomeRowItem?, level: CarouselDataLevel): CarouselInfo? = when (item) {
    is HomeRowItem.Game -> carouselInfoFor(item.game, level)
    is HomeRowItem.Media -> carouselInfoFor(item.media)
    is HomeRowItem.ViewAll, is HomeRowItem.Section, null -> null
}

fun carouselInfoFor(game: HomeGameUi, level: CarouselDataLevel): CarouselInfo = CarouselInfo(
    key = "game-${game.id}",
    title = game.title,
    facts = listOfNotNull(
        game.platformDisplayName.takeIf { it.isNotBlank() },
        game.releaseYear?.takeIf { it > 0 }?.toString()
    ),
    ratings = CarouselRatings(
        communityPercent = game.rating?.toInt(),
        ownOutOfTen = game.userRating.takeIf { it > 0 },
        achievementsEarned = game.earnedAchievementCount,
        achievementsTotal = game.achievementCount.coerceAtLeast(0)
    ),
    play = carouselPlayFor(game).takeIf { level == CarouselDataLevel.RATINGS_AND_PLAY },
    summary = game.description?.trim()?.takeIf { it.isNotEmpty() }
)

fun carouselInfoFor(media: HomeMediaUi): CarouselInfo = CarouselInfo(
    key = "media-${media.itemId}",
    title = media.title,
    facts = listOfNotNull(media.subtitle?.takeIf { it.isNotBlank() }),
    summary = media.overview?.trim()?.takeIf { it.isNotEmpty() }
)

/**
 * The play row for [game], or null for a game that has never been played.
 */
fun carouselPlayFor(game: HomeGameUi): CarouselPlay? {
    val played = game.playTimeMinutes > 0 || game.playCount > 0 || game.lastPlayedAt != null
    if (!played) return null
    return CarouselPlay(
        minutes = game.playTimeMinutes.coerceAtLeast(0),
        playCount = game.playCount.coerceAtLeast(0),
        lastPlayedAt = game.lastPlayedAt,
        completion = CompletionStatus.fromApiValue(game.status)
    )
}
