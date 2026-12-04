package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.data.local.entity.MissingLocalGame
import com.nendo.argosy.ui.components.ActionPreference
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.InfoPreference
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.primitives.ArgosyConfirmModalHost
import com.nendo.argosy.ui.screens.gamedetail.components.OptionItem
import com.nendo.argosy.ui.screens.settings.MissingRomAction
import com.nendo.argosy.ui.screens.settings.MissingRomsState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SectionPaneLayout
import com.nendo.argosy.ui.theme.Dimens

internal sealed class MissingRomItem(val key: String) {
    data object FindAll : MissingRomItem("findAll")
    data object DeleteAll : MissingRomItem("deleteAll")
    data object Empty : MissingRomItem("empty")
    data class Game(val game: MissingLocalGame) : MissingRomItem("game-${game.id}")
}

internal fun missingRomItems(state: MissingRomsState): List<MissingRomItem> =
    if (state.games.isEmpty()) {
        listOf(MissingRomItem.Empty)
    } else {
        listOf(MissingRomItem.FindAll, MissingRomItem.DeleteAll) + state.games.map { MissingRomItem.Game(it) }
    }

internal fun missingRomsMaxFocusIndex(state: MissingRomsState): Int = missingRomItems(state).size - 1

internal fun missingRomItemAtFocusIndex(index: Int, state: MissingRomsState): MissingRomItem? =
    missingRomItems(state).getOrNull(index)

@Composable
fun MissingRomsSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val state = uiState.missingRoms
    val items = remember(state.games) { missingRomItems(state) }
    val maxIndex = items.size - 1

    LaunchedEffect(maxIndex) {
        if (uiState.focusedIndex > maxIndex) viewModel.setFocusIndex(maxIndex)
    }

    fun isFocused(index: Int): Boolean = uiState.focusedIndex == index

    SectionPaneLayout(
        items = items,
        sections = emptyList(),
        focusedIndex = uiState.focusedIndex,
        focusToListIndex = { it },
        itemKey = { it.key },
        isNavItem = { false },
        isHeader = { false },
        onSectionTap = {},
        modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) { item ->
        val index = items.indexOf(item)
        when (item) {
            MissingRomItem.Empty -> InfoPreference(
                title = stringResource(R.string.settings_missing_empty_title),
                value = "",
                subtitle = stringResource(R.string.settings_missing_empty_subtitle),
                isFocused = isFocused(index)
            )
            MissingRomItem.FindAll -> ActionPreference(
                icon = Icons.Default.Search,
                title = stringResource(R.string.settings_missing_find_all_title),
                subtitle = findAllSubtitle(state),
                isFocused = isFocused(index),
                isEnabled = !state.searching,
                spinIcon = state.searching && state.searchingGameId == null,
                onClick = {
                    viewModel.setFocusIndex(index)
                    viewModel.findAllMissingRoms()
                }
            )
            MissingRomItem.DeleteAll -> ActionPreference(
                icon = Icons.Default.Delete,
                title = stringResource(R.string.settings_missing_delete_all_title),
                subtitle = stringResource(R.string.settings_missing_delete_all_subtitle),
                isFocused = isFocused(index),
                isEnabled = !state.searching,
                isDangerous = true,
                onClick = {
                    viewModel.setFocusIndex(index)
                    viewModel.requestDeleteAllMissingRoms()
                }
            )
            is MissingRomItem.Game -> {
                val game = item.game
                val searchingThis = state.searching && state.searchingGameId == game.id
                ActionPreference(
                    icon = if (game.id in state.notFoundIds) Icons.Default.ErrorOutline else Icons.Default.Description,
                    title = game.title,
                    subtitle = when {
                        searchingThis -> pluralStringResource(
                            R.plurals.settings_missing_searching,
                            state.scannedFiles,
                            state.scannedFiles
                        )
                        game.id in state.notFoundIds -> stringResource(R.string.settings_missing_not_found)
                        else -> game.localPath ?: stringResource(R.string.settings_missing_no_path)
                    },
                    trailingText = game.platformName,
                    isFocused = isFocused(index),
                    isEnabled = !state.searching,
                    spinIcon = searchingThis,
                    onClick = {
                        viewModel.setFocusIndex(index)
                        viewModel.openMissingRomActions(game.id)
                    }
                )
            }
        }
    }

    MissingRomModals(state, viewModel)
}

