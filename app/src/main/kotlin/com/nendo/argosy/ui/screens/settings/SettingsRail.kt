package com.nendo.argosy.ui.screens.settings

import androidx.annotation.StringRes
import com.nendo.argosy.R

enum class SettingsRailGroup(@StringRes val titleRes: Int) {
    LAUNCHER(R.string.settings_main_section_launcher),
    GAMEPLAY(R.string.settings_main_section_gameplay),
    LIBRARY(R.string.settings_main_section_library),
    CONNECTIONS(R.string.settings_main_section_connections),
    SYSTEM(R.string.settings_main_section_system)
}

/**
 * One entry of the Settings rail, in rail order. [section] is the section whose rows show beside
 * the rail while the entry is selected. Search and Android Settings have no section of their own
 * and are hosted by [SettingsSection.MAIN].
 */
enum class SettingsRailEntry(
    val group: SettingsRailGroup?,
    @StringRes val titleRes: Int,
    val section: SettingsSection
) {
    SEARCH(null, R.string.settings_search_row_title, SettingsSection.MAIN),
    THEME(SettingsRailGroup.LAUNCHER, R.string.settings_main_theme_title, SettingsSection.THEME),
    PRESENTATION(
        SettingsRailGroup.LAUNCHER,
        R.string.settings_main_presentation_title,
        SettingsSection.PRESENTATION_PAGES
    ),
    INTERFACE(SettingsRailGroup.LAUNCHER, R.string.settings_main_interface_title, SettingsSection.INTERFACE),
    CONTROLLER(SettingsRailGroup.LAUNCHER, R.string.settings_main_controller_title, SettingsSection.CONTROLLER),
    NAVIGATION(SettingsRailGroup.LAUNCHER, R.string.settings_main_navigation_title, SettingsSection.NAVIGATION),
    SHORTCUTS(SettingsRailGroup.LAUNCHER, R.string.settings_main_shortcuts_title, SettingsSection.SHORTCUTS),
    AUDIO(SettingsRailGroup.LAUNCHER, R.string.settings_main_audio_title, SettingsSection.AUDIO),
    DISPLAYS(SettingsRailGroup.LAUNCHER, R.string.settings_main_displays_title, SettingsSection.DISPLAYS),
    BUILTIN_EMULATOR(
        SettingsRailGroup.GAMEPLAY,
        R.string.settings_main_builtin_emulator_title,
        SettingsSection.BUILTIN_EMULATOR
    ),
    SAVES(SettingsRailGroup.GAMEPLAY, R.string.settings_main_saves_title, SettingsSection.SAVES),
    RETRO_ACHIEVEMENTS(
        SettingsRailGroup.GAMEPLAY,
        R.string.settings_main_retroachievements_title,
        SettingsSection.RETRO_ACHIEVEMENTS
    ),
    BIOS(SettingsRailGroup.GAMEPLAY, R.string.settings_main_bios_title, SettingsSection.BIOS),
    DRIVERS(SettingsRailGroup.GAMEPLAY, R.string.settings_main_drivers_title, SettingsSection.DRIVERS),
    PERFORMANCE_PROFILES(
        SettingsRailGroup.GAMEPLAY,
        R.string.settings_main_performance_profiles_title,
        SettingsSection.PERFORMANCE_PROFILES
    ),
    PLATFORMS(SettingsRailGroup.LIBRARY, R.string.settings_main_platforms_title, SettingsSection.PLATFORMS),
    STORAGE(SettingsRailGroup.LIBRARY, R.string.settings_main_storage_title, SettingsSection.STORAGE),
    PLAY_TIME(SettingsRailGroup.LIBRARY, R.string.settings_main_play_time_title, SettingsSection.PLAY_TIME),
    NETWORK_BLUETOOTH(
        SettingsRailGroup.CONNECTIONS,
        R.string.settings_main_network_title,
        SettingsSection.NETWORK_BLUETOOTH
    ),
    ROMM(SettingsRailGroup.CONNECTIONS, R.string.settings_main_romm_title, SettingsSection.ROMM),
    METADATA_PROVIDERS(
        SettingsRailGroup.CONNECTIONS,
        R.string.settings_main_metadata_title,
        SettingsSection.METADATA_PROVIDERS
    ),
    STEAM(SettingsRailGroup.CONNECTIONS, R.string.settings_main_steam_title, SettingsSection.STEAM_SETTINGS),
    JELLYFIN(SettingsRailGroup.CONNECTIONS, R.string.settings_main_jellyfin_title, SettingsSection.JELLYFIN),
    NAVIDROME(SettingsRailGroup.CONNECTIONS, R.string.settings_navidrome_main_title, SettingsSection.NAVIDROME),
    AUDIOBOOKSHELF(
        SettingsRailGroup.CONNECTIONS,
        R.string.settings_audiobookshelf_rail_title,
        SettingsSection.AUDIOBOOKSHELF
    ),
    SOCIAL(SettingsRailGroup.CONNECTIONS, R.string.settings_main_social_title, SettingsSection.SOCIAL),
    PERMISSIONS(SettingsRailGroup.SYSTEM, R.string.settings_main_permissions_title, SettingsSection.PERMISSIONS),
    MANAGED_INSTALLERS(
        SettingsRailGroup.SYSTEM,
        R.string.settings_main_installers_title,
        SettingsSection.MANAGED_INSTALLERS
    ),
    DEVICE_SETTINGS(SettingsRailGroup.SYSTEM, R.string.settings_main_device_title, SettingsSection.MAIN),
    ABOUT(SettingsRailGroup.SYSTEM, R.string.settings_main_about_title, SettingsSection.ABOUT)
}

