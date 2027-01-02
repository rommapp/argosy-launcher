package com.nendo.argosy.ui.screens.settings

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.home.sections.HomeSectionsListInput
import com.nendo.argosy.ui.screens.pattern.PatternBrowserInput
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ValueRowHorizontal
import com.nendo.argosy.ui.primitives.valueEditAdjustResult
import com.nendo.argosy.ui.primitives.valueEditResult
import com.nendo.argosy.ui.screens.settings.cores.CoresPage
import com.nendo.argosy.ui.screens.settings.cores.ManageCoresInput
import com.nendo.argosy.ui.screens.settings.sections.aboutSettings
import com.nendo.argosy.ui.screens.settings.sections.ambientLedSettings
import com.nendo.argosy.ui.screens.settings.sections.audioSettings
import com.nendo.argosy.ui.screens.settings.sections.builtinControlsSettings
import com.nendo.argosy.ui.screens.settings.sections.builtinEmulatorSettings
import com.nendo.argosy.ui.screens.settings.sections.builtinSavesSettings
import com.nendo.argosy.ui.screens.settings.sections.controllerGripSettings
import com.nendo.argosy.ui.screens.settings.sections.controllerSettings
import com.nendo.argosy.ui.screens.settings.sections.controlsGuideSettings
import com.nendo.argosy.ui.screens.settings.sections.customizeSoundsSettings
import com.nendo.argosy.ui.screens.settings.sections.displaysSettings
import com.nendo.argosy.ui.screens.settings.sections.gameButtonsSettings
import com.nendo.argosy.ui.screens.settings.sections.homeScreenSettings
import com.nendo.argosy.ui.screens.settings.sections.interfaceSettings
import com.nendo.argosy.ui.screens.settings.sections.jellyfinFormOpen
import com.nendo.argosy.ui.screens.settings.sections.jellyfinSettings
import com.nendo.argosy.ui.screens.settings.sections.librarySettings
import com.nendo.argosy.ui.screens.settings.sections.metadataProvidersSettings
import com.nendo.argosy.ui.screens.settings.sections.audiobookServerSettings
import com.nendo.argosy.ui.screens.settings.sections.audiobookshelfFormOpen
import com.nendo.argosy.ui.screens.settings.sections.audiobookshelfSettings
import com.nendo.argosy.ui.screens.settings.sections.navidromeFormOpen
import com.nendo.argosy.ui.screens.settings.sections.navidromeSettings
import com.nendo.argosy.ui.screens.settings.sections.navigationSettings
import com.nendo.argosy.ui.screens.settings.sections.presentationPagesSettings
import com.nendo.argosy.ui.screens.settings.sections.presentationSettings
import com.nendo.argosy.ui.screens.settings.sections.raFormOpen
import com.nendo.argosy.ui.screens.settings.sections.raSettings
import com.nendo.argosy.ui.screens.settings.sections.savesSettings
import com.nendo.argosy.ui.screens.settings.sections.shortcutsSettings
import com.nendo.argosy.ui.screens.settings.sections.socialSettings
import com.nendo.argosy.ui.screens.settings.sections.themeBackdropSettings
import com.nendo.argosy.ui.screens.settings.sections.themeFontsSettings
import com.nendo.argosy.ui.screens.settings.sections.themeSettings
import com.nendo.argosy.ui.screens.settings.sections.input.SectionListInput
import com.nendo.argosy.ui.screens.settings.sections.input.BoxArtSectionInput
import com.nendo.argosy.ui.screens.settings.sections.input.PlatformContextSectionInput
import com.nendo.argosy.ui.screens.settings.sections.input.RomMSectionInput
import com.nendo.argosy.ui.screens.settings.sections.input.SyncSettingsSectionInput
import com.nendo.argosy.ui.screens.settings.sections.input.BuiltinVideoSectionInput
import com.nendo.argosy.ui.screens.settings.sections.input.EmulatorsSectionInput
import com.nendo.argosy.ui.screens.settings.sections.input.FrameSectionInput
import com.nendo.argosy.ui.screens.settings.sections.input.PerformanceProfilesSectionInput
import com.nendo.argosy.ui.screens.settings.sections.input.PlatformDetailSectionInput
import com.nendo.argosy.ui.screens.settings.sections.input.CoreOptionsSectionInput
import com.nendo.argosy.ui.screens.settings.sections.input.ScreensSectionInput
import com.nendo.argosy.ui.screens.settings.sections.input.DriversSectionInput
import com.nendo.argosy.ui.screens.settings.sections.input.LaunchTargetsSectionInput
import com.nendo.argosy.ui.screens.settings.sections.input.LightSectionsInput
import com.nendo.argosy.ui.screens.settings.sections.input.NetworkSectionInput
import com.nendo.argosy.ui.screens.settings.sections.input.OverlayEditorSectionInput
import com.nendo.argosy.ui.screens.settings.sections.input.PlayTimeListSectionInput
import com.nendo.argosy.ui.screens.settings.sections.input.PlayTimeSectionInput
import com.nendo.argosy.ui.screens.settings.sections.input.StorageCachesSectionInput
import com.nendo.argosy.ui.screens.settings.sections.input.StorageGamesSectionInput
import com.nendo.argosy.ui.screens.settings.sections.input.StorageMediaSectionInput
import com.nendo.argosy.ui.screens.settings.sections.input.StoragePlatformGamesSectionInput
import com.nendo.argosy.ui.screens.settings.sections.input.StorageSectionInput

