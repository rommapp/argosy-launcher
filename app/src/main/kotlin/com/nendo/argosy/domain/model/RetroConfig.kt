package com.nendo.argosy.domain.model

import org.json.JSONObject

/**
 * Where the 16-bit look takes its accent from: the player's own color, or the console or the cover
 * of the game last selected.
 */
enum class RetroAccentFrom { MINE, CONSOLE, COVER }

/**
 * The most colors a cover is drawn with. [limit] is null for as many as it has.
 */
enum class RetroCoverColors(val limit: Int?) {
    SIXTEEN(16),
    FORTY_EIGHT(48),
    ALL(null)
}

/**
 * The console drawn around the screen. [MATCH_MODE] is the SNES in light mode and the Genesis in
 * dark mode.
 */
enum class RetroShell { MATCH_GAME, MATCH_MODE, SNES, GENESIS }

/**
 * What is behind the pages: the console's own drifting pattern, the art of the selected game, or
 * the backdrop chosen in Theme.
 */
enum class RetroBackdropKind { PATTERN, GAME_ART, THEME }

/**
 * What a notice is drawn as: a piece of the console with a display in it, a title card its art
 * stands out of, or a window like the menus.
 */
enum class RetroNotices { PLATE, CARD, WINDOW }

/**
 * The 16-bit layout's settings. [accentStrength] runs from 0, grey, to 100, full color, and
 * [windowShade] from 0, the lightest windows, to 100, nearly black ones.
 */
data class RetroConfig(
    val accentFrom: RetroAccentFrom = RetroAccentFrom.MINE,
    val accentStrength: Int = PERCENT.last,
    val windowShade: Int = 40,
    val coverColors: RetroCoverColors = RetroCoverColors.FORTY_EIGHT,
    val scanlines: Boolean = false,
    val shell: RetroShell = RetroShell.MATCH_GAME,
    val backdrop: RetroBackdropKind = RetroBackdropKind.PATTERN,
    val notices: RetroNotices = RetroNotices.PLATE
) : HomeLayoutConfig {
    override val kind: HomeLayoutKind get() = HomeLayoutKind.RETRO

    fun withOwnAccent(): RetroConfig = copy(accentFrom = RetroAccentFrom.MINE)

    fun toJson(): JSONObject = JSONObject().apply {
        put(KEY_ACCENT_FROM, accentFrom.name)
        put(KEY_ACCENT_STRENGTH, accentStrength)
        put(KEY_WINDOW_SHADE, windowShade)
        put(KEY_COVER_COLORS, coverColors.name)
        put(KEY_SCANLINES, scanlines)
        put(KEY_SHELL, shell.name)
        put(KEY_BACKDROP, backdrop.name)
        put(KEY_NOTICES, notices.name)
    }

    companion object {
        val PERCENT = 0..100

        private const val KEY_ACCENT_FROM = "accentFrom"
        private const val KEY_ACCENT_STRENGTH = "accentStrength"
        private const val KEY_WINDOW_SHADE = "windowShade"
        private const val KEY_COVER_COLORS = "coverColors"
        private const val KEY_SCANLINES = "scanlines"
        private const val KEY_SHELL = "shell"
        private const val KEY_BACKDROP = "backdrop"
        private const val KEY_NOTICES = "notices"

        fun fromJson(json: JSONObject?): RetroConfig {
            val defaults = RetroConfig()
            if (json == null) return defaults
            return RetroConfig(
                accentFrom = enumOrDefault(json.optString(KEY_ACCENT_FROM), defaults.accentFrom),
                accentStrength = json.optInt(KEY_ACCENT_STRENGTH, defaults.accentStrength).coerceIn(PERCENT),
                windowShade = json.optInt(KEY_WINDOW_SHADE, defaults.windowShade).coerceIn(PERCENT),
                coverColors = enumOrDefault(json.optString(KEY_COVER_COLORS), defaults.coverColors),
                scanlines = json.optBoolean(KEY_SCANLINES, defaults.scanlines),
                shell = enumOrDefault(json.optString(KEY_SHELL), defaults.shell),
                backdrop = enumOrDefault(json.optString(KEY_BACKDROP), defaults.backdrop),
                notices = enumOrDefault(json.optString(KEY_NOTICES), defaults.notices)
            )
        }
    }
}

internal inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, fallback: T): T =
    raw?.takeIf { it.isNotBlank() }
        ?.let { name -> enumValues<T>().firstOrNull { it.name == name } }
        ?: fallback
