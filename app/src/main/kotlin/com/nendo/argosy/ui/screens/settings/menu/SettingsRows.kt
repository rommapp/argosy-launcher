package com.nendo.argosy.ui.screens.settings.menu

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.stepOption
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.search.SearchableSetting

internal typealias SettingsRowText = @Composable (uiState: SettingsUiState) -> String?

internal typealias SettingsRowContent = @Composable (
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    isFocused: Boolean,
    focusIndex: Int
) -> Unit

/**
 * One entry of a settings section list. [key] is unique within its section.
 */
internal sealed class SettingsItem(
    val key: String,
    val visibleWhen: (SettingsUiState) -> Boolean
) {
    class Header(key: String, @StringRes val titleRes: Int) : SettingsItem(key, { true })

    class GroupSpacer(key: String) : SettingsItem(key, { true })

    /**
     * Something drawn among the rows that takes no focus and no input.
     */
    class Display(
        key: String,
        visibleWhen: (SettingsUiState) -> Boolean = { true },
        val content: @Composable (SettingsUiState) -> Unit
    ) : SettingsItem(key, visibleWhen)
}

/**
 * A focusable settings row. [confirm] is the gamepad A press and [adjust] a Left or Right press,
 * with a direction of -1 or 1. A row drawn with a value control receives neither the A press that
 * enters or leaves edit mode nor a Left or Right press made outside it.
 */
