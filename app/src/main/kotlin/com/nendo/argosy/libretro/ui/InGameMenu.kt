package com.nendo.argosy.libretro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed as listItemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.libretro.SaveStateManager
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.primitives.NavRow
import com.nendo.argosy.ui.primitives.OptionItem
import android.text.format.DateUtils
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.material3.HorizontalDivider
import com.nendo.argosy.ui.primitives.ArgosyToggle
import com.nendo.argosy.ui.primitives.RowChevron
import com.nendo.argosy.ui.primitives.RowValue
import com.nendo.argosy.ui.primitives.rowPaddingHorizontal
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.DimensionTokens
import com.nendo.argosy.ui.theme.gripReserveBottomInset
import com.nendo.argosy.ui.theme.motionEnter
import com.nendo.argosy.ui.theme.motionExit
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.scrollEdgeFade
import androidx.annotation.StringRes
import kotlinx.coroutines.flow.collectLatest

sealed class InGameMenuAction {
    data object SwapDisc : InGameMenuAction()
    data object Resume : InGameMenuAction()
    data object QuickSave : InGameMenuAction()
    data object QuickLoad : InGameMenuAction()
    data object ManageStates : InGameMenuAction()
    data object Settings : InGameMenuAction()
    data object Cheats : InGameMenuAction()
    data object Achievements : InGameMenuAction()
    data object ViewManual : InGameMenuAction()
    data object ViewWalkthrough : InGameMenuAction()
    data object ToggleWalkthroughPanel : InGameMenuAction()
    data object Reset : InGameMenuAction()
    data object Quit : InGameMenuAction()
    data object Netplay : InGameMenuAction()
    data object CustomizeTouchControls : InGameMenuAction()
    data object ToggleSpeedrun : InGameMenuAction()
    data object SwapScreens : InGameMenuAction()
}

enum class NetplayMenuRole { Host, Guest }

enum class QuickHistoryFocus { NONE, BUTTON, STRIP }

/**
 * Connection quality tier. The constants were title-cased so `.name` could be printed
 * straight to the screen, which made the identifier and the copy the same string. [label]
 * is the half that shows.
 */
enum class NetplayQualityLabel(@StringRes val labelRes: Int) {
    Excellent(R.string.ingame_netplay_quality_excellent),
    Good(R.string.ingame_netplay_quality_good),
    Fair(R.string.ingame_netplay_quality_fair),
    Poor(R.string.ingame_netplay_quality_poor),
    Bad(R.string.ingame_netplay_quality_bad)
}

data class NetplayQualityInfo(
    val peerDisplayName: String,
    val role: NetplayMenuRole,
    val pingMs: Int?,
    val label: NetplayQualityLabel
) {
    companion object {
        fun labelForRttMs(pingMs: Int?): NetplayQualityLabel {
            if (pingMs == null) return NetplayQualityLabel.Bad
            return when {
                pingMs < 40 -> NetplayQualityLabel.Excellent
                pingMs < 80 -> NetplayQualityLabel.Good
                pingMs < 150 -> NetplayQualityLabel.Fair
                pingMs < 200 -> NetplayQualityLabel.Poor
                else -> NetplayQualityLabel.Bad
            }
        }
    }
}

