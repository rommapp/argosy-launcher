package com.nendo.argosy.ui.screens.settings.delegates

import android.app.Application
import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.ActiveControllerProfile
import com.nendo.argosy.data.preferences.ActiveControllerProfiles
import com.nendo.argosy.data.preferences.ControlsPreferences
import com.nendo.argosy.data.preferences.ControlsPreferencesRepository
import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.model.GameButtonGesture
import com.nendo.argosy.data.model.GameButtonSlot
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.data.model.GameButtons
import com.nendo.argosy.data.preferences.SelectSwapMode
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.core.input.ConnectedControllerTracker
import com.nendo.argosy.core.input.ControllerProfile
import com.nendo.argosy.core.input.DetectedLayout
import com.nendo.argosy.core.input.DetectionResult
import com.nendo.argosy.hardware.SystemHotkeyAction
import com.nendo.argosy.hardware.SystemHotkeyCombos
import com.nendo.argosy.ui.components.ListReorder
import com.nendo.argosy.ui.components.ReorderStep
import com.nendo.argosy.ui.input.HapticFeedbackManager
import com.nendo.argosy.ui.input.HapticPattern
import com.nendo.argosy.ui.input.UiShortcut
import com.nendo.argosy.ui.input.UiShortcutKeys
import com.nendo.argosy.ui.navigation.NavAvailabilitySource
import com.nendo.argosy.ui.navigation.NavRing
import com.nendo.argosy.ui.screens.settings.ControlsState
import com.nendo.argosy.ui.screens.settings.shortcutKey
import com.nendo.argosy.util.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