internal sealed class SettingsRow(
    key: String,
    @StringRes override val labelRes: Int,
    visibleWhen: (SettingsUiState) -> Boolean
) : SettingsItem(key, visibleWhen), SearchableSetting {

    abstract fun confirm(viewModel: SettingsViewModel, state: SettingsUiState): InputResult

    open fun adjust(viewModel: SettingsViewModel, state: SettingsUiState, direction: Int): InputResult =
        InputResult.UNHANDLED

    class Toggle(
        key: String,
        @StringRes labelRes: Int,
        val isOn: (SettingsUiState) -> Boolean,
        val change: (SettingsViewModel, Boolean) -> Unit,
        val subtitle: SettingsRowText? = null,
        visibleWhen: (SettingsUiState) -> Boolean = { true }
    ) : SettingsRow(key, labelRes, visibleWhen) {
        override fun confirm(viewModel: SettingsViewModel, state: SettingsUiState): InputResult {
            change(viewModel, !isOn(state))
            return InputResult.handled(SoundType.TOGGLE)
        }
    }

    /**
     * A fixed set of options whose Left and Right stop at either end.
     */
    class Choice<T>(
        key: String,
        @StringRes labelRes: Int,
        val options: List<T>,
        val optionLabelRes: (T) -> Int,
        val current: (SettingsUiState) -> T,
        val change: (SettingsViewModel, T) -> Unit,
        val subtitle: SettingsRowText? = null,
        visibleWhen: (SettingsUiState) -> Boolean = { true }
    ) : SettingsRow(key, labelRes, visibleWhen) {
        override fun confirm(viewModel: SettingsViewModel, state: SettingsUiState): InputResult =
            InputResult.handled(SoundType.SILENT)

        override fun adjust(viewModel: SettingsViewModel, state: SettingsUiState, direction: Int): InputResult =
            stepOption(options, current(state), direction) { change(viewModel, it) }
    }

    /**
     * An option list opened by A. [step] moves the value by a signed number of places and owns what
     * happens past either end. A picked option goes to [select], or through [step] when that is null.
     * With a single option there is no list: A and Left or Right do nothing, and
     * [tapWithoutOptions] is what a tap runs.
     */
    class ListChoice<T>(
        key: String,
        @StringRes labelRes: Int,
        val options: (SettingsUiState) -> List<T>,
        val optionLabel: (Context, T) -> String,
        val current: (SettingsUiState) -> T,
        val step: (SettingsViewModel, Int) -> Unit,
        val select: ((SettingsViewModel, T) -> Unit)? = null,
        val tapWithoutOptions: ((SettingsViewModel) -> Unit)? = null,
        val subtitle: SettingsRowText? = null,
        visibleWhen: (SettingsUiState) -> Boolean = { true }
    ) : SettingsRow(key, labelRes, visibleWhen) {
        override fun confirm(viewModel: SettingsViewModel, state: SettingsUiState): InputResult {
            if (options(state).size <= 1) return InputResult.handled(SoundType.SILENT)
            viewModel.requestEnumPicker(key)
            return InputResult.handled(SoundType.OPEN_MODAL)
        }

        override fun adjust(viewModel: SettingsViewModel, state: SettingsUiState, direction: Int): InputResult {
            if (options(state).size <= 1) return InputResult.handled(SoundType.BOUNDARY)
            step(viewModel, direction)
            return InputResult.HANDLED
        }

        fun selectAt(viewModel: SettingsViewModel, state: SettingsUiState, index: Int) {
            val shown = options(state)
            if (select != null) {
                select.invoke(viewModel, shown[index])
            } else {
                step(viewModel, index - shown.indexOf(current(state)).coerceAtLeast(0))
            }
        }
    }

    /**
     * A stepped number. [value] and [range] are in display units; [change] receives a signed
     * amount in stored units, [stepSize] per press.
     */
    class Slider(
        key: String,
        @StringRes labelRes: Int,
        val value: (SettingsUiState) -> Int,
        val range: IntRange,
        private val stepSize: Int,
        private val change: (SettingsViewModel, Int) -> Unit,
        val suffix: String? = null,
        visibleWhen: (SettingsUiState) -> Boolean = { true }
    ) : SettingsRow(key, labelRes, visibleWhen) {
        fun step(viewModel: SettingsViewModel, direction: Int) = change(viewModel, direction * stepSize)

        override fun confirm(viewModel: SettingsViewModel, state: SettingsUiState): InputResult =
            InputResult.handled(SoundType.SILENT)

        override fun adjust(viewModel: SettingsViewModel, state: SettingsUiState, direction: Int): InputResult {
            step(viewModel, direction)
            return InputResult.HANDLED
        }
    }

    /**
     * A colour stored as an ARGB int and picked by hue. A null [color] is the default colour, which
     * [reset] restores.
     */
    class Hue(
        key: String,
        @StringRes labelRes: Int,
        val color: (SettingsUiState) -> Int?,
        val change: (SettingsViewModel, Int) -> Unit,
        val reset: (SettingsViewModel) -> Unit,
        private val step: (SettingsViewModel, Int) -> Unit,
        val readableOnTheme: Boolean = false,
        visibleWhen: (SettingsUiState) -> Boolean = { true }
    ) : SettingsRow(key, labelRes, visibleWhen) {
        override fun confirm(viewModel: SettingsViewModel, state: SettingsUiState): InputResult {
            reset(viewModel)
            return InputResult.HANDLED
        }

        override fun adjust(viewModel: SettingsViewModel, state: SettingsUiState, direction: Int): InputResult {
            step(viewModel, direction)
            return InputResult.HANDLED
        }
    }

    /**
     * Opens another settings section. A tap focuses the row first, and Back returns to it.
     */
    class Link(
        key: String,
        @StringRes labelRes: Int,
        val icon: ImageVector,
        val open: (SettingsViewModel) -> Unit,
        val subtitle: SettingsRowText? = null,
        visibleWhen: (SettingsUiState) -> Boolean = { true }
    ) : SettingsRow(key, labelRes, visibleWhen) {
        override fun confirm(viewModel: SettingsViewModel, state: SettingsUiState): InputResult {
            open(viewModel)
            return InputResult.HANDLED
        }
    }

    /**
     * Performs [perform]. [confirmResult] answers the A press; [focusesOnTap] makes a tap focus the
     * row before performing it.
     */
    class Action(
        key: String,
        @StringRes labelRes: Int,
        val icon: ImageVector,
        val perform: (SettingsViewModel) -> Unit,
        val subtitle: SettingsRowText? = null,
        val focusesOnTap: Boolean = false,
        private val confirmResult: InputResult = InputResult.HANDLED,
        visibleWhen: (SettingsUiState) -> Boolean = { true }
    ) : SettingsRow(key, labelRes, visibleWhen) {
        override fun confirm(viewModel: SettingsViewModel, state: SettingsUiState): InputResult {
            perform(viewModel)
            return confirmResult
        }
    }

    /**
     * A row that supplies its own drawing, touch handling and gamepad behaviour.
     */
    class Custom(
        key: String,
        @StringRes labelRes: Int,
        private val onConfirm: (SettingsViewModel, SettingsUiState) -> InputResult,
        private val onAdjust: (SettingsViewModel, SettingsUiState, Int) -> InputResult,
        visibleWhen: (SettingsUiState) -> Boolean = { true },
        val content: SettingsRowContent
    ) : SettingsRow(key, labelRes, visibleWhen) {
        override fun confirm(viewModel: SettingsViewModel, state: SettingsUiState): InputResult =
            onConfirm(viewModel, state)

        override fun adjust(viewModel: SettingsViewModel, state: SettingsUiState, direction: Int): InputResult =
            onAdjust(viewModel, state, direction)
    }
}
