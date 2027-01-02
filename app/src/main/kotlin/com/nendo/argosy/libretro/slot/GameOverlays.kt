package com.nendo.argosy.libretro.slot

import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.ui.components.overlay.OverlayLiveSource
import com.nendo.argosy.ui.quickpanel.QuickPanelOverlay
import com.nendo.argosy.ui.screens.running.ResumeOverlay
import kotlinx.coroutines.flow.MutableStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Opens Argosy's own overlays over a built-in game, main process only. Each game is named by an
 * owner, so a game that goes away takes only the panel it opened with it.
 */
@Singleton
class GameOverlays @Inject constructor(
    private val resumeOverlay: ResumeOverlay,
    private val quickPanel: QuickPanelOverlay,
    private val tracker: PlaySessionTracker
) {
    private val frameRate = MutableStateFlow<Int?>(null)
    private var panelOwner: Any? = null

    /**
     * Opens [overlay] over [displayId]. [onClosed] runs once: with false at once when the overlay
     * cannot open, with true when it closes.
     */
    fun show(owner: Any, overlay: GameOverlay, displayId: Int, onClosed: (shown: Boolean) -> Unit) {
        val shown = when (overlay) {
            GameOverlay.RESUME -> resumeOverlay.show(displayId) { onClosed(true) }
            GameOverlay.QUICK_PANEL -> showQuickPanel(owner, displayId) { onClosed(true) }
        }
        if (!shown) onClosed(false)
    }

    /**
     * The rate [owner] draws at, for the panel's overlay readings; null while it has none to show.
     */
    fun reportFrameRate(owner: Any, fps: Int?) {
        if (owner == panelOwner) frameRate.value = fps
    }

    fun onGameGone(owner: Any) {
        if (owner == panelOwner) quickPanel.hideNow()
    }

    private fun showQuickPanel(owner: Any, displayId: Int, onClosed: () -> Unit): Boolean {
        val opensIt = !quickPanel.isOpen.value
        val shown = quickPanel.show(
            displayId,
            resultOwner = null,
            overlayLive = OverlayLiveSource.of(tracker, frameRate),
            onClosed = {
                if (opensIt) {
                    panelOwner = null
                    frameRate.value = null
                }
                onClosed()
            }
        )
        if (shown && opensIt) panelOwner = owner
        return shown
    }
}
