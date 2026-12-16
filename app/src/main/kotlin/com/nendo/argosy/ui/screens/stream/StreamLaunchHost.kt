package com.nendo.argosy.ui.screens.stream

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.nendo.argosy.ui.primitives.BusyIndicator
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Text
import com.nendo.argosy.ui.theme.LocalArgosyType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.EnumPickerModal
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.Overlay
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.RowValue
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme

@Composable
fun StreamLaunchHost(controller: StreamLaunchController) {
    val state by controller.state.collectAsState()
    val handler = remember(controller) { controller.inputHandler() }
    val current = state
    ModalInputEffect(active = current != null, handler = handler)
    Overlay(
        visible = current != null,
        onDismiss = { if (current?.step != StreamLaunchStep.Starting) controller.dismiss() },
        maxWidth = Dimens.modalWidthLg
    ) {
        if (current != null) StreamLaunchContent(current, controller)
    }
}

@Composable
private fun StreamLaunchContent(state: StreamLaunchUiState, controller: StreamLaunchController) {
    val theme = LocalArgosyTheme.current
    Column(modifier = Modifier.width(Dimens.modalWidthLg).padding(Dimens.spacingLg)) {
        Text(
            text = stringResource(R.string.stream_launch_title, state.containerLabel),
            style = LocalArgosyType.current.sectionTitle,
            color = theme.textPrimary
        )
        Text(
            text = state.title,
            style = LocalArgosyType.current.body,
            color = theme.textSecondary
        )
        Spacer(Modifier.height(Dimens.spacingMd))
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.buttonHeight),
            verticalArrangement = Arrangement.Center
        ) {
            when (val step = state.step) {
                StreamLaunchStep.Loading -> Progress(stringResource(R.string.stream_launch_loading))
                StreamLaunchStep.Starting -> Progress(stringResource(R.string.stream_launch_starting))
                StreamLaunchStep.Pick -> PickBody(state, controller)
                is StreamLaunchStep.Busy -> BodyText(busyMessage(step))
                is StreamLaunchStep.CardDecision -> CardBody(step)
                is StreamLaunchStep.Notice -> {
                    BodyText(stringResource(step.message))
                    step.detail?.let { BodyText(it) }
                }
            }
        }
        val actions = state.rows.filter { it != StreamLaunchRow.STATE && it != StreamLaunchRow.SAVE }
        Spacer(Modifier.height(Dimens.spacingLg))
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.buttonHeight),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm, Alignment.End)
        ) {
            actions.forEach { row ->
                ActionButton(
                    label = stringResource(row.labelRes()),
                    icon = row.icon(),
                    focused = state.focusedRow == row,
                    destructive = row == StreamLaunchRow.FRESH_CARD,
                    onClick = {
                        controller.focusRow(row)
                        controller.activate(row)
                    }
                )
            }
        }
    }
}

@Composable
private fun PickBody(state: StreamLaunchUiState, controller: StreamLaunchController) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
        if (state.showsStatePicker) {
            PickerRow(
                row = StreamLaunchRow.STATE,
                label = stringResource(R.string.stream_launch_state_label),
                options = state.states.map { optionLabel(it, freshStart = true) },
                selectedIndex = state.stateIndex,
                state = state,
                controller = controller
            )
        }
        if (state.showsSavePicker) {
            PickerRow(
                row = StreamLaunchRow.SAVE,
                label = stringResource(R.string.stream_launch_save_label),
                options = state.saves.map { optionLabel(it, freshStart = false) },
                selectedIndex = state.saveIndex,
                state = state,
                controller = controller
            )
        }
        if (!state.showsStatePicker && !state.showsSavePicker) {
            BodyText(stringResource(R.string.stream_launch_ready))
        }
    }
}

@Composable
private fun PickerRow(
    row: StreamLaunchRow,
    label: String,
    options: List<String>,
    selectedIndex: Int,
    state: StreamLaunchUiState,
    controller: StreamLaunchController
) {
    val focused = state.focusedRow == row
    val open = {
        controller.focusRow(row)
        controller.openPicker(row)
    }
    ArgosyRow(focused = focused, onClick = open) {
        RowText(label = label, focused = focused, modifier = Modifier.weight(1f))
        RowValue(text = options.getOrNull(selectedIndex).orEmpty(), focused = focused, onOpen = open)
    }
    EnumPickerModal(
        title = label,
        options = options,
        selectedIndex = selectedIndex,
        onSelect = { controller.select(row, it) },
        onDismiss = { controller.closePicker() },
        visible = state.openPicker == row && options.isNotEmpty()
    )
}

