package com.nendo.argosy.ui.gamesview

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.ArgosyToggle
import com.nendo.argosy.ui.primitives.Overlay
import com.nendo.argosy.ui.primitives.OverlayTier
import com.nendo.argosy.ui.primitives.PillRowLayout
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.SegmentedControl
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class GamesViewSettingRow { LAYOUT, DENSITY, SCROLL, COUNT, TITLES, PANE }

/**
 * The rows only some hosts offer. Home offers both and the Library neither.
 */
val GAMES_VIEW_OPTIONAL_ROWS: Set<GamesViewSettingRow> =
    setOf(GamesViewSettingRow.SCROLL, GamesViewSettingRow.COUNT)

/**
 * The rows the settings panel offers for [settings]. A choice that does not apply to the
 * current layout is left out, and a row in [GAMES_VIEW_OPTIONAL_ROWS] shows only when the host
 * names it in [optional].
 */
fun gamesViewSettingRows(
    settings: GamesViewSettings,
    optional: Set<GamesViewSettingRow> = emptySet()
): List<GamesViewSettingRow> = GamesViewSettingRow.entries.filter { row ->
    when (row) {
        GamesViewSettingRow.LAYOUT, GamesViewSettingRow.PANE -> true
        GamesViewSettingRow.DENSITY, GamesViewSettingRow.TITLES -> !settings.isList
        GamesViewSettingRow.SCROLL -> !settings.isList && row in optional
        GamesViewSettingRow.COUNT -> row in optional
    }
}

/**
 * [this] after Left or Right on [row], or null when the press moves nothing: a toggle row, or a
 * pill already at its end.
 */
fun GamesViewSettings.stepped(row: GamesViewSettingRow, delta: Int): GamesViewSettings? = when (row) {
    GamesViewSettingRow.LAYOUT -> GamesViewLayout.entries.getOrNull(layout.ordinal + delta)?.let { copy(layout = it) }
    GamesViewSettingRow.DENSITY ->
        GamesViewDensity.entries.getOrNull(density.ordinal + delta)?.let { copy(density = it) }
    GamesViewSettingRow.SCROLL -> GamesViewScroll.entries.getOrNull(scroll.ordinal + delta)?.let { copy(scroll = it) }
    GamesViewSettingRow.COUNT -> GamesViewCount.entries.getOrNull(count.ordinal + delta)?.let { copy(count = it) }
    GamesViewSettingRow.TITLES, GamesViewSettingRow.PANE -> null
}

/**
 * [this] after Confirm on [row], or null on a pill row, which Confirm does not adjust.
 */
fun GamesViewSettings.confirmed(row: GamesViewSettingRow): GamesViewSettings? = when (row) {
    GamesViewSettingRow.TITLES -> copy(showTitles = !showTitles)
    GamesViewSettingRow.PANE -> copy(showPane = !showPane)
    GamesViewSettingRow.LAYOUT,
    GamesViewSettingRow.DENSITY,
    GamesViewSettingRow.SCROLL,
    GamesViewSettingRow.COUNT -> null
}

/**
 * The one holder of the settings panel's focus. [focusIndex] is null while the panel is closed.
 */
class GamesViewSettingsController {
    private val _focusIndex = MutableStateFlow<Int?>(null)
    val focusIndex: StateFlow<Int?> = _focusIndex.asStateFlow()

    val isOpen: Boolean get() = _focusIndex.value != null

    fun open() {
        _focusIndex.value = 0
    }

    fun close() {
        _focusIndex.value = null
    }

    fun focus(index: Int) {
        _focusIndex.update { if (it == null) null else index.coerceAtLeast(0) }
    }

    fun move(delta: Int, rowCount: Int): Boolean {
        val current = _focusIndex.value ?: return false
        val next = (current + delta).coerceIn(0, (rowCount - 1).coerceAtLeast(0))
        _focusIndex.update { if (it == null) null else next }
        return next != current
    }
}