class SettingsInputHandler(
    private val viewModel: SettingsViewModel,
    private val onBackNavigation: () -> Unit
) : InputHandler {

    companion object {
        internal const val SLIDER_STEP = 10
        internal const val FONT_SCALE_STEP = 5
        internal const val HUE_STEP = com.nendo.argosy.ui.theme.AccentHue.STEP
    }

    private val modalRouter = ModalInputRouter(viewModel)
    private val lightHandler = LightSectionsInput(viewModel)

    private val handlers: Map<SettingsSection, InputHandler> = buildMap {
        put(SettingsSection.BUILTIN_VIDEO, BuiltinVideoSectionInput(viewModel))
        put(SettingsSection.PLATFORMS, EmulatorsSectionInput(viewModel))
        put(SettingsSection.PLATFORM_DETAIL, PlatformDetailSectionInput(viewModel))
        put(SettingsSection.BUILTIN_CONTROLS, PlatformContextSectionInput(viewModel, builtinControlsSettings))
        put(SettingsSection.BUILTIN_SAVES, PlatformContextSectionInput(viewModel, builtinSavesSettings))
        put(SettingsSection.BOX_ART, BoxArtSectionInput(viewModel))
        put(SettingsSection.BACKDROP_PATTERNS, PatternBrowserInput(viewModel.patternBrowser, viewModel::setUsesReadyMadePatterns))
        put(SettingsSection.CORE_MANAGEMENT, ManageCoresInput(viewModel, CoresPage.PLATFORMS))
        put(SettingsSection.DOWNLOADED_CORES, ManageCoresInput(viewModel, CoresPage.DOWNLOADED))
        put(SettingsSection.SYNC_SETTINGS, SyncSettingsSectionInput(viewModel))
        for ((section, list) in listOf(
            SettingsSection.THEME to themeSettings,
            SettingsSection.THEME_BACKDROP to themeBackdropSettings,
            SettingsSection.THEME_FONTS to themeFontsSettings,
            SettingsSection.INTERFACE to interfaceSettings,
            SettingsSection.DISPLAYS to displaysSettings,
            SettingsSection.AMBIENT_LED to ambientLedSettings
        )) {
            put(section, SectionListInput(viewModel, list, pastLastGroup = InputResult.UNHANDLED))
        }
        for ((section, list) in listOf(
            SettingsSection.PRESENTATION_PAGES to presentationPagesSettings,
            SettingsSection.HOME_SCREEN to homeScreenSettings,
            SettingsSection.SCREENSAVER to com.nendo.argosy.ui.screens.settings.sections.screensaverSettings,
            SettingsSection.AUDIO to audioSettings,
            SettingsSection.CONTROLLER_GRIP to controllerGripSettings,
            SettingsSection.PRESENTATION to presentationSettings,
            SettingsSection.LIBRARY_VIEW to librarySettings,
            SettingsSection.CONTROLLER to controllerSettings,
            SettingsSection.NAVIGATION to navigationSettings,
            SettingsSection.SHORTCUTS to shortcutsSettings,
            SettingsSection.CONTROLS to controlsGuideSettings,
            SettingsSection.GAME_BUTTONS to gameButtonsSettings,
            SettingsSection.SAVES to savesSettings,
            SettingsSection.ABOUT to aboutSettings,
            SettingsSection.BUILTIN_EMULATOR to builtinEmulatorSettings,
            SettingsSection.METADATA_PROVIDERS to metadataProvidersSettings,
            SettingsSection.SOCIAL to socialSettings
        )) {
            put(section, SectionListInput(viewModel, list, pastLastGroup = InputResult.HANDLED))
        }
        for ((section, list, formOpen) in listOf(
            Triple(SettingsSection.JELLYFIN, jellyfinSettings, ::jellyfinFormOpen),
            Triple(SettingsSection.NAVIDROME, navidromeSettings, ::navidromeFormOpen),
            Triple(SettingsSection.AUDIOBOOKSHELF, audiobookshelfSettings, ::audiobookshelfFormOpen),
            Triple(SettingsSection.AUDIOBOOKSHELF_SERVER, audiobookServerSettings, ::audiobookshelfFormOpen),
            Triple(SettingsSection.RETRO_ACHIEVEMENTS, raSettings, ::raFormOpen)
        )) {
            put(section, SectionListInput(viewModel, list, InputResult.HANDLED, formOpen = formOpen))
        }
        put(SettingsSection.ROMM, RomMSectionInput(viewModel))
        put(
            SettingsSection.CUSTOMIZE_SOUNDS,
            SectionListInput(
                viewModel,
                customizeSoundsSettings,
                pastLastGroup = InputResult.UNHANDLED,
                unusedButton = InputResult.handled(SoundType.SILENT)
            )
        )
        put(SettingsSection.SCREENS, ScreensSectionInput(viewModel))
        put(SettingsSection.LAUNCH_TARGETS, LaunchTargetsSectionInput(viewModel))
        put(SettingsSection.CORE_OPTIONS, CoreOptionsSectionInput(viewModel))
        put(SettingsSection.STORAGE, StorageSectionInput(viewModel))
        put(SettingsSection.STORAGE_GAMES, StorageGamesSectionInput(viewModel))
        put(SettingsSection.STORAGE_MEDIA, StorageMediaSectionInput(viewModel))
        put(SettingsSection.STORAGE_PLATFORM_GAMES, StoragePlatformGamesSectionInput(viewModel))
        put(SettingsSection.STORAGE_CACHES, StorageCachesSectionInput(viewModel))
        put(SettingsSection.PLAY_TIME, PlayTimeSectionInput(viewModel))
        val playTimeListInput = PlayTimeListSectionInput(viewModel)
        put(SettingsSection.PLAY_TIME_PLATFORMS, playTimeListInput)
        put(SettingsSection.PLAY_TIME_DEVICES, playTimeListInput)
        put(SettingsSection.PLAY_TIME_GAMES, playTimeListInput)
        put(SettingsSection.DRIVERS, DriversSectionInput(viewModel))
        put(
            SettingsSection.NETWORK_BLUETOOTH,
            NetworkSectionInput(viewModel.networkConnectionsInput, viewModel.networkConnections)
        )
        put(
            SettingsSection.HOME_SECTIONS,
            HomeSectionsListInput(viewModel.homeSections) { viewModel.uiState.value.controls.menuWrapMode }
        )
        put(SettingsSection.FRAME_PICKER, FrameSectionInput(viewModel))
        val performanceInput = PerformanceProfilesSectionInput(viewModel)
        put(SettingsSection.PERFORMANCE_PROFILES, performanceInput)
        put(SettingsSection.PERFORMANCE_PROFILE_EDITOR, performanceInput)
        put(SettingsSection.GAME_OVERLAY, OverlayEditorSectionInput(viewModel))
        for (s in listOf(
            SettingsSection.MAIN,
            SettingsSection.ACCOUNTS,
            SettingsSection.BIOS,
            SettingsSection.STEAM_SETTINGS,
            SettingsSection.EMULATOR_OPTIONS
        )) {
            put(s, lightHandler)
        }
    }

    private fun dispatch(method: InputMethod, fallback: () -> InputResult): InputResult {
        viewModel.exitTouchMode()
        val state = viewModel.uiState.value
        modalRouter.intercept(state, method)?.let { return it }
        railStep(state, method)?.let { return it }
        if (state.railFocused) return railInput(method)
        val handler = handlers[state.currentSection]
        valueEditGate(method, handler)?.let { return it }
        return handler?.let {
            val result = when (pageMethod(method, state.controls.quickNavigation, stepsRail(state))) {
                InputMethod.UP -> it.onUp()
                InputMethod.DOWN -> it.onDown()
                InputMethod.LEFT -> it.onLeft()
                InputMethod.RIGHT -> it.onRight()
                InputMethod.CONFIRM -> it.onConfirm()
                InputMethod.BACK -> it.onBack()
                InputMethod.CONTEXT_MENU -> it.onContextMenu()
                InputMethod.LONG_CONTEXT_MENU -> it.onLongContextMenu()
                InputMethod.SECONDARY_ACTION -> it.onSecondaryAction()
                InputMethod.PREV_SECTION -> it.onPrevSection()
                InputMethod.NEXT_SECTION -> it.onNextSection()
                InputMethod.PREV_TRIGGER -> it.onPrevTrigger()
                InputMethod.NEXT_TRIGGER -> it.onNextTrigger()
                InputMethod.MENU -> it.onMenu()
                InputMethod.SELECT -> it.onSelect()
                InputMethod.LEFT_STICK_CLICK -> it.onLeftStickClick()
                InputMethod.RIGHT_STICK_CLICK -> it.onRightStickClick()
                InputMethod.LONG_CONFIRM -> it.onLongConfirm()
            }
            if (result != InputResult.UNHANDLED) result else fallback()
        } ?: fallback()
    }

    private fun valueEditGate(method: InputMethod, handler: InputHandler?): InputResult? {
        val edit = viewModel.valueEdit
        return when (method) {
            InputMethod.CONFIRM -> if (edit.confirm()) valueEditResult(edit.editing) else null
            InputMethod.RIGHT -> when (edit.horizontal()) {
                ValueRowHorizontal.Adjust -> valueEditAdjustResult(handler?.onRight() ?: InputResult.UNHANDLED)
                ValueRowHorizontal.Navigate -> InputResult.UNHANDLED
                ValueRowHorizontal.Pass -> null
            }
            InputMethod.LEFT, InputMethod.BACK -> null
            else -> {
                edit.leave()
                null
            }
        }
    }

    private fun railStep(state: SettingsUiState, method: InputMethod): InputResult? {
        val delta = when (method) {
            InputMethod.PREV_SECTION -> if (state.controls.quickNavigation) return null else -1
            InputMethod.NEXT_SECTION -> if (state.controls.quickNavigation) return null else 1
            InputMethod.PREV_TRIGGER -> if (state.controls.quickNavigation) -1 else return null
            InputMethod.NEXT_TRIGGER -> if (state.controls.quickNavigation) 1 else return null
            else -> return null
        }
        return if (stepsRail(state)) routeRailStep(viewModel, delta) else null
    }

    private fun railInput(method: InputMethod): InputResult = when (method) {
        InputMethod.UP -> routeRailMove(viewModel, -1)
        InputMethod.DOWN -> routeRailMove(viewModel, 1)
        InputMethod.RIGHT -> routeRailEnterRows(viewModel)
        InputMethod.CONFIRM -> routeRailConfirm(viewModel)
        InputMethod.LONG_CONFIRM -> InputResult.HANDLED
        else -> InputResult.UNHANDLED
    }

    override fun onUp(): InputResult = dispatch(InputMethod.UP) {
        if (viewModel.moveFocus(-1)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
    }

    override fun onDown(): InputResult = dispatch(InputMethod.DOWN) {
        if (viewModel.moveFocus(1)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
    }

    override fun onLeft(): InputResult {
        viewModel.exitTouchMode()
        val state = viewModel.uiState.value
        modalRouter.intercept(state, InputMethod.LEFT)?.let { return it }
        if (state.railFocused) return railInput(InputMethod.LEFT)
        val handler = handlers[state.currentSection]
        return when (viewModel.valueEdit.horizontal()) {
            ValueRowHorizontal.Adjust -> valueEditAdjustResult(handler?.onLeft() ?: InputResult.UNHANDLED)
            ValueRowHorizontal.Navigate -> routeSettleRowLeft(viewModel, InputResult.UNHANDLED)
            ValueRowHorizontal.Pass -> routeSettleRowLeft(viewModel, handler?.onLeft() ?: InputResult.UNHANDLED)
        }
    }

    override fun onRight(): InputResult = dispatch(InputMethod.RIGHT) {
        InputResult.UNHANDLED
    }

    override fun onConfirm(): InputResult = dispatch(InputMethod.CONFIRM) {
        viewModel.handleConfirm()
    }

    override fun onLongConfirm(): InputResult = dispatch(InputMethod.LONG_CONFIRM) {
        InputResult.UNHANDLED
    }

    override fun onBack(): InputResult {
        viewModel.exitTouchMode()
        val state = viewModel.uiState.value
        modalRouter.intercept(state, InputMethod.BACK)?.let { return it }
        if (viewModel.valueEdit.back()) return valueEditResult(entered = false)
        if (state.railFocused) {
            onBackNavigation()
            return InputResult.HANDLED
        }
        if (viewModel.navigateBack()) return InputResult.HANDLED
        if (viewModel.uiState.value.openedAtSection || !routeRailFocus(viewModel)) onBackNavigation()
        return InputResult.HANDLED
    }

    override fun onContextMenu(): InputResult = dispatch(InputMethod.CONTEXT_MENU) {
        InputResult.UNHANDLED
    }

    override fun onLongContextMenu(): InputResult = dispatch(InputMethod.LONG_CONTEXT_MENU) {
        InputResult.UNHANDLED
    }

    override fun armsHold(event: GamepadEvent): Boolean {
        val state = viewModel.uiState.value
        return !state.railFocused && handlers[state.currentSection]?.armsHold(event) == true
    }

    override fun onSecondaryAction(): InputResult = dispatch(InputMethod.SECONDARY_ACTION) {
        InputResult.UNHANDLED
    }

    override fun onPrevSection(): InputResult = dispatch(InputMethod.PREV_SECTION) {
        bumperFallback()
    }

    override fun onNextSection(): InputResult = dispatch(InputMethod.NEXT_SECTION) {
        bumperFallback()
    }

    private fun bumperFallback(): InputResult = InputResult.HANDLED

    override fun onPrevTrigger(): InputResult = dispatch(InputMethod.PREV_TRIGGER) {
        InputResult.UNHANDLED
    }

    override fun onNextTrigger(): InputResult = dispatch(InputMethod.NEXT_TRIGGER) {
        InputResult.UNHANDLED
    }

    override fun onSelect(): InputResult = dispatch(InputMethod.SELECT) {
        InputResult.UNHANDLED
    }

    override fun onMenu(): InputResult = InputResult.UNHANDLED

    override fun onLeftStickClick(): InputResult = InputResult.UNHANDLED

    override fun onRightStickClick(): InputResult = InputResult.UNHANDLED
}

internal fun pageMethod(method: InputMethod, quickNavigation: Boolean, railStepsShoulders: Boolean): InputMethod {
    if (railStepsShoulders) {
        return when (method) {
            InputMethod.PREV_SECTION, InputMethod.PREV_TRIGGER -> InputMethod.PREV_SECTION
            InputMethod.NEXT_SECTION, InputMethod.NEXT_TRIGGER -> InputMethod.NEXT_SECTION
            else -> method
        }
    }
    if (!quickNavigation) return method
    return when (method) {
        InputMethod.PREV_SECTION -> InputMethod.PREV_TRIGGER
        InputMethod.NEXT_SECTION -> InputMethod.NEXT_TRIGGER
        InputMethod.PREV_TRIGGER -> InputMethod.PREV_SECTION
        InputMethod.NEXT_TRIGGER -> InputMethod.NEXT_SECTION
        else -> method
    }
}
