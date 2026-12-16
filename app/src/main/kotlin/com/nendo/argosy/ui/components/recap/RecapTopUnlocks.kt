package com.nendo.argosy.ui.components.recap

import com.nendo.argosy.domain.model.SessionUnlock

/**
 * The unlocks a recap leads with: the [limit] worth the most points, most points first. When a
 * tie would overfill the slots, an unlock from a game not yet picked goes first, then the most
 * recent one.
 */
object RecapTopUnlocks {

    const val DEFAULT_LIMIT = 3

    fun pick(unlocks: List<SessionUnlock>, limit: Int = DEFAULT_LIMIT): List<SessionUnlock> {
        if (limit <= 0) return emptyList()
        val picked = mutableListOf<SessionUnlock>()
        val tiers = unlocks.groupBy { it.points ?: 0 }.toSortedMap(compareByDescending<Int> { it })
        for (tier in tiers.values) {
            val remaining = tier.sortedByDescending { it.unlockedAt }.toMutableList()
            while (remaining.isNotEmpty() && picked.size < limit) {
                val games = picked.map { it.gameTitle }.toSet()
                val next = if (remaining.size > limit - picked.size) {
                    remaining.firstOrNull { it.gameTitle !in games } ?: remaining.first()
                } else {
                    remaining.first()
                }
                remaining.remove(next)
                picked += next
            }
            if (picked.size >= limit) break
        }
        return picked
    }
}
