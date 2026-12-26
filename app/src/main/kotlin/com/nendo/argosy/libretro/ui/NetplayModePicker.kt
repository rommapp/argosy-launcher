package com.nendo.argosy.libretro.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.social.NetplaySessionMode
import com.nendo.argosy.data.social.PrivateGameMarks
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.LocalValueEdit
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.StepperControl
import com.nendo.argosy.ui.primitives.ValueEditState
import com.nendo.argosy.ui.primitives.ValueRowHorizontal
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.primitives.valueEditResult
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.gripReserveBottomInset

/**
 * What friends who aren't invited see of a session. [REVEALED] shows them a game its host
 * normally hides, [HIDDEN] shows them nothing.
 */
enum class NetplayVisibility { SHOWN, REVEALED, HIDDEN }

internal fun netplayVisibility(
    prefs: SyncPreferences,
    game: GameEntity?,
    privateGames: PrivateGameMarks,
    canHideRooms: Boolean
): NetplayVisibility {
    val isPrivate = game != null && privateGames.isPrivate(game)
    return when {
        prefs.socialShowNowPlaying && prefs.socialOnlineStatusEnabled && !isPrivate -> NetplayVisibility.SHOWN
        canHideRooms -> NetplayVisibility.HIDDEN
        else -> NetplayVisibility.REVEALED
    }
}

/**
 * How many people fit in a session about to be opened, the host included, and who sees it.
 */
data class NetplaySizeChoice(
    val players: Int,
    val spectators: Int,
    val mostPlayers: Int,
    val visibility: NetplayVisibility = NetplayVisibility.SHOWN
) {
    val canChangePlayers: Boolean get() = mostPlayers > 1

    fun withPlayers(change: Int) = copy(players = (players + change).coerceIn(if (spectators == 0) 2 else 1, mostPlayers))

    fun withSpectators(change: Int) =
        copy(spectators = (spectators + change).coerceIn(if (players == 1) 1 else 0, MAX_SPECTATORS))

    private companion object {
        const val MAX_SPECTATORS = 8
    }
}

internal enum class ModeRow(
    @StringRes val label: Int,
    @StringRes val description: Int,
    val mode: NetplaySessionMode? = null
) {
    OPEN(R.string.ingame_netplay_mode_open_label, R.string.ingame_netplay_mode_open_description, NetplaySessionMode.OPEN),
    PRIVATE(
        R.string.ingame_netplay_mode_private_label,
        R.string.ingame_netplay_mode_private_description,
        NetplaySessionMode.PRIVATE
    ),
    INVITE(
        R.string.ingame_netplay_mode_invite_label,
        R.string.ingame_netplay_mode_invite_description,
        NetplaySessionMode.INVITE_ONLY
    ),
    PLAYERS(R.string.ingame_netplay_size_players_label, R.string.ingame_netplay_size_players_description),
    SPECTATORS(R.string.ingame_netplay_size_spectators_label, R.string.ingame_netplay_size_spectators_description)
}

internal fun rowsFor(size: NetplaySizeChoice?): List<ModeRow> = ModeRow.entries.filter { row ->
    when (row) {
        ModeRow.PLAYERS -> size?.canChangePlayers == true
        ModeRow.SPECTATORS -> size != null
        ModeRow.INVITE -> true
        ModeRow.OPEN, ModeRow.PRIVATE -> size == null || size.visibility == NetplayVisibility.SHOWN
    }
}

/**
 * Asks who may join a session about to be opened, and with [size] how many.
 */
