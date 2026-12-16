package com.nendo.argosy.ui.screens.settings.components

import android.view.KeyEvent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import com.nendo.argosy.ui.util.clickableNoFocus
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.data.repository.InputPresets
import com.nendo.argosy.ui.input.LocalGamepadInputHandler
import com.nendo.argosy.data.local.entity.CoreInputMode
import com.nendo.argosy.data.local.entity.HotkeyAction
import com.nendo.argosy.data.local.entity.HotkeyEntity
import com.nendo.argosy.data.local.entity.HotkeyScopeType
import com.nendo.argosy.libretro.HotkeyManager
import com.nendo.argosy.libretro.coreoptions.CoreControlDef
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.ArgosyToggle
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.ProgressBarStyle
import com.nendo.argosy.ui.primitives.RowIcon
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.rowPaddingHorizontal
import com.nendo.argosy.ui.primitives.rowValueColor
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.Motion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val HOTKEY_ACTIONS = listOf(
    HotkeyAction.IN_GAME_MENU,
    HotkeyAction.RESET_GAME,
    HotkeyAction.QUICK_SAVE,
    HotkeyAction.QUICK_LOAD,
    HotkeyAction.FAST_FORWARD,
    HotkeyAction.REWIND,
    HotkeyAction.QUICK_SUSPEND,
    HotkeyAction.SPEEDRUN_SPLIT,
    HotkeyAction.SPEEDRUN_UNDO_SPLIT,
    HotkeyAction.SPEEDRUN_SKIP_SPLIT,
    HotkeyAction.SPEEDRUN_TOGGLE_TIMER,
    HotkeyAction.SPEEDRUN_RESET_TIMER,
    HotkeyAction.SUN_BRIGHTER,
    HotkeyAction.SUN_DIMMER,
    HotkeyAction.RECENTER_GYRO_AIM,
    HotkeyAction.NEXT_SCREEN_LAYOUT
)

private val HOLD_DELAY_CYCLE = listOf(0L, 1000L, 2000L, 3000L)

private sealed interface RecordTarget {
    val label: String
        @Composable get

    data class System(val action: HotkeyAction) : RecordTarget {
        override val label: String
            @Composable get() = getActionDisplayName(action)
    }

    data class Core(val def: CoreControlDef) : RecordTarget {
        override val label: String
            @Composable get() = def.label
    }
}

private sealed interface MenuRow {
    val focusable: Boolean

    data class Header(val title: String, val dimmed: Boolean) : MenuRow {
        override val focusable get() = false
    }

    data class Placeholder(val text: String) : MenuRow {
        override val focusable get() = false
    }

    data class System(
        val action: HotkeyAction,
        val combo: List<Int>,
        val holdMs: Long,
        val conflicting: Boolean,
        val inherited: Boolean,
        val shadowedByConsoleButton: Boolean
    ) : MenuRow {
        override val focusable get() = true
    }

    data class Core(val def: CoreControlDef, val boundEntity: HotkeyEntity?) : MenuRow {
        override val focusable get() = true
    }

    data class ScopeToggle(val platformLabel: String, val enabled: Boolean) : MenuRow {
        override val focusable get() = true
    }
}

private sealed class HotkeysState {
    data class ActionList(val focusedIndex: Int = 0) : HotkeysState()
    data class Recording(
        val target: RecordTarget,
        val returnFocusIndex: Int,
        val heldKeys: Set<Int> = emptySet(),
        val progress: Float = 0f,
        val isComplete: Boolean = false
    ) : HotkeysState()
}