@Composable
private fun findAllSubtitle(state: MissingRomsState): String {
    val found = state.lastFound
    return when {
        state.searching && state.searchingGameId == null -> pluralStringResource(
            R.plurals.settings_missing_searching,
            state.scannedFiles,
            state.scannedFiles
        )
        found != null && state.lastSearched > 1 -> pluralStringResource(
            R.plurals.settings_missing_find_result,
            state.lastSearched,
            found,
            state.lastSearched
        )
        else -> stringResource(R.string.settings_missing_find_all_subtitle)
    }
}

@Composable
private fun MissingRomModals(state: MissingRomsState, viewModel: SettingsViewModel) {
    val actionsGame = state.actionsGame
    MissingRomActionsModal(
        title = actionsGame?.title,
        focusIndex = state.actionsFocus,
        onMove = { viewModel.moveMissingRomActions(it) },
        onConfirm = { viewModel.confirmMissingRomActions() },
        onAction = { viewModel.runMissingRomAction(it) },
        onDismiss = { viewModel.closeMissingRomActions() }
    )

    val choice = state.choices.firstOrNull()
    MissingRomChoiceModal(
        title = choice?.title,
        paths = choice?.paths.orEmpty(),
        focusIndex = state.choiceFocus,
        onMove = { viewModel.moveMissingRomChoice(it) },
        onConfirm = { viewModel.confirmMissingRomChoice() },
        onPick = { viewModel.pickMissingRomChoice(it) },
        onDismiss = { viewModel.skipMissingRomChoice() }
    )

    val deleteGame = state.confirmDeleteGame
    ArgosyConfirmModalHost(
        visible = deleteGame != null,
        title = stringResource(R.string.settings_missing_delete_title),
        message = stringResource(R.string.settings_missing_delete_message, deleteGame?.title.orEmpty()),
        confirmLabel = stringResource(R.string.settings_missing_delete_confirm),
        destructive = true,
        onConfirm = { viewModel.confirmDeleteMissingRoms() },
        onDismiss = { viewModel.dismissDeleteMissingRoms() }
    )

    ArgosyConfirmModalHost(
        visible = state.confirmDeleteAll,
        title = stringResource(R.string.settings_missing_delete_all_confirm_title),
        message = pluralStringResource(
            R.plurals.settings_missing_delete_all_message,
            state.games.size,
            state.games.size
        ),
        confirmLabel = stringResource(R.string.settings_missing_delete_all_confirm),
        destructive = true,
        onConfirm = { viewModel.confirmDeleteMissingRoms() },
        onDismiss = { viewModel.dismissDeleteMissingRoms() }
    )
}

@Composable
private fun MissingRomActionsModal(
    title: String?,
    focusIndex: Int,
    onMove: (Int) -> Unit,
    onConfirm: () -> Unit,
    onAction: (MissingRomAction) -> Unit,
    onDismiss: () -> Unit
) {
    val inputHandler = rememberChoiceModalInput(onMove, onConfirm, onDismiss)
    ModalInputEffect(active = title != null, handler = inputHandler)
    if (title == null) return

    Modal(title = title, onDismiss = onDismiss) {
        MissingRomAction.entries.forEachIndexed { index, action ->
            OptionItem(
                icon = if (action == MissingRomAction.FIND) Icons.Default.Search else Icons.Default.Delete,
                label = stringResource(
                    if (action == MissingRomAction.FIND) {
                        R.string.settings_missing_action_find
                    } else {
                        R.string.settings_missing_action_delete
                    }
                ),
                isFocused = index == focusIndex,
                isDangerous = action == MissingRomAction.DELETE,
                onClick = { onAction(action) }
            )
        }
    }
}

@Composable
private fun MissingRomChoiceModal(
    title: String?,
    paths: List<String>,
    focusIndex: Int,
    onMove: (Int) -> Unit,
    onConfirm: () -> Unit,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val inputHandler = rememberChoiceModalInput(onMove, onConfirm, onDismiss)
    ModalInputEffect(active = title != null, handler = inputHandler)
    if (title == null) return

    val listState = rememberLazyListState()
    FocusedScroll(listState = listState, focusedIndex = focusIndex)
    Modal(
        title = stringResource(R.string.settings_missing_choice_title, title),
        onDismiss = onDismiss
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            itemsIndexed(paths, key = { _, path -> path }) { index, path ->
                OptionItem(
                    icon = Icons.Default.Description,
                    label = path.substringAfterLast('/'),
                    subtext = path,
                    isFocused = index == focusIndex,
                    onClick = { onPick(index) }
                )
            }
        }
    }
}
