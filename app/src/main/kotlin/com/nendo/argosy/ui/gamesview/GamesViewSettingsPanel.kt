package com.nendo.argosy.ui.gamesview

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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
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
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.gamebuttons.GameButtonOverridesController
import com.nendo.argosy.ui.gamebuttons.GameButtonOverridesPanel
import com.nendo.argosy.ui.input.CapturingInputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.ArgosyToggle
import com.nendo.argosy.ui.primitives.Overlay
import com.nendo.argosy.ui.primitives.OverlayTier
import com.nendo.argosy.ui.primitives.PillRowLayout
import com.nendo.argosy.ui.primitives.RowChevron
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.LocalValueEdit
import com.nendo.argosy.ui.primitives.SegmentedControl
import com.nendo.argosy.ui.primitives.ValueEditState
import com.nendo.argosy.ui.primitives.ValueRowHorizontal
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.primitives.valueEditAdjustResult
import com.nendo.argosy.ui.primitives.valueEditResult
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class GamesViewSettingRow { LAYOUT, DENSITY, SCROLL, COUNT, TITLES, PANE, BUTTONS }

/**
 * The choices each host's panel writes. Collections and categories share one layout and density of
 * their own, and a host that draws no games view offers its buttons alone.
 */
object GamesViewRows {
    val HOME: Set<GamesViewSettingRow> = GamesViewSettingRow.entries.toSet()
    val LIBRARY: Set<GamesViewSettingRow> = HOME - setOf(GamesViewSettingRow.SCROLL, GamesViewSettingRow.COUNT)
    val GAME_SET: Set<GamesViewSettingRow> =
        setOf(GamesViewSettingRow.LAYOUT, GamesViewSettingRow.DENSITY, GamesViewSettingRow.BUTTONS)
    val BUTTONS_ONLY: Set<GamesViewSettingRow> = setOf(GamesViewSettingRow.BUTTONS)
}

/**
 * The rows of [offered] the settings panel shows for [settings]. A choice that does not apply to
 * the current layout is left out.
 */
