package com.nendo.argosy.ui.screens.gamedetail.delegates

import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.showError
import com.nendo.argosy.data.cache.ImageCacheManager
import com.nendo.argosy.data.model.ArtSlot
import com.nendo.argosy.data.model.TITLE_CARD_KEY
import com.nendo.argosy.ui.common.LandscapeArtSource
import com.nendo.argosy.ui.screens.gamedetail.ArtCandidate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

class ArtworkDelegate @Inject constructor(
    private val imageCacheManager: ImageCacheManager,
    private val notificationManager: NotificationManager,
    private val landscapeArt: LandscapeArtSource
) {

    /**
     * Stores [candidate] as [slot]'s override, placed at [focusX] where the slot has a placement. A
     * failure raises an error notice; [onFinished] runs either way.
     */
    fun applyOverride(
        scope: CoroutineScope,
        gameId: Long,
        slot: ArtSlot,
        candidate: ArtCandidate,
        focusX: Float?,
        onFinished: () -> Unit
    ) {
        scope.launch {
            if (!store(gameId, slot, candidate, focusX)) {
                notificationManager.showError(NotificationText.Res(R.string.gamedetail_notice_artwork_failed))
            }
            onFinished()
        }
    }

    private suspend fun store(gameId: Long, slot: ArtSlot, candidate: ArtCandidate, focusX: Float?): Boolean {
        val source = candidate.source
        return when {
            candidate.titleCardCover != null -> {
                val card = landscapeArt.titleCard(candidate.titleCardCover) ?: return false
                imageCacheManager.applyArtOverrideFromFile(gameId, slot, card, key = TITLE_CARD_KEY)
            }
            source.startsWith("/") -> imageCacheManager.applyArtOverrideFromFile(gameId, slot, source, focusX)
            else -> imageCacheManager.applyArtOverride(gameId, slot, source, focusX)
        }
    }

    fun revertOverride(scope: CoroutineScope, gameId: Long, slot: ArtSlot, onFinished: () -> Unit) {
        scope.launch {
            imageCacheManager.clearArtOverride(gameId, slot)
            onFinished()
        }
    }
}
