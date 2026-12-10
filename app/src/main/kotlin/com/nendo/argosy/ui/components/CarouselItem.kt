package com.nendo.argosy.ui.components

import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.screens.home.HomeMediaUi

/**
 * How a card reacts to touch. TOUCH ignores non-touch pointers and carries no long press.
 */
enum class CarouselTapMode { CLICK, TOUCH }

sealed class CarouselItem {
    abstract val key: String

    data class Game(
        override val key: String,
        val game: HomeGameUi,
        val downloadIndicator: GameDownloadIndicator = GameDownloadIndicator.NONE,
        val coverPathOverride: String? = null
    ) : CarouselItem()

    /**
     * A show or a film on one of home's media rows: a poster, the episode a press starts, how far
     * through it the reader is and whether it is on the device.
     */
    data class Media(
        override val key: String,
        val media: HomeMediaUi,
        val downloadIndicator: GameDownloadIndicator = GameDownloadIndicator.NONE
    ) : CarouselItem()

    data class ViewAll(
        override val key: String,
        val remainingCount: Int = 0
    ) : CarouselItem()
}
