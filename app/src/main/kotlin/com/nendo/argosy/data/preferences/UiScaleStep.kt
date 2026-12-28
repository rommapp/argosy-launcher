package com.nendo.argosy.data.preferences

/**
 * A named step of the whole-UI scale, measured from the scale computed for the display.
 * [token] is the stored value.
 */
enum class UiScaleStep(val token: String) {
    COMPACT("COMPACT"),
    DEFAULT("DEFAULT"),
    LARGE("LARGE"),
    EXTRA_LARGE("EXTRA_LARGE");

    companion object {
        fun fromString(value: String?): UiScaleStep =
            entries.find { it.token == value } ?: DEFAULT

        /**
         * The steps offered on a screen with room for steps up to [largest].
         */
        fun upTo(largest: UiScaleStep): List<UiScaleStep> = entries.filter { it <= largest }
    }
}
