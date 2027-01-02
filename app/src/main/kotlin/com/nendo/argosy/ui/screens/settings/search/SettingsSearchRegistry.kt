package com.nendo.argosy.ui.screens.settings.search

import com.nendo.argosy.R
import com.nendo.argosy.ui.common.DisplayText
import com.nendo.argosy.ui.input.ButtonGlyphs
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.PlatformDetailState
import com.nendo.argosy.ui.screens.settings.menu.SettingsLayout
import com.nendo.argosy.ui.screens.settings.routePushSection
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.sections.BuiltinVideoLayoutState
import com.nendo.argosy.ui.screens.settings.sections.builtinControlsRow
import com.nendo.argosy.ui.screens.settings.sections.builtinControlsSettings
import com.nendo.argosy.ui.screens.settings.sections.builtinEmulatorSettings
import com.nendo.argosy.ui.screens.settings.sections.builtinSavesRow
import com.nendo.argosy.ui.screens.settings.sections.builtinSavesSettings
import com.nendo.argosy.ui.screens.settings.sections.builtinVideoLayout
import com.nendo.argosy.ui.screens.settings.sections.builtinVideoRow
import com.nendo.argosy.ui.screens.settings.sections.createPlatformDetailLayout
import com.nendo.argosy.ui.screens.settings.sections.globalControlsState
import com.nendo.argosy.ui.screens.settings.sections.homeScreenSettings
import com.nendo.argosy.ui.screens.settings.sections.librarySettings
import com.nendo.argosy.ui.screens.settings.sections.navigationControlsRow
import com.nendo.argosy.ui.screens.settings.sections.navigationGameButtonsRow
import com.nendo.argosy.ui.screens.settings.sections.navigationSettings
import com.nendo.argosy.ui.screens.settings.sections.controlsGuideSettings
import com.nendo.argosy.ui.screens.settings.sections.gameButtonsSettings
import com.nendo.argosy.ui.screens.settings.sections.platformDetailVisibilityOf
import com.nendo.argosy.ui.screens.settings.sections.presentationSettings
import com.nendo.argosy.ui.screens.settings.sections.aboutSettings
import com.nendo.argosy.ui.screens.settings.sections.hasRommConnection
import com.nendo.argosy.ui.screens.settings.sections.jellyfinFormOpen
import com.nendo.argosy.ui.screens.settings.sections.jellyfinSettings
import com.nendo.argosy.ui.screens.settings.sections.metadataProvidersSettings
import com.nendo.argosy.ui.screens.settings.sections.audiobookshelfFormOpen
import com.nendo.argosy.ui.screens.settings.sections.audiobookshelfSettings
import com.nendo.argosy.ui.screens.settings.sections.navidromeFormOpen
import com.nendo.argosy.ui.screens.settings.sections.navidromeSettings
import com.nendo.argosy.ui.screens.settings.sections.permissionsLayout
import com.nendo.argosy.ui.screens.settings.sections.raFormOpen
import com.nendo.argosy.ui.screens.settings.sections.raSettings
import com.nendo.argosy.ui.screens.settings.sections.rommSettings
import com.nendo.argosy.ui.screens.settings.sections.rommSyncSettingsRow
import com.nendo.argosy.ui.screens.settings.sections.savesSettings
import com.nendo.argosy.ui.screens.settings.sections.shortcutsSettings
import com.nendo.argosy.ui.screens.settings.sections.socialSettings
import com.nendo.argosy.ui.screens.settings.sections.syncSettingsList
import com.nendo.argosy.ui.screens.settings.sections.ambientLedSettings
import com.nendo.argosy.ui.screens.settings.sections.audioCustomizeSoundsRow
import com.nendo.argosy.ui.screens.settings.sections.audioSettings
import com.nendo.argosy.ui.screens.settings.sections.customizeSoundsSettings
import com.nendo.argosy.ui.screens.settings.sections.displaysAmbientLedRow
import com.nendo.argosy.ui.screens.settings.sections.displaysControllerGripRow
import com.nendo.argosy.ui.screens.settings.sections.displaysPresentationScreenRow
import com.nendo.argosy.ui.screens.settings.sections.displaysSettings
import com.nendo.argosy.ui.screens.settings.sections.themeSettings
import com.nendo.argosy.ui.screens.settings.sections.StorageCachesLayoutState
import com.nendo.argosy.ui.screens.settings.sections.StorageItem
import com.nendo.argosy.ui.screens.settings.sections.StorageLayoutState
import com.nendo.argosy.ui.screens.settings.sections.biosSettingsLayout
import com.nendo.argosy.ui.screens.settings.sections.boxArtSettings
import com.nendo.argosy.ui.screens.settings.sections.controllerGripSettings
import com.nendo.argosy.ui.screens.settings.sections.controllerSettings
import com.nendo.argosy.ui.screens.settings.sections.createStorageLayoutInfo
import com.nendo.argosy.ui.screens.settings.sections.interfaceSettings
import com.nendo.argosy.ui.screens.settings.sections.presentationBoxArtRow
import com.nendo.argosy.ui.screens.settings.sections.presentationHomeScreenRow
import com.nendo.argosy.ui.screens.settings.sections.presentationLibraryRow
import com.nendo.argosy.ui.screens.settings.sections.presentationPagesSettings
import com.nendo.argosy.ui.screens.settings.sections.storageCachesLayout
import com.nendo.argosy.ui.screens.settings.sections.storageFocusIndexOf
import com.nendo.argosy.ui.screens.settings.sections.storageLayout
import com.nendo.argosy.ui.screens.settings.sections.themeBackdropSettings
import com.nendo.argosy.ui.screens.settings.sections.themeBackdropRow
import com.nendo.argosy.ui.screens.settings.sections.themeFontsRow
import com.nendo.argosy.ui.screens.settings.sections.themeFontsSettings

