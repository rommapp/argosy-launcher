package com.nendo.argosy.ui.screens.setup

import com.nendo.argosy.core.input.ConnectedControllerTracker
import com.nendo.argosy.core.input.ControllerDetector
import com.nendo.argosy.core.input.ControllerProfile
import com.nendo.argosy.data.preferences.ActiveControllerProfiles
import com.nendo.argosy.data.preferences.BackdropPreset
import com.nendo.argosy.data.preferences.BoxArtShape
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.preferences.LibraryLayout
import com.nendo.argosy.data.preferences.ThemeMode
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.domain.model.AppStyle
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.ui.controls.ControlsGuideState
import com.nendo.argosy.ui.retro.StyleCurtain
import com.nendo.argosy.ui.screens.settings.delegates.ControlsSettingsDelegate
import com.nendo.argosy.ui.screens.setup.components.ButtonCheckController
import com.nendo.argosy.ui.screens.setup.components.ButtonCheckState
import com.nendo.argosy.ui.theme.AccentHue
import com.nendo.argosy.ui.theme.backdrop.withPreset
import com.nendo.argosy.ui.theme.toThemeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SetupPersonalizeState(
    val gamepadConnected: Boolean = false,
    val controllerNintendo: Boolean = false,
    val buttonIcons: String = ControllerProfile.ICONS_POSITION,
    val buttonCheck: ButtonCheckState = ButtonCheckState(),
    val look: SetupLookState = SetupLookState(),
    val controls: ControlsGuideState = ControlsGuideState()
)

/**
 * The controller and customization pages: whether a gamepad is connected, the chosen face-button
 * layout and button icons, the button check, and the theme, backdrop, Home and library choices, each
 * written to its stored preference as it changes.
 */