@Composable
fun NetplayModePickerDialog(
    focusedIndex: Int,
    onFocusChange: (Int) -> Unit,
    size: NetplaySizeChoice?,
    onSizeChange: (NetplaySizeChoice) -> Unit,
    onSelect: (NetplaySessionMode) -> Unit,
    onDismiss: () -> Unit
): InputHandler {
    val rows = remember(size) { rowsFor(size) }
    val edit = remember { ValueEditState() }
    val currentRows = rememberUpdatedState(rows)
    val currentSize = rememberUpdatedState(size)
    val currentFocus = rememberUpdatedState(focusedIndex)
    val currentOnFocusChange = rememberUpdatedState(onFocusChange)
    val currentOnSizeChange = rememberUpdatedState(onSizeChange)
    val currentOnSelect = rememberUpdatedState(onSelect)
    val currentOnDismiss = rememberUpdatedState(onDismiss)

    fun change(row: ModeRow?, by: Int): Boolean {
        val current = currentSize.value ?: return false
        val changed = when (row) {
            ModeRow.PLAYERS -> current.withPlayers(by)
            ModeRow.SPECTATORS -> current.withSpectators(by)
            else -> current
        }
        if (changed == current) return false
        currentOnSizeChange.value(changed)
        return true
    }

    val inputHandler = remember {
        object : InputHandler {
            private fun focused(): ModeRow? = currentRows.value.getOrNull(currentFocus.value)

            private fun move(by: Int): InputResult {
                edit.leave()
                currentOnFocusChange.value((currentFocus.value + by).mod(currentRows.value.size))
                return InputResult.HANDLED
            }

            private fun adjust(by: Int): InputResult {
                if (edit.horizontal() != ValueRowHorizontal.Adjust) return InputResult.HANDLED
                return if (change(focused(), by)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
            }

            override fun onUp(): InputResult = move(-1)
            override fun onDown(): InputResult = move(1)
            override fun onLeft(): InputResult = adjust(-1)
            override fun onRight(): InputResult = adjust(1)

            override fun onConfirm(): InputResult {
                val row = focused() ?: return InputResult.HANDLED
                row.mode?.let(currentOnSelect.value) ?: return valueEditResult(edit.confirm(ValueRowKind.Adjust) && edit.editing)
                return InputResult.HANDLED
            }

            override fun onBack(): InputResult {
                if (!edit.back()) currentOnDismiss.value()
                return InputResult.HANDLED
            }
        }
    }

    Modal(
        title = stringResource(R.string.ingame_netplay_mode_picker_title),
        contentPadding = PaddingValues(bottom = gripReserveBottomInset())
    ) {
        CompositionLocalProvider(LocalValueEdit provides edit) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
            ) {
                rows.forEachIndexed { index, row ->
                    val isFocused = index == focusedIndex
                    if (row.mode != null) {
                        OptionItem(
                            label = stringResource(row.label),
                            subtext = stringResource(row.description),
                            isFocused = isFocused,
                            onClick = { onSelect(row.mode) }
                        )
                    } else if (size != null) {
                        SizeRow(
                            row = row,
                            value = if (row == ModeRow.PLAYERS) size.players else size.spectators,
                            isFocused = isFocused,
                            onTap = { if (isFocused) edit.confirm(ValueRowKind.Adjust) else onFocusChange(index) },
                            onChange = { change(row, it) }
                        )
                    }
                }
                val note = when (size?.visibility) {
                    NetplayVisibility.REVEALED -> R.string.ingame_netplay_mode_reveals_game
                    NetplayVisibility.HIDDEN -> R.string.ingame_netplay_mode_hides_game
                    NetplayVisibility.SHOWN, null -> null
                }
                if (note != null) {
                    Text(
                        text = stringResource(note),
                        style = LocalArgosyType.current.caption,
                        color = LocalArgosyTheme.current.textSecondary,
                        modifier = Modifier.padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingXs)
                    )
                }
            }
        }
    }

    return inputHandler
}

@Composable
private fun SizeRow(row: ModeRow, value: Int, isFocused: Boolean, onTap: () -> Unit, onChange: (Int) -> Unit) {
    ArgosyRow(focused = isFocused, onClick = onTap) {
        RowText(
            label = stringResource(row.label),
            supporting = stringResource(row.description),
            supportingStyle = LocalArgosyType.current.caption,
            focused = isFocused,
            modifier = Modifier.weight(1f)
        )
        StepperControl(
            display = if (value == 0) stringResource(R.string.ingame_netplay_size_none) else value.toString(),
            focused = isFocused,
            onDecrement = { onChange(-1) },
            onIncrement = { onChange(1) },
            numericValue = value
        )
    }
}
