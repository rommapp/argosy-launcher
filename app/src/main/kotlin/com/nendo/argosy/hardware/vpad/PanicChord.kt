package com.nendo.argosy.hardware.vpad

/**
 * The layer 3 release chord: Select, Start, L1 and R1 held together for [HOLD_NANOS], or Start,
 * L1, R1 and L2 on a pad whose layout has no Select. Matched on Android keycode labels after the
 * source key layout.
 */
class PanicChord(hasSelect: Boolean) {
    private val chord = if (hasSelect) WITH_SELECT else WITHOUT_SELECT
    private var heldSince: Long? = null

    /**
     * Whether the chord has been held for the full time at [nowNanos], given the labels held now.
     */
    fun update(held: Set<String>, nowNanos: Long): Boolean {
        if (!held.containsAll(chord)) {
            heldSince = null
            return false
        }
        val since = heldSince ?: nowNanos.also { heldSince = it }
        return nowNanos - since >= HOLD_NANOS
    }

    companion object {
        const val HOLD_NANOS = 5_000_000_000L
        val WITH_SELECT = setOf("BUTTON_SELECT", "BUTTON_START", "BUTTON_L1", "BUTTON_R1")
        val WITHOUT_SELECT = setOf("BUTTON_START", "BUTTON_L1", "BUTTON_R1", "BUTTON_L2")
    }
}
