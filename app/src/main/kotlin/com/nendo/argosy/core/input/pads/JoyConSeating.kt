package com.nendo.argosy.core.input.pads

/**
 * A connected Joy-Con half, by the id of that half alone.
 */
data class JoyConHalf(val side: JoyConSide, val controllerId: String, val deviceId: Int)

sealed interface JoyConRole {
    /**
     * Seated by nobody. It reads upright.
     */
    data object Loose : JoyConRole

    /**
     * Seated alone, held sideways.
     */
    data object Sideways : JoyConRole

    /**
     * Seated together with its other half. Both read as the left half's input device.
     */
    data class Paired(val pairId: String, val leftDeviceId: Int, val rightDeviceId: Int) : JoyConRole

    /**
     * Seated as a pair that lost its other half during this game.
     */
    data class Waiting(val pairId: String) : JoyConRole
}

/**
 * How Joy-Cons are seated: the saved [pairs] and the halves saved alone, held [sideways]. [inGame]
 * is on while a built-in game is in front, and [played] holds the pairs that were whole in it.
 */
data class JoyConSeating(
    val pairs: Set<String> = emptySet(),
    val sideways: Set<String> = emptySet(),
    val inGame: Boolean = false,
    val played: Set<String> = emptySet()
) {
    fun withOrder(controllerIds: Collection<String>): JoyConSeating {
        val saved = controllerIds.filterTo(mutableSetOf(), JoyConIds::isPair)
        return copy(
            pairs = saved,
            sideways = controllerIds.filterTo(mutableSetOf()) { JoyConIds.sideOf(it) != null },
            played = played intersect saved
        )
    }

    /**
     * Marks the pairs whose halves are both in [connected] as part of the running game.
     */
    fun notingWhole(connected: Set<String>): JoyConSeating =
        if (!inGame) this else copy(played = played + pairs.filter { connected.containsAll(JoyConIds.padsOf(it)) })

    /**
     * The role of [half] while [connected] halves are present, by controller id with their device ids.
     */
    fun roleOf(half: String, connected: Map<String, Int>): JoyConRole {
        val pair = pairs.firstOrNull { half in JoyConIds.padsOf(it) }
        if (pair != null) {
            val (left, right) = JoyConIds.padsOf(pair).map(connected::get)
            if (left != null && right != null) return JoyConRole.Paired(pair, left, right)
            if (inGame && pair in played) return JoyConRole.Waiting(pair)
        }
        return if (half in sideways) JoyConRole.Sideways else JoyConRole.Loose
    }
}
