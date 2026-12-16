package com.nendo.argosy.data.model

/**
 * An achievement the player earned, whichever service awarded it. [badgePath] is an image file on
 * this device or a web address, null when there is neither.
 */
data class EarnedTrophy(val title: String, val badgePath: String?, val earnedAt: Long)
