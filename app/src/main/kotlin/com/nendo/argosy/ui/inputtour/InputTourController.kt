package com.nendo.argosy.ui.inputtour

import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.controls.ControlsGuideState
import com.nendo.argosy.ui.screens.settings.delegates.ControlsSettingsDelegate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The settings the tour writes or opens: the Button Icons choice of the pad in use, Quick Panel
 * in Other Emulators, and the system screen for Argosy's accessibility service.
 */
interface InputTourSettings {
    fun writeButtonIcons(icons: String)
    fun writeQuickPanelInEmulators(enabled: Boolean)
    fun openAccessibilitySettings()
    fun refreshAccessibilityService()
}

/**
 * The tour's cards, focus and demos. Every press ends the demo loops; [autoStep] plays them
 * until then.
 */
class InputTourController(private val settings: InputTourSettings) {
    private val _state = MutableStateFlow(InputTourState())
    val state: StateFlow<InputTourState> = _state.asStateFlow()

    private var pulseSerial = 0
    private var autoIndex = 0

    /**
     * Opens on the intro with [library] for the demos.
     */
    fun open(library: TourLibrary) {
        autoIndex = 0
        _state.update {
            InputTourState(
                buttonIcons = it.buttonIcons,
                guide = it.guide.copy(view = null),
                quickPanelInEmulators = it.quickPanelInEmulators,
                accessibilityServiceOn = it.accessibilityServiceOn
            ).withLibrary(library)
        }
    }

    /**
     * Replaces the demos' library while the tour is open, for a Home that finished loading after the
     * tour opened. Each demo restarts from its first position.
     */
    fun offerLibrary(library: TourLibrary) {
        if (library == _state.value.library) return
        _state.update { it.withLibrary(library) }
    }

    /**
     * Takes the player's settings. The view the Face Buttons card reads stays the tour's own.
     */
    fun syncSettings(guide: ControlsGuideState, buttonIcons: String, quickPanelInEmulators: Boolean) {
        _state.update {
            it.copy(
                guide = guide.copy(view = it.guide.view),
                buttonIcons = buttonIcons,
                quickPanelInEmulators = quickPanelInEmulators
            )
        }
    }

    fun syncAccessibilityService(on: Boolean) {
        _state.update { it.copy(accessibilityServiceOn = on) }
    }

    fun refreshAccessibilityService() {
        settings.refreshAccessibilityService()
    }

    /**
     * Runs the focused footer control. [TourExit.DONE] past the last card, [TourExit.CONTROLS] for
     * the Controls button, null when the tour stays open.
     */
    fun confirm(): TourExit? {
        touch()
        return when (_state.value.focus) {
            TourFocus.NEXT -> step(1)
            TourFocus.BACK -> {
                step(-1)
                null
            }
            TourFocus.CONTROLS -> TourExit.CONTROLS
            TourFocus.ICONS, TourFocus.VIEW, TourFocus.PANEL_TOGGLE -> null
        }
    }

    /**
     * One card back. False on the intro card, which stays.
     */
    fun back(): Boolean {
        touch()
        if (_state.value.card == TourCard.INTRO) return false
        step(-1)
        return true
    }

    fun showCard(index: Int) {
        touch()
        val target = TourCard.entries.getOrNull(index) ?: return
        _state.update {
            if (it.card == target) it else it.copy(
                card = target,
                focus = TourFocus.NEXT,
                cardDirection = if (target.ordinal > it.card.ordinal) 1 else -1,
                pulse = null
            )
        }
    }

    /**
     * Up and Down between the card's own controls and the footer. False when focus stays.
     */
    fun moveVertical(delta: Int): Boolean {
        touch()
        val state = _state.value
        val stops = state.rows + TourFocus.NEXT
        val current = if (state.focus in state.footer) stops.lastIndex else stops.indexOf(state.focus)
        val target = stops.getOrNull(current + delta) ?: return false
        _state.update { it.copy(focus = target) }
        return true
    }

