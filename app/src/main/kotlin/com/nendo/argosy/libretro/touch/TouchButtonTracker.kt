package com.nendo.argosy.libretro.touch

import androidx.compose.ui.geometry.Offset

/**
 * Follows the fingers on a set of buttons, so a finger that slides from one button to the next
 * releases the first and presses the second. [buttonAt] names the button under a point.
 */
class TouchButtonTracker(
    private val buttonAt: (Offset) -> String?,
    private val onPress: (String) -> Unit,
    private val onRelease: (String) -> Unit
) {
    private val fingers = mutableMapOf<Long, String>()

    /**
     * Reports finger [id] at [position], and returns whether it has just moved onto a button.
     */
    fun update(id: Long, position: Offset, pressed: Boolean): Boolean {
        val held = fingers[id]
        val hit = if (pressed) buttonAt(position) else null
        if (hit == held) return false
        val alreadyDown = hit in fingers.values
        fingers.remove(id)
        if (hit != null) fingers[id] = hit
        if (held != null && held !in fingers.values) onRelease(held)
        if (hit != null && !alreadyDown) onPress(hit)
        return hit != null
    }

    fun releaseAll() {
        val held = fingers.values.toSet()
        fingers.clear()
        held.forEach(onRelease)
    }
}
