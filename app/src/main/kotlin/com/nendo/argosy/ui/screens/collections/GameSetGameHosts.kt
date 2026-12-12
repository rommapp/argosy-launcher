package com.nendo.argosy.ui.screens.collections

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.AddToCollectionModal
import com.nendo.argosy.ui.components.CollectionItem
import com.nendo.argosy.ui.gameoptions.GameOptionsMenu
import com.nendo.argosy.ui.gamesview.GamesViewRows
import com.nendo.argosy.ui.gamesview.GamesViewSettings
import com.nendo.argosy.ui.gamesview.GamesViewSettingsPanel
import com.nendo.argosy.ui.screens.collections.dialogs.CreateCollectionDialog
import com.nendo.argosy.ui.screens.running.RunningGameCloseHost

/**
 * Everything [actions] opens over a game set: the game Options menu, the Add to Collection
 * picker with its create dialog, the view settings, and the prompt to close a running game.
 * [layout] is null on a screen that draws no games view, whose settings are its buttons alone.
 */
@Composable
fun GameSetGameHosts(actions: GameSetGameActions, hooks: GameSetGameHooks, layout: GameSetLayout?) {
    val menu by actions.menu.collectAsState()
    val picker by actions.collectionPicker.collectAsState()

    GameOptionsMenu(
        controller = actions.gameOptions,
        title = menu?.title.orEmpty(),
        rows = remember(menu) { menu?.rows.orEmpty() },
        onAction = { row -> actions.runOption(row, hooks) },
        onDismiss = actions::closeMenu
    )

    AnimatedVisibility(visible = picker?.isVisible == true, enter = fadeIn(), exit = fadeOut()) {
        AddToCollectionModal(
            collections = picker?.collections.orEmpty().map { collection ->
                CollectionItem(
                    id = collection.id,
                    name = collection.name,
                    isInCollection = collection.isInCollection
                )
            },
            focusIndex = picker?.focusIndex ?: 0,
            onToggleCollection = actions::toggleInCollection,
            onCreate = actions::showCreateCollection,
            onDismiss = actions::dismissCollectionPicker
        )
    }

    if (picker?.showCreateDialog == true) {
        CreateCollectionDialog(
            onDismiss = actions::hideCreateCollection,
            onCreate = actions::createCollection
        )
    }

    GamesViewSettingsPanel(
        controller = actions.viewSettings,
        buttons = actions.buttonOverrides,
        title = stringResource(R.string.game_buttons_collections_panel_title),
        settings = remember(layout) { layout?.toGamesViewSettings() ?: GamesViewSettings() },
        offered = if (layout == null) GamesViewRows.BUTTONS_ONLY else GamesViewRows.GAME_SET,
        onChange = actions::applyViewSettings,
        onDismiss = actions.viewSettings::close
    )

    RunningGameCloseHost(actions.runningGameMenu)
}
