package com.nendo.argosy.ui.screens.library.retro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.liftedReorderHints
import com.nendo.argosy.ui.gamebuttons.overlayShown
import com.nendo.argosy.ui.gamesview.GamesViewRegion
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.retro.RetroJump
import com.nendo.argosy.ui.retro.RetroPageBars
import com.nendo.argosy.ui.retro.PatternGame
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.retro.retroGameButtons
import com.nendo.argosy.ui.screens.library.LibraryGameUi
import com.nendo.argosy.ui.screens.library.LibraryUiState
import com.nendo.argosy.ui.screens.library.librarySetName

private const val LONGEST_PLATFORM = 17
private const val MEDIA_SKIN = "media"

/**
 * Whether the cursor on the games is drawn. Touch hides it until a cover is tapped.
 */
val LibraryUiState.showsCursor: Boolean get() = !isTouchMode || hasSelectedGame

/**
 * Whether the cursor is on the buttons above the covers or the consoles.
 */
val LibraryUiState.isOnHeader: Boolean
    get() = if (isPlatformGrid) {
        landingHeaderStop != null
    } else {
        gamesFocus.region != GamesViewRegion.GAMES && gamesFocus.region != GamesViewRegion.JUMP_LIST
    }

/**
 * The console whose colors the page wears: the one under the hand on the list, the one in view, or
 * the selected game's among games of every console.
 */
val LibraryUiState.skinSlug: String?
    get() {
        if (!isPlatformGrid) return currentPlatform?.slug ?: focusedGame?.platformSlug
        val cell = platformCells.getOrNull(platformGridFocusedIndex) ?: return null
        return if (cell.isMedia) MEDIA_SKIN else cell.slug.ifEmpty { null }
    }

val LibraryUiState.patternGame: PatternGame?
    get() = focusedGame?.takeUnless { isPlatformGrid }?.let { game ->
        PatternGame(game.id, game.title, focusedDetails?.takeIf { it.gameId == game.id }?.series, game.platformSlug)
    }

/**
 * What the console around the Library shows. The shoulder buttons only change the set of games while
 * one is open, and the triggers do it in their place with [triggersChangeSets].
 */
@Composable
fun retroLibraryBars(
    uiState: LibraryUiState,
    triggersChangeSets: Boolean,
    canGoBack: Boolean,
    indicatorFor: (Long) -> GameDownloadIndicator
): RetroPageBars {
    val shortName = uiState.currentPlatform?.takeIf { it.displayName.length > LONGEST_PLATFORM }?.shortName
    val name = shortName ?: librarySetName(uiState)
    val showsJump = !uiState.isPlatformGrid && uiState.platforms.isNotEmpty()
    val jump = if (triggersChangeSets) RetroJump(name, "LT", "RT") else RetroJump(name, "L", "R")
    return RetroPageBars(
        route = Screen.Library.route,
        jump = jump.takeIf { showsJump },
        buttons = when {
            uiState.isReorderingPlatforms -> liftedButtons()
            overlayShown() || uiState.isLoading -> emptyList()
            uiState.isPlatformGrid -> consoleButtons(uiState)
            else -> gamesButtons(uiState, canGoBack, indicatorFor)
        },
        gameId = uiState.focusedGame?.id.takeUnless { uiState.isPlatformGrid }
    )
}

@Composable
private fun liftedButtons(): List<Pair<InputButton, String>> = liftedReorderHints(
    move = stringResource(R.string.library_landing_hint_move),
    cancel = stringResource(R.string.library_landing_hint_cancel)
).filter { (button, _) -> button == InputButton.A || button == InputButton.B }

@Composable
private fun openButton() = InputButton.A to stringResource(R.string.retro_home_action_open)

@Composable
private fun backButton() = InputButton.B to stringResource(R.string.retro_home_action_back)

@Composable
private fun consoleButtons(uiState: LibraryUiState): List<Pair<InputButton, String>> = when {
    uiState.platformGridIsEmpty -> emptyList()
    uiState.landingHeaderStop != null -> listOf(openButton(), backButton())
    uiState.focusedPlatformCell != null ->
        listOf(openButton(), InputButton.Y to stringResource(R.string.library_landing_hint_reorder))
    else -> listOf(openButton(), cardArtButton())
}

@Composable
internal fun cardArtButton(): Pair<InputButton, String> = InputButton.X to stringResource(R.string.card_art_hint_library)

@Composable
internal fun customizeButton(): Pair<InputButton, String> = InputButton.X to stringResource(R.string.card_art_hint_customize)

@Composable
private fun gamesButtons(
    uiState: LibraryUiState,
    canGoBack: Boolean,
    indicatorFor: (Long) -> GameDownloadIndicator
): List<Pair<InputButton, String>> {
    val game = uiState.focusedGame
    return when {
        uiState.isJumpListFocused ->
            listOf(InputButton.DPAD_VERTICAL to stringResource(R.string.retro_home_hint_jump), backButton())
        !uiState.gamesFocus.onGames -> listOf(openButton(), backButton())
        game != null && uiState.showsCursor -> focusedGameButtons(game, indicatorFor)
        canGoBack -> listOf(backButton())
        else -> emptyList()
    }
}

@Composable
private fun focusedGameButtons(
    game: LibraryGameUi,
    indicatorFor: (Long) -> GameDownloadIndicator
): List<Pair<InputButton, String>> {
    val card = remember(game) { game.toRetroItem().game }
    val indicator by remember(game.id, indicatorFor) { derivedStateOf { indicatorFor(game.id).copy(progress = 0f) } }
    return retroGameButtons(GameButtonView.LIBRARY, card, indicator)
}