@Composable
fun InGameMenu(
    gameName: String,
    coreName: String? = null,
    cheatsAvailable: Boolean = false,
    achievementsAvailable: Boolean = false,
    statesSupported: Boolean = false,
    focusedIndex: Int,
    onFocusChange: (Int) -> Unit,
    onAction: (InGameMenuAction) -> Unit,
    isHardcoreMode: Boolean = false,
    hardcoreConfirmed: Boolean = false,
    availableDiscs: Int = 0,
    netplaySupported: Boolean = false,
    isInNetplaySession: Boolean = false,
    touchControlsVisible: Boolean = false,
    speedrunAvailable: Boolean = false,
    speedrunArmed: Boolean = false,
    hasQuickSave: Boolean = false,
    quickHistoryFocus: QuickHistoryFocus = QuickHistoryFocus.NONE,
    quickHistoryIndex: Int = 0,
    quickHistoryEntries: List<SaveStateManager.SlotInfo> = emptyList(),
    onQuickHistoryFocusChange: (QuickHistoryFocus, Int) -> Unit = { _, _ -> },
    onQuickHistoryLoad: (Int) -> Unit = {},
    twoColumnMenu: Boolean = false,
    manualAvailable: Boolean = false,
    walkthroughAvailable: Boolean = false,
    walkthroughPanelAvailable: Boolean = false,
    walkthroughPanelShown: Boolean = false,
    swapScreensAvailable: Boolean = false,
    openSection: InGameMenuSection? = null,
    onCloseSection: () -> Unit = {},
    sectionContent: @Composable (InGameMenuSection) -> InputHandler
): InputHandler {
    val menuItems: List<Pair<Int, InGameMenuAction>> = remember(
        swapScreensAvailable,
        manualAvailable,
        walkthroughAvailable,
        walkthroughPanelAvailable,
        walkthroughPanelShown,
        cheatsAvailable,
        achievementsAvailable,
        statesSupported,
        isHardcoreMode,
        availableDiscs,
        netplaySupported,
        isInNetplaySession,
        touchControlsVisible,
        speedrunAvailable,
        speedrunArmed,
        hasQuickSave
    ) {
        buildList {
            if (availableDiscs > 1 && !isInNetplaySession) {
                add(R.string.ingame_menu_swap_disc to InGameMenuAction.SwapDisc)
            }
            add(R.string.ingame_menu_resume to InGameMenuAction.Resume)
            val showStates = !isHardcoreMode && statesSupported && !isInNetplaySession
            if (showStates) {
                add(R.string.ingame_menu_quick_save to InGameMenuAction.QuickSave)
                add(R.string.ingame_menu_quick_load to InGameMenuAction.QuickLoad)
                add(R.string.ingame_menu_manage_states to InGameMenuAction.ManageStates)
            }
            if (achievementsAvailable) {
                add(R.string.ingame_menu_achievements to InGameMenuAction.Achievements)
            }
            if (!isInNetplaySession && cheatsAvailable) {
                add(R.string.ingame_menu_cheats to InGameMenuAction.Cheats)
            }
            if (manualAvailable) {
                add(R.string.ingame_menu_view_manual to InGameMenuAction.ViewManual)
            }
            if (walkthroughAvailable) {
                add(R.string.ingame_menu_view_walkthrough to InGameMenuAction.ViewWalkthrough)
                if (walkthroughPanelShown) {
                    add(R.string.ingame_menu_hide_walkthrough_panel to InGameMenuAction.ToggleWalkthroughPanel)
                } else if (walkthroughPanelAvailable) {
                    add(R.string.ingame_menu_walkthrough_beside_game to InGameMenuAction.ToggleWalkthroughPanel)
                }
            }
            if (netplaySupported) {
                add(R.string.ingame_menu_netplay to InGameMenuAction.Netplay)
            }
            add(R.string.ingame_menu_settings to InGameMenuAction.Settings)
            if (swapScreensAvailable) {
                add(R.string.ingame_menu_swap_screens to InGameMenuAction.SwapScreens)
            }
            if (speedrunAvailable && !isInNetplaySession) {
                add(R.string.ingame_menu_speedrun_timer to InGameMenuAction.ToggleSpeedrun)
            }
            if (touchControlsVisible) {
                add(R.string.ingame_menu_touch_controls to InGameMenuAction.CustomizeTouchControls)
            }
            if (!isInNetplaySession) {
                add(R.string.ingame_menu_reset to InGameMenuAction.Reset)
            }
            add(R.string.ingame_menu_quit to InGameMenuAction.Quit)
        }
    }

    LaunchedEffect(menuItems.size) {
        val clamped = focusedIndex.coerceIn(0, (menuItems.size - 1).coerceAtLeast(0))
        if (clamped != focusedIndex) onFocusChange(clamped)
    }

    val currentFocusedIndex = rememberUpdatedState(focusedIndex)
    val currentOnFocusChange = rememberUpdatedState(onFocusChange)
    val currentOnAction = rememberUpdatedState(onAction)
    val currentHasQuickSave = rememberUpdatedState(hasQuickSave)
    val currentQuickHistoryFocus = rememberUpdatedState(quickHistoryFocus)
    val currentQuickHistoryIndex = rememberUpdatedState(quickHistoryIndex)
    val currentQuickHistoryEntries = rememberUpdatedState(quickHistoryEntries)
    val currentOnQuickHistoryFocusChange = rememberUpdatedState(onQuickHistoryFocusChange)
    val currentOnQuickHistoryLoad = rememberUpdatedState(onQuickHistoryLoad)

    val columns = if (twoColumnMenu && LocalConfiguration.current.screenWidthDp >= DimensionTokens.Layout.menuBreakpointWide) 2 else 1

    val inputHandler = remember(menuItems, columns) {
        object : InputHandler {
            private val historyFocus: QuickHistoryFocus get() = currentQuickHistoryFocus.value

            private fun focusHistory(focus: QuickHistoryFocus, index: Int = 0) {
                currentOnQuickHistoryFocusChange.value(focus, index)
            }

            private fun collapseHistory() {
                if (historyFocus != QuickHistoryFocus.NONE) focusHistory(QuickHistoryFocus.NONE)
            }

            private fun enterStrip() {
                if (currentQuickHistoryEntries.value.isNotEmpty()) focusHistory(QuickHistoryFocus.STRIP)
            }

            override fun onUp(): InputResult {
                if (historyFocus == QuickHistoryFocus.STRIP) {
                    focusHistory(QuickHistoryFocus.BUTTON)
                    return InputResult.HANDLED
                }
                collapseHistory()
                val idx = currentFocusedIndex.value
                val newIndex = if (columns == 1) {
                    if (idx <= 0) menuItems.lastIndex else idx - 1
                } else {
                    val target = idx - columns
                    if (target >= 0) target else idx
                }
                if (newIndex != idx) currentOnFocusChange.value(newIndex)
                return InputResult.HANDLED
            }
            override fun onDown(): InputResult {
                if (historyFocus == QuickHistoryFocus.BUTTON && currentQuickHistoryEntries.value.isNotEmpty()) {
                    enterStrip()
                    return InputResult.HANDLED
                }
                collapseHistory()
                val idx = currentFocusedIndex.value
                val newIndex = if (columns == 1) {
                    if (idx >= menuItems.lastIndex) 0 else idx + 1
                } else {
                    val target = idx + columns
                    when {
                        target <= menuItems.lastIndex -> target
                        idx < menuItems.lastIndex -> menuItems.lastIndex
                        else -> idx
                    }
                }
                if (newIndex != idx) currentOnFocusChange.value(newIndex)
                return InputResult.HANDLED
            }
            override fun onLeft(): InputResult {
                when (historyFocus) {
                    QuickHistoryFocus.STRIP -> {
                        val index = currentQuickHistoryIndex.value
                        if (index > 0) {
                            focusHistory(QuickHistoryFocus.STRIP, index - 1)
                        } else {
                            focusHistory(QuickHistoryFocus.BUTTON)
                        }
                        return InputResult.HANDLED
                    }
                    QuickHistoryFocus.BUTTON -> {
                        focusHistory(QuickHistoryFocus.NONE)
                        return InputResult.HANDLED
                    }
                    QuickHistoryFocus.NONE -> Unit
                }
                if (columns > 1) {
                    val idx = currentFocusedIndex.value
                    if (idx % columns != 0) {
                        val newIndex = idx - 1
                        val newAction = menuItems.getOrNull(newIndex)?.second
                        if (newAction == InGameMenuAction.QuickLoad && currentHasQuickSave.value) {
                            focusHistory(QuickHistoryFocus.BUTTON)
                        }
                        currentOnFocusChange.value(newIndex)
                    }
                }
                return InputResult.HANDLED
            }
            override fun onRight(): InputResult {
                when (historyFocus) {
                    QuickHistoryFocus.STRIP -> {
                        val index = currentQuickHistoryIndex.value
                        val next = (index + 1).coerceAtMost(currentQuickHistoryEntries.value.lastIndex)
                        if (next > index) focusHistory(QuickHistoryFocus.STRIP, next)
                        return InputResult.HANDLED
                    }
                    QuickHistoryFocus.BUTTON -> {
                        enterStrip()
                        return InputResult.HANDLED
                    }
                    QuickHistoryFocus.NONE -> Unit
                }
                val idx = currentFocusedIndex.value
                val action = menuItems.getOrNull(idx)?.second
                if (action == InGameMenuAction.QuickLoad && currentHasQuickSave.value) {
                    focusHistory(QuickHistoryFocus.BUTTON)
                } else if (columns > 1) {
                    if (idx % columns != columns - 1 && idx + 1 <= menuItems.lastIndex) {
                        currentOnFocusChange.value(idx + 1)
                    }
                }
                return InputResult.HANDLED
            }
            override fun onConfirm(): InputResult {
                when (historyFocus) {
                    QuickHistoryFocus.STRIP -> {
                        currentQuickHistoryEntries.value.getOrNull(currentQuickHistoryIndex.value)
                            ?.let { currentOnQuickHistoryLoad.value(it.slotNumber) }
                        return InputResult.HANDLED
                    }
                    QuickHistoryFocus.BUTTON -> {
                        enterStrip()
                        return InputResult.HANDLED
                    }
                    QuickHistoryFocus.NONE -> Unit
                }
                val action = menuItems.getOrNull(currentFocusedIndex.value)?.second
                if (action == InGameMenuAction.QuickLoad && !currentHasQuickSave.value) {
                    return InputResult.HANDLED
                }
                action?.let { currentOnAction.value(it) }
                return InputResult.HANDLED
            }
            override fun onBack(): InputResult {
                when (historyFocus) {
                    QuickHistoryFocus.STRIP -> focusHistory(QuickHistoryFocus.BUTTON)
                    QuickHistoryFocus.BUTTON -> focusHistory(QuickHistoryFocus.NONE)
                    QuickHistoryFocus.NONE -> currentOnAction.value(InGameMenuAction.Resume)
                }
                return InputResult.HANDLED
            }
        }
    }

    val condensedWidth = if (columns > 1) {
        DimensionTokens.Layout.inGameMenuWidthWide.dp
    } else {
        DimensionTokens.Layout.inGameMenuWidth.dp
    }

    return InGameMenuPanel(
        menuItems = menuItems,
        openSection = openSection,
        condensedWidth = condensedWidth,
        listHandler = inputHandler,
        onFocusChange = onFocusChange,
        onAction = onAction,
        onCloseSection = onCloseSection,
        list = { collapsed ->
            InGameMenuList(
                gameName = gameName,
                coreName = coreName,
                hardcoreConfirmed = hardcoreConfirmed,
                menuItems = menuItems,
                columns = columns,
                collapsed = collapsed,
                openAction = openSection?.action,
                focusedIndex = focusedIndex,
                speedrunArmed = speedrunArmed,
                hasQuickSave = hasQuickSave,
                quickHistoryFocus = quickHistoryFocus,
                quickHistoryIndex = quickHistoryIndex,
                quickHistoryEntries = quickHistoryEntries,
                onFocusChange = onFocusChange,
                onQuickHistoryFocusChange = onQuickHistoryFocusChange,
                onQuickHistoryLoad = onQuickHistoryLoad,
                onAction = onAction,
                onCloseSection = onCloseSection
            )
        },
        sectionContent = sectionContent
    )
}

