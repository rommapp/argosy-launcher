package com.nendo.argosy.data.model

/**
 * An achievement the player earned, whichever service awarded it. [badgePath] is an image file on
 * this device, null when none is stored.
 */
data class EarnedTrophy(val title: String, val badgePath: String?, val earnedAt: Long)
