package com.nendo.argosy.ui.screens.home.retro

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.data.remote.romm.ServerState
import com.nendo.argosy.ui.common.LocalRunningGames
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.gamebuttons.LocalGameButtons
import com.nendo.argosy.ui.gamebuttons.gameButtonHints
import com.nendo.argosy.ui.gamebuttons.hintedGameButtons
import com.nendo.argosy.ui.gamebuttons.overlayShown
import com.nendo.argosy.ui.input.GamePress
import com.nendo.argosy.ui.input.gamePressAction
import com.nendo.argosy.ui.retro.PixelButtonIcon
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelText
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.pixelCentered
import com.nendo.argosy.ui.retro.pixelHeight
import com.nendo.argosy.ui.retro.pixelRound
import com.nendo.argosy.ui.retro.pixelWidth
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.HomeGamePrimaryAction
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.screens.home.HomeRow
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.screens.home.HomeUiState
import com.nendo.argosy.ui.screens.home.carousel.CarouselFocusRow
import com.nendo.argosy.ui.screens.home.homeGamePrimaryAction
import com.nendo.argosy.ui.screens.home.isOnDevice
import com.nendo.argosy.ui.screens.stream.LocalStreamFirst
import com.nendo.argosy.ui.util.clickableNoFocus

const val RETRO_HINTS_HEIGHT = 13

private const val CHIP_PAD = 4
private const val ICON_GAP = 3
private const val LABEL_GAP = 5
private const val HINT_GAP = 14

/**
 * A hint under the games: the [buttons] that do what [label] says.
 */
data class RetroHint(val buttons: List<InputButton>, val label: String)

@Composable
fun RetroHintLine(
    hints: List<RetroHint>,
    onPress: (InputButton) -> Unit,
    modifier: Modifier = Modifier,
    alignment: Alignment.Horizontal = Alignment.CenterHorizontally
) {
    Row(
        modifier.fillMaxWidth().height(RETRO_HINTS_HEIGHT.dp),
        horizontalArrangement = Arrangement.spacedBy(HINT_GAP.dp, alignment),
        verticalAlignment = pixelCentered()
    ) {
        hints.forEach { hint ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(LABEL_GAP.dp),
                verticalAlignment = pixelCentered()
            ) {
                Row(
                    modifier = Modifier
                        .height(RETRO_HINTS_HEIGHT.dp)
                        .drawBehind { pixelRound(0, 0, pixelWidth, pixelHeight, 3, RetroColors.hint) }
                        .padding(horizontal = CHIP_PAD.dp),
                    horizontalArrangement = Arrangement.spacedBy(ICON_GAP.dp),
                    verticalAlignment = pixelCentered()
                ) {
                    hint.buttons.forEach { button ->
                        PixelButtonIcon(button, RetroColors.paperInk, Modifier.clickableNoFocus { onPress(button) })
                    }
                }
                PixelText(
                    hint.label,
                    PixelFont.LABEL,
                    LocalRetroAccent.current.ink.text,
                    Modifier.clickableNoFocus { onPress(hint.buttons.last()) },
                    shadow = true
                )
            }
        }
    }
}

/**
 * What the two buttons at the bottom say.
 */
@Composable
fun retroHomeButtons(
    uiState: HomeUiState,
    onBar: Boolean,
    indicator: GameDownloadIndicator
): List<Pair<InputButton, String>> {
    val item = uiState.focusedItem
    val back = InputButton.B to stringResource(R.string.retro_home_action_back)
    return when {
        overlayShown() -> emptyList()
        onBar || uiState.appBarFocused -> listOf(InputButton.A to stringResource(R.string.retro_home_action_open), back)
        uiState.carouselRow == CarouselFocusRow.SECTIONS ->
            listOf(InputButton.DPAD_HORIZONTAL to stringResource(R.string.retro_home_action_change), back)
        item is HomeRowItem.Game -> retroGameButtons(GameButtonView.HOME, item.game, indicator)
        item is HomeRowItem.Media -> listOf(
            InputButton.A to stringResource(
                if (item.media.hasResumePosition) R.string.retro_home_action_resume_game else R.string.retro_home_action_play
            ),
            InputButton.Y to stringResource(R.string.retro_home_action_details)
        )
        canSync(uiState) -> listOf(InputButton.A to stringResource(R.string.retro_home_action_sync))
        else -> emptyList()
    }
}

