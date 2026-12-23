package com.nendo.argosy.ui.screens.settings.delegates

import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.core.input.VirtualPadStatus
import com.nendo.argosy.core.input.VirtualPads
import com.nendo.argosy.core.notification.NotificationDuration
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.NotificationType
import com.nendo.argosy.core.notification.showError
import com.nendo.argosy.data.emulator.config.binding.BindingClass
import com.nendo.argosy.data.emulator.config.binding.BindingFailure
import com.nendo.argosy.data.emulator.config.binding.BindingRestoreSummary
import com.nendo.argosy.data.emulator.config.binding.BindingState
import com.nendo.argosy.data.emulator.config.binding.ControllerBindings
import com.nendo.argosy.data.emulator.config.binding.EmulatorBindingReport
import com.nendo.argosy.data.emulator.config.binding.RetroArchBindingSpec
import com.nendo.argosy.data.preferences.ControlsPreferencesRepository
import com.nendo.argosy.hardware.pad.VirtualControllersSwitch
import com.nendo.argosy.hardware.pad.VpadSessionPublisher
import com.nendo.argosy.hardware.vpad.VpadMode
import com.nendo.argosy.hardware.vpad.VpadState
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.common.messageRes
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.util.RootShell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class VirtualControllerSeat(val player: Int, val name: String)

/**
 * One installed emulator in the virtual controller screens. [neutralisedFiles] are the names of the
 * files holding settings the binding sets aside.
 */
data class EmulatorBindingRow(
    val emulatorId: String,
    val displayName: String,
    val bindingClass: BindingClass,
    val state: BindingState?,
    val failure: BindingFailure?,
    val neutralisedFiles: List<String>
)

sealed interface EnableParagraph {
    data object Intro : EnableParagraph
    data class Written(val emulators: List<String>) : EnableParagraph
    data object RetroArchDetail : EnableParagraph
    data class Neutralised(val files: List<String>) : EnableParagraph
    data class KeycodeOnly(val emulators: List<String>) : EnableParagraph
    data class PressOrder(val emulators: List<String>) : EnableParagraph
    data class Manual(val emulators: List<String>) : EnableParagraph
    data object Uninstall : EnableParagraph
    data object TouchOverlay : EnableParagraph
    data object Accessibility : EnableParagraph
}

/**
 * The turn-on dialog. [buttonFocus] is [CANCEL_BUTTON] or [CONFIRM_BUTTON]; [scrollIndex] is the
 * paragraph the gamepad scrolled to.
 */
data class VirtualControllersEnableDialog(
    val loading: Boolean = true,
    val paragraphs: List<EnableParagraph> = listOf(EnableParagraph.Intro),
    val buttonFocus: Int = CONFIRM_BUTTON,
    val scrollIndex: Int = 0,
    val working: Boolean = false
) {
    companion object {
        const val CANCEL_BUTTON = 0
        const val CONFIRM_BUTTON = 1
    }
}

sealed interface BindingsListItem {
    val key: String

    data class Emulator(val row: EmulatorBindingRow) : BindingsListItem {
        override val key: String = "emulator:${row.emulatorId}"
    }

    data object Rebind : BindingsListItem {
        override val key: String = "rebind"
    }

    data object Restore : BindingsListItem {
        override val key: String = "restore"
    }
}

data class VirtualControllersBindingsList(
    val loading: Boolean = true,
    val items: List<BindingsListItem> = emptyList(),
    val focusIndex: Int = 0,
    val working: Boolean = false
)

/**
 * The virtual controllers group of Settings > Controller. [available] is false without root or on a
 * 32-bit system, which hides the group. [enabled] is the switch the player set; [gatekeeper] is
 * the mode the daemon last reported, so the two differ while a turn-off waits for a game to close.
 */