    /**
     * Left and Right: steps the focused pill, else moves along the footer. False at either end
     * and on the toggle row, where nothing changes.
     */
    fun moveHorizontal(delta: Int): Boolean {
        touch()
        val state = _state.value
        return when (state.focus) {
            TourFocus.ICONS -> stepIcons(delta)
            TourFocus.VIEW -> stepView(delta)
            TourFocus.PANEL_TOGGLE -> false
            TourFocus.BACK, TourFocus.CONTROLS, TourFocus.NEXT -> {
                val footer = state.footer
                val target = footer.getOrNull(footer.indexOf(state.focus) + delta) ?: return false
                _state.update { it.copy(focus = target) }
                true
            }
        }
    }

    fun focus(target: TourFocus) {
        touch()
        if (target in _state.value.focusables) _state.update { it.copy(focus = target) }
    }

    fun chooseIcons(icons: String) {
        touch()
        if (icons !in ControlsSettingsDelegate.ICON_OPTIONS) return
        _state.update { it.copy(buttonIcons = icons, focus = TourFocus.ICONS) }
        settings.writeButtonIcons(icons)
    }

    /**
     * Shows the Face Buttons callouts from [index] of [TOUR_VIEWS]. Reads the player's tables and
     * writes nothing.
     */
    fun chooseView(index: Int) {
        touch()
        if (index !in TOUR_VIEWS.indices) return
        _state.update { it.copy(guide = it.guide.copy(view = TOUR_VIEWS[index]), focus = TourFocus.VIEW) }
    }

    /**
     * The Over Other Emulators row under the panel preview: flips the setting and returns its new value, or, while
     * it is on with the accessibility service off, opens the service's system screen and returns
     * null.
     */
    fun togglePanelInEmulators(): Boolean? {
        touch()
        val state = _state.value
        if (state.card != TourCard.QUICK_PANEL) return null
        if (state.panelServiceOff) {
            _state.update { it.copy(focus = TourFocus.PANEL_TOGGLE) }
            settings.openAccessibilitySettings()
            return null
        }
        val enabled = !state.quickPanelInEmulators
        _state.update { it.copy(quickPanelInEmulators = enabled, focus = TourFocus.PANEL_TOGGLE) }
        settings.writeQuickPanelInEmulators(enabled)
        return enabled
    }

    /**
     * A press of [button] on the gamepad or a key label: pulses it when this card teaches it and
     * drives the card's demo. On the intro a lit button other than A and B opens its card. [hold] is
     * a held press.
     */
    fun press(button: InputButton, hold: Boolean = false) {
        touch()
        val target = introTarget(button).takeIf { _state.value.card == TourCard.INTRO && button !in INTRO_KEEPS }
        if (target != null) showCard(target.ordinal) else act(button, hold)
    }

    /**
     * A tap on a lit button of the drawing. On the intro it opens that button's card; elsewhere it is
     * a press.
     */
    fun tapPad(button: InputButton) {
        touch()
        val target = introTarget(button).takeIf { _state.value.card == TourCard.INTRO }
        if (target != null) showCard(target.ordinal) else act(button, hold = false)
    }

    /**
     * One step of the current card's demo loop, while nothing has been pressed.
     */
    fun autoStep() {
        if (_state.value.touched) return
        val sequence = AUTO_SEQUENCES[_state.value.card] ?: return
        act(sequence[autoIndex % sequence.size], hold = false)
        autoIndex++
    }

    private fun act(button: InputButton, hold: Boolean) {
        val state = _state.value
        val content = tourCardContent(state.card, state.guide, selectSwap = null)
        val pulse = if (button in content.taught) TourPulse(button, hold, ++pulseSerial) else state.pulse
        _state.update { current ->
            val quickNavigation = current.guide.quickNavigation
            val moved = when (current.card) {
                TourCard.SHOULDERS -> when (button) {
                    InputButton.LB -> if (quickNavigation) current.stepPage(-1) else current.stepSection(-1)
                    InputButton.RB -> if (quickNavigation) current.stepPage(1) else current.stepSection(1)
                    else -> current
                }
                TourCard.TRIGGERS -> when (button) {
                    InputButton.LT -> if (quickNavigation) current.stepSection(-1) else current.jumpLetter(-1)
                    InputButton.RT -> if (quickNavigation) current.stepSection(1) else current.jumpLetter(1)
                    else -> current
                }
                TourCard.QUICK_MENU -> when (button) {
                    InputButton.LEFT_STICK_CLICK -> current.copy(previewSerial = current.previewSerial + 1)
                    InputButton.LB -> current.copy(tab = (current.tab - 1).coerceAtLeast(0))
                    InputButton.RB -> current.copy(tab = (current.tab + 1).coerceAtMost(SAMPLE_TAB_COUNT - 1))
                    else -> current
                }
                TourCard.QUICK_PANEL -> if (opensPanel(button, hold)) {
                    current.copy(previewSerial = current.previewSerial + 1)
                } else {
                    current
                }
                TourCard.INTRO, TourCard.FACE_BUTTONS -> current
            }
            moved.copy(pulse = pulse)
        }
    }

