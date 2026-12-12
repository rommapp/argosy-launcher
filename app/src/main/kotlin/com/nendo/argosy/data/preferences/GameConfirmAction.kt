package com.nendo.argosy.data.preferences

/**
 * The "Confirm on a Game" value earlier versions stored. Read once to carry a player's choice into
 * their game buttons; nothing writes it any more.
 */
enum class GameConfirmAction {
    PLAY, DETAILS;

    companion object {
        fun fromString(value: String?): GameConfirmAction =
            entries.find { it.name == value } ?: PLAY
    }
}