@Composable
fun HotkeysModal(
    hotkeys: List<HotkeyEntity>,
    onSaveHotkey: suspend (HotkeyAction, List<Int>, HotkeyScopeType, String?) -> Unit,
    onClearHotkey: suspend (HotkeyAction, HotkeyScopeType, String?) -> Unit,
    onSetHoldMs: suspend (HotkeyAction, Long, HotkeyScopeType, String?) -> Unit,
    onDismiss: () -> Unit,
    coreId: String? = null,
    coreName: String? = null,
    platformSlug: String? = null,
    platformName: String? = null,
    coreControls: List<CoreControlDef> = emptyList(),
    onSaveCoreControl: suspend (Int, CoreInputMode, List<Int>) -> Unit = { _, _, _ -> },
    onClearCoreBind: suspend (Long) -> Unit = {}
) {
    var state by remember { mutableStateOf<HotkeysState>(HotkeysState.ActionList()) }
    val scope = rememberCoroutineScope()
    val gamepadInputHandler = LocalGamepadInputHandler.current
    val context = LocalContext.current

    val canScopePlatform = platformSlug != null
    var scopeToPlatform by remember(canScopePlatform) { mutableStateOf(false) }
    val activeScopeType = if (scopeToPlatform && canScopePlatform) HotkeyScopeType.PLATFORM else HotkeyScopeType.GLOBAL
    val activeScopeKey = if (activeScopeType == HotkeyScopeType.PLATFORM) platformSlug else null

    val conflictingActions = remember(hotkeys, activeScopeType, activeScopeKey) {
        findConflictingActions(hotkeys, activeScopeType, activeScopeKey)
    }

    val scopeLabel = if (canScopePlatform) platformName ?: platformSlug else null

    val rows = remember(hotkeys, coreControls, coreId, coreName, conflictingActions, activeScopeType, activeScopeKey, platformSlug, scopeLabel) {
        buildRows(context, hotkeys, coreControls, coreId, coreName, conflictingActions, activeScopeType, activeScopeKey, platformSlug, scopeLabel)
    }
    val focusableRows = remember(rows) { rows.filter { it.focusable } }

    fun scopedSystemEntity(action: HotkeyAction): HotkeyEntity? =
        hotkeys.find { it.action == action && it.scopeType == activeScopeType && it.scopeKey == activeScopeKey }

    fun cycleHoldDelay(action: HotkeyAction) {
        val current = scopedSystemEntity(action)?.holdMs ?: 0L
        val currentIdx = HOLD_DELAY_CYCLE.indexOf(current).coerceAtLeast(0)
        val nextHoldMs = HOLD_DELAY_CYCLE[(currentIdx + 1) % HOLD_DELAY_CYCLE.size]
        scope.launch { onSetHoldMs(action, nextHoldMs, activeScopeType, activeScopeKey) }
    }

    fun startRecording(focusableIndex: Int) {
        val target = when (val row = focusableRows.getOrNull(focusableIndex)) {
            is MenuRow.System -> RecordTarget.System(row.action)
            is MenuRow.Core -> RecordTarget.Core(row.def)
            is MenuRow.ScopeToggle -> {
                scopeToPlatform = !scopeToPlatform
                return
            }
            else -> return
        }
        state = HotkeysState.Recording(target = target, returnFocusIndex = focusableIndex)
    }

    fun clearBind(focusableIndex: Int) {
        when (val row = focusableRows.getOrNull(focusableIndex)) {
            is MenuRow.System -> scope.launch { onClearHotkey(row.action, activeScopeType, activeScopeKey) }
            is MenuRow.Core -> row.boundEntity?.let { entity -> scope.launch { onClearCoreBind(entity.id) } }
            else -> {}
        }
    }

    fun cycleHoldDelayAt(focusableIndex: Int) {
        (focusableRows.getOrNull(focusableIndex) as? MenuRow.System)?.let { cycleHoldDelay(it.action) }
    }

    DisposableEffect(state, gamepadInputHandler, focusableRows) {
        val listener: (KeyEvent) -> Boolean = { event ->
            when (val currentState = state) {
                is HotkeysState.ActionList -> {
                    if (event.action == KeyEvent.ACTION_DOWN) {
                        when (event.keyCode) {
                            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK -> onDismiss()
                            KeyEvent.KEYCODE_BUTTON_A -> startRecording(currentState.focusedIndex)
                            KeyEvent.KEYCODE_BUTTON_Y -> clearBind(currentState.focusedIndex)
                            KeyEvent.KEYCODE_BUTTON_X -> cycleHoldDelayAt(currentState.focusedIndex)
                            KeyEvent.KEYCODE_DPAD_UP -> {
                                if (currentState.focusedIndex > 0) {
                                    state = currentState.copy(focusedIndex = currentState.focusedIndex - 1)
                                }
                            }
                            KeyEvent.KEYCODE_DPAD_DOWN -> {
                                if (currentState.focusedIndex < focusableRows.size - 1) {
                                    state = currentState.copy(focusedIndex = currentState.focusedIndex + 1)
                                }
                            }
                        }
                    }
                }
                is HotkeysState.Recording -> {
                    if (!currentState.isComplete) {
                        if (event.action == KeyEvent.ACTION_DOWN) {
                            if (event.keyCode == KeyEvent.KEYCODE_BUTTON_B || event.keyCode == KeyEvent.KEYCODE_BACK) {
                                state = HotkeysState.ActionList(focusedIndex = currentState.returnFocusIndex)
                            } else if (isRecordableKey(event.keyCode)) {
                                val newKeys = currentState.heldKeys + event.keyCode
                                if (newKeys.size <= 3) {
                                    state = currentState.copy(heldKeys = newKeys)
                                }
                            }
                        } else if (event.action == KeyEvent.ACTION_UP) {
                            if (isRecordableKey(event.keyCode) && event.keyCode in currentState.heldKeys) {
                                state = currentState.copy(heldKeys = currentState.heldKeys - event.keyCode)
                            }
                        }
                    }
                }
            }
            true
        }

        gamepadInputHandler?.setRawKeyEventListener(listener)

        onDispose {
            gamepadInputHandler?.setRawKeyEventListener(null)
        }
    }

    val subtitle = when {
        !canScopePlatform -> stringResource(R.string.settings_hotkeys_subtitle_default)
        scopeToPlatform -> stringResource(
            R.string.settings_hotkeys_subtitle_platform_only,
            platformName ?: platformSlug ?: ""
        )
        else -> stringResource(R.string.settings_hotkeys_subtitle_all)
    }
    when (val currentState = state) {
        is HotkeysState.ActionList -> MenuListContent(
            rows = rows,
            focusableRows = focusableRows,
            focusedIndex = currentState.focusedIndex,
            subtitle = subtitle,
            onSelect = ::startRecording,
            onCycleHoldDelay = ::cycleHoldDelayAt,
            onClearBind = ::clearBind,
            onDismiss = onDismiss
        )
        is HotkeysState.Recording -> RecordingContent(
            title = currentState.target.label,
            heldKeys = currentState.heldKeys,
            isComplete = currentState.isComplete,
            onComplete = { keys ->
                scope.launch {
                    when (val target = currentState.target) {
                        is RecordTarget.System -> onSaveHotkey(target.action, keys.toList(), activeScopeType, activeScopeKey)
                        is RecordTarget.Core -> onSaveCoreControl(target.def.retropadId, target.def.mode, keys.toList())
                    }
                    delay(500)
                    state = HotkeysState.ActionList(focusedIndex = currentState.returnFocusIndex)
                }
            },
            onCancel = {
                state = HotkeysState.ActionList(focusedIndex = currentState.returnFocusIndex)
            },
            onUpdateComplete = { complete ->
                state = currentState.copy(isComplete = complete)
            }
        )
    }
}

