package com.nendo.argosy.ui.gamebuttons

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.input.LocalButtonGlyphs
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.primitives.InputGlyph
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.primitives.Overlay
import com.nendo.argosy.ui.primitives.OverlayTier
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion

/**
 * The overrides page of [controller]'s view: one row per slot naming what it does there, and the
 * picker that changes it. Open, and taking gamepad input, while the controller holds a state.
 */
@Composable
fun GameButtonOverridesPanel(controller: GameButtonOverridesController) {
    val state by controller.state.collectAsState()
    ModalInputEffect(active = state != null, handler = controller.input, onInputLost = controller::close)
    val shown = state ?: return
    FooterHints(hints = emptyList())

    Overlay(
        onDismiss = controller::close,
        tier = OverlayTier.Rich,
        maxWidth = ComponentDefaults.GamesView.settingsPanelWidthDp.dp
    ) {
        GameButtonSlots(shown, onSlotClick = controller::openPicker)
    }
    if (shown.picking) GameButtonOverridePicker(shown, controller)
}

@Composable
private fun GameButtonSlots(state: GameButtonOverridesState, onSlotClick: (Int) -> Unit) {
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    val glyphs = LocalButtonGlyphs.current
    LaunchedEffect(state.row) { listState.animateScrollToItemCentered(state.row, reduced) }
    Column(modifier = Modifier.fillMaxSize().padding(Dimens.spacingLg)) {
        Text(
            text = stringResource(state.view.buttonsTitleRes),
            style = LocalArgosyType.current.sectionTitle.copy(fontWeight = FontWeight.Bold),
            color = LocalArgosyTheme.current.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = Dimens.spacingSm)
        )
        Spacer(modifier = Modifier.height(Dimens.spacingMd))
        LazyColumn(state = listState) {
            itemsIndexed(state.slots, key = { _, slot -> slot.token }) { index, slot ->
                OptionItem(
                    label = stringResource(slot.gesture.slotNameRes, stringResource(slot.button.labelRes(glyphs))),
                    subtext = if (state.overrideOf(slot) == null) {
                        stringResource(R.string.game_buttons_same_as_everywhere)
                    } else {
                        null
                    },
                    value = stringResource(state.buttons.actionFor(slot, state.view).labelRes),
                    isFocused = index == state.row,
                    leading = { InputGlyph(button = slot.button.glyph, size = Dimens.iconMd) },
                    onClick = { onSlotClick(index) }
                )
            }
        }
    }
}

@Composable
private fun GameButtonOverridePicker(state: GameButtonOverridesState, controller: GameButtonOverridesController) {
    val slot = state.slot
    val current = state.overrideOf(slot)
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    LaunchedEffect(state.pickerIndex) { listState.animateScrollToItemCentered(state.pickerIndex, reduced) }
    Modal(
        title = stringResource(
            slot.gesture.slotNameRes,
            stringResource(slot.button.labelRes(LocalButtonGlyphs.current))
        ),
        onDismiss = controller::closePicker
    ) {
        LazyColumn(state = listState, modifier = Modifier.weight(1f, fill = false)) {
            itemsIndexed(state.choices, key = { _, choice -> choice?.name ?: INHERIT_CHOICE_KEY }) { index, choice ->
                val allowed = state.isAllowed(choice)
                OptionItem(
                    label = stringResource(choice?.labelRes ?: R.string.game_buttons_same_as_everywhere),
                    subtext = when {
                        !allowed -> stringResource(gameButtonRefusalRes(slot, choice))
                        choice == null -> stringResource(state.buttons.inheritedAction(slot, state.view).labelRes)
                        else -> viewChoiceNoteRes(state.view, choice)?.let { stringResource(it) }
                    },
                    isFocused = index == state.pickerIndex,
                    isSelected = choice == current,
                    isEnabled = allowed,
                    onClick = { controller.pick(choice) }
                )
            }
        }
    }
}

private const val INHERIT_CHOICE_KEY = "inherit"
