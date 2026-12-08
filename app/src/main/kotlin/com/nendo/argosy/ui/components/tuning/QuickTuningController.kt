package com.nendo.argosy.ui.components.tuning

import com.nendo.argosy.data.model.ProfileTier
import com.nendo.argosy.hardware.PerformanceTuningControls
import com.nendo.argosy.hardware.SaveTargets
import com.nendo.argosy.ui.components.QuickTuningUi
import com.nendo.argosy.ui.components.TEXT_ENTRY_CANCEL_BUTTON
import com.nendo.argosy.ui.components.TextEntryFocus
import com.nendo.argosy.ui.components.TextEntryRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface QuickTuningSheet {
    data object Chooser : QuickTuningSheet
    data object SaveChoice : QuickTuningSheet
    data class Naming(
        val text: String,
        val focus: TextEntryFocus = TextEntryFocus(row = TextEntryRow.BUTTONS)
    ) : QuickTuningSheet
    data object Assign : QuickTuningSheet
}

/**
 * The quick panel's profile chooser and two-step Save: update or save as new, then which tier of
 * the running session to assign it to.
 */
class QuickTuningController(
    private val controls: PerformanceTuningControls,
    private val onPick: (String) -> Unit,
    private val scope: CoroutineScope
) {
    private val _sheet = MutableStateFlow<QuickTuningSheet?>(null)
    val sheet: StateFlow<QuickTuningSheet?> = _sheet.asStateFlow()

    val saveTargets: StateFlow<SaveTargets?> = controls.saveTargets

    fun openChooser() {
        _sheet.value = QuickTuningSheet.Chooser
    }

    fun choose(profileId: String) {
        _sheet.value = null
        onPick(profileId)
    }

    fun openSave(tuning: QuickTuningUi) {
        _sheet.value = if (tuning.canUpdate) QuickTuningSheet.SaveChoice else naming(tuning)
    }

    fun startNaming(tuning: QuickTuningUi) {
        _sheet.value = naming(tuning)
    }

    fun update() {
        scope.launch { if (controls.updateActive()) afterSave() else dismiss() }
    }

    fun setName(text: String) {
        _sheet.update { sheet -> (sheet as? QuickTuningSheet.Naming)?.copy(text = text) ?: sheet }
    }

    fun setNamingFocus(row: TextEntryRow, buttonIndex: Int? = null) {
        _sheet.update { sheet ->
            (sheet as? QuickTuningSheet.Naming)?.let {
                it.copy(focus = it.focus.copy(row = row, buttonIndex = buttonIndex ?: it.focus.buttonIndex))
            } ?: sheet
        }
    }

    fun confirmNamingFocus() {
        val naming = _sheet.value as? QuickTuningSheet.Naming ?: return
        when {
            naming.focus.row == TextEntryRow.FIELD -> _sheet.value = naming.copy(focus = naming.focus.requestKeyboard())
            naming.focus.buttonIndex == TEXT_ENTRY_CANCEL_BUTTON -> dismiss()
            else -> submitName()
        }
    }

    fun submitName() {
        val naming = _sheet.value as? QuickTuningSheet.Naming ?: return
        val name = naming.text.trim()
        if (name.isEmpty()) return
        scope.launch { if (controls.saveAsNew(name)) afterSave() else dismiss() }
    }

    fun assign(tier: ProfileTier?) {
        _sheet.value = null
        if (tier != null) scope.launch { controls.assignActive(tier) }
    }

    fun dismiss() {
        _sheet.value = null
    }

    private fun naming(tuning: QuickTuningUi) =
        QuickTuningSheet.Naming(text = controls.saveTargets.value?.gameTitle ?: tuning.profileName.orEmpty())

    private fun afterSave() {
        _sheet.value = if (controls.saveTargets.value != null) QuickTuningSheet.Assign else null
    }
}
