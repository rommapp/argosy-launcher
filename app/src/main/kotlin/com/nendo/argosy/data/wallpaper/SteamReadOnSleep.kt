package com.nendo.argosy.data.wallpaper

import kotlinx.coroutines.withTimeoutOrNull

internal class SteamReadOnSleep(private val budgetMs: Long) {
    @Volatile
    private var hasPlayedSinceRead = true

    fun onPlay() {
        hasPlayedSinceRead = true
    }

    suspend fun read(isDue: suspend () -> Boolean, ask: suspend () -> Boolean): Boolean {
        if (!hasPlayedSinceRead || !isDue()) return false
        hasPlayedSinceRead = false
        return withTimeoutOrNull(budgetMs) { ask() } == true
    }
}