class ControlsSettingsDelegate @Inject constructor(
    private val application: Application,
    private val controlsPreferences: ControlsPreferencesRepository,
    private val hapticManager: HapticFeedbackManager,
    private val permissionHelper: PermissionHelper,
    private val controllerTracker: ConnectedControllerTracker,
    private val activeControllerProfiles: ActiveControllerProfiles,
    private val navAvailability: NavAvailabilitySource
) {
    private val _state = MutableStateFlow(ControlsState())
    val state: StateFlow<ControlsState> = _state.asStateFlow()

    fun updateState(newState: ControlsState) {
        _state.value = newState
    }

    fun activeControllerProfile(prefs: UserPreferences): ActiveControllerProfile =
        activeControllerProfiles.current(prefs)

    fun observeActiveControllerProfile(scope: CoroutineScope) {
        scope.launch {
            activeControllerProfiles.active.collect { active ->
                _state.update { it.withActiveProfile(active) }
            }
        }
    }

    fun navRingHiddenNow(): Set<String> = NavRing.hiddenTokens(navAvailability.state.value)

    fun observeNavAvailability(scope: CoroutineScope) {
        scope.launch {
            navAvailability.state.collect { availability ->
                val hidden = NavRing.hiddenTokens(availability)
                _state.update { state ->
                    if (state.navRingHidden == hidden) {
                        state
                    } else {
                        state.copy(
                            navRingRoutes = state.navRingReorder?.backup
                                ?.let { NavRing.merge(it, state.navRingRoutes, state.navRingHidden) }
                                ?: state.navRingRoutes,
                            navRingHidden = hidden,
                            navRingReorder = null,
                            navRingFocusIndex = 0
                        )
                    }
                }
            }
        }
    }

    fun setHapticEnabled(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            controlsPreferences.setHapticEnabled(enabled)
            _state.update { it.copy(hapticEnabled = enabled) }
        }
    }

    fun adjustVibrationStrength(scope: CoroutineScope, delta: Float) {
        scope.launch {
            val previous = _state.value.vibrationStrength
            val strength = controlsPreferences.adjustHapticStrength(delta)
            hapticManager.setStrength(strength)
            _state.update { it.copy(vibrationStrength = strength) }
            if (strength != previous) {
                hapticManager.vibrate(HapticPattern.STRENGTH_PREVIEW)
            }
        }
    }

    fun setSwapAB(scope: CoroutineScope, enabled: Boolean) {
        scope.launch { activeControllerProfiles.setSwapAB(enabled) }
    }

    fun setSwapXY(scope: CoroutineScope, enabled: Boolean) {
        scope.launch { activeControllerProfiles.setSwapXY(enabled) }
    }

    fun setControllerLayout(scope: CoroutineScope, layout: String) {
        scope.launch { activeControllerProfiles.setControllerLayout(layout) }
    }

    fun setButtonIcons(scope: CoroutineScope, icons: String) {
        scope.launch { activeControllerProfiles.setButtonIcons(icons) }
    }

    fun forgetActiveController(scope: CoroutineScope) {
        scope.launch { activeControllerProfiles.forgetActive() }
    }

    fun detectActiveController(): DetectionResult = controllerTracker.detectActive()

    fun refreshDetectedLayout() {
        val result = detectActiveController()
        val layoutName = when (result.layout) {
            DetectedLayout.XBOX -> "Xbox"
            DetectedLayout.NINTENDO -> "Nintendo"
            null -> null
        }
        _state.update {
            it.copy(
                detectedLayout = layoutName,
                detectedDeviceName = result.deviceName
            )
        }
    }

    fun setQuickNavigation(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            controlsPreferences.setQuickNavigation(enabled)
            _state.update { it.copy(quickNavigation = enabled) }
        }
    }

    fun setIgnoreControllerTouchpad(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            controlsPreferences.setIgnoreControllerTouchpad(enabled)
            _state.update { it.copy(ignoreControllerTouchpad = enabled) }
        }
    }

    fun setNavBarAutoHide(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            controlsPreferences.setNavBarAutoHide(enabled)
            _state.update { it.copy(navBarAutoHide = enabled) }
        }
    }

    fun setSwapStartSelect(scope: CoroutineScope, enabled: Boolean) {
        scope.launch { activeControllerProfiles.setSwapStartSelect(enabled) }
    }

    fun setSelectLCombo(scope: CoroutineScope, value: String) {
        scope.launch {
            controlsPreferences.setSelectLCombo(value)
            _state.update { it.copy(selectLCombo = value) }
        }
    }

    fun setSelectRCombo(scope: CoroutineScope, value: String) {
        scope.launch {
            controlsPreferences.setSelectRCombo(value)
            _state.update { it.copy(selectRCombo = value) }
        }
    }

    private fun ControlsState.withActiveProfile(active: ActiveControllerProfile): ControlsState = copy(
        controllerLayout = active.profile.controllerLayout,
        swapAB = active.profile.swapAB,
        swapXY = active.profile.swapXY,
        swapStartSelect = active.profile.swapStartSelect,
        buttonIcons = active.profile.buttonIcons,
        controllerProfileSaved = active.saved
    )

    companion object {
        val LAYOUT_OPTIONS = listOf("auto", "xbox", "nintendo")
        val ICON_OPTIONS = listOf(
            ControllerProfile.ICONS_POSITION,
            ControllerProfile.ICONS_LETTERS,
            ControllerProfile.ICONS_SHAPES
        )
        val COMBO_OPTIONS = listOf("quick_menu", "quick_settings", "none")

        @StringRes
        fun comboDisplayNameRes(value: String): Int = when (value) {
            "quick_menu" -> R.string.settings_navigation_combo_quick_menu
            "quick_settings" -> R.string.settings_navigation_combo_quick_panel
            else -> R.string.settings_navigation_combo_none
        }

        @StringRes
        fun layoutDisplayNameRes(value: String): Int = when (value) {
            "nintendo" -> R.string.settings_navigation_controller_layout_nintendo
            "xbox" -> R.string.settings_navigation_controller_layout_xbox
            else -> R.string.settings_navigation_controller_layout_auto
        }

        @StringRes
        fun iconsDisplayNameRes(value: String): Int = when (value) {
            ControllerProfile.ICONS_LETTERS -> R.string.settings_navigation_button_icons_letters
            ControllerProfile.ICONS_SHAPES -> R.string.settings_navigation_button_icons_shapes
            else -> R.string.settings_navigation_button_icons_position
        }
    }

    fun setMenuWrapMode(scope: CoroutineScope, mode: MenuWrapMode) {
        scope.launch {
            controlsPreferences.setMenuWrapMode(mode)
            _state.update { it.copy(menuWrapMode = mode) }
        }
    }

    fun setSelectSwapMode(scope: CoroutineScope, mode: SelectSwapMode) {
        scope.launch {
            controlsPreferences.setSelectSwapMode(mode)
            _state.update { it.copy(selectSwapMode = mode) }
        }
    }

    private fun setGameButtonAction(scope: CoroutineScope, slot: GameButtonSlot, action: GameButtonAction): Boolean {
        var accepted: GameButtons? = null
        _state.update { state ->
            accepted = state.gameButtons.withGlobal(slot, action)
            accepted?.let { state.copy(gameButtons = it) } ?: state
        }
        val buttons = accepted ?: return false
        scope.launch { controlsPreferences.setGameButtons(buttons) }
        return true
    }

    fun setGameButtonsGesture(gesture: GameButtonGesture) {
        _state.update { it.copy(gameButtonsGesture = gesture) }
    }

    fun setControlsGuideView(view: GameButtonView) {
        _state.update { it.copy(controlsGuideView = view) }
    }

    fun openGameButtonsPicker(slot: GameButtonSlot) {
        _state.update { state ->
            state.copy(
                gameButtonsGesture = slot.gesture,
                gameButtonsPicker = slot,
                gameButtonsPickerFocus = GameButtonAction.entries.indexOf(state.gameButtons.globalAction(slot))
            )
        }
    }

    fun closeGameButtonsPicker() {
        _state.update { it.copy(gameButtonsPicker = null) }
    }

    fun moveGameButtonsPickerFocus(delta: Int) {
        _state.update { state ->
            val slot = state.gameButtonsPicker ?: return@update state
            val size = GameButtonAction.entries.size
            val next = (1..size).asSequence()
                .map { step -> (state.gameButtonsPickerFocus + delta * step).mod(size) }
                .firstOrNull { state.gameButtons.withGlobal(slot, GameButtonAction.entries[it]) != null }
                ?: state.gameButtonsPickerFocus
            state.copy(gameButtonsPickerFocus = next)
        }
    }

    /**
     * Binds [action] to the slot the open picker edits and closes the picker. Returns false, with
     * the picker left open, when no picker is open or the table refuses the binding.
     */
    fun pickGameButtonAction(scope: CoroutineScope, action: GameButtonAction): Boolean {
        val slot = _state.value.gameButtonsPicker ?: return false
        if (!setGameButtonAction(scope, slot, action)) return false
        closeGameButtonsPicker()
        return true
    }

    fun confirmGameButtonsPicker(scope: CoroutineScope): Boolean {
        val action = GameButtonAction.entries.getOrNull(_state.value.gameButtonsPickerFocus) ?: return false
        return pickGameButtonAction(scope, action)
    }

    fun setButtonCheckOpen(open: Boolean) {
        _state.update { it.copy(showButtonCheck = open) }
    }

    fun showNavRingModal() {
        _state.update {
            it.copy(
                showNavRingModal = true,
                navRingFocusIndex = 0,
                navRingReorder = null
            )
        }
    }

    fun dismissNavRingModal() {
        _state.update { state ->
            state.copy(
                navRingRoutes = state.navRingReorder?.backup
                    ?.let { NavRing.merge(it, state.navRingRoutes, state.navRingHidden) }
                    ?: state.navRingRoutes,
                showNavRingModal = false,
                navRingFocusIndex = 0,
                navRingReorder = null
            )
        }
    }

    fun backNavRing() {
        if (_state.value.navRingReorder != null) cancelNavRingHold() else dismissNavRingModal()
    }

    fun focusNavRing(index: Int) {
        _state.update { state ->
            if (state.navRingReorder != null || index !in state.navRingRows.indices) {
                state
            } else {
                state.copy(navRingFocusIndex = index)
            }
        }
    }

    fun moveNavRingFocus(delta: Int) {
        _state.update { state ->
            val reorder = state.navRingReorder
            if (reorder != null) {
                applyNavRingStep(state, reorder.moveBy(state.navRingVisible, delta))
            } else {
                val rowCount = state.navRingRows.size
                state.copy(navRingFocusIndex = (state.navRingFocusIndex + delta).mod(rowCount))
            }
        }
    }

    fun confirmNavRing(scope: CoroutineScope) {
        val state = _state.value
        if (state.navRingReorder != null) {
            dropNavRing(scope)
            return
        }
        state.navRingRows.getOrNull(state.navRingFocusIndex)?.let { toggleNavRing(scope, it) }
    }

    fun toggleNavRing(scope: CoroutineScope, token: String) {
        var committed: List<String>? = null
        _state.update { state ->
            if (state.navRingReorder != null || token in state.navRingHidden) return@update state
            val updated = NavRing.toggle(state.navRingRoutes, token)
            if (updated == state.navRingRoutes) return@update state
            committed = updated
            state.copy(
                navRingRoutes = updated,
                navRingFocusIndex = NavRing.rows(updated, state.navRingHidden).indexOf(token).coerceAtLeast(0)
            )
        }
        committed?.let { order -> scope.launch { controlsPreferences.setNavRingRoutes(order) } }
    }

    fun toggleNavRingLift(scope: CoroutineScope) {
        if (_state.value.navRingReorder != null) dropNavRing(scope) else liftNavRing()
    }

    fun liftNavRing() {
        _state.update { state ->
            if (state.navRingReorder != null) return@update state
            val reorder = ListReorder.lift(state.navRingVisible, state.navRingFocusIndex)
                ?: return@update state
            state.copy(navRingReorder = reorder)
        }
    }

    fun liftNavRingAt(token: String) {
        _state.update { state ->
            val index = state.navRingVisible.indexOf(token)
            val reorder = ListReorder.liftOrRegrab(state.navRingReorder, state.navRingVisible, index)
                ?: return@update state
            state.copy(navRingReorder = reorder, navRingFocusIndex = reorder.heldIndex)
        }
    }

    fun moveNavRingTo(token: String, targetIndex: Int) {
        _state.update { state ->
            val reorder = state.navRingReorder
            if (reorder == null || state.navRingHeld != token) {
                state
            } else {
                applyNavRingStep(state, reorder.moveTo(state.navRingVisible, targetIndex))
            }
        }
    }

    fun dropNavRing(scope: CoroutineScope) {
        var committed: List<String>? = null
        _state.update { state ->
            val reorder = state.navRingReorder
            committed = reorder?.changedOrder(state.navRingVisible)
                ?.let { NavRing.merge(it, state.navRingRoutes, state.navRingHidden) }
            if (reorder == null) state else state.copy(navRingReorder = null)
        }
        committed?.let { order -> scope.launch { controlsPreferences.setNavRingRoutes(order) } }
    }

    fun cancelNavRingHold() {
        _state.update { state ->
            val reorder = state.navRingReorder ?: return@update state
            state.copy(
                navRingRoutes = NavRing.merge(reorder.backup, state.navRingRoutes, state.navRingHidden),
                navRingReorder = null,
                navRingFocusIndex = reorder.originIndex
            )
        }
    }

    fun showDrawerPagesModal() {
        _state.update { it.copy(showDrawerPagesModal = true, drawerPagesFocusIndex = 0) }
    }

    fun dismissDrawerPagesModal() {
        _state.update { it.copy(showDrawerPagesModal = false, drawerPagesFocusIndex = 0) }
    }

    fun focusDrawerPage(index: Int) {
        if (index !in NavRing.PAGES.indices) return
        _state.update { it.copy(drawerPagesFocusIndex = index) }
    }

    fun moveDrawerPagesFocus(delta: Int) {
        _state.update { state ->
            state.copy(drawerPagesFocusIndex = (state.drawerPagesFocusIndex + delta).mod(NavRing.PAGES.size))
        }
    }

    /**
     * Shows or hides the focused page in the drawer. Returns whether the page is now listed, or
     * null when the page can never be hidden and nothing changed.
     */
    fun confirmDrawerPage(scope: CoroutineScope): Boolean? {
        val page = NavRing.PAGES.getOrNull(_state.value.drawerPagesFocusIndex) ?: return null
        return toggleDrawerPage(scope, NavRing.token(page.route))
    }

    /**
     * Shows or hides [pageToken] in the drawer. Returns whether the page is now listed, or null
     * when the page can never be hidden and nothing changed.
     */
    fun toggleDrawerPage(scope: CoroutineScope, pageToken: String): Boolean? {
        var committed: Set<String>? = null
        _state.update { state ->
            val updated = NavRing.toggleHidden(state.drawerHiddenPages, pageToken)
            committed = updated.takeIf { it != state.drawerHiddenPages }
            if (committed == null) state else state.copy(drawerHiddenPages = updated)
        }
        val hidden = committed ?: return null
        scope.launch { controlsPreferences.setDrawerHiddenPages(hidden) }
        return pageToken !in hidden
    }

    private fun applyNavRingStep(state: ControlsState, step: ReorderStep<String>): ControlsState =
        state.copy(
            navRingRoutes = NavRing.merge(step.items, state.navRingRoutes, state.navRingHidden),
            navRingReorder = step.reorder,
            navRingFocusIndex = step.reorder.heldIndex
        )

    fun startShortcutCapture(shortcut: UiShortcut) {
        _state.update { it.copy(shortcutCaptureTarget = shortcut) }
    }

    fun cancelShortcutCapture() {
        _state.update { it.copy(shortcutCaptureTarget = null) }
    }

    fun assignShortcutKey(scope: CoroutineScope, shortcut: UiShortcut, keyCode: Int) {
        if (!UiShortcutKeys.isBindable(keyCode)) return
        val current = _state.value
        val otherShortcut = when (shortcut) {
            UiShortcut.OPEN_NAVIGATION -> UiShortcut.OPEN_QUICK_PANEL
            UiShortcut.OPEN_QUICK_PANEL -> UiShortcut.OPEN_NAVIGATION
        }
        val otherHoldsKey = current.shortcutKey(otherShortcut) == keyCode
        _state.update { it.copy(shortcutCaptureTarget = null) }
        scope.launch {
            if (otherHoldsKey) writeShortcutKey(otherShortcut, ControlsPreferences.UNASSIGNED_KEY)
            writeShortcutKey(shortcut, keyCode)
        }
    }

    fun clearShortcutKey(scope: CoroutineScope, shortcut: UiShortcut) {
        scope.launch { writeShortcutKey(shortcut, ControlsPreferences.UNASSIGNED_KEY) }
    }

    private suspend fun writeShortcutKey(shortcut: UiShortcut, keyCode: Int) {
        when (shortcut) {
            UiShortcut.OPEN_NAVIGATION -> {
                controlsPreferences.setOpenNavigationKey(keyCode)
                _state.update { it.copy(openNavigationKey = keyCode) }
            }
            UiShortcut.OPEN_QUICK_PANEL -> {
                controlsPreferences.setOpenQuickPanelKey(keyCode)
                _state.update { it.copy(openQuickPanelKey = keyCode) }
            }
        }
    }

    fun setSystemHotkeysEnabled(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            controlsPreferences.setSystemHotkeysEnabled(enabled)
            _state.update { it.copy(systemHotkeysEnabled = enabled) }
        }
    }

    fun setHomeButtonInGames(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            controlsPreferences.setHomeButtonInGames(enabled)
            _state.update { it.copy(homeButtonInGames = enabled) }
        }
    }

    fun startSystemComboCapture(action: SystemHotkeyAction) {
        _state.update { it.copy(systemComboCaptureTarget = action) }
    }

    fun cancelSystemComboCapture() {
        _state.update { it.copy(systemComboCaptureTarget = null) }
    }

    fun assignSystemCombo(scope: CoroutineScope, action: SystemHotkeyAction, keyCodes: List<Int>) {
        _state.update { it.copy(systemComboCaptureTarget = null) }
        if (!SystemHotkeyCombos.isValid(keyCodes)) return
        scope.launch { writeSystemCombo(action, keyCodes) }
    }

    fun resetSystemCombo(scope: CoroutineScope, action: SystemHotkeyAction) {
        scope.launch { writeSystemCombo(action, null) }
    }

    private suspend fun writeSystemCombo(action: SystemHotkeyAction, keyCodes: List<Int>?) {
        when (action) {
            SystemHotkeyAction.HOME -> {
                controlsPreferences.setSystemHomeCombo(keyCodes)
                _state.update { it.copy(systemHomeCombo = keyCodes) }
            }
            SystemHotkeyAction.BACK -> {
                controlsPreferences.setSystemBackCombo(keyCodes)
                _state.update { it.copy(systemBackCombo = keyCodes) }
            }
            SystemHotkeyAction.QUICK_PANEL -> {
                controlsPreferences.setSystemQuickPanelCombo(keyCodes)
                _state.update { it.copy(overlayCombos = it.overlayCombos.copy(quickPanel = keyCodes)) }
            }
            SystemHotkeyAction.RESUME -> {
                controlsPreferences.setSystemResumeCombo(keyCodes)
                _state.update { it.copy(overlayCombos = it.overlayCombos.copy(resume = keyCodes)) }
            }
            SystemHotkeyAction.SCREENSHOT -> {
                controlsPreferences.setSystemScreenshotCombo(keyCodes)
                _state.update { it.copy(systemScreenshotCombo = keyCodes) }
            }
        }
    }

    fun refreshUsageStatsPermission() {
        val hasPermission = permissionHelper.hasUsageStatsPermission(application)
        _state.update { it.copy(hasUsageStatsPermission = hasPermission) }
    }

    fun openUsageStatsSettings() {
        permissionHelper.openUsageStatsSettings(application)
    }
}
