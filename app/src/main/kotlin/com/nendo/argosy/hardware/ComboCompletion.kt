package com.nendo.argosy.hardware

/**
 * When a key going down completes a combo. [held] and [heldBefore] are the keys down on the same
 * reader; [held] includes [keyCode], [heldBefore] does not.
 */
object ComboCompletion {
    /**
     * The global Back and screenshot rule: [keyCode] is the combo's last key and every key of the
     * combo is held.
     */
    fun lastKeyCompletes(combo: List<Int>, keyCode: Int, held: Set<Int>): Boolean =
        combo.size >= SystemHotkeyCombos.MIN_KEYS && keyCode == combo.last() && held.containsAll(combo)

    /**
     * The in-game hotkey rule: [keyCode] is the press that makes every key of the combo held, in
     * any order.
     */
    fun anyOrderCompletes(combo: Set<Int>, keyCode: Int, heldBefore: Set<Int>): Boolean =
        combo.isNotEmpty() && !heldBefore.containsAll(combo) && (heldBefore + keyCode).containsAll(combo)
}