private fun buildRows(
    context: android.content.Context,
    hotkeys: List<HotkeyEntity>,
    coreControls: List<CoreControlDef>,
    coreId: String?,
    coreName: String?,
    conflictingActions: Set<HotkeyAction>,
    scopeType: HotkeyScopeType,
    scopeKey: String?,
    platformSlug: String?,
    platformLabel: String?
): List<MenuRow> = buildList {
    if (platformLabel != null) {
        add(MenuRow.ScopeToggle(platformLabel = platformLabel, enabled = scopeType == HotkeyScopeType.PLATFORM))
    }
    add(MenuRow.Header(context.getString(R.string.settings_hotkeys_section_system), dimmed = false))
    HOTKEY_ACTIONS.forEach { action ->
        val scopeEntity = hotkeys.find { it.action == action && it.scopeType == scopeType && it.scopeKey == scopeKey }
        val inherited = scopeType == HotkeyScopeType.PLATFORM && scopeEntity == null
        val displayEntity = scopeEntity
            ?: if (inherited) {
                hotkeys.find { it.action == action && it.scopeType == HotkeyScopeType.GLOBAL && it.scopeKey == null }
            } else {
                null
            }
        val boundEntity = displayEntity?.takeIf { it.isEnabled }
        val combo = boundEntity?.let { parseComboJson(it.buttonComboJson) } ?: emptyList()
        val shadowed = platformSlug != null && combo.size == 1 &&
            InputPresets.keyMapsToConsoleButton(combo.first(), platformSlug)
        add(
            MenuRow.System(
                action = action,
                combo = combo,
                holdMs = boundEntity?.holdMs ?: 0L,
                conflicting = action in conflictingActions,
                inherited = inherited,
                shadowedByConsoleButton = shadowed
            )
        )
    }

    if (coreId != null) {
        val coreBinds = hotkeys.filter {
            it.scopeType == HotkeyScopeType.CORE && it.scopeKey == coreId &&
                it.action == HotkeyAction.SEND_CORE_INPUT
        }
        val controlRows = coreControls.map { def ->
            MenuRow.Core(def, coreBinds.find { it.coreInputRetropadId == def.retropadId })
        }
        val headerTitle = coreName?.let {
            context.getString(R.string.settings_hotkeys_section_core_named, it)
        } ?: context.getString(R.string.settings_hotkeys_section_core)
        add(MenuRow.Header(headerTitle, dimmed = controlRows.isEmpty()))
        if (controlRows.isEmpty()) {
            add(MenuRow.Placeholder(context.getString(R.string.settings_hotkeys_core_empty)))
        } else {
            addAll(controlRows)
        }
    }
}

