package com.nendo.argosy.ui.screens.pattern

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.PatternColors
import com.nendo.argosy.domain.model.PatternUseKind
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.ChoiceChip
import com.nendo.argosy.ui.primitives.InputGlyph
import com.nendo.argosy.ui.primitives.RowChevron
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.StepperControl
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.util.clickableNoFocus

@Composable
internal fun PatternSampleName(state: PatternEditorState, onFlip: (Int) -> Unit, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val game = state.sample
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        InputGlyph(InputButton.LB, Modifier.clickableNoFocus { onFlip(-1) }, size = Dimens.iconLg)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = game?.title ?: stringResource(R.string.pattern_sample_none),
                style = type.row,
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            if (game != null) {
                Text(
                    text = stringResource(
                        R.string.pattern_sample_place, state.samplePlatform, state.sampleIndex + 1, state.matches.size
                    ),
                    style = type.fact,
                    color = theme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        InputGlyph(InputButton.RB, Modifier.clickableNoFocus { onFlip(1) }, size = Dimens.iconLg)
    }
}

@Composable
internal fun PatternOptionPane(
    state: PatternEditorState,
    isSampleDark: Boolean,
    onPress: (PatternOption) -> Unit,
    onStep: (PatternOption, Int) -> Unit,
    modifier: Modifier = Modifier,
    rows: List<List<PatternOption>> = patternOptionRows
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
        rows.forEach { row ->
            val only = row.singleOrNull()
            when {
                only == PatternOption.PICK -> PickRow(state, onPress)
                only != null -> ValueRow(only, state, onPress, onStep)
                else -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
                    row.forEach { option -> OptionButton(option, state, isSampleDark, onPress, Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun ValueRow(
    option: PatternOption,
    state: PatternEditorState,
    onPress: (PatternOption) -> Unit,
    onStep: (PatternOption, Int) -> Unit
) {
    val focused = state.focus == PatternFocus.Option(option)
    val value = if (option == PatternOption.SPACING) state.spacing else state.offset
    ArgosyRow(focused = focused, restFill = true, onClick = { onPress(option) }) {
        RowText(
            label = stringResource(option.labelRes),
            focused = focused,
            labelMaxLines = 1,
            modifier = Modifier.weight(1f)
        )
        StepperControl(
            display = if (option == PatternOption.OFFSET) stringResource(R.string.pattern_offset_value, value) else value.toString(),
            focused = state.editing == option,
            onDecrement = { onStep(option, -1) },
            onIncrement = { onStep(option, 1) },
            numericValue = value
        )
    }
}

@Composable
private fun PickRow(state: PatternEditorState, onPress: (PatternOption) -> Unit) {
    val focused = state.focus == PatternFocus.Option(PatternOption.PICK)
    ArgosyRow(focused = focused, restFill = true, onClick = { onPress(PatternOption.PICK) }) {
        RowText(
            label = state.use?.label ?: stringResource(R.string.pattern_pick_none),
            focused = focused,
            labelMaxLines = 1,
            modifier = Modifier.weight(1f)
        )
        RowChevron(focused)
    }
}

@Composable
private fun OptionButton(
    option: PatternOption,
    state: PatternEditorState,
    isSampleDark: Boolean,
    onPress: (PatternOption) -> Unit,
    modifier: Modifier
) {
    val focused = state.focus == PatternFocus.Option(option)
    val label = stringResource(option.labelRes)
    if (option == PatternOption.DISCARD || option == PatternOption.DONE) {
        val isDone = option == PatternOption.DONE
        ActionButton(
            label = label,
            onClick = { onPress(option) },
            modifier = modifier,
            focused = focused,
            primary = isDone,
            enabled = !isDone || state.canFinish,
            glyph = InputButton.START.takeIf { isDone }
        )
        return
    }
    val theme = LocalArgosyTheme.current
    ChoiceChip(
        label = label,
        selected = state.isChosen(option, isSampleDark),
        focused = focused,
        onClick = { onPress(option) },
        modifier = modifier.background(theme.surfaceRaised, RoundedCornerShape(Dimens.radiusControl))
    )
}

private fun PatternEditorState.isChosen(option: PatternOption, isSampleDark: Boolean): Boolean = when (option) {
    PatternOption.GAME -> kind == PatternUseKind.GAME
    PatternOption.SERIES -> kind == PatternUseKind.SERIES
    PatternOption.NAME -> kind == PatternUseKind.NAME
    PatternOption.PLATFORM -> kind == PatternUseKind.PLATFORM
    PatternOption.CONSOLE -> colors == PatternColors.CONSOLE
    PatternOption.COVER -> colors == PatternColors.COVER
    PatternOption.DARK -> isSampleDark
    PatternOption.LIGHT -> !isSampleDark
    else -> false
}

private val PatternOption.labelRes: Int
    @StringRes get() = when (this) {
        PatternOption.GAME -> R.string.pattern_for_game
        PatternOption.SERIES -> R.string.pattern_for_series
        PatternOption.NAME -> R.string.pattern_for_name
        PatternOption.PLATFORM -> R.string.pattern_for_platform
        PatternOption.PICK -> R.string.pattern_pick_none
        PatternOption.SPACING -> R.string.pattern_value_spacing
        PatternOption.OFFSET -> R.string.pattern_value_offset
        PatternOption.CONSOLE -> R.string.pattern_colors_console
        PatternOption.COVER -> R.string.pattern_colors_cover
        PatternOption.DARK -> R.string.pattern_mode_dark
        PatternOption.LIGHT -> R.string.pattern_mode_light
        PatternOption.DISCARD -> R.string.pattern_action_discard
        PatternOption.DONE -> R.string.pattern_action_done
    }
