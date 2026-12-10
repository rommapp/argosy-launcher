package com.nendo.argosy.data.preferences

/**
 * What Confirm does on a game in a list or grid: [PLAY] runs the game's primary action, [DETAILS]
 * opens its details. [other] is the one a held gamepad Confirm runs.
 */
enum class GameConfirmAction {
    PLAY, DETAILS;

    val other: GameConfirmAction
        get() = when (this) {
            PLAY -> DETAILS
            DETAILS -> PLAY
        }

    companion object {
        fun fromString(value: String?): GameConfirmAction =
            entries.find { it.name == value } ?: PLAY
    }
}
