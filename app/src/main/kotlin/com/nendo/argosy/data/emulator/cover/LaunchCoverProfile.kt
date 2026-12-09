package com.nendo.argosy.data.emulator.cover

data class LaunchCoverProfile(
    val emulatorPackage: String,
    val gameScreenMarker: String,
    val gameStartMarker: String,
    val gameStartLine: Regex
) {
    fun gameExecutable(logLine: String): String? =
        gameStartLine.find(logLine)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
}

object LaunchCoverProfiles {
    private const val GAMENATIVE_PACKAGE = "app.gamenative"
    private const val GAMENATIVE_GAME_START = "Initiated CPU pinning for:"
    private const val GAMENATIVE_GAME_SCREEN = "onDestinationChanged to xserver"

    private val profiles = listOf(
        LaunchCoverProfile(
            emulatorPackage = GAMENATIVE_PACKAGE,
            gameScreenMarker = GAMENATIVE_GAME_SCREEN,
            gameStartMarker = GAMENATIVE_GAME_START,
            gameStartLine = Regex("""Initiated CPU pinning for: (.+\.exe)""", RegexOption.IGNORE_CASE)
        )
    )

    fun forPackage(packageName: String?): LaunchCoverProfile? =
        profiles.firstOrNull { it.emulatorPackage == packageName }
}
