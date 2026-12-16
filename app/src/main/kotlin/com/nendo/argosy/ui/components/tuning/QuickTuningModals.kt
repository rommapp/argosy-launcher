package com.nendo.argosy.ui.components.tuning

import android.content.res.Resources
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.model.PerformanceProfile
import com.nendo.argosy.data.model.ProfileTier
import com.nendo.argosy.ui.components.QuickOption
import com.nendo.argosy.ui.components.QuickOptionsModal
import com.nendo.argosy.ui.components.QuickProfileChoice
import com.nendo.argosy.ui.components.QuickTuningUi
import com.nendo.argosy.ui.components.TEXT_ENTRY_CANCEL_BUTTON
import com.nendo.argosy.ui.components.TEXT_ENTRY_CONFIRM_BUTTON
import com.nendo.argosy.ui.components.TextEntryModal
import com.nendo.argosy.ui.components.TextEntryRow
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.ModalInputEffect
import java.util.Locale

@Composable
fun QuickTuningModals(controller: QuickTuningController, tuning: QuickTuningUi?) {
    val sheet by controller.sheet.collectAsState()
    val targets by controller.saveTargets.collectAsState()
    if (tuning == null) return
    when (val current = sheet) {
        null -> Unit
        QuickTuningSheet.Chooser -> {
            val resources = LocalContext.current.resources
            val configuration = LocalConfiguration.current
            val options = remember(tuning.choices, tuning.profileId, controller, resources, configuration) {
                val selectedId = tuning.profileId ?: PerformanceProfile.STOCK_ID
                tuning.choices.map { choice ->
                    QuickOption(
                        label = choice.name ?: resources.getString(R.string.ui_quick_settings_profile_stock),
                        icon = Icons.Default.Tune,
                        onSelect = { controller.choose(choice.id) },
                        subtext = choiceSummary(resources, choice),
                        selected = choice.id == selectedId,
                        key = choice.id
                    )
                }
            }
            QuickOptionsModal(
                title = stringResource(R.string.ui_quick_settings_tuning_chooser_title),
                options = options,
                onDismiss = controller::dismiss
            )
        }

        QuickTuningSheet.SaveChoice -> QuickOptionsModal(
            title = stringResource(R.string.ui_quick_settings_tuning_save_title),
            options = listOf(
                QuickOption(
                    label = stringResource(R.string.ui_quick_settings_tuning_save_update, tuning.profileName.orEmpty()),
                    icon = Icons.Default.Save,
                    onSelect = controller::update
                ),
                QuickOption(
                    label = stringResource(R.string.ui_quick_settings_tuning_save_new),
                    icon = Icons.Default.Add,
                    onSelect = { controller.startNaming(tuning) }
                )
            ),
            onDismiss = controller::dismiss
        )

        is QuickTuningSheet.Naming -> NamingModal(controller, current)

        QuickTuningSheet.Assign -> {
            val scope = targets?.scope
            QuickOptionsModal(
                title = stringResource(R.string.ui_quick_settings_tuning_assign_title),
                options = listOfNotNull(
                    QuickOption(
                        label = stringResource(R.string.ui_quick_settings_tuning_assign_game),
                        icon = Icons.Default.SportsEsports,
                        onSelect = { controller.assign(ProfileTier.GAME) },
                        subtext = targets?.gameTitle
                    ),
                    scope?.coreId?.let {
                        QuickOption(
                            label = stringResource(R.string.ui_quick_settings_tuning_assign_core, targets?.coreName ?: it),
                            icon = Icons.Default.Memory,
                            onSelect = { controller.assign(ProfileTier.CORE) }
                        )
                    },
                    scope?.emulatorId?.let {
                        QuickOption(
                            label = stringResource(
                                R.string.ui_quick_settings_tuning_assign_emulator,
                                targets?.emulatorName ?: it
                            ),
                            icon = Icons.Default.Memory,
                            onSelect = { controller.assign(ProfileTier.EMULATOR) }
                        )
                    },
                    scope?.platformSlug?.let {
                        QuickOption(
                            label = stringResource(
                                R.string.ui_quick_settings_tuning_assign_platform,
                                targets?.platformName ?: it
                            ),
                            icon = Icons.Default.Category,
                            onSelect = { controller.assign(ProfileTier.PLATFORM) }
                        )
                    },
                    QuickOption(
                        label = stringResource(R.string.ui_quick_settings_tuning_assign_none),
                        icon = Icons.Default.Block,
                        onSelect = { controller.assign(null) }
                    )
                ),
                onDismiss = controller::dismiss
            )
        }
    }
}

private fun choiceSummary(resources: Resources, choice: QuickProfileChoice): String {
    if (choice.name == null) return resources.getString(R.string.ui_quick_settings_tuning_stock_summary)
    val cpu = joinCpuGhz(resources, choice.cpuMaxKhz, Locale.getDefault())
    val limits = resources.getString(R.string.ui_quick_settings_tuning_summary, cpu, gpuMhz(choice.gpuMaxHz))
    val target = choice.autoTargetFps ?: return limits
    return resources.getString(R.string.ui_quick_settings_tuning_auto_summary, target) +
        resources.getString(R.string.settings_perf_profiles_summary_separator) + limits
}

private class NamingInputHandler(private val controller: QuickTuningController) : InputHandler {
    private fun row(): TextEntryRow? = (controller.sheet.value as? QuickTuningSheet.Naming)?.focus?.row

    override fun onUp(): InputResult {
        controller.setNamingFocus(TextEntryRow.FIELD)
        return InputResult.HANDLED
    }

    override fun onDown(): InputResult {
        controller.setNamingFocus(TextEntryRow.BUTTONS)
        return InputResult.HANDLED
    }

    override fun onLeft(): InputResult {
        if (row() == TextEntryRow.BUTTONS) controller.setNamingFocus(TextEntryRow.BUTTONS, TEXT_ENTRY_CANCEL_BUTTON)
        return InputResult.HANDLED
    }

    override fun onRight(): InputResult {
        if (row() == TextEntryRow.BUTTONS) controller.setNamingFocus(TextEntryRow.BUTTONS, TEXT_ENTRY_CONFIRM_BUTTON)
        return InputResult.HANDLED
    }

    override fun onConfirm(): InputResult {
        controller.confirmNamingFocus()
        return InputResult.HANDLED
    }

    override fun onBack(): InputResult {
        controller.dismiss()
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
    override fun onLeftStickClick(): InputResult = InputResult.HANDLED
    override fun onRightStickClick(): InputResult = InputResult.HANDLED
    override fun onLongConfirm(): InputResult = InputResult.HANDLED
}

@Composable
private fun NamingModal(controller: QuickTuningController, naming: QuickTuningSheet.Naming) {
    val handler = remember(controller) { NamingInputHandler(controller) }
    ModalInputEffect(active = true, handler = handler)
    TextEntryModal(
        title = stringResource(R.string.ui_quick_settings_tuning_name_title),
        label = stringResource(R.string.ui_quick_settings_tuning_name_label),
        confirmLabel = stringResource(R.string.ui_quick_settings_tuning_name_confirm),
        cancelLabel = stringResource(R.string.ui_quick_settings_tuning_name_cancel),
        text = naming.text,
        onTextChange = controller::setName,
        onDismiss = controller::dismiss,
        onSubmit = controller::submitName,
        focus = naming.focus
    )
}