/**
 * What the two buttons at the bottom say while [drawer] is open on [game].
 */
@Composable
fun retroDrawerButtons(
    drawer: RetroDrawer,
    canPin: Boolean,
    game: HomeGameUi?,
    indicator: GameDownloadIndicator
): List<Pair<InputButton, String>> {
    val back = InputButton.B to stringResource(R.string.retro_home_action_back)
    if (game == null) return listOf(back)
    if (drawer.page != RetroDrawerPage.SAVES) {
        val details = InputButton.Y to stringResource(R.string.retro_home_action_details)
        return listOf(InputButton.A to stringResource(primaryAction(game, indicator).labelRes), details)
    }
    val go = when {
        drawer.saves.isBusy -> R.string.retro_drawer_action_working
        drawer.asksToReplace -> R.string.retro_drawer_action_replace
        drawer.save != null && !drawer.canCarryOn -> R.string.retro_home_action_details
        drawer.save?.isActive == true -> R.string.retro_home_action_play
        else -> R.string.retro_drawer_action_load
    }
    val pin = if (drawer.save?.isPinned == true) R.string.retro_drawer_action_unpin else R.string.retro_drawer_action_pin
    return listOf(
        InputButton.A to stringResource(go),
        if (canPin && !drawer.asksToReplace) InputButton.Y to stringResource(pin) else back
    )
}

private fun canSync(uiState: HomeUiState): Boolean =
    uiState.isMediaRow ||
        (uiState.serverState == ServerState.ONLINE && !uiState.isPlatformRowLoading &&
            uiState.currentRow !is HomeRow.PinnedRegular && uiState.currentRow !is HomeRow.PinnedVirtual)

/**
 * What A and one other button do to [game] in [view]. The other one is the button that opens the
 * game's page or plays it, when there is one.
 */
@Composable
fun retroGameButtons(
    view: GameButtonView,
    game: HomeGameUi,
    indicator: GameDownloadIndicator
): List<Pair<InputButton, String>> {
    val buttons = LocalGameButtons.current
    val confirm = gamePressAction(buttons, view, GamePress.CONFIRM)
    val confirmLabel = if (confirm == GameButtonAction.PLAY) primaryAction(game, indicator).labelRes else confirm.labelRes
    val others = gameButtonHints(view, game.isFavorite)
    val details = hintedGameButtons(buttons, view)
        .indexOfFirst { it.second == GameButtonAction.DETAILS || it.second == GameButtonAction.PLAY }
    val second = others.getOrNull(details) ?: others.firstOrNull()
    return listOfNotNull(InputButton.A to stringResource(confirmLabel), second)
}

@Composable
private fun primaryAction(game: HomeGameUi, indicator: GameDownloadIndicator): HomeGamePrimaryAction {
    val streams = LocalStreamFirst.current.leads(game.platformSlug, game.isRommGame, game.isOnDevice(indicator))
    return homeGamePrimaryAction(game, LocalRunningGames.current.isRunning(game.id), indicator, streams)
}

@get:StringRes
private val HomeGamePrimaryAction.labelRes: Int
    get() = when (this) {
        HomeGamePrimaryAction.RESUME_GAME -> R.string.retro_home_action_resume_game
        HomeGamePrimaryAction.INSTALL -> R.string.retro_home_action_install
        HomeGamePrimaryAction.PLAY -> R.string.retro_home_action_play
        HomeGamePrimaryAction.RESUME_DOWNLOAD -> R.string.retro_home_action_resume_download
        HomeGamePrimaryAction.QUEUED -> R.string.retro_home_action_queued
        HomeGamePrimaryAction.DOWNLOADING -> R.string.retro_home_action_pause_download
        HomeGamePrimaryAction.EXTRACTING -> R.string.retro_home_action_extracting
        HomeGamePrimaryAction.STREAM -> R.string.retro_home_action_stream
        HomeGamePrimaryAction.DOWNLOAD -> R.string.retro_home_action_download
    }
