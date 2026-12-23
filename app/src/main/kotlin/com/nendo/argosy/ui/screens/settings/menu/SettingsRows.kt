package com.nendo.argosy.ui.screens.settings.menu

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.ButtonGlyphs
import com.nendo.argosy.ui.input.InputDispatcher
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
 * An option label for [SettingsRow.ListChoice] whose text is the string resource of each option.
 */
internal fun <T> resourceLabel(labelRes: (T) -> Int): (Context, T) -> String =
    { context, option -> context.getString(labelRes(option)) }

/**
 * The list request counter for the row keyed [rowKey], which is 0 while the last request was for
 * another row.
 */
internal fun SettingsUiState.pickerTokenFor(rowKey: String): Int =
    if (enumPickerKey == rowKey) enumPickerToken else 0

internal class ActionStatus(
    @StringRes val titleRes: Int? = null,
    val icon: ImageVector? = null,
    val isEnabled: Boolean = true,
    val isDangerous: Boolean = false,
    val isBusy: Boolean = false,
    val hasFailed: Boolean = false,
    val confirmResult: InputResult = InputResult.HANDLED
)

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
    visibleWhen: (SettingsUiState) -> Boolean,
    @StringRes override val keywordsRes: Int? = null
) : SettingsItem(key, visibleWhen), SearchableSetting {

    abstract fun confirm(viewModel: SettingsViewModel, state: SettingsUiState): InputResult

    open fun adjust(viewModel: SettingsViewModel, state: SettingsUiState, direction: Int): InputResult =
        InputResult.UNHANDLED

    /**
     * An X press. Null means the row has nothing on X in this state.
     */
    open fun contextMenu(viewModel: SettingsViewModel, state: SettingsUiState): InputResult? = null

    /**
     * A Y press. Null means the row has nothing on Y in this state.
     */
    open fun secondaryAction(viewModel: SettingsViewModel, state: SettingsUiState): InputResult? = null

    /**
     * A switch. [confirmResult] answers the A press and receives the new value.
     */
    class Toggle(
        key: String,
        @StringRes labelRes: Int,
        val isOn: (SettingsUiState) -> Boolean,
        val change: (SettingsViewModel, Boolean) -> Unit,
        val subtitle: SettingsRowText? = null,
        private val confirmResult: (Boolean) -> InputResult = { InputResult.handled(SoundType.TOGGLE) },
        @StringRes keywordsRes: Int? = null,
        visibleWhen: (SettingsUiState) -> Boolean = { true }
    ) : SettingsRow(key, labelRes, visibleWhen, keywordsRes) {
        override fun confirm(viewModel: SettingsViewModel, state: SettingsUiState): InputResult {
            val turnedOn = !isOn(state)
            change(viewModel, turnedOn)
            return confirmResult(turnedOn)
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
        @StringRes keywordsRes: Int? = null,
        visibleWhen: (SettingsUiState) -> Boolean = { true }
    ) : SettingsRow(key, labelRes, visibleWhen, keywordsRes) {
        override fun confirm(viewModel: SettingsViewModel, state: SettingsUiState): InputResult =
            InputResult.handled(SoundType.SILENT)

        override fun adjust(viewModel: SettingsViewModel, state: SettingsUiState, direction: Int): InputResult =
            stepOption(options, current(state), direction) { change(viewModel, it) }
    }

    /**
     * An option list opened by A. [step] moves the value by a signed number of places and owns what
     * happens past either end. A picked option goes to [select], or through [step] when that is null.
     *
     * A row with [tapWithoutOptions] offers no list while it has a single option: A and Left or
     * Right do nothing, and a tap runs [tapWithoutOptions]. [alwaysList] keeps the list form at any
     * width, and [optionLeading] draws ahead of each option in the list. [onListVisible] hears the
     * list open and close. With [stepsWhileHeld] false, a held Left or Right changes nothing after
     * its first press.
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
        val alwaysList: Boolean = false,
        val optionLeading: (@Composable (T) -> Unit)? = null,
        val onListVisible: ((Boolean) -> Unit)? = null,
        private val stepsWhileHeld: Boolean = true,
        visibleWhen: (SettingsUiState) -> Boolean = { true }
    ) : SettingsRow(key, labelRes, visibleWhen) {
        fun offersList(state: SettingsUiState): Boolean = tapWithoutOptions == null || options(state).size > 1

        override fun confirm(viewModel: SettingsViewModel, state: SettingsUiState): InputResult {
            if (!offersList(state)) return InputResult.handled(SoundType.SILENT)
            viewModel.requestEnumPicker(key)
            return InputResult.handled(SoundType.OPEN_MODAL)
        }

        override fun adjust(viewModel: SettingsViewModel, state: SettingsUiState, direction: Int): InputResult {
            if (!offersList(state)) return InputResult.handled(SoundType.BOUNDARY)
            if (!stepsWhileHeld && InputDispatcher.currentIsRepeat) return InputResult.handled(SoundType.SILENT)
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
     * A list with a check mark on every option that is on, opened by A or a tap. [toggle] flips one
     * option and the list stays open. The row's value is how many options are on, or [summary] when
     * it has one. [optionNamesRes] names the options for search, and [emptyTextRes] is shown in
     * place of an empty list.
     */
    class CheckList<T>(
        key: String,
        @StringRes labelRes: Int,
        val options: (SettingsUiState) -> List<T>,
        val optionLabel: (Context, T) -> String,
        private val isOn: (SettingsUiState, T) -> Boolean,
        private val toggle: (SettingsViewModel, T) -> Unit,
        private val summary: ((Context, SettingsUiState) -> String)? = null,
        @StringRes val emptyTextRes: Int? = null,
        override val optionNamesRes: List<Int> = emptyList(),
        visibleWhen: (SettingsUiState) -> Boolean = { true }
    ) : SettingsRow(key, labelRes, visibleWhen) {
        fun checkedIndices(state: SettingsUiState): Set<Int> {
            val shown = options(state)
            return shown.indices.filter { isOn(state, shown[it]) }.toSet()
        }

        fun valueText(context: Context, state: SettingsUiState): String =
            summary?.invoke(context, state) ?: context.getString(
                R.string.settings_row_check_list_count,
                checkedIndices(state).size,
                options(state).size
            )

        fun toggleAt(viewModel: SettingsViewModel, state: SettingsUiState, index: Int) {
            options(state).getOrNull(index)?.let { toggle(viewModel, it) }
        }

        override fun confirm(viewModel: SettingsViewModel, state: SettingsUiState): InputResult {
            viewModel.requestEnumPicker(key)
            return InputResult.handled(SoundType.OPEN_MODAL)
        }
    }

    /**
     * A stepped number. [value] and [range] are in display units; [change] receives a signed
     * amount in stored units, [stepSize] per press. The value is drawn with [suffix], or as
     * [valueLabel] when the row has one. [confirmResult] answers an A press that reaches the row.
     * With [boundarySound], a Left or Right press at the end of [range] skips [change] and plays the
     * boundary sound.
     */
    class Slider(
        key: String,
        @StringRes labelRes: Int,
        val value: (SettingsUiState) -> Int,
        val range: IntRange,
        private val stepSize: Int,
        private val change: (SettingsViewModel, Int) -> Unit,
        private val suffix: String? = null,
        private val valueLabel: ((Context, SettingsUiState) -> String)? = null,
        val subtitle: SettingsRowText? = null,
        private val confirmResult: InputResult = InputResult.handled(SoundType.SILENT),
        private val boundarySound: Boolean = false,
        visibleWhen: (SettingsUiState) -> Boolean = { true }
    ) : SettingsRow(key, labelRes, visibleWhen) {
        fun valueText(context: Context, state: SettingsUiState): String =
            valueLabel?.invoke(context, state) ?: "${value(state)}${suffix.orEmpty()}"

        fun step(viewModel: SettingsViewModel, direction: Int) = change(viewModel, direction * stepSize)

        override fun confirm(viewModel: SettingsViewModel, state: SettingsUiState): InputResult = confirmResult

        override fun adjust(viewModel: SettingsViewModel, state: SettingsUiState, direction: Int): InputResult {
            val end = if (direction < 0) range.first else range.last
            if (boundarySound && value(state) == end) return InputResult.handled(SoundType.BOUNDARY)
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
     * Opens another settings section or a modal, drawn with a chevron. [confirmResult] answers the
     * A press; [focusesOnTap] makes a tap focus the row first, so Back returns to it.
     */
    class Link(
        key: String,
        @StringRes labelRes: Int,
        val icon: ImageVector,
        val open: (SettingsViewModel) -> Unit,
        val subtitle: SettingsRowText? = null,
        val focusesOnTap: Boolean = true,
        private val confirmResult: InputResult = InputResult.HANDLED,
        @StringRes keywordsRes: Int? = null,
        visibleWhen: (SettingsUiState) -> Boolean = { true }
    ) : SettingsRow(key, labelRes, visibleWhen, keywordsRes) {
        override fun confirm(viewModel: SettingsViewModel, state: SettingsUiState): InputResult {
            open(viewModel)
            return confirmResult
        }
    }

    /**
     * Performs [perform]. [confirmResult] answers the A press; [focusesOnTap] makes a tap focus the
     * row before performing it. [trailingText] is a value drawn at the end of the row.
     */
    class Action(
        key: String,
        @StringRes labelRes: Int,
        val perform: (SettingsViewModel) -> Unit,
        val icon: ImageVector? = null,
        val subtitle: SettingsRowText? = null,
        val trailingText: SettingsRowText? = null,
        val focusesOnTap: Boolean = false,
        private val confirmResult: InputResult = InputResult.HANDLED,
        @StringRes keywordsRes: Int? = null,
        visibleWhen: (SettingsUiState) -> Boolean = { true }
    ) : SettingsRow(key, labelRes, visibleWhen, keywordsRes) {
        override fun confirm(viewModel: SettingsViewModel, state: SettingsUiState): InputResult {
            perform(viewModel)
            return confirmResult
        }
    }

    class StatusAction(
        key: String,
        @StringRes labelRes: Int,
        val status: (SettingsUiState) -> ActionStatus,
        val perform: (SettingsViewModel, SettingsUiState) -> Unit,
        val subtitle: SettingsRowText? = null,
        val trailingText: SettingsRowText? = null,
        visibleWhen: (SettingsUiState) -> Boolean = { true }
    ) : SettingsRow(key, labelRes, visibleWhen) {
        override fun confirm(viewModel: SettingsViewModel, state: SettingsUiState): InputResult {
            val current = status(state)
            if (!current.isEnabled) return InputResult.handled(SoundType.SILENT)
            perform(viewModel, state)
            return current.confirmResult
        }
    }

    /**
     * A row that supplies its own drawing, touch handling and gamepad behaviour. [onContextMenu] is
     * X and [onSecondaryAction] is Y; either answers null when it has nothing to do. [glyphLabelRes]
     * names a row after the controller button it shows.
     */
    class Custom(
        key: String,
        @StringRes labelRes: Int,
        private val onConfirm: (SettingsViewModel, SettingsUiState) -> InputResult,
        private val onAdjust: (SettingsViewModel, SettingsUiState, Int) -> InputResult,
        private val onContextMenu: (SettingsViewModel, SettingsUiState) -> InputResult? = { _, _ -> null },
        private val onSecondaryAction: (SettingsViewModel, SettingsUiState) -> InputResult? = { _, _ -> null },
        private val glyphLabelRes: ((ButtonGlyphs) -> Int)? = null,
        @StringRes keywordsRes: Int? = null,
        visibleWhen: (SettingsUiState) -> Boolean = { true },
        val content: SettingsRowContent
    ) : SettingsRow(key, labelRes, visibleWhen, keywordsRes) {
        override fun shownLabelRes(glyphs: ButtonGlyphs): Int = glyphLabelRes?.invoke(glyphs) ?: labelRes

        override fun confirm(viewModel: SettingsViewModel, state: SettingsUiState): InputResult =
            onConfirm(viewModel, state)

        override fun adjust(viewModel: SettingsViewModel, state: SettingsUiState, direction: Int): InputResult =
            onAdjust(viewModel, state, direction)

        override fun contextMenu(viewModel: SettingsViewModel, state: SettingsUiState): InputResult? =
            onContextMenu(viewModel, state)

        override fun secondaryAction(viewModel: SettingsViewModel, state: SettingsUiState): InputResult? =
            onSecondaryAction(viewModel, state)
    }
}
