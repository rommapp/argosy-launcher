package com.nendo.argosy.ui.components.tuning

import com.nendo.argosy.data.model.PerformanceProfile
import com.nendo.argosy.hardware.PerformanceTuningControls
import com.nendo.argosy.hardware.TuningPanel
import com.nendo.argosy.ui.components.QuickAutoUi
import com.nendo.argosy.ui.components.QuickProfileChoice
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
    data class Naming(
        val text: String,
        val focus: TextEntryFocus = TextEntryFocus(row = TextEntryRow.BUTTONS)
    ) : QuickTuningSheet
}

internal fun TuningPanel.toQuickUi(): QuickTuningUi {
    val profile = active?.profile
    return QuickTuningUi(
        profileId = active?.profileId,
        profileName = profile?.takeUnless { it.isOwn }?.name,
        isCustom = profile?.isOwn == true,
        scope = scope,
        cpuLimits = cpuLimitRows(live.cpuMaxKhz, steps),
        gpuLimit = gpuLimitRow(live.gpuMaxHz, steps),
        choices = listOf(QuickProfileChoice(PerformanceProfile.STOCK_ID, null, stock.cpuMaxKhz, stock.gpuMaxHz)) +
            profiles.map { QuickProfileChoice(it.id, it.name, it.cpuMaxKhz, it.gpuMaxHz, it.autoTargetFps) },
        auto = auto?.let {
            QuickAutoUi(
                enabled = it.enabled,
                targetFps = it.targetFps,
                targets = it.targets,
                holding = it.status.holding,
                fps = it.status.fps,
                cpuKhz = it.status.cpuKhz,
                gpuHz = it.status.gpuHz
            )
        }
    )
}

/**
 * The quick panel's profile chooser, naming a new profile, and limit writes.
 */
class QuickTuningController(
    private val controls: PerformanceTuningControls,
    private val onPick: (String) -> Unit,
    private val scope: CoroutineScope
) {
    private val _sheet = MutableStateFlow<QuickTuningSheet?>(null)
    val sheet: StateFlow<QuickTuningSheet?> = _sheet.asStateFlow()

    fun openChooser() {
        _sheet.value = QuickTuningSheet.Chooser
    }

    fun choose(profileId: String) {
        _sheet.value = null
        onPick(profileId)
    }

    fun openSave(tuning: QuickTuningUi) {
        _sheet.value = QuickTuningSheet.Naming(
            text = controls.saveTargets.value?.gameTitle ?: tuning.profileName.orEmpty()
        )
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
            naming.focus.row == TextEntryRow.FIELD -> _sheet.update { sheet ->
                (sheet as? QuickTuningSheet.Naming)?.let { it.copy(focus = it.focus.requestKeyboard()) } ?: sheet
            }
            naming.focus.buttonIndex == TEXT_ENTRY_CANCEL_BUTTON -> dismiss()
            else -> submitName()
        }
    }

    fun submitName() {
        val naming = _sheet.value as? QuickTuningSheet.Naming ?: return
        val name = naming.text.trim()
        if (name.isEmpty()) return
        dismiss()
        scope.launch { controls.saveAsNew(name) }
    }

    fun dismiss() {
        _sheet.value = null
    }

    /**
     * Moves limit [row] of [tuning] by [delta] steps and writes it live. False when [row] is out of
     * range or the limit already sits at that end of its steps.
     */
    fun stepLimit(tuning: QuickTuningUi, row: Int, delta: Int): Boolean {
        val limits = tuning.limits.withLimitStepped(row, delta) ?: return false
        writeLimits(tuning, limits)
        return true
    }

    fun setAuto(enabled: Boolean) {
        scope.launch { controls.setAuto(enabled) }
    }

    /**
     * Moves the Auto target [delta] places along [tuning]'s targets. False when Auto is off or the
     * target already sits at that end.
     */
    fun stepAutoTarget(tuning: QuickTuningUi, delta: Int): Boolean {
        val auto = tuning.auto?.takeIf { it.enabled } ?: return false
        val next = auto.targets.getOrNull(auto.targets.indexOf(auto.targetFps) + delta) ?: return false
        scope.launch { controls.setAutoTarget(next) }
        return true
    }

    fun setAutoTarget(fps: Int) {
        scope.launch { controls.setAutoTarget(fps) }
    }

    fun setLimitFraction(tuning: QuickTuningUi, row: Int, fraction: Float) {
        writeLimits(tuning, tuning.limits.withLimitFraction(row, fraction))
    }

    private fun writeLimits(tuning: QuickTuningUi, limits: List<ClockLimitRow>) {
        if (limits != tuning.limits) scope.launch { controls.setLimits(limits.toClockLimits()) }
    }
}