data class VirtualControllersUi(
    val available: Boolean = false,
    val enabled: Boolean = false,
    val state: String = VpadState.STOPPED,
    val gatekeeper: Boolean = false,
    val otherPackage: String? = null,
    val seats: List<VirtualControllerSeat> = emptyList(),
    val externalRemapsOff: Boolean = false,
    val restoreOwed: Boolean = false,
    val rootAvailable: Boolean = false,
    val enableDialog: VirtualControllersEnableDialog? = null,
    val bindingsList: VirtualControllersBindingsList? = null
) {
    val turnOffPending: Boolean get() = !enabled && gatekeeper

    val showsRestore: Boolean
        get() = restoreOwed && (!enabled || state == VpadState.SUSPENDED || state == VpadState.FAILED)

    val restoreAfterFailure: Boolean get() = enabled && state == VpadState.FAILED

    val rootLost: Boolean get() = restoreOwed && !rootAvailable
}

/**
 * Owns the virtual controllers group of Settings > Controller: the switch with its turn-on dialog,
 * the status row, and the emulator bindings list. Each open dialog holds the input stack through
 * its own handler.
 */
class VirtualControllersDelegate @Inject constructor(
    private val controlsPreferences: ControlsPreferencesRepository,
    private val bindings: ControllerBindings,
    private val controllersSwitch: VirtualControllersSwitch,
    private val padSessions: VpadSessionPublisher,
    private val notificationManager: NotificationManager
) {
    private val _state = MutableStateFlow(VirtualControllersUi())
    val state: StateFlow<VirtualControllersUi> = _state.asStateFlow()

    private lateinit var scope: CoroutineScope
    private var work: Job? = null

    fun bind(scope: CoroutineScope) {
        this.scope = scope
        scope.launch {
            RootShell.routes.collect { routes ->
                val available = routes.root && android.os.Process.is64Bit()
                _state.update { it.copy(available = available, rootAvailable = routes.root) }
            }
        }
        scope.launch {
            combine(
                controlsPreferences.preferences.map { it.virtualControllersEnabled },
                VirtualPads.status,
                padSessions.accessibilityBound,
                bindings.restoreOwed
            ) { enabled, status, bound, owed -> Snapshot(enabled, status, bound, owed) }
                .collect { snapshot -> _state.update { it.withSnapshot(snapshot) } }
        }
    }

    private data class Snapshot(
        val enabled: Boolean,
        val status: VirtualPadStatus,
        val accessibilityBound: Boolean,
        val restoreOwed: Boolean
    )

    private fun VirtualControllersUi.withSnapshot(snapshot: Snapshot): VirtualControllersUi = copy(
        enabled = snapshot.enabled,
        state = snapshot.status.state,
        gatekeeper = snapshot.status.mode == VpadMode.GATEKEEPER,
        otherPackage = snapshot.status.otherPackage,
        seats = snapshot.status.pads.filter { it.player > 0 }
            .sortedBy { it.player }
            .map { VirtualControllerSeat(it.player, it.name) },
        externalRemapsOff = snapshot.status.running && !snapshot.accessibilityBound,
        restoreOwed = snapshot.restoreOwed
    )

    /**
     * The switch row: turning on opens the dialog first; turning off restores the emulators at once,
     * or once the running game closes.
     */
    fun toggle() {
        if (!_state.value.enabled) {
            openEnableDialog()
            return
        }
        runExclusive {
            val deferred = controllersSwitch.turnOff()
            if (deferred) {
                notificationManager.show(NotificationText.Res(R.string.settings_vpad_turn_off_deferred), type = NotificationType.INFO)
            } else {
                controllersSwitch.lastRestore.value?.let(::announce)
            }
        }
    }

    fun closeGameAndTurnOff() {
        runExclusive {
            controllersSwitch.closeGamesAndTurnOff()
            controllersSwitch.lastRestore.value?.let(::announce)
        }
    }

    fun restoreNow() {
        runExclusive { announce(controllersSwitch.restoreNow()) }
    }

    fun openEnableDialog() {
        if (_state.value.enableDialog != null) return
        _state.update { it.copy(enableDialog = VirtualControllersEnableDialog()) }
        scope.launch {
            val reports = bindings.reports()
            _state.update { state ->
                val dialog = state.enableDialog ?: return@update state
                state.copy(enableDialog = dialog.copy(loading = false, paragraphs = paragraphsFor(reports)))
            }
        }
    }

    fun dismissEnableDialog() {
        _state.update { it.copy(enableDialog = null) }
    }

    fun confirmEnableDialog() {
        val dialog = _state.value.enableDialog ?: return
        if (dialog.working) return
        _state.update { it.copy(enableDialog = dialog.copy(working = true)) }
        scope.launch {
            val refusal = controllersSwitch.turnOn()
            _state.update { it.copy(enableDialog = null) }
            if (refusal != null) {
                notificationManager.showError(NotificationText.Res(refusal.messageRes))
                return@launch
            }
            announceBindFailures(bindings.reports())
        }
    }

    private fun focusEnableButton(button: Int) {
        _state.update { state ->
            val dialog = state.enableDialog ?: return@update state
            state.copy(enableDialog = dialog.copy(buttonFocus = button))
        }
    }

    private fun scrollEnableDialog(delta: Int): InputResult {
        val dialog = _state.value.enableDialog ?: return InputResult.HANDLED
        val next = (dialog.scrollIndex + delta).coerceIn(0, dialog.paragraphs.lastIndex)
        if (next == dialog.scrollIndex) return InputResult.handled(SoundType.BOUNDARY)
        _state.update { state -> state.copy(enableDialog = state.enableDialog?.copy(scrollIndex = next)) }
        return InputResult.HANDLED
    }

    val enableDialogInput: InputHandler = object : InputHandler {
        override fun onUp(): InputResult = scrollEnableDialog(-1)
        override fun onDown(): InputResult = scrollEnableDialog(1)
        override fun onLeft(): InputResult {
            focusEnableButton(VirtualControllersEnableDialog.CANCEL_BUTTON)
            return InputResult.HANDLED
        }
        override fun onRight(): InputResult {
            focusEnableButton(VirtualControllersEnableDialog.CONFIRM_BUTTON)
            return InputResult.HANDLED
        }
        override fun onConfirm(): InputResult {
            val dialog = _state.value.enableDialog ?: return InputResult.HANDLED
            if (dialog.working || dialog.loading) return InputResult.handled(SoundType.SILENT)
            if (dialog.buttonFocus == VirtualControllersEnableDialog.CONFIRM_BUTTON) {
                confirmEnableDialog()
                return InputResult.handled(SoundType.TOGGLE)
            }
            dismissEnableDialog()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }
        override fun onBack(): InputResult {
            if (_state.value.enableDialog?.working == true) return InputResult.handled(SoundType.SILENT)
            dismissEnableDialog()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }
        override fun onMenu(): InputResult = InputResult.HANDLED
        override fun onSecondaryAction(): InputResult = InputResult.HANDLED
        override fun onContextMenu(): InputResult = InputResult.HANDLED
        override fun onPrevSection(): InputResult = InputResult.HANDLED
        override fun onNextSection(): InputResult = InputResult.HANDLED
        override fun onPrevTrigger(): InputResult = InputResult.HANDLED
        override fun onNextTrigger(): InputResult = InputResult.HANDLED
        override fun onSelect(): InputResult = InputResult.HANDLED
        override fun onLongSelect(): InputResult = InputResult.HANDLED
        override fun onLeftStickClick(): InputResult = InputResult.HANDLED
        override fun onRightStickClick(): InputResult = InputResult.HANDLED
        override fun onRightStickUp(): InputResult = InputResult.HANDLED
        override fun onRightStickDown(): InputResult = InputResult.HANDLED
        override fun onRightStickLeft(): InputResult = InputResult.HANDLED
        override fun onRightStickRight(): InputResult = InputResult.HANDLED
        override fun onLongConfirm(): InputResult = InputResult.HANDLED
    }

    fun openBindingsList() {
        if (_state.value.bindingsList != null) return
        _state.update { it.copy(bindingsList = VirtualControllersBindingsList()) }
        reloadBindingsList()
    }

    fun closeBindingsList() {
        _state.update { it.copy(bindingsList = null) }
    }

    fun focusBindingsItem(index: Int) {
        _state.update { state ->
            val list = state.bindingsList ?: return@update state
            if (index !in list.items.indices) state else state.copy(bindingsList = list.copy(focusIndex = index))
        }
    }

    /**
     * Acts on the bindings list item at [index]: an emulator Argosy writes is set up again, the
     * action rows run their action.
     */
    fun activateBindingsItem(index: Int) {
        val list = _state.value.bindingsList ?: return
        if (list.working) return
        when (val item = list.items.getOrNull(index) ?: return) {
            is BindingsListItem.Emulator -> if (item.row.bindingClass == BindingClass.WRITTEN) {
                runListWork { bindings.rebind(item.row.emulatorId)?.let { announceFailure(item.row.displayName, it) } }
            }
            BindingsListItem.Rebind -> runListWork {
                list.items.filterIsInstance<BindingsListItem.Emulator>()
                    .filter { it.row.bindingClass == BindingClass.WRITTEN }
                    .forEach { emulator -> bindings.rebind(emulator.row.emulatorId)?.let { announceFailure(emulator.row.displayName, it) } }
            }
            BindingsListItem.Restore -> runListWork { announce(controllersSwitch.restoreNow()) }
        }
    }

    private fun moveBindingsFocus(delta: Int): InputResult {
        val list = _state.value.bindingsList ?: return InputResult.HANDLED
        if (list.items.size < 2) return InputResult.handled(SoundType.BOUNDARY)
        _state.update { state ->
            val current = state.bindingsList ?: return@update state
            state.copy(bindingsList = current.copy(focusIndex = (current.focusIndex + delta).mod(current.items.size)))
        }
        return InputResult.HANDLED
    }

    val bindingsListInput: InputHandler = object : InputHandler {
        override fun onUp(): InputResult = moveBindingsFocus(-1)
        override fun onDown(): InputResult = moveBindingsFocus(1)
        override fun onConfirm(): InputResult {
            val list = _state.value.bindingsList ?: return InputResult.HANDLED
            activateBindingsItem(list.focusIndex)
            return InputResult.HANDLED
        }
        override fun onBack(): InputResult {
            closeBindingsList()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }
        override fun onLeft(): InputResult = InputResult.HANDLED
        override fun onRight(): InputResult = InputResult.HANDLED
        override fun onMenu(): InputResult = InputResult.HANDLED
        override fun onSecondaryAction(): InputResult = InputResult.HANDLED
        override fun onContextMenu(): InputResult = InputResult.HANDLED
        override fun onPrevSection(): InputResult = InputResult.HANDLED
        override fun onNextSection(): InputResult = InputResult.HANDLED
        override fun onPrevTrigger(): InputResult = InputResult.HANDLED
        override fun onNextTrigger(): InputResult = InputResult.HANDLED
        override fun onSelect(): InputResult = InputResult.HANDLED
        override fun onLongSelect(): InputResult = InputResult.HANDLED
        override fun onLeftStickClick(): InputResult = InputResult.HANDLED
        override fun onRightStickClick(): InputResult = InputResult.HANDLED
        override fun onRightStickUp(): InputResult = InputResult.HANDLED
        override fun onRightStickDown(): InputResult = InputResult.HANDLED
        override fun onRightStickLeft(): InputResult = InputResult.HANDLED
        override fun onRightStickRight(): InputResult = InputResult.HANDLED
        override fun onLongConfirm(): InputResult = InputResult.HANDLED
    }

    private fun reloadBindingsList() {
        scope.launch {
            val reports = bindings.reports()
            _state.update { state ->
                val list = state.bindingsList ?: return@update state
                val items = listItemsFor(state, reports)
                state.copy(
                    bindingsList = list.copy(
                        loading = false,
                        working = false,
                        items = items,
                        focusIndex = list.focusIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
                    )
                )
            }
        }
    }

    private fun runListWork(block: suspend () -> Unit) {
        if (work?.isActive == true) return
        _state.update { state -> state.copy(bindingsList = state.bindingsList?.copy(working = true)) }
        runExclusive {
            block()
            reloadBindingsList()
        }
    }

    private fun runExclusive(block: suspend () -> Unit) {
        if (work?.isActive == true) return
        work = scope.launch { block() }
    }

    private fun listItemsFor(state: VirtualControllersUi, reports: List<EmulatorBindingReport>): List<BindingsListItem> =
        buildList {
            reports.filter { it.state != null }.sortedBy { it.displayName.lowercase() }
                .forEach { add(BindingsListItem.Emulator(it.toRow())) }
            if (state.enabled && reports.any { it.bindingClass == BindingClass.WRITTEN }) add(BindingsListItem.Rebind)
            if (state.restoreOwed) add(BindingsListItem.Restore)
        }

    private fun announce(summary: BindingRestoreSummary) {
        when {
            summary.rootMissing || summary.failed.isNotEmpty() ->
                notificationManager.showError(NotificationText.Res(R.string.settings_vpad_restore_failed))
            summary.deferred.isNotEmpty() ->
                notificationManager.show(NotificationText.Res(R.string.settings_vpad_restore_deferred), type = NotificationType.INFO)
            summary.restored > 0 || summary.userChanged > 0 -> notificationManager.show(
                title = NotificationText.Res(R.string.settings_vpad_restore_done),
                subtitle = NotificationText.Res(R.string.settings_vpad_restore_partial).takeIf { summary.userChanged > 0 },
                type = NotificationType.SUCCESS,
                duration = NotificationDuration.MEDIUM
            )
        }
    }

    private fun announceBindFailures(reports: List<EmulatorBindingReport>) {
        reports.filter { it.state == BindingState.FAILED }.forEach { report ->
            report.failure?.let { announceFailure(report.displayName, it) }
        }
    }

    private fun announceFailure(emulator: String, failure: BindingFailure) {
        notificationManager.show(
            title = NotificationText.Res(R.string.settings_vpad_bind_failed, listOf(emulator)),
            subtitle = NotificationText.Res(failure.labelRes),
            type = NotificationType.ERROR,
            duration = NotificationDuration.MEDIUM
        )
    }

    private fun EmulatorBindingReport.toRow(): EmulatorBindingRow = EmulatorBindingRow(
        emulatorId = emulatorId,
        displayName = displayName,
        bindingClass = bindingClass,
        state = state,
        failure = failure,
        neutralisedFiles = neutralised.map { it.path.substringAfterLast('/') }
    )

    companion object {
        /**
         * The turn-on dialog's paragraphs for the installed emulators in [reports], in reading
         * order. A class with no installed emulator adds no paragraph.
         */
        fun paragraphsFor(reports: List<EmulatorBindingReport>): List<EnableParagraph> = buildList {
            fun namesOf(bindingClass: BindingClass) =
                reports.filter { it.bindingClass == bindingClass }.map { it.displayName }.distinct().sorted()
            add(EnableParagraph.Intro)
            val written = namesOf(BindingClass.WRITTEN)
            if (written.isNotEmpty()) add(EnableParagraph.Written(written))
            if (reports.any { it.emulatorId in RetroArchBindingSpec.emulatorIds }) add(EnableParagraph.RetroArchDetail)
            val neutralised = reports.flatMap { report -> report.neutralised.map { it.path.substringAfterLast('/') } }.distinct()
            if (neutralised.isNotEmpty()) add(EnableParagraph.Neutralised(neutralised))
            namesOf(BindingClass.KEYCODE_ONLY).takeIf { it.isNotEmpty() }?.let { add(EnableParagraph.KeycodeOnly(it)) }
            namesOf(BindingClass.PRESS_ORDER).takeIf { it.isNotEmpty() }?.let { add(EnableParagraph.PressOrder(it)) }
            namesOf(BindingClass.MANUAL).takeIf { it.isNotEmpty() }?.let { add(EnableParagraph.Manual(it)) }
            add(EnableParagraph.Uninstall)
            add(EnableParagraph.TouchOverlay)
            add(EnableParagraph.Accessibility)
        }
    }
}