class SetupPersonalizeDelegate @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    private val displayPreferencesRepository: DisplayPreferencesRepository,
    private val controllerTracker: ConnectedControllerTracker,
    private val activeControllerProfiles: ActiveControllerProfiles
) {
    private val _state = MutableStateFlow(SetupPersonalizeState())
    val state: StateFlow<SetupPersonalizeState> = _state.asStateFlow()

    private lateinit var scope: CoroutineScope
    lateinit var buttonCheck: ButtonCheckController
        private set

    val gamepadConnected: Boolean get() = controllerTracker.controllers.value.isNotEmpty()

    fun bind(scope: CoroutineScope) {
        this.scope = scope
        buttonCheck = ButtonCheckController(activeControllerProfiles, scope)
        scope.launch {
            controllerTracker.controllers.map { it.isNotEmpty() }.distinctUntilChanged().collect { connected ->
                _state.update { it.copy(gamepadConnected = connected) }
            }
        }
        scope.launch {
            buttonCheck.state.collect { check -> _state.update { it.copy(buttonCheck = check) } }
        }
        scope.launch {
            combine(activeControllerProfiles.active, controllerTracker.activePad) { active, pad ->
                ControllerDetector.isNintendoLayout(active.profile.controllerLayout, pad.layout)
            }.distinctUntilChanged().collect { nintendo ->
                _state.update { it.copy(controllerNintendo = nintendo) }
            }
        }
        scope.launch {
            activeControllerProfiles.active.map { it.profile.buttonIcons }.distinctUntilChanged().collect { icons ->
                _state.update { it.copy(buttonIcons = icons) }
            }
        }
        scope.launch {
            preferencesRepository.userPreferences.collect { prefs ->
                _state.update {
                    it.copy(
                        look = SetupLookState(
                            themeMode = prefs.display.themeMode,
                            primaryColor = prefs.display.primaryColor,
                            backdrop = prefs.toThemeState().surfaceBackdrop,
                            homeLayout = prefs.display.homeLayout,
                            libraryLayout = prefs.display.libraryLayout,
                            boxArtShape = prefs.display.boxArtShape
                        ),
                        controls = ControlsGuideState(
                            buttons = prefs.controls.gameButtons,
                            quickNavigation = prefs.controls.quickNavigation,
                            selectLCombo = prefs.controls.selectLCombo,
                            selectRCombo = prefs.controls.selectRCombo
                        )
                    )
                }
            }
        }
    }

    fun recheckControllers() = controllerTracker.refresh()

    fun selectLayout(nintendo: Boolean) {
        _state.update { it.copy(controllerNintendo = nintendo) }
        scope.launch { activeControllerProfiles.setControllerLayout(if (nintendo) LAYOUT_NINTENDO else LAYOUT_XBOX) }
    }

    fun setButtonIcons(icons: String) {
        scope.launch { activeControllerProfiles.setButtonIcons(icons) }
    }

    fun setBackdrop(choice: BackdropPreset?) {
        val next = choice?.let { _state.value.look.backdrop.withPreset(it) }
        scope.launch {
            if (next != null) displayPreferencesRepository.setBackdropPreset(next.preset, next.edgeStyle, next.vertexIcons)
            displayPreferencesRepository.setBackdropEnabled(next != null)
        }
    }

    fun setStyle(style: AppStyle) {
        val settings = _state.value.look.homeLayout.styled(style)
        scope.launch { StyleCurtain.changeTo(style) { displayPreferencesRepository.setHomeLayout(settings) } }
    }

    fun setThemeMode(mode: ThemeMode) {
        scope.launch { displayPreferencesRepository.setThemeMode(mode) }
    }

    fun setAccent(color: Int?) {
        scope.launch { displayPreferencesRepository.setPrimaryColor(color) }
    }

    fun setHomeLayout(kind: HomeLayoutKind) {
        val settings = _state.value.look.homeLayout.choosing(kind)
        scope.launch { displayPreferencesRepository.setHomeLayout(settings) }
    }

    fun setLibraryLayout(layout: LibraryLayout) {
        scope.launch { displayPreferencesRepository.setLibraryLayout(layout) }
    }

    fun setBoxArtShape(shape: BoxArtShape) {
        scope.launch { displayPreferencesRepository.setBoxArtShape(shape) }
    }

    /**
     * Steps the segmented control behind [target] by [direction]. False at either end, where the
     * value stays.
     */
    fun step(target: SetupTarget, direction: Int): Boolean {
        val look = _state.value.look
        return when (target) {
            SetupTarget.Style -> stepIn(look.homeLayout.offeredStyles, look.homeLayout.style, direction, ::setStyle)
            SetupTarget.ThemeMode -> stepIn(ThemeMode.entries, look.themeMode, direction, ::setThemeMode)
            SetupTarget.Accent -> stepIn(AccentHue.SWATCHES, look.primaryColor, direction, ::setAccent)
            SetupTarget.Backdrop -> stepIn(SETUP_BACKDROPS, look.backdropChoice, direction, ::setBackdrop)
            SetupTarget.ButtonIcons ->
                stepIn(ControlsSettingsDelegate.ICON_OPTIONS, _state.value.buttonIcons, direction, ::setButtonIcons)
            SetupTarget.HomeLayout ->
                stepIn(look.homeLayout.offeredKinds, look.homeLayout.selected, direction, ::setHomeLayout)
            SetupTarget.LibraryLayout -> stepIn(LibraryLayout.entries, look.libraryLayout, direction, ::setLibraryLayout)
            SetupTarget.BoxArtShape -> stepIn(SETUP_BOX_ART_SHAPES, look.boxArtShape, direction, ::setBoxArtShape)
            else -> false
        }
    }

    private fun <T> stepIn(options: List<T>, current: T, direction: Int, apply: (T) -> Unit): Boolean {
        val next = options.getOrNull(options.indexOf(current).coerceAtLeast(0) + direction) ?: return false
        apply(next)
        return true
    }

    private companion object {
        const val LAYOUT_NINTENDO = "nintendo"
        const val LAYOUT_XBOX = "xbox"
    }
}