internal enum class SettingsSearchProvider {
    ENABLED_PLATFORMS,
    ENABLED_PLATFORM_ROWS,
    DOWNLOADED_CORE_OPTIONS,
    OVERLAY_EDITOR_ROWS
}

internal sealed interface SettingsSearchSource {
    val section: SettingsSection

    class Rows<Item : Any, State>(
        override val section: SettingsSection,
        val path: List<Int>,
        val layout: SettingsLayout<Item, State>,
        val stateOf: (SettingsUiState) -> State,
        val keyOf: (Item) -> String,
        val reachable: (SettingsUiState) -> Boolean = { true },
        val open: (SettingsViewModel) -> Unit
    ) : SettingsSearchSource {
        fun entries(ui: SettingsUiState, glyphs: ButtonGlyphs): List<SettingsSearchEntry> {
            if (!reachable(ui)) return emptyList()
            val crumbs = path.map { DisplayText.Res(it) }
            return layout.focusableItems(stateOf(ui)).mapNotNull { item ->
                val row = item as? SearchableSetting ?: return@mapNotNull null
                SettingsSearchEntry(
                    target = SettingsSearchTarget.Row(section, keyOf(item)),
                    label = DisplayText.Res(row.shownLabelRes(glyphs)),
                    keywords = row.searchKeywords(),
                    path = crumbs
                )
            }
        }

        fun focusIndexOf(key: String, ui: SettingsUiState): Int =
            layout.focusableItems(stateOf(ui)).indexOfFirst { keyOf(it) == key }
    }

    class Provided(
        override val section: SettingsSection,
        val provider: SettingsSearchProvider
    ) : SettingsSearchSource

    class NotSearchable(override val section: SettingsSection) : SettingsSearchSource

    class NotYetIndexed(override val section: SettingsSection) : SettingsSearchSource
}

