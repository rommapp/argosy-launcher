package com.nendo.argosy.ui.screens.common

import com.nendo.argosy.hardware.AmbientLedManager
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hands the launched game's box art colours to the ambient LEDs, which keep them while the game
 * is open, whichever screen it was launched from.
 */
@Singleton
class LaunchLedColors @Inject constructor(
    private val ambientLedManager: AmbientLedManager,
    private val gradients: GradientExtractionDelegate
) {
    suspend fun holdFor(gameId: Long) {
        if (!ambientLedManager.coverArtEnabled) return
        val colors = gradients.loadGradient(gameId) ?: return
        ambientLedManager.setHoverColors(colors.first, colors.second)
    }
}
