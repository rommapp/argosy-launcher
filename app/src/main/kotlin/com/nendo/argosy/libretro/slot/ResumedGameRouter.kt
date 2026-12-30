package com.nendo.argosy.libretro.slot

import com.nendo.argosy.core.notification.ResolvedNotice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * An Argosy overlay a built-in game opens over itself.
 */
enum class GameOverlay { QUICK_PANEL, RESUME }

/**
 * What the main process hands to the built-in game in front.
 */
class ResumedGameCalls(
    val onGuideKey: (pressed: Boolean) -> Unit,
    val onNotice: (ResolvedNotice) -> Unit,
    val onOverlay: (GameOverlay) -> Unit
)

/**
 * The built-in game resumed in front, main process only. It receives the system Home key as its
 * guide button, the launcher notices that play over it, drawn by its own in-game host, and the
 * overlays the player opens with a system combo.
 */
object ResumedGameRouter {

    private class Claim(val owner: Any, val calls: ResumedGameCalls)

    private val lock = Any()

    @Volatile
    private var claim: Claim? = null

    private val _gameInFront = MutableStateFlow(false)
    val gameInFront: StateFlow<Boolean> = _gameInFront.asStateFlow()

    val hasGameInFront: Boolean get() = claim != null

    fun ownerOf(slotIndex: Int): String = "slot:$slotIndex"

    fun isInFront(slotIndex: Int): Boolean = claim?.owner == ownerOf(slotIndex)

    fun claim(owner: Any, calls: ResumedGameCalls) {
        synchronized(lock) {
            claim = Claim(owner, calls)
            _gameInFront.value = true
        }
    }

    fun release(owner: Any) {
        synchronized(lock) {
            if (claim?.owner != owner) return
            claim = null
            _gameInFront.value = false
        }
    }

    /**
     * Hands a guide press or release to the claimant; false when no built-in game holds the key.
     */
    fun deliverGuideKey(pressed: Boolean): Boolean {
        val current = claim ?: return false
        current.calls.onGuideKey(pressed)
        return true
    }

    /**
     * Asks the resumed game to open [overlay] over itself; false when no built-in game is in front.
     */
    fun openOverlay(overlay: GameOverlay): Boolean {
        val current = claim ?: return false
        current.calls.onOverlay(overlay)
        return true
    }

    /**
     * Hands a notice to the resumed game's own host; false when no built-in game is in front.
     */
    fun deliverNotice(notice: ResolvedNotice): Boolean {
        val current = claim ?: return false
        current.calls.onNotice(notice)
        return true
    }
}
