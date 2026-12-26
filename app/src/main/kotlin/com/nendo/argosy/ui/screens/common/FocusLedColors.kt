package com.nendo.argosy.ui.screens.common

import androidx.compose.ui.graphics.Color
import com.nendo.argosy.hardware.AmbientLedContext
import com.nendo.argosy.hardware.AmbientLedManager
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Points the ambient LEDs at the game a browsing screen has focused: its box art colours when
 * cover-art LEDs are on, the launcher colours when no game is focused. [known] is the screen's
 * own copy of the game's colours, used before the shared extraction cache and the stored
 * colours. A focus reported while the device is asleep leaves the LEDs as they are.
 */
@Singleton
class FocusLedColors @Inject constructor(
    private val ambientLedManager: AmbientLedManager,
    private val gradients: GradientExtractionDelegate
) {
    suspend fun show(gameId: Long?, known: Pair<Color, Color>?) {
        if (!ambientLedManager.isDeviceAwake) return
        if (gameId == null) {
            ambientLedManager.clearHoverColors()
            ambientLedManager.setContext(AmbientLedContext.ARGOSY_UI)
            return
        }
        ambientLedManager.setContext(AmbientLedContext.GAME_HOVER)
        if (!ambientLedManager.coverArtEnabled) return
        val colors = known ?: gradients.loadGradient(gameId)
        if (colors != null) {
            ambientLedManager.setHoverColors(colors.first, colors.second)
        } else {
            ambientLedManager.clearHoverColors()
        }
    }

    /**
     * Follows [focus], the focused game's id and colours, until the collecting scope ends. A
     * newer focus cancels a colour lookup still running for the previous one.
     */
    suspend fun follow(focus: kotlinx.coroutines.flow.Flow<Pair<Long, Pair<Color, Color>?>?>) {
        focus.distinctUntilChanged().collectLatest { show(it?.first, it?.second) }
    }
}