@Composable
private fun InGameMenuList(
    gameName: String,
    coreName: String?,
    hardcoreConfirmed: Boolean,
    menuItems: List<Pair<Int, InGameMenuAction>>,
    columns: Int,
    collapsed: Boolean,
    openAction: InGameMenuAction?,
    focusedIndex: Int,
    speedrunArmed: Boolean,
    hasQuickSave: Boolean,
    quickHistoryFocus: QuickHistoryFocus,
    quickHistoryIndex: Int,
    quickHistoryEntries: List<SaveStateManager.SlotInfo>,
    onFocusChange: (Int) -> Unit,
    onQuickHistoryFocusChange: (QuickHistoryFocus, Int) -> Unit,
    onQuickHistoryLoad: (Int) -> Unit,
    onAction: (InGameMenuAction) -> Unit,
    onCloseSection: () -> Unit
) {
    val menuGridState = rememberLazyGridState()
    val gridColumns = if (collapsed) 1 else columns
    val reduced = reducedMotion()
    val shownItems = remember(menuItems, collapsed) {
        menuItems.withIndex().filter { !collapsed || inGameRailShows(it.value.second) }
    }

    val ruleBefore = remember(shownItems, collapsed, gridColumns) {
        if (collapsed || gridColumns != 1) -1 else shownItems.indexOfFirst { inGameSitsApart(it.value.second) }
    }
    val quickLoadFact = remember(quickHistoryEntries) {
        quickHistoryEntries.mapNotNull { it.timestamp }.maxOrNull()?.let { newest ->
            DateUtils.getRelativeTimeSpanString(
                newest,
                System.currentTimeMillis(),
                DateUtils.MINUTE_IN_MILLIS,
                DateUtils.FORMAT_ABBREV_RELATIVE
            ).toString()
        }
    }

    LaunchedEffect(focusedIndex, shownItems, gridColumns, ruleBefore) {
        if (shownItems.isEmpty()) return@LaunchedEffect
        val position = shownItems.indexOfFirst { it.index == focusedIndex }.coerceAtLeast(0)
        val target = menuGridPosition(position, ruleBefore)
        snapshotFlow { menuGridState.layoutInfo.viewportSize.height }
            .collectLatest {
                menuGridState.animateScrollToItemCentered(target, reduced)
            }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = Dimens.spacingLg),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd, Alignment.Top)
    ) {
        InGameMenuHeader(
            gameName = gameName,
            coreName = coreName,
            hardcoreConfirmed = hardcoreConfirmed,
            collapsed = collapsed
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(gridColumns),
            state = menuGridState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .scrollEdgeFade(menuGridState, length =Dimens.spacingXl),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            shownItems.forEachIndexed { position, indexed ->
                if (position == ruleBefore) {
                    item(key = "apart-rule", span = { GridItemSpan(maxLineSpan) }) {
                        HorizontalDivider(
                            color = LocalArgosyTheme.current.hairlineLow,
                            modifier = Modifier.padding(
                                horizontal = Dimens.spacingLg,
                                vertical = Dimens.spacingSm
                            )
                        )
                    }
                }
                item(key = indexed.value.second.toString()) {
                val index = indexed.index
                val (labelRes, action) = indexed.value
                val label = stringResource(labelRes)
                val rowFocused = !collapsed && index == focusedIndex
                val onRowClick = {
                    if (collapsed && action == openAction) onCloseSection() else onAction(action)
                }
                if (action == InGameMenuAction.QuickLoad && hasQuickSave) {
                    val historyFocus = if (rowFocused) quickHistoryFocus else QuickHistoryFocus.NONE
                    QuickLoadCell(
                        text = label,
                        historyFocus = historyFocus,
                        stripFocusIndex = quickHistoryIndex.takeIf { historyFocus == QuickHistoryFocus.STRIP },
                        isFocused = rowFocused && historyFocus == QuickHistoryFocus.NONE,
                        collapsed = collapsed,
                        fact = quickLoadFact,
                        entries = quickHistoryEntries,
                        onClick = onRowClick,
                        onHistoryClick = {
                            if (historyFocus == QuickHistoryFocus.NONE) {
                                onFocusChange(index)
                                onQuickHistoryFocusChange(QuickHistoryFocus.BUTTON, 0)
                            } else {
                                onQuickHistoryFocusChange(QuickHistoryFocus.NONE, 0)
                            }
                        },
                        onEntryClick = onQuickHistoryLoad
                    )
                } else {
                    NavRow(
                        icon = action.icon,
                        label = label,
                        focused = rowFocused,
                        current = action == openAction,
                        onClick = onRowClick,
                        modifier = Modifier.padding(horizontal = rowPaddingHorizontal),
                        enabled = action != InGameMenuAction.QuickLoad,
                        minHeight = Dimens.spacingXxl,
                        trailing = {
                            when {
                                collapsed -> Unit
                                action == InGameMenuAction.ToggleSpeedrun -> ArgosyToggle(
                                    checked = speedrunArmed,
                                    onToggle = { onAction(action) },
                                    focused = rowFocused
                                )
                                inGameOpensSection(action) -> RowChevron(focused = rowFocused)
                            }
                        }
                    )
                }
                }
            }
        }
    }
}