internal fun settingsSearchSource(section: SettingsSection): SettingsSearchSource = when (section) {
    SettingsSection.MAIN -> SettingsSearchSource.NotSearchable(SettingsSection.MAIN)
    SettingsSection.ACCOUNTS -> SettingsSearchSource.NotSearchable(SettingsSection.ACCOUNTS)
    SettingsSection.ROMM -> SettingsSearchSource.Rows(
        section = SettingsSection.ROMM,
        path = listOf(R.string.settings_search_crumb_romm),
        layout = rommSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        reachable = { !it.server.rommConfiguring },
        open = { it.navigateToSection(SettingsSection.ROMM) }
    )
    SettingsSection.SAVES -> SettingsSearchSource.Rows(
        section = SettingsSection.SAVES,
        path = listOf(R.string.settings_search_crumb_saves),
        layout = savesSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        open = { it.navigateToSection(SettingsSection.SAVES) }
    )
    SettingsSection.SYNC_SETTINGS -> SettingsSearchSource.Rows(
        section = SettingsSection.SYNC_SETTINGS,
        path = listOf(R.string.settings_search_crumb_romm, R.string.settings_search_crumb_sync_settings),
        layout = syncSettingsList.layout,
        stateOf = { it },
        keyOf = { it.key },
        reachable = { hasRommConnection(it.server) && !it.server.rommConfiguring },
        open = { vm ->
            val parentFocus = rommSettings.layout.focusIndexOf(rommSyncSettingsRow, vm.uiState.value)
            vm.navigateToSection(SettingsSection.ROMM)
            vm.setFocusIndex(parentFocus)
            vm.navigateToSection(SettingsSection.SYNC_SETTINGS)
        }
    )
    SettingsSection.STEAM_SETTINGS -> SettingsSearchSource.NotSearchable(SettingsSection.STEAM_SETTINGS)
    SettingsSection.JELLYFIN -> SettingsSearchSource.Rows(
        section = SettingsSection.JELLYFIN,
        path = listOf(R.string.settings_search_crumb_jellyfin),
        layout = jellyfinSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        reachable = { !jellyfinFormOpen(it) },
        open = { it.navigateToSection(SettingsSection.JELLYFIN) }
    )
    SettingsSection.NAVIDROME -> SettingsSearchSource.Rows(
        section = SettingsSection.NAVIDROME,
        path = listOf(R.string.settings_navidrome_search_crumb),
        layout = navidromeSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        reachable = { !navidromeFormOpen(it) },
        open = { it.navigateToSection(SettingsSection.NAVIDROME) }
    )
    SettingsSection.AUDIOBOOKSHELF -> SettingsSearchSource.Rows(
        section = SettingsSection.AUDIOBOOKSHELF,
        path = listOf(R.string.settings_audiobookshelf_search_crumb),
        layout = audiobookshelfSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        reachable = { !audiobookshelfFormOpen(it) },
        open = { it.navigateToSection(SettingsSection.AUDIOBOOKSHELF) }
    )
    SettingsSection.AUDIOBOOKSHELF_SERVER -> SettingsSearchSource.NotSearchable(SettingsSection.AUDIOBOOKSHELF_SERVER)
    SettingsSection.NETWORK_BLUETOOTH -> SettingsSearchSource.NotSearchable(SettingsSection.NETWORK_BLUETOOTH)
    SettingsSection.RETRO_ACHIEVEMENTS -> SettingsSearchSource.Rows(
        section = SettingsSection.RETRO_ACHIEVEMENTS,
        path = listOf(R.string.settings_search_crumb_retroachievements),
        layout = raSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        reachable = { !raFormOpen(it) },
        open = { it.navigateToSection(SettingsSection.RETRO_ACHIEVEMENTS) }
    )
    SettingsSection.METADATA_PROVIDERS -> SettingsSearchSource.Rows(
        section = SettingsSection.METADATA_PROVIDERS,
        path = listOf(R.string.settings_metadata_search_crumb),
        layout = metadataProvidersSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        reachable = { it.metadataProviders.igdbEditor == null },
        open = { it.navigateToSection(SettingsSection.METADATA_PROVIDERS) }
    )
    SettingsSection.STORAGE -> SettingsSearchSource.Rows(
        section = SettingsSection.STORAGE,
        path = listOf(R.string.settings_search_crumb_storage),
        layout = storageLayout,
        stateOf = { StorageLayoutState.from(it) },
        keyOf = { it.key },
        open = { it.navigateToSection(SettingsSection.STORAGE) }
    )
    SettingsSection.STORAGE_GAMES -> SettingsSearchSource.NotSearchable(SettingsSection.STORAGE_GAMES)
    SettingsSection.STORAGE_MEDIA -> SettingsSearchSource.NotSearchable(SettingsSection.STORAGE_MEDIA)
    SettingsSection.STORAGE_AUDIOBOOKS -> SettingsSearchSource.NotSearchable(SettingsSection.STORAGE_AUDIOBOOKS)
    SettingsSection.STORAGE_PLATFORM_GAMES ->
        SettingsSearchSource.NotSearchable(SettingsSection.STORAGE_PLATFORM_GAMES)
    SettingsSection.STORAGE_CACHES -> SettingsSearchSource.Rows(
        section = SettingsSection.STORAGE_CACHES,
        path = listOf(R.string.settings_search_crumb_storage, R.string.settings_search_crumb_storage_caches),
        layout = storageCachesLayout,
        stateOf = { StorageCachesLayoutState.from(it) },
        keyOf = { it.key },
        open = { vm ->
            vm.navigateToSection(SettingsSection.STORAGE)
            vm.setFocusIndex(storageFocusIndexOf(StorageItem.CachesTile, createStorageLayoutInfo(vm.uiState.value)))
            vm.navigateToStorageCaches()
        }
    )
    SettingsSection.PLAY_TIME -> SettingsSearchSource.NotSearchable(SettingsSection.PLAY_TIME)
    SettingsSection.PLAY_TIME_PLATFORMS -> SettingsSearchSource.NotSearchable(SettingsSection.PLAY_TIME_PLATFORMS)
    SettingsSection.PLAY_TIME_DEVICES -> SettingsSearchSource.NotSearchable(SettingsSection.PLAY_TIME_DEVICES)
    SettingsSection.PLAY_TIME_GAMES -> SettingsSearchSource.NotSearchable(SettingsSection.PLAY_TIME_GAMES)
    SettingsSection.BIOS -> SettingsSearchSource.Rows(
        section = SettingsSection.BIOS,
        path = listOf(R.string.settings_search_crumb_bios),
        layout = biosSettingsLayout,
        stateOf = { },
        keyOf = { it.key },
        open = { it.navigateToSection(SettingsSection.BIOS) }
    )
    SettingsSection.THEME -> SettingsSearchSource.Rows(
        section = SettingsSection.THEME,
        path = listOf(R.string.settings_search_crumb_theme),
        layout = themeSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        open = { it.navigateToSection(SettingsSection.THEME) }
    )
    SettingsSection.AUDIO -> SettingsSearchSource.Rows(
        section = SettingsSection.AUDIO,
        path = listOf(R.string.settings_search_crumb_audio),
        layout = audioSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        open = { it.navigateToSection(SettingsSection.AUDIO) }
    )
    SettingsSection.CUSTOMIZE_SOUNDS -> SettingsSearchSource.Rows(
        section = SettingsSection.CUSTOMIZE_SOUNDS,
        path = listOf(R.string.settings_search_crumb_audio, R.string.settings_search_crumb_customize_sounds),
        layout = customizeSoundsSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        open = { vm ->
            vm.navigateToSection(SettingsSection.AUDIO)
            vm.setFocusIndex(audioSettings.layout.focusIndexOf(audioCustomizeSoundsRow, vm.uiState.value))
            routePushSection(vm, SettingsSection.CUSTOMIZE_SOUNDS)
        }
    )
    SettingsSection.THEME_FONTS -> SettingsSearchSource.Rows(
        section = SettingsSection.THEME_FONTS,
        path = listOf(R.string.settings_search_crumb_theme, R.string.settings_search_crumb_fonts),
        layout = themeFontsSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        reachable = { themeSettings.layout.focusIndexOf(themeFontsRow, it) >= 0 },
        open = { vm ->
            vm.navigateToSection(SettingsSection.THEME)
            vm.setFocusIndex(themeSettings.layout.focusIndexOf(themeFontsRow, vm.uiState.value))
            vm.navigateToThemeFonts()
        }
    )
    SettingsSection.THEME_BACKDROP -> SettingsSearchSource.Rows(
        section = SettingsSection.THEME_BACKDROP,
        path = listOf(R.string.settings_search_crumb_theme, R.string.settings_search_crumb_backdrop),
        layout = themeBackdropSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        reachable = { themeSettings.layout.focusIndexOf(themeBackdropRow, it) >= 0 },
        open = { vm ->
            vm.navigateToSection(SettingsSection.THEME)
            vm.setFocusIndex(themeSettings.layout.focusIndexOf(themeBackdropRow, vm.uiState.value))
            vm.navigateToThemeBackdrop()
        }
    )
    SettingsSection.PRESENTATION_PAGES -> SettingsSearchSource.Rows(
        section = SettingsSection.PRESENTATION_PAGES,
        path = listOf(R.string.settings_search_crumb_presentation),
        layout = presentationPagesSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        open = { it.navigateToSection(SettingsSection.PRESENTATION_PAGES) }
    )
    SettingsSection.INTERFACE -> SettingsSearchSource.Rows(
        section = SettingsSection.INTERFACE,
        path = listOf(R.string.settings_search_crumb_interface),
        layout = interfaceSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        open = { it.navigateToSection(SettingsSection.INTERFACE) }
    )
    SettingsSection.BOX_ART -> SettingsSearchSource.Rows(
        section = SettingsSection.BOX_ART,
        path = listOf(R.string.settings_search_crumb_presentation, R.string.settings_search_crumb_box_art),
        layout = boxArtSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        open = { vm ->
            vm.navigateToSection(SettingsSection.PRESENTATION_PAGES)
            vm.setFocusIndex(presentationPagesSettings.layout.focusIndexOf(presentationBoxArtRow, vm.uiState.value))
            vm.navigateToBoxArt()
        }
    )
    SettingsSection.CONTROLLER_GRIP -> SettingsSearchSource.Rows(
        section = SettingsSection.CONTROLLER_GRIP,
        path = listOf(R.string.settings_search_crumb_displays, R.string.settings_search_crumb_controller_grip),
        layout = controllerGripSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        open = { vm ->
            vm.navigateToSection(SettingsSection.DISPLAYS)
            vm.setFocusIndex(displaysSettings.layout.focusIndexOf(displaysControllerGripRow, vm.uiState.value))
            vm.navigateToControllerGrip()
        }
    )
    SettingsSection.HOME_SCREEN -> SettingsSearchSource.Rows(
        section = SettingsSection.HOME_SCREEN,
        path = listOf(R.string.settings_search_crumb_presentation, R.string.settings_search_crumb_home_screen),
        layout = homeScreenSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        open = { vm ->
            vm.navigateToSection(SettingsSection.PRESENTATION_PAGES)
            vm.setFocusIndex(presentationPagesSettings.layout.focusIndexOf(presentationHomeScreenRow, vm.uiState.value))
            vm.navigateToHomeScreen()
        }
    )
    SettingsSection.HOME_SECTIONS -> SettingsSearchSource.NotSearchable(SettingsSection.HOME_SECTIONS)
    SettingsSection.BACKDROP_PATTERNS -> SettingsSearchSource.NotSearchable(SettingsSection.BACKDROP_PATTERNS)
    SettingsSection.SCREENSAVER -> SettingsSearchSource.Rows(
        section = SettingsSection.SCREENSAVER,
        path = listOf(R.string.settings_search_crumb_presentation, R.string.screensaver_settings_crumb),
        layout = com.nendo.argosy.ui.screens.settings.sections.screensaverSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        open = { vm ->
            vm.navigateToSection(SettingsSection.PRESENTATION_PAGES)
            vm.setFocusIndex(
                presentationPagesSettings.layout.focusIndexOf(
                    com.nendo.argosy.ui.screens.settings.sections.presentationScreensaverRow, vm.uiState.value
                )
            )
            vm.navigateToScreensaver()
        }
    )
    SettingsSection.PRESENTATION -> SettingsSearchSource.Rows(
        section = SettingsSection.PRESENTATION,
        path = listOf(R.string.settings_search_crumb_displays, R.string.settings_search_crumb_presentation_screen),
        layout = presentationSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        reachable = { displaysSettings.layout.focusIndexOf(displaysPresentationScreenRow, it) >= 0 },
        open = { vm ->
            vm.navigateToSection(SettingsSection.DISPLAYS)
            vm.setFocusIndex(displaysSettings.layout.focusIndexOf(displaysPresentationScreenRow, vm.uiState.value))
            vm.navigateToPresentation()
        }
    )
    SettingsSection.LIBRARY_VIEW -> SettingsSearchSource.Rows(
        section = SettingsSection.LIBRARY_VIEW,
        path = listOf(R.string.settings_search_crumb_presentation, R.string.settings_search_crumb_library_view),
        layout = librarySettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        open = { vm ->
            vm.navigateToSection(SettingsSection.PRESENTATION_PAGES)
            vm.setFocusIndex(presentationPagesSettings.layout.focusIndexOf(presentationLibraryRow, vm.uiState.value))
            vm.navigateToLibraryView()
        }
    )
    SettingsSection.DISPLAYS -> SettingsSearchSource.Rows(
        section = SettingsSection.DISPLAYS,
        path = listOf(R.string.settings_search_crumb_displays),
        layout = displaysSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        open = { it.navigateToSection(SettingsSection.DISPLAYS) }
    )
    SettingsSection.SCREENS -> SettingsSearchSource.NotSearchable(SettingsSection.SCREENS)
    SettingsSection.LAUNCH_TARGETS -> SettingsSearchSource.NotSearchable(SettingsSection.LAUNCH_TARGETS)
    SettingsSection.AMBIENT_LED -> SettingsSearchSource.Rows(
        section = SettingsSection.AMBIENT_LED,
        path = listOf(R.string.settings_search_crumb_displays, R.string.settings_search_crumb_ambient_led),
        layout = ambientLedSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        reachable = { it.display.ambientLedAvailable },
        open = { vm ->
            vm.navigateToSection(SettingsSection.DISPLAYS)
            vm.setFocusIndex(displaysSettings.layout.focusIndexOf(displaysAmbientLedRow, vm.uiState.value))
            vm.navigateToAmbientLed()
        }
    )
    SettingsSection.CONTROLLER -> SettingsSearchSource.Rows(
        section = SettingsSection.CONTROLLER,
        path = listOf(R.string.settings_search_crumb_controller),
        layout = controllerSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        open = { it.navigateToSection(SettingsSection.CONTROLLER) }
    )
    SettingsSection.NAVIGATION -> SettingsSearchSource.Rows(
        section = SettingsSection.NAVIGATION,
        path = listOf(R.string.settings_search_crumb_navigation),
        layout = navigationSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        open = { it.navigateToSection(SettingsSection.NAVIGATION) }
    )
    SettingsSection.SHORTCUTS -> SettingsSearchSource.Rows(
        section = SettingsSection.SHORTCUTS,
        path = listOf(R.string.settings_search_crumb_shortcuts),
        layout = shortcutsSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        open = { it.navigateToSection(SettingsSection.SHORTCUTS) }
    )
    SettingsSection.GAME_BUTTONS -> SettingsSearchSource.Rows(
        section = SettingsSection.GAME_BUTTONS,
        path = listOf(R.string.settings_search_crumb_navigation, R.string.settings_search_crumb_game_buttons),
        layout = gameButtonsSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        open = { vm ->
            vm.navigateToSection(SettingsSection.NAVIGATION)
            vm.setFocusIndex(navigationSettings.layout.focusIndexOf(navigationGameButtonsRow, vm.uiState.value))
            vm.navigateToGameButtons()
        }
    )
    SettingsSection.CONTROLS -> SettingsSearchSource.Rows(
        section = SettingsSection.CONTROLS,
        path = listOf(R.string.settings_search_crumb_navigation, R.string.settings_search_crumb_controls),
        layout = controlsGuideSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        open = { vm ->
            vm.navigateToSection(SettingsSection.NAVIGATION)
            vm.setFocusIndex(navigationSettings.layout.focusIndexOf(navigationControlsRow, vm.uiState.value))
            vm.navigateToControls()
        }
    )
    SettingsSection.PLATFORMS ->
        SettingsSearchSource.Provided(SettingsSection.PLATFORMS, SettingsSearchProvider.ENABLED_PLATFORMS)
    SettingsSection.BUILTIN_EMULATOR -> SettingsSearchSource.Rows(
        section = SettingsSection.BUILTIN_EMULATOR,
        path = listOf(R.string.settings_search_crumb_builtin_emulator),
        layout = builtinEmulatorSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        open = { it.navigateToSection(SettingsSection.BUILTIN_EMULATOR) }
    )
    SettingsSection.GAME_OVERLAY ->
        SettingsSearchSource.Provided(SettingsSection.GAME_OVERLAY, SettingsSearchProvider.OVERLAY_EDITOR_ROWS)
    SettingsSection.BUILTIN_VIDEO -> SettingsSearchSource.Rows(
        section = SettingsSection.BUILTIN_VIDEO,
        path = listOf(R.string.settings_search_crumb_builtin_emulator, R.string.settings_search_crumb_builtin_video),
        layout = builtinVideoLayout,
        stateOf = { BuiltinVideoLayoutState.global(it.builtinVideo) },
        keyOf = { it.key },
        reachable = { it.emulators.builtinLibretroEnabled },
        open = { vm -> openBuiltinChild(vm, builtinVideoRow,SettingsSection.BUILTIN_VIDEO) }
    )
    SettingsSection.BUILTIN_CONTROLS -> SettingsSearchSource.Rows(
        section = SettingsSection.BUILTIN_CONTROLS,
        path = listOf(R.string.settings_search_crumb_builtin_emulator, R.string.settings_search_crumb_builtin_controls),
        layout = builtinControlsSettings.layout,
        stateOf = ::globalControlsState,
        keyOf = { it.key },
        reachable = { it.emulators.builtinLibretroEnabled },
        open = { vm -> openBuiltinChild(vm, builtinControlsRow,SettingsSection.BUILTIN_CONTROLS) }
    )
    SettingsSection.BUILTIN_SAVES -> SettingsSearchSource.Rows(
        section = SettingsSection.BUILTIN_SAVES,
        path = listOf(R.string.settings_search_crumb_builtin_emulator, R.string.settings_search_crumb_builtin_saves),
        layout = builtinSavesSettings.layout,
        stateOf = { it.copy(builtinVideo = it.builtinVideo.copy(platformContextIndex = 0)) },
        keyOf = { it.key },
        reachable = { it.emulators.builtinLibretroEnabled },
        open = { vm -> openBuiltinChild(vm, builtinSavesRow,SettingsSection.BUILTIN_SAVES) }
    )
    SettingsSection.SHADER_STACK -> SettingsSearchSource.NotSearchable(SettingsSection.SHADER_STACK)
    SettingsSection.FRAME_PICKER -> SettingsSearchSource.NotSearchable(SettingsSection.FRAME_PICKER)
    SettingsSection.CORE_MANAGEMENT -> SettingsSearchSource.NotSearchable(SettingsSection.CORE_MANAGEMENT)
    SettingsSection.DOWNLOADED_CORES -> SettingsSearchSource.NotSearchable(SettingsSection.DOWNLOADED_CORES)
    SettingsSection.CORE_OPTIONS ->
        SettingsSearchSource.Provided(SettingsSection.CORE_OPTIONS, SettingsSearchProvider.DOWNLOADED_CORE_OPTIONS)
    SettingsSection.PLATFORM_DETAIL ->
        SettingsSearchSource.Provided(SettingsSection.PLATFORM_DETAIL, SettingsSearchProvider.ENABLED_PLATFORM_ROWS)
    SettingsSection.EMULATOR_OPTIONS -> SettingsSearchSource.NotSearchable(SettingsSection.EMULATOR_OPTIONS)
    SettingsSection.CUSTOM_EMULATORS -> SettingsSearchSource.NotSearchable(SettingsSection.CUSTOM_EMULATORS)
    SettingsSection.SOCIAL ->SettingsSearchSource.Rows(
        section = SettingsSection.SOCIAL,
        path = listOf(R.string.settings_search_crumb_social),
        layout = socialSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        open = { it.navigateToSection(SettingsSection.SOCIAL) }
    )
    SettingsSection.PERMISSIONS -> SettingsSearchSource.Rows(
        section = SettingsSection.PERMISSIONS,
        path = listOf(R.string.settings_search_crumb_permissions),
        layout = permissionsLayout,
        stateOf = { it.permissions },
        keyOf = { it.key },
        open = { it.navigateToSection(SettingsSection.PERMISSIONS) }
    )
    SettingsSection.DRIVERS -> SettingsSearchSource.NotSearchable(SettingsSection.DRIVERS)
    SettingsSection.MANAGED_INSTALLERS -> SettingsSearchSource.NotSearchable(SettingsSection.MANAGED_INSTALLERS)
    SettingsSection.PERFORMANCE_PROFILES -> SettingsSearchSource.NotSearchable(SettingsSection.PERFORMANCE_PROFILES)
    SettingsSection.PERFORMANCE_PROFILE_EDITOR ->
        SettingsSearchSource.NotSearchable(SettingsSection.PERFORMANCE_PROFILE_EDITOR)
    SettingsSection.MISSING_ROMS -> SettingsSearchSource.NotSearchable(SettingsSection.MISSING_ROMS)
    SettingsSection.ABOUT -> SettingsSearchSource.Rows(
        section = SettingsSection.ABOUT,
        path = listOf(R.string.settings_search_crumb_about),
        layout = aboutSettings.layout,
        stateOf = { it },
        keyOf = { it.key },
        open = { it.navigateToSection(SettingsSection.ABOUT) }
    )
}