/**
 * The panel that holds a games view's choices, with [title] naming whose copy it writes. Open
 * while [controller] holds a focus index, and takes gamepad input for as long. Every change goes
 * to [onChange] at once. [optionalRows] names the rows of [GAMES_VIEW_OPTIONAL_ROWS] the host offers.
 */
@Composable
fun GamesViewSettingsPanel(
    controller: GamesViewSettingsController,
    title: String,
    settings: GamesViewSettings,
    onChange: (GamesViewSettings) -> Unit,
    onDismiss: () -> Unit,
    optionalRows: Set<GamesViewSettingRow> = emptySet()
) {
    val focusIndex by controller.focusIndex.collectAsState()
    val open = focusIndex != null
    val rows = remember(settings.isList, optionalRows) { gamesViewSettingRows(settings, optionalRows) }
    val currentRows by rememberUpdatedState(rows)
    val currentSettings by rememberUpdatedState(settings)
    val currentOnChange by rememberUpdatedState(onChange)
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    val inputHandler = remember(controller) {
        object : InputHandler {
            private fun focusedRow(): GamesViewSettingRow? =
                controller.focusIndex.value?.let { currentRows.getOrNull(it.coerceAtMost(currentRows.lastIndex)) }

            private fun moved(delta: Int): InputResult =
                if (controller.move(delta, currentRows.size)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)

            private fun step(delta: Int): InputResult {
                val row = focusedRow() ?: return InputResult.HANDLED
                val next = currentSettings.stepped(row, delta) ?: return InputResult.handled(SoundType.BOUNDARY)
                currentOnChange(next)
                return InputResult.HANDLED
            }

            override fun onUp(): InputResult = moved(-1)
            override fun onDown(): InputResult = moved(1)
            override fun onLeft(): InputResult = step(-1)
            override fun onRight(): InputResult = step(1)

            override fun onConfirm(): InputResult {
                val row = focusedRow() ?: return InputResult.HANDLED
                val next = currentSettings.confirmed(row) ?: return InputResult.handled(SoundType.SILENT)
                currentOnChange(next)
                return InputResult.HANDLED
            }

            override fun onBack(): InputResult {
                currentOnDismiss()
                return InputResult.HANDLED
            }

            override fun onMenu(): InputResult {
                currentOnDismiss()
                return InputResult.UNHANDLED
            }

            override fun onSecondaryAction(): InputResult = InputResult.HANDLED
            override fun onContextMenu(): InputResult = InputResult.HANDLED
            override fun onSelect(): InputResult = InputResult.HANDLED
            override fun onPrevSection(): InputResult = InputResult.HANDLED
            override fun onNextSection(): InputResult = InputResult.HANDLED
            override fun onPrevTrigger(): InputResult = InputResult.HANDLED
            override fun onNextTrigger(): InputResult = InputResult.HANDLED
            override fun onLeftStickClick(): InputResult = InputResult.HANDLED
            override fun onRightStickClick(): InputResult = InputResult.HANDLED
            override fun onRightStickUp(): InputResult = InputResult.HANDLED
            override fun onRightStickDown(): InputResult = InputResult.HANDLED
            override fun onRightStickLeft(): InputResult = InputResult.HANDLED
            override fun onRightStickRight(): InputResult = InputResult.HANDLED
            override fun onLongConfirm(): InputResult = InputResult.HANDLED
            override fun onLongSelect(): InputResult = InputResult.HANDLED
        }
    }
    ModalInputEffect(active = open, handler = inputHandler, onInputLost = { currentOnDismiss() })

    val panelWidth = ComponentDefaults.GamesView.settingsPanelWidthDp.dp
    Overlay(
        onDismiss = onDismiss,
        visible = open,
        tier = OverlayTier.Rich,
        maxWidth = panelWidth
    ) {
        val shownFocus = (focusIndex ?: -1).coerceAtMost(rows.lastIndex)
        Column(modifier = Modifier.fillMaxSize().padding(Dimens.spacingLg)) {
            Text(
                text = title,
                style = LocalArgosyType.current.sectionTitle.copy(fontWeight = FontWeight.Bold),
                color = LocalArgosyTheme.current.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = Dimens.spacingSm)
            )
            Spacer(modifier = Modifier.height(Dimens.spacingMd))
            rows.forEachIndexed { index, row ->
                val focused = index == shownFocus
                when (row) {
                    GamesViewSettingRow.LAYOUT -> SettingPillRow(
                        label = stringResource(R.string.gamesview_settings_layout),
                        options = listOf(
                            stringResource(R.string.gamesview_settings_layout_grid),
                            stringResource(R.string.gamesview_settings_layout_list)
                        ),
                        selectedIndex = settings.layout.ordinal,
                        focused = focused,
                        onSelect = { picked ->
                            controller.focus(index)
                            onChange(settings.copy(layout = GamesViewLayout.entries[picked]))
                        }
                    )
                    GamesViewSettingRow.DENSITY -> SettingPillRow(
                        label = stringResource(R.string.gamesview_settings_density),
                        options = listOf(
                            stringResource(R.string.gamesview_settings_density_large),
                            stringResource(R.string.gamesview_settings_density_medium),
                            stringResource(R.string.gamesview_settings_density_small)
                        ),
                        selectedIndex = settings.density.ordinal,
                        focused = focused,
                        onSelect = { picked ->
                            controller.focus(index)
                            onChange(settings.copy(density = GamesViewDensity.entries[picked]))
                        }
                    )
                    GamesViewSettingRow.SCROLL -> SettingPillRow(
                        label = stringResource(R.string.gamesview_settings_scroll),
                        options = listOf(
                            stringResource(R.string.gamesview_settings_scroll_vertical),
                            stringResource(R.string.gamesview_settings_scroll_horizontal)
                        ),
                        selectedIndex = settings.scroll.ordinal,
                        focused = focused,
                        onSelect = { picked ->
                            controller.focus(index)
                            onChange(settings.copy(scroll = GamesViewScroll.entries[picked]))
                        }
                    )
                    GamesViewSettingRow.COUNT -> SettingPillRow(
                        label = stringResource(R.string.gamesview_settings_count),
                        options = GamesViewCount.entries.map { count ->
                            count.limit?.toString() ?: stringResource(R.string.gamesview_settings_count_all)
                        },
                        selectedIndex = settings.count.ordinal,
                        focused = focused,
                        onSelect = { picked ->
                            controller.focus(index)
                            onChange(settings.copy(count = GamesViewCount.entries[picked]))
                        }
                    )
                    GamesViewSettingRow.TITLES -> SettingToggleRow(
                        label = stringResource(R.string.gamesview_settings_titles),
                        checked = settings.showTitles,
                        focused = focused,
                        onToggle = {
                            controller.focus(index)
                            onChange(settings.copy(showTitles = !settings.showTitles))
                        }
                    )
                    GamesViewSettingRow.PANE -> SettingToggleRow(
                        label = stringResource(R.string.gamesview_settings_pane),
                        checked = settings.showPane,
                        focused = focused,
                        onToggle = {
                            controller.focus(index)
                            onChange(settings.copy(showPane = !settings.showPane))
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingPillRow(
    label: String,
    options: List<String>,
    selectedIndex: Int,
    focused: Boolean,
    onSelect: (Int) -> Unit
) {
    PillRowLayout(
        labelText = label,
        pillWidth = ComponentDefaults.GamesView.settingsPanelWidthDp.dp,
        focused = focused,
        alwaysStacked = true,
        label = { labelModifier -> RowText(label = label, modifier = labelModifier, focused = focused) },
        pill = { pillModifier ->
            SegmentedControl(
                options = options,
                selectedIndex = selectedIndex,
                onSelect = onSelect,
                modifier = pillModifier,
                focused = focused
            )
        }
    )
}

@Composable
private fun SettingToggleRow(label: String, checked: Boolean, focused: Boolean, onToggle: () -> Unit) {
    ArgosyRow(focused = focused, onClick = onToggle) {
        RowText(label = label, modifier = Modifier.weight(1f), focused = focused)
        ArgosyToggle(checked = checked, onToggle = { onToggle() }, focused = focused)
    }
}
