package com.nendo.argosy.ui.screens.music.retro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.nendo.argosy.domain.model.MusicArt
import com.nendo.argosy.domain.model.MusicColumn
import com.nendo.argosy.ui.retro.PixelCover
import com.nendo.argosy.ui.retro.PixelCoverSize
import com.nendo.argosy.ui.retro.PixelCoverStore
import com.nendo.argosy.ui.retro.rememberPixelCoverStore
import com.nendo.argosy.ui.screens.music.MusicContentsUiState
import com.nendo.argosy.ui.screens.music.MusicStackUi
import com.nendo.argosy.ui.screens.music.stableKey

private const val MOST_SLEEVES = 3

internal data class RetroSleeves(val front: MusicArt?, val behind: List<MusicArt>, val record: MusicArt?) {
    val all: List<MusicArt> get() = (listOfNotNull(front, record) + behind).distinct()
}

internal fun shelfSleeves(column: MusicColumn, stack: MusicStackUi?): RetroSleeves {
    if (stack != null) return albumSleeves(stack.albums.drop(stack.index).map { it.art })
    val front = column.photo ?: column.sleeves.firstOrNull() ?: column.heroArt
    return RetroSleeves(
        front = front,
        behind = column.sleeves.filter { it != front }.take(MOST_SLEEVES - 1),
        record = column.sleeves.firstOrNull() ?: front
    )
}

internal fun openedSleeves(contents: MusicContentsUiState): RetroSleeves =
    if (contents.isFlat) shelfSleeves(contents.column, null)
    else albumSleeves(contents.albums.drop(contents.albumIndex).map { it.art })

private fun albumSleeves(art: List<MusicArt?>): RetroSleeves {
    val shown = art.take(MOST_SLEEVES)
    val front = shown.firstOrNull()
    return RetroSleeves(front, shown.drop(1).filterNotNull(), front)
}

internal class RetroSleeveArt(private val store: PixelCoverStore) {
    fun cover(art: MusicArt?, size: PixelCoverSize): PixelCover? = store.cover(art?.stableKey, size)

    fun prepare(art: MusicArt, size: PixelCoverSize) = when (art) {
        is MusicArt.Remote -> store.prepareRemote(art.url, art.stableKey, size)
        is MusicArt.Local -> store.prepare(art.path, size)
    }
}

@Composable
internal fun rememberRetroSleeveArt(): RetroSleeveArt {
    val store = rememberPixelCoverStore()
    return remember(store) { RetroSleeveArt(store) }
}
