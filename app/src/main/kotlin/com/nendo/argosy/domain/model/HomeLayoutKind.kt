package com.nendo.argosy.domain.model

/**
 * The Home layouts. One that [needsRoom] is left out on a screen too small for it, and one that
 * [needsLandscape] on a screen that isn't wider than it is tall.
 */
enum class HomeLayoutKind(val needsRoom: Boolean, val needsLandscape: Boolean = false) {
    CAROUSEL(needsRoom = true),
    AUTO_GRID(needsRoom = false),
    CUSTOM_GRID(needsRoom = false),
    COLUMNS(needsRoom = true),
    RETRO(needsRoom = true, needsLandscape = true);

    /**
     * Whether the layout is one row of covers under a list of sections.
     */
    val showsOneRow: Boolean get() = this == CAROUSEL || this == RETRO
}