@Composable
private fun MenuListContent(
    rows: List<MenuRow>,
    focusableRows: List<MenuRow>,
    focusedIndex: Int,
    subtitle: String,
    onSelect: (Int) -> Unit,
    onCycleHoldDelay: (Int) -> Unit,
    onClearBind: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val listState = rememberLazyListState()
    val focusedRow = focusableRows.getOrNull(focusedIndex)
    val focusedRowPosition = focusedRow?.let { rows.indexOf(it) } ?: 0

    FocusedScroll(listState = listState, focusedIndex = focusedRowPosition)

    Modal(
        centered = true,
        title = stringResource(R.string.settings_hotkeys_title),
        subtitle = subtitle,
        baseWidth = Dimens.modalWidthLg,
        onDismiss = onDismiss,
        footerHints = listOf(
            InputButton.A to stringResource(R.string.settings_hotkeys_hint_record),
            InputButton.B to stringResource(R.string.settings_hotkeys_hint_back),
            InputButton.X to stringResource(R.string.settings_hotkeys_hint_hold_delay),
            InputButton.Y to stringResource(R.string.settings_hotkeys_hint_clear)
        ),
        onHintClick = { button ->
            when (button) {
                InputButton.A -> onSelect(focusedIndex)
                InputButton.B -> onDismiss()
                InputButton.X -> onCycleHoldDelay(focusedIndex)
                InputButton.Y -> onClearBind(focusedIndex)
                else -> Unit
            }
        }
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            itemsIndexed(rows) { _, row ->
                when (row) {
                    is MenuRow.Header -> GroupHeader(
                        title = row.title,
                        modifier = Modifier.padding(
                            top = Dimens.spacingSm,
                            bottom = Dimens.spacingXs,
                            start = Dimens.spacingXs
                        ),
                        dimmed = row.dimmed,
                        inset = false
                    )
                    is MenuRow.Placeholder -> PlaceholderRow(row.text)
                    is MenuRow.ScopeToggle -> {
                        val fIndex = focusableRows.indexOf(row)
                        ScopeToggleRow(
                            platformLabel = row.platformLabel,
                            enabled = row.enabled,
                            isFocused = fIndex == focusedIndex,
                            onToggle = { onSelect(fIndex) }
                        )
                    }
                    is MenuRow.System -> {
                        val fIndex = focusableRows.indexOf(row)
                        HotkeyRow(
                            title = getActionDisplayName(row.action),
                            combo = row.combo,
                            holdMs = row.holdMs,
                            isFocused = fIndex == focusedIndex,
                            isConflicting = row.conflicting,
                            inherited = row.inherited,
                            shadowedByConsoleButton = row.shadowedByConsoleButton,
                            onClick = { onSelect(fIndex) },
                            onSecondaryClick = { onCycleHoldDelay(fIndex) }
                        )
                    }
                    is MenuRow.Core -> {
                        val fIndex = focusableRows.indexOf(row)
                        HotkeyRow(
                            title = row.def.label,
                            combo = row.boundEntity?.let { parseComboJson(it.buttonComboJson) } ?: emptyList(),
                            holdMs = 0L,
                            isFocused = fIndex == focusedIndex,
                            isConflicting = false,
                            onClick = { onSelect(fIndex) },
                            onSecondaryClick = {}
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScopeToggleRow(
    platformLabel: String,
    enabled: Boolean,
    isFocused: Boolean,
    onToggle: () -> Unit
) {
    ArgosyRow(focused = isFocused, onClick = onToggle) {
        RowText(
            label = stringResource(R.string.settings_hotkeys_scope_only_for, platformLabel),
            supporting = if (enabled) {
                stringResource(R.string.settings_hotkeys_scope_overrides)
            } else {
                stringResource(R.string.settings_hotkeys_scope_using_shared)
            },
            supportingStyle = LocalArgosyType.current.caption,
            focused = isFocused,
            modifier = Modifier.weight(1f)
        )
        ArgosyToggle(
            checked = enabled,
            onToggle = { onToggle() },
            focused = isFocused
        )
    }
}

@Composable
private fun PlaceholderRow(text: String) {
    Text(
        text = text,
        style = LocalArgosyType.current.body,
        color = LocalArgosyTheme.current.textDisabled,
        modifier = Modifier.padding(horizontal = rowPaddingHorizontal, vertical = Dimens.spacingSm)
    )
}

@Composable
private fun HotkeyRow(
    title: String,
    combo: List<Int>,
    holdMs: Long,
    isFocused: Boolean,
    isConflicting: Boolean,
    inherited: Boolean = false,
    shadowedByConsoleButton: Boolean = false,
    onClick: () -> Unit,
    onSecondaryClick: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val showWarning = shadowedByConsoleButton && !isConflicting
    val valueColor = when {
        isConflicting && !isFocused -> theme.statusCritical
        else -> rowValueColor(isFocused)
    }
    val bound = combo.isNotEmpty() && !inherited

    ArgosyRow(focused = isFocused, critical = isConflicting, onClick = onClick) {
        RowText(
            label = title,
            focused = isFocused,
            critical = isConflicting,
            modifier = Modifier.weight(1f)
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showWarning) {
                Icon(
                    painter = painterResource(R.drawable.ic_controller),
                    contentDescription = stringResource(R.string.settings_hotkeys_icon_console_desc),
                    modifier = Modifier.size(Dimens.iconXs),
                    tint = theme.statusWarning
                )
            }
            if (holdMs > 0L) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
                    modifier = Modifier.clickableNoFocus(onClick = onSecondaryClick)
                ) {
                    RowIcon(
                        icon = Icons.Default.Timer,
                        focused = isFocused,
                        size = Dimens.iconXs,
                        contentDescription = stringResource(R.string.settings_hotkeys_icon_hold_delay_desc)
                    )
                    Text(
                        text = stringResource(R.string.settings_hotkeys_hold_delay_seconds, holdMs / 1000),
                        style = type.caption,
                        color = valueColor
                    )
                }
                Text(
                    text = "·",
                    style = type.caption,
                    color = theme.textFaint
                )
            }
            Text(
                text = when {
                    inherited && combo.isNotEmpty() -> stringResource(
                        R.string.settings_hotkeys_combo_inherited_suffix,
                        HotkeyManager.formatCombo(combo)
                    )
                    inherited -> stringResource(R.string.settings_hotkeys_combo_inherited)
                    else -> HotkeyManager.formatCombo(combo)
                },
                style = type.body,
                color = if (bound) valueColor else theme.textFaint
            )
            if (isFocused) {
                RowIcon(icon = Icons.Default.Edit, focused = true, size = Dimens.iconXs)
            }
        }
    }
}

@Composable
internal fun RecordingContent(
    title: String,
    heldKeys: Set<Int>,
    isComplete: Boolean,
    onComplete: (Set<Int>) -> Unit,
    onCancel: () -> Unit,
    onUpdateComplete: (Boolean) -> Unit,
    prompt: String = stringResource(R.string.settings_hotkeys_recording_prompt)
) {
    var holdProgress by remember { mutableFloatStateOf(0f) }
    var savedKeys by remember { mutableStateOf<Set<Int>>(emptySet()) }

    val animatedProgress by animateFloatAsState(
        targetValue = holdProgress,
        animationSpec = tween(durationMillis = Motion.durationFast),
        label = "progress"
    )

    LaunchedEffect(heldKeys) {
        if (heldKeys.isNotEmpty() && !isComplete) {
            holdProgress = 0f
            savedKeys = heldKeys
            val holdDurationMs = 2000L
            val updateIntervalMs = 50L
            val steps = holdDurationMs / updateIntervalMs

            for (i in 1..steps) {
                delay(updateIntervalMs)
                if (heldKeys != savedKeys || heldKeys.isEmpty()) {
                    holdProgress = 0f
                    return@LaunchedEffect
                }
                holdProgress = i.toFloat() / steps.toFloat()
            }

            if (heldKeys == savedKeys && heldKeys.isNotEmpty()) {
                onUpdateComplete(true)
                onComplete(savedKeys)
            }
        } else if (heldKeys.isEmpty()) {
            holdProgress = 0f
            savedKeys = emptySet()
        }
    }

    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Modal(
        centered = true,
        title = stringResource(R.string.settings_hotkeys_recording_title),
        subtitle = title,
        baseWidth = Dimens.modalWidth,
        onDismiss = onCancel,
        footerHints = listOf(InputButton.B to stringResource(R.string.settings_hotkeys_hint_cancel)),
        onHintClick = { button -> if (button == InputButton.B) onCancel() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Dimens.spacingXl),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingLg)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
                ) {
                    if (isComplete) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(Dimens.iconXl),
                            tint = theme.accentInk
                        )
                    } else {
                        Text(
                            text = if (heldKeys.isEmpty()) "..." else "${heldKeys.size}",
                            style = type.screenTitle,
                            color = theme.textPrimary
                        )
                    }
                    ArgosyProgressBar(
                        progress = animatedProgress,
                        style = if (isComplete || heldKeys.isNotEmpty()) {
                            ProgressBarStyle.Active
                        } else {
                            ProgressBarStyle.Paused
                        }
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
                ) {
                    Text(
                        text = if (isComplete) {
                            stringResource(R.string.settings_hotkeys_recording_saved)
                        } else if (heldKeys.isEmpty()) {
                            prompt
                        } else {
                            stringResource(R.string.settings_hotkeys_recording_holding)
                        },
                        style = type.body,
                        color = theme.textPrimary
                    )
                    if (heldKeys.isNotEmpty() && !isComplete) {
                        Text(
                            text = HotkeyManager.formatCombo(heldKeys.toList()),
                            style = type.row,
                            color = theme.accentInk
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun getActionDisplayName(action: HotkeyAction): String {
    return when (action) {
        HotkeyAction.IN_GAME_MENU -> stringResource(R.string.settings_hotkeys_action_in_game_menu)
        HotkeyAction.RESET_GAME -> stringResource(R.string.settings_hotkeys_action_reset_game)
        HotkeyAction.QUICK_SAVE -> stringResource(R.string.settings_hotkeys_action_quick_save)
        HotkeyAction.QUICK_LOAD -> stringResource(R.string.settings_hotkeys_action_quick_load)
        HotkeyAction.FAST_FORWARD -> stringResource(R.string.settings_hotkeys_action_fast_forward)
        HotkeyAction.REWIND -> stringResource(R.string.settings_hotkeys_action_rewind)
        HotkeyAction.QUICK_SUSPEND -> stringResource(R.string.settings_hotkeys_action_quick_suspend)
        HotkeyAction.CYCLE_CORE_OPTION -> stringResource(R.string.settings_hotkeys_action_cycle_core_option)
        HotkeyAction.SEND_CORE_INPUT -> stringResource(R.string.settings_hotkeys_action_core_input)
        HotkeyAction.SPEEDRUN_SPLIT -> stringResource(R.string.settings_hotkeys_action_split)
        HotkeyAction.SPEEDRUN_UNDO_SPLIT -> stringResource(R.string.settings_hotkeys_action_undo_split)
        HotkeyAction.SPEEDRUN_SKIP_SPLIT -> stringResource(R.string.settings_hotkeys_action_skip_split)
        HotkeyAction.SPEEDRUN_TOGGLE_TIMER -> stringResource(R.string.settings_hotkeys_action_toggle_timer)
        HotkeyAction.SPEEDRUN_RESET_TIMER -> stringResource(R.string.settings_hotkeys_action_reset_timer)
        HotkeyAction.SUN_BRIGHTER -> stringResource(R.string.settings_hotkeys_action_sun_brighter)
        HotkeyAction.SUN_DIMMER -> stringResource(R.string.settings_hotkeys_action_sun_dimmer)
        HotkeyAction.RECENTER_GYRO_AIM -> stringResource(R.string.settings_hotkeys_action_recenter_gyro_aim)
        HotkeyAction.NEXT_SCREEN_LAYOUT -> stringResource(R.string.settings_hotkeys_action_next_screen_layout)
    }
}

private fun findConflictingActions(
    hotkeys: List<HotkeyEntity>,
    scopeType: HotkeyScopeType,
    scopeKey: String?
): Set<HotkeyAction> {
    val grouped = hotkeys
        .filter { it.isEnabled }
        .filter { it.action != HotkeyAction.CYCLE_CORE_OPTION && it.action != HotkeyAction.SEND_CORE_INPUT }
        .filter { it.scopeType == scopeType && it.scopeKey == scopeKey }
        .filter { it.buttonComboJson.isNotBlank() }
        .mapNotNull { entity ->
            val combo = parseComboJson(entity.buttonComboJson)
            if (combo.isEmpty()) return@mapNotNull null
            val key = HotkeyManager.canonicalizeCombo(combo) to entity.controllerId
            key to entity
        }
        .groupBy({ it.first }, { it.second })

    val result = mutableSetOf<HotkeyAction>()
    for ((_, group) in grouped) {
        if (group.size < 2) continue
        val instants = group.count { it.holdMs == 0L }
        val holds = group.count { it.holdMs > 0L }
        if (group.size > 2 || instants > 1 || holds > 1) {
            result.addAll(group.map { it.action })
        }
    }
    return result
}

private fun parseComboJson(jsonStr: String): List<Int> {
    return try {
        val result = mutableListOf<Int>()
        val jsonArray = org.json.JSONArray(jsonStr)
        for (i in 0 until jsonArray.length()) {
            result.add(jsonArray.getInt(i))
        }
        result
    } catch (e: Exception) {
        emptyList()
    }
}

private fun isRecordableKey(keyCode: Int): Boolean = InputPresets.isBindableKey(keyCode)