internal fun settingsRailEntries(state: SettingsUiState): List<SettingsRailEntry> =
    SettingsRailEntry.entries.filter {
        it != SettingsRailEntry.PERFORMANCE_PROFILES || state.performanceProfiles.available
    }

internal fun settingsRailEntryFor(section: SettingsSection): SettingsRailEntry? =
    SettingsRailEntry.entries.firstOrNull { it.section == section && it.section != SettingsSection.MAIN }

internal fun settingsRailParentOf(section: SettingsSection): SettingsRailEntry? = when (section) {
    SettingsSection.ACCOUNTS -> SettingsRailEntry.ROMM
    SettingsSection.CONTROLS -> SettingsRailEntry.NAVIGATION
    else -> null
}

internal val SettingsRailEntry.opensOutside: Boolean
    get() = this == SettingsRailEntry.DEVICE_SETTINGS

internal val SettingsUiState.isRailRoot: Boolean
    get() = backStack.isEmpty()

internal val SettingsUiState.railAhead: Boolean
    get() = isRailRoot && railFocused && railEntry.section != currentSection

internal fun SettingsUiState.railSelected(entry: SettingsRailEntry): SettingsUiState = copy(
    railEntry = entry,
    openedAtSection = false,
    backStack = emptyList(),
    currentSection = entry.section,
    focusedIndex = 0,
    railFocused = railFocused || entry.opensOutside
)

internal fun SettingsUiState.railNeighbour(delta: Int, wrap: Boolean = false): SettingsRailEntry? {
    val entries = settingsRailEntries(this)
    val current = entries.indexOf(railEntry).coerceAtLeast(0)
    val target = if (wrap) (current + delta).mod(entries.size) else (current + delta).coerceIn(0, entries.lastIndex)
    return entries[target].takeIf { it != railEntry }
}

internal fun SettingsUiState.rowsEntered(): SettingsUiState =
    if (railFocused && !(isRailRoot && railEntry.opensOutside)) copy(railFocused = false) else this

internal fun SettingsUiState.railReturned(): SettingsUiState =
    if (isRailRoot && !railFocused) copy(railFocused = true) else this

internal fun rowPressMoved(handled: Boolean, boundary: Boolean): Boolean = handled && !boundary

internal enum class RowLeftOutcome { STAY, BACK, RAIL }

internal fun rowLeftOutcome(moved: Boolean, isRepeat: Boolean, isRailRoot: Boolean): RowLeftOutcome = when {
    moved || isRepeat -> RowLeftOutcome.STAY
    isRailRoot -> RowLeftOutcome.RAIL
    else -> RowLeftOutcome.BACK
}

internal fun stepsRail(state: SettingsUiState): Boolean =
    state.railFocused || (state.isRailRoot && state.currentSection !in SHOULDER_OWNING_SECTIONS)

internal val SHOULDER_OWNING_SECTIONS = setOf(SettingsSection.NETWORK_BLUETOOTH)

internal val FULL_SCREEN_SECTIONS = setOf(SettingsSection.SHADER_STACK, SettingsSection.FRAME_PICKER)

internal const val NO_ROW_FOCUS = -1

internal fun SettingsUiState.withRailFocusHidingRowFocus(): SettingsUiState =
    if (railFocused) copy(focusedIndex = NO_ROW_FOCUS) else this