fun gamesViewSettingRows(
    settings: GamesViewSettings,
    offered: Set<GamesViewSettingRow>
): List<GamesViewSettingRow> = GamesViewSettingRow.entries.filter { row ->
    row in offered && when (row) {
        GamesViewSettingRow.DENSITY, GamesViewSettingRow.TITLES, GamesViewSettingRow.SCROLL -> !settings.isList
        GamesViewSettingRow.LAYOUT,
        GamesViewSettingRow.COUNT,
        GamesViewSettingRow.PANE,
        GamesViewSettingRow.BUTTONS -> true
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
    GamesViewSettingRow.TITLES, GamesViewSettingRow.PANE, GamesViewSettingRow.BUTTONS -> null
}

fun GamesViewSettings.confirmed(row: GamesViewSettingRow): GamesViewSettings? = when (row) {
    GamesViewSettingRow.TITLES -> copy(showTitles = !showTitles)
    GamesViewSettingRow.PANE -> copy(showPane = !showPane)
    GamesViewSettingRow.LAYOUT,
    GamesViewSettingRow.DENSITY,
    GamesViewSettingRow.SCROLL,
    GamesViewSettingRow.COUNT,
    GamesViewSettingRow.BUTTONS -> null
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
 * to [onChange] at once. [offered] is one of [GamesViewRows], and its Buttons row opens [buttons],
 * whose page this panel hosts.
 */
@Composable
fun GamesViewSettingsPanel(
    controller: GamesViewSettingsController,
    buttons: GameButtonOverridesController,
    title: String,
    settings: GamesViewSettings,
    offered: Set<GamesViewSettingRow>,
    onChange: (GamesViewSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val focusIndex by controller.focusIndex.collectAsState()
    val open = focusIndex != null
    val rows = remember(settings.isList, offered) { gamesViewSettingRows(settings, offered) }
    val currentRows by rememberUpdatedState(rows)
    val currentSettings by rememberUpdatedState(settings)
    val currentOnChange by rememberUpdatedState(onChange)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val valueEdit = remember { ValueEditState() }

    val inputHandler = remember(controller, buttons) {
        object : CapturingInputHandler {
            private fun focusedRow(): GamesViewSettingRow? =
                controller.focusIndex.value?.let { currentRows.getOrNull(it.coerceAtMost(currentRows.lastIndex)) }

            private fun focusedKind(): ValueRowKind? = when (focusedRow()) {
                GamesViewSettingRow.LAYOUT,
                GamesViewSettingRow.DENSITY,
                GamesViewSettingRow.SCROLL,
                GamesViewSettingRow.COUNT -> ValueRowKind.Adjust
                else -> null
            }

            private fun moved(delta: Int): InputResult {
                valueEdit.leave()
                return if (controller.move(delta, currentRows.size)) {
                    InputResult.HANDLED
                } else {
                    InputResult.handled(SoundType.BOUNDARY)
                }
            }

            private fun step(delta: Int): InputResult {
                val row = focusedRow() ?: return InputResult.HANDLED
                val next = currentSettings.stepped(row, delta) ?: return InputResult.handled(SoundType.BOUNDARY)
                currentOnChange(next)
                return InputResult.HANDLED
            }

            private fun horizontal(delta: Int): InputResult = when (valueEdit.horizontal(focusedKind())) {
                ValueRowHorizontal.Adjust -> valueEditAdjustResult(step(delta))
                ValueRowHorizontal.Navigate -> InputResult.handled(SoundType.BOUNDARY)
                ValueRowHorizontal.Pass -> step(delta)
            }

            override fun onUp(): InputResult = moved(-1)
            override fun onDown(): InputResult = moved(1)
            override fun onLeft(): InputResult = horizontal(-1)
            override fun onRight(): InputResult = horizontal(1)

            override fun onConfirm(): InputResult {
                val row = focusedRow() ?: return InputResult.HANDLED
                if (valueEdit.confirm(focusedKind())) return valueEditResult(valueEdit.editing)
                if (row == GamesViewSettingRow.BUTTONS) {
                    buttons.open()
                    return InputResult.handled(SoundType.OPEN_MODAL)
                }
                val next = currentSettings.confirmed(row) ?: return InputResult.handled(SoundType.SILENT)
                currentOnChange(next)
                return InputResult.HANDLED
            }

            override fun onBack(): InputResult {
                if (valueEdit.back()) return valueEditResult(entered = false)
                currentOnDismiss()
                return InputResult.HANDLED
            }

            override fun onMenu(): InputResult {
                currentOnDismiss()
                return InputResult.UNHANDLED
            }
        }
    }
    ModalInputEffect(active = open, handler = inputHandler, onInputLost = { currentOnDismiss() })
    if (open) FooterHints(hints = emptyList())

    val panelWidth = ComponentDefaults.GamesView.settingsPanelWidthDp.dp
    Overlay(
        onDismiss = onDismiss,
        visible = open,
        tier = OverlayTier.Rich,
        maxWidth = panelWidth
    ) {
        val shownFocus = (focusIndex ?: -1).coerceAtMost(rows.lastIndex)
        val listState = rememberLazyListState()
        val reduced = reducedMotion()
        LaunchedEffect(shownFocus) {
            if (shownFocus >= 0) listState.animateScrollToItemCentered(shownFocus, reduced)
        }
        CompositionLocalProvider(LocalValueEdit provides valueEdit) {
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
            LazyColumn(state = listState) {
                itemsIndexed(rows, key = { _, row -> row.name }) { index, row ->
                    SettingRow(
                        row = row,
                        settings = settings,
                        focused = index == shownFocus,
                        onChange = { next ->
                            controller.focus(index)
                            onChange(next)
                        },
                        onOpenButtons = {
                            controller.focus(index)
                            buttons.open()
                        }
                    )
                }
            }
        }
        }
    }
    GameButtonOverridesPanel(buttons)
}

@Composable
private fun SettingRow(
    row: GamesViewSettingRow,
    settings: GamesViewSettings,
    focused: Boolean,
    onChange: (GamesViewSettings) -> Unit,
    onOpenButtons: () -> Unit
) {
    when (row) {
        GamesViewSettingRow.LAYOUT -> SettingPillRow(
            label = stringResource(R.string.gamesview_settings_layout),
            options = listOf(
                stringResource(R.string.gamesview_settings_layout_grid),
                stringResource(R.string.gamesview_settings_layout_list)
            ),
            selectedIndex = settings.layout.ordinal,
            focused = focused,
            onSelect = { onChange(settings.copy(layout = GamesViewLayout.entries[it])) }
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
            onSelect = { onChange(settings.copy(density = GamesViewDensity.entries[it])) }
        )
        GamesViewSettingRow.SCROLL -> SettingPillRow(
            label = stringResource(R.string.gamesview_settings_scroll),
            options = listOf(
                stringResource(R.string.gamesview_settings_scroll_vertical),
                stringResource(R.string.gamesview_settings_scroll_horizontal)
            ),
            selectedIndex = settings.scroll.ordinal,
            focused = focused,
            onSelect = { onChange(settings.copy(scroll = GamesViewScroll.entries[it])) }
        )
        GamesViewSettingRow.COUNT -> SettingPillRow(
            label = stringResource(R.string.gamesview_settings_count),
            options = GamesViewCount.entries.map { count ->
                count.limit?.toString() ?: stringResource(R.string.gamesview_settings_count_all)
            },
            selectedIndex = settings.count.ordinal,
            focused = focused,
            onSelect = { onChange(settings.copy(count = GamesViewCount.entries[it])) }
        )
        GamesViewSettingRow.TITLES -> SettingToggleRow(
            label = stringResource(R.string.gamesview_settings_titles),
            checked = settings.showTitles,
            focused = focused,
            onToggle = { onChange(settings.copy(showTitles = !settings.showTitles)) }
        )
        GamesViewSettingRow.PANE -> SettingToggleRow(
            label = stringResource(R.string.gamesview_settings_pane),
            checked = settings.showPane,
            focused = focused,
            onToggle = { onChange(settings.copy(showPane = !settings.showPane)) }
        )
        GamesViewSettingRow.BUTTONS -> ArgosyRow(focused = focused, onClick = onOpenButtons) {
            RowText(
                label = stringResource(R.string.game_buttons_panel_row),
                modifier = Modifier.weight(1f),
                focused = focused
            )
            RowChevron(focused = focused)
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