internal fun menuGridPosition(position: Int, ruleBefore: Int): Int =
    if (ruleBefore in 0..position) position + 1 else position

@Composable
private fun InGameMenuHeader(
    gameName: String,
    coreName: String?,
    hardcoreConfirmed: Boolean,
    collapsed: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacingLg),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        val theme = LocalArgosyTheme.current
        val type = LocalArgosyType.current
        val hardcoreLabel = stringResource(R.string.ingame_menu_hardcore_badge)
        val facts = listOfNotNull(
            coreName?.takeIf { it.isNotBlank() },
            hardcoreLabel.takeIf { hardcoreConfirmed }
        ).joinToString(FACT_SEPARATOR)
        Text(
            text = gameName,
            style = if (collapsed) type.row else type.sectionTitle,
            fontWeight = FontWeight.Bold,
            color = theme.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (!collapsed && facts.isNotEmpty()) {
            Text(
                text = facts,
                style = type.fact,
                color = theme.textSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
fun DiscMenu(
    labels: List<String>,
    currentIndex: Int,
    focusedIndex: Int,
    onFocusChange: (Int) -> Unit,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
    title: String = stringResource(R.string.ingame_disc_title)
): InputHandler {
    val currentFocusedIndex = rememberUpdatedState(focusedIndex)
    val currentOnFocusChange = rememberUpdatedState(onFocusChange)
    val currentOnSelect = rememberUpdatedState(onSelect)
    val currentOnDismiss = rememberUpdatedState(onDismiss)

    val inputHandler = remember(labels) {
        object : InputHandler {
            override fun onUp(): InputResult {
                val idx = currentFocusedIndex.value
                val newIndex = if (idx <= 0) labels.lastIndex else idx - 1
                if (newIndex != idx) currentOnFocusChange.value(newIndex)
                return InputResult.HANDLED
            }
            override fun onDown(): InputResult {
                val idx = currentFocusedIndex.value
                val newIndex = if (idx >= labels.lastIndex) 0 else idx + 1
                if (newIndex != idx) currentOnFocusChange.value(newIndex)
                return InputResult.HANDLED
            }
            override fun onConfirm(): InputResult {
                currentOnSelect.value(currentFocusedIndex.value)
                return InputResult.HANDLED
            }
            override fun onBack(): InputResult {
                currentOnDismiss.value()
                return InputResult.HANDLED
            }
        }
    }

    val listState = rememberLazyListState()
    val reduced = reducedMotion()

    LaunchedEffect(focusedIndex, labels.size) {
        if (labels.isEmpty()) return@LaunchedEffect
        val target = focusedIndex.coerceIn(0, labels.lastIndex)
        if (reduced) listState.scrollToItem(target) else listState.animateScrollToItem(target)
    }

    Modal(
        title = title,
        baseWidth = DimensionTokens.Layout.inGameMenuWidth.dp,
        contentPadding = PaddingValues(bottom = gripReserveBottomInset())
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            listItemsIndexed(labels, key = { index, _ -> index }) { index, label ->
                val text = if (index == currentIndex) {
                    stringResource(R.string.ingame_disc_current, label)
                } else {
                    label
                }
                OptionItem(
                    label = text,
                    icon = InGameMenuAction.SwapDisc.icon,
                    isFocused = index == focusedIndex,
                    isSelected = index == currentIndex,
                    onClick = { onSelect(index) }
                )
            }
        }
    }

    return inputHandler
}

@Composable
private fun QuickLoadCell(
    text: String,
    historyFocus: QuickHistoryFocus,
    stripFocusIndex: Int?,
    isFocused: Boolean,
    collapsed: Boolean,
    fact: String?,
    entries: List<SaveStateManager.SlotInfo>,
    onClick: () -> Unit,
    onHistoryClick: () -> Unit,
    onEntryClick: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        QuickLoadRow(
            text = text,
            isFocused = isFocused,
            collapsed = collapsed,
            fact = fact,
            historyFocus = historyFocus,
            onClick = onClick,
            onHistoryClick = onHistoryClick
        )
        AnimatedVisibility(
            visible = historyFocus != QuickHistoryFocus.NONE,
            enter = motionEnter(
                expandVertically(tween(Motion.durationSlide, easing = Motion.argosyEase)) +
                    fadeIn(tween(Motion.durationContent))
            ),
            exit = motionExit(
                shrinkVertically(tween(Motion.durationSlide, easing = Motion.argosyEase)) +
                    fadeOut(tween(Motion.durationContent))
            )
        ) {
            QuickLoadHistoryStrip(
                entries = entries,
                focusedIndex = stripFocusIndex,
                onLoad = onEntryClick,
                modifier = Modifier.padding(
                    start = Dimens.spacingLg,
                    end = Dimens.spacingMd,
                    top = Dimens.spacingSm
                )
            )
        }
    }
}

@Composable
private fun QuickLoadRow(
    text: String,
    isFocused: Boolean,
    collapsed: Boolean,
    fact: String?,
    historyFocus: QuickHistoryFocus,
    onClick: () -> Unit,
    onHistoryClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = rowPaddingHorizontal),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        NavRow(
            icon = InGameMenuAction.QuickLoad.icon,
            label = text,
            focused = isFocused,
            current = false,
            onClick = onClick,
            modifier = Modifier.weight(1f),
            minHeight = Dimens.spacingXxl,
            trailing = {
                if (!collapsed && fact != null) RowValue(text = fact, focused = isFocused)
            }
        )
        AnimatedVisibility(
            visible = !collapsed,
            enter = motionEnter(
                expandHorizontally(tween(Motion.durationSlide, easing = Motion.argosyEase)) +
                    fadeIn(tween(Motion.durationContent))
            ),
            exit = motionExit(
                shrinkHorizontally(tween(Motion.durationSlide, easing = Motion.argosyEase)) +
                    fadeOut(tween(Motion.durationContent))
            )
        ) {
            IconActionButton(
                icon = Icons.Filled.History,
                contentDescription = stringResource(R.string.ingame_menu_quick_save_history_action),
                onClick = onHistoryClick,
                focused = historyFocus == QuickHistoryFocus.BUTTON,
                tint = LocalArgosyTheme.current.accentInk.takeIf { historyFocus == QuickHistoryFocus.STRIP }
            )
        }
    }
}

private const val FACT_SEPARATOR = " · "