    private fun opensPanel(button: InputButton, hold: Boolean): Boolean =
        button == InputButton.RIGHT_STICK_CLICK || (button == InputButton.B && hold)

    private fun stepIcons(delta: Int): Boolean {
        val options = ControlsSettingsDelegate.ICON_OPTIONS
        val current = options.indexOf(_state.value.buttonIcons).coerceAtLeast(0)
        val next = options.getOrNull(current + delta) ?: return false
        chooseIcons(next)
        return true
    }

    private fun stepView(delta: Int): Boolean {
        val next = TOUR_VIEWS.indexOf(_state.value.guide.view) + delta
        if (next !in TOUR_VIEWS.indices) return false
        chooseView(next)
        return true
    }

    private fun step(delta: Int): TourExit? {
        val state = _state.value
        val index = state.card.ordinal + delta
        if (index >= TourCard.entries.size) return TourExit.DONE
        val target = TourCard.entries.getOrNull(index) ?: return null
        autoIndex = 0
        _state.update { it.copy(card = target, focus = TourFocus.NEXT, cardDirection = delta, pulse = null) }
        return null
    }

    private fun touch() {
        if (!_state.value.touched) _state.update { it.copy(touched = true) }
    }

    private fun InputTourState.stepSection(delta: Int): InputTourState {
        val last = library.sections.lastIndex
        if (last < 0) return this
        val next = (section + delta).coerceIn(0, last)
        return if (next == section) this else copy(section = next, sectionDirection = delta)
    }

    private fun InputTourState.stepPage(delta: Int): InputTourState {
        val last = library.games.lastIndex
        if (last < 0) return this
        return copy(listRow = (listRow + delta * TOUR_LIST_PAGE).coerceIn(0, last))
    }

    private fun InputTourState.jumpLetter(delta: Int): InputTourState {
        val games = library.games
        val letter = games.getOrNull(listRow)?.letter ?: return this
        val rail = library.rail
        val target = rail.getOrNull(rail.indexOf(letter) + delta) ?: return this
        return copy(listRow = games.indexOfFirst { it.letter == target })
    }

    private fun InputTourState.withLibrary(library: TourLibrary): InputTourState = copy(
        library = library,
        section = stripStartSection(library.sections.size),
        sectionDirection = 0,
        listRow = library.games.size / 2
    )

    private companion object {
        const val SAMPLE_TAB_COUNT = 6

        val INTRO_KEEPS: Set<InputButton> = setOf(InputButton.A, InputButton.B)

        val AUTO_SEQUENCES: Map<TourCard, List<InputButton>> = mapOf(
            TourCard.SHOULDERS to listOf(InputButton.RB, InputButton.RB, InputButton.LB, InputButton.LB),
            TourCard.TRIGGERS to listOf(
                InputButton.RT, InputButton.RT, InputButton.RT, InputButton.LT, InputButton.LT, InputButton.LT
            ),
            TourCard.QUICK_MENU to listOf(
                InputButton.RB, InputButton.RB, InputButton.RB, InputButton.LB, InputButton.LB, InputButton.LB
            ),
            TourCard.QUICK_PANEL to listOf(InputButton.RIGHT_STICK_CLICK)
        )
    }
}

/**
 * How long one demo step waits under [card]'s loop, in milliseconds, or null for a card with no
 * loop.
 */
fun demoStepMs(card: TourCard, stepMs: Long, singleStepMs: Long): Long? = when (card) {
    TourCard.SHOULDERS, TourCard.TRIGGERS, TourCard.QUICK_MENU -> stepMs
    TourCard.QUICK_PANEL -> singleStepMs
    TourCard.INTRO, TourCard.FACE_BUTTONS -> null
}