internal fun buildSettingsSearchIndex(
    ui: SettingsUiState,
    glyphs: ButtonGlyphs = ButtonGlyphs()
): List<SettingsSearchEntry> =
    SettingsSection.entries.flatMap { section ->
        when (val source = settingsSearchSource(section)) {
            is SettingsSearchSource.Rows<*, *> -> source.entries(ui, glyphs)
            is SettingsSearchSource.Provided -> providedEntries(source.provider, ui)
            is SettingsSearchSource.NotSearchable, is SettingsSearchSource.NotYetIndexed -> emptyList()
        }
    }

private fun SearchableSetting.searchKeywords(): List<DisplayText> =
    (listOfNotNull(keywordsRes) + optionNamesRes).map { DisplayText.Res(it) }

private fun providedEntries(provider: SettingsSearchProvider, ui: SettingsUiState): List<SettingsSearchEntry> =
    when (provider) {
        SettingsSearchProvider.ENABLED_PLATFORMS -> enabledPlatformEntries(ui)
        SettingsSearchProvider.ENABLED_PLATFORM_ROWS -> enabledPlatformRowEntries(ui)
        SettingsSearchProvider.DOWNLOADED_CORE_OPTIONS ->
            if (ui.emulators.builtinLibretroEnabled) coreOptionEntries(ui.settingsSearch.coreOptions) else emptyList()
        SettingsSearchProvider.OVERLAY_EDITOR_ROWS -> overlayEditorEntries(ui)
    }