@Composable
private fun CardBody(step: StreamLaunchStep.CardDecision) {
    if (step.unreadable) {
        BodyText(stringResource(R.string.stream_launch_card_unreadable))
        step.reason?.let { BodyText(stringResource(R.string.stream_launch_card_reason, it)) }
        BodyText(stringResource(R.string.stream_launch_card_erase_warning))
        return
    }
    BodyText(pluralStringResource(R.plurals.stream_launch_card_found, step.fileCount, step.fileCount))
    if (step.gameCodes.isNotEmpty()) {
        BodyText(stringResource(R.string.stream_launch_card_games, step.gameCodes.joinToString()))
    }
}

@Composable
private fun busyMessage(step: StreamLaunchStep.Busy): String {
    val context = LocalContext.current
    val since = step.sinceMillis
    return when {
        step.draining -> stringResource(R.string.stream_launch_busy_draining)
        step.romName != null && since != null -> stringResource(
            R.string.stream_launch_busy_playing_since,
            step.romName,
            DateUtils.formatDateTime(context, since, DateUtils.FORMAT_SHOW_TIME)
        )
        else -> stringResource(R.string.stream_launch_busy_fallback)
    }
}

@Composable
private fun optionLabel(option: StreamOptionUi, freshStart: Boolean): String {
    if (option.id == null && freshStart) return stringResource(R.string.stream_launch_state_fresh)
    val context = LocalContext.current
    val time = option.timestampMillis?.let {
        DateUtils.formatDateTime(context, it, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME)
    }
    val owner = option.owner
    return when {
        time != null && owner != null -> stringResource(R.string.stream_launch_option_by_owner, time, owner)
        time != null -> time
        else -> option.title
    }
}

@Composable
private fun Progress(label: String) {
    val theme = LocalArgosyTheme.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        BusyIndicator(modifier = Modifier.size(Dimens.iconSm))
        Spacer(Modifier.width(Dimens.spacingSm))
        Text(text = label, style = LocalArgosyType.current.body, color = theme.textSecondary)
    }
}

@Composable
private fun BodyText(text: String) {
    Text(
        text = text,
        style = LocalArgosyType.current.body,
        color = LocalArgosyTheme.current.textSecondary,
        modifier = Modifier.padding(bottom = Dimens.spacingXs)
    )
}

private fun StreamLaunchRow.icon(): ImageVector = when (this) {
    StreamLaunchRow.STATE -> Icons.Default.History
    StreamLaunchRow.SAVE -> Icons.Default.Save
    StreamLaunchRow.START -> Icons.Default.PlayArrow
    StreamLaunchRow.JOIN -> Icons.Default.GroupAdd
    StreamLaunchRow.BACK -> Icons.AutoMirrored.Filled.ArrowBack
    StreamLaunchRow.IMPORT_CARD -> Icons.Default.FileOpen
    StreamLaunchRow.FRESH_CARD -> Icons.Default.Add
    StreamLaunchRow.CANCEL, StreamLaunchRow.DISMISS -> Icons.Default.Close
}

private fun StreamLaunchRow.labelRes(): Int = when (this) {
    StreamLaunchRow.STATE -> R.string.stream_launch_state_label
    StreamLaunchRow.SAVE -> R.string.stream_launch_save_label
    StreamLaunchRow.START -> R.string.stream_launch_action_start
    StreamLaunchRow.CANCEL -> R.string.stream_launch_action_cancel
    StreamLaunchRow.JOIN -> R.string.stream_launch_action_join
    StreamLaunchRow.BACK -> R.string.stream_launch_action_back
    StreamLaunchRow.IMPORT_CARD -> R.string.stream_launch_action_import_card
    StreamLaunchRow.FRESH_CARD -> R.string.stream_launch_action_fresh_card
    StreamLaunchRow.DISMISS -> R.string.stream_launch_action_dismiss
}