internal fun enabledPlatformEntries(ui: SettingsUiState): List<SettingsSearchEntry> {
    val crumbs = listOf(DisplayText.Res(R.string.settings_search_crumb_platforms))
    return ui.emulators.platforms
        .filter { it.platform.syncEnabled }
        .map { config ->
            SettingsSearchEntry(
                target = SettingsSearchTarget.Platform(config.platform.id),
                label = DisplayText.Raw(config.platform.name),
                keywords = listOf(DisplayText.Raw(config.platform.shortName)),
                path = crumbs
            )
        }
}

internal fun enabledPlatformRowEntries(ui: SettingsUiState): List<SettingsSearchEntry> {
    val layout = createPlatformDetailLayout()
    return ui.emulators.platforms
        .filter { it.platform.syncEnabled }
        .flatMap { config ->
            val crumbs = listOf(
                DisplayText.Res(R.string.settings_search_crumb_platforms),
                DisplayText.Raw(config.platform.name)
            )
            layout.focusableItems(platformDetailVisibilityOf(ui, config, PlatformDetailState()))
                .mapNotNull { item ->
                    val row = item as? SearchableSetting ?: return@mapNotNull null
                    SettingsSearchEntry(
                        target = SettingsSearchTarget.Platform(config.platform.id, item.key),
                        label = DisplayText.Res(row.labelRes),
                        keywords = row.searchKeywords(),
                        path = crumbs
                    )
                }
        }
}

private fun openBuiltinChild(vm: SettingsViewModel, parentRow: SettingsRow, child: SettingsSection) {
    vm.navigateToSection(SettingsSection.BUILTIN_EMULATOR)
    val context = vm.uiState.value.builtinVideo.platformContextIndex
    if (context != 0) vm.cyclePlatformContext(-context)
    vm.setFocusIndex(builtinEmulatorSettings.layout.focusIndexOf(parentRow, vm.uiState.value))
    vm.navigateToSection(child)
}

internal fun coreOptionEntries(options: List<SettingsSearchCoreOption>): List<SettingsSearchEntry> =
    options.map { option ->
        SettingsSearchEntry(
            target = SettingsSearchTarget.CoreOption(option.coreId, option.optionKey),
            label = DisplayText.Raw(option.optionName),
            keywords = emptyList(),
            path = listOf(
                DisplayText.Res(R.string.settings_search_crumb_builtin_emulator),
                DisplayText.Res(R.string.settings_search_crumb_core_options),
                DisplayText.Raw(option.coreName)
            )
        )
    }
