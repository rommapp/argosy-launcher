package com.nendo.argosy.ui.gamebuttons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.data.model.GameButton
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.model.GameButtonGesture
import com.nendo.argosy.data.model.GameButtonSlot
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.data.model.GameButtons
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.input.LocalHintTapDispatch
import com.nendo.argosy.ui.input.LocalModalPresence
import com.nendo.argosy.ui.primitives.InputGlyph
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.isShortScreen
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.util.clickableNoFocus

val LocalGameButtons = compositionLocalOf { GameButtons() }

/**
 * What a press of X and of Y does to the focused game in [view], leaving out a button that does
 * nothing there. A null [view] is a list on the global table. [missing] are the actions of [view]
 * that the screen drawing the hints does not have.
 */
fun hintedGameButtons(
    buttons: GameButtons,
    view: GameButtonView?,
    missing: Set<GameButtonAction> = emptySet()
): List<Pair<GameButton, GameButtonAction>> =
    listOf(GameButton.X, GameButton.Y).mapNotNull { button ->
        val action = buttons.actionFor(GameButtonSlot(button, GameButtonGesture.PRESS), view)
        (button to action).takeIf { action != GameButtonAction.NOTHING && action !in missing }
    }

/**
 * The X and Y hints for the focused game in [view]. Favorite reads as Unfavorite when
 * [focusedIsFavorite].
 */
@Composable
fun gameButtonHints(
    view: GameButtonView?,
    focusedIsFavorite: Boolean,
    missing: Set<GameButtonAction> = emptySet()
): List<Pair<InputButton, String>> =
    hintedGameButtons(LocalGameButtons.current, view, missing).map { (button, action) ->
        val label = if (action == GameButtonAction.FAVORITE && focusedIsFavorite) {
            R.string.game_buttons_action_unfavorite
        } else {
            action.labelRes
        }
        button.glyph to stringResource(label)
    }

/**
 * [gameButtonHints] for the screen's corner, empty while an overlay covers the games and on a short
 * screen whose corner sits [overTiles].
 */
@Composable
fun cornerGameButtonHints(
    view: GameButtonView?,
    focusedIsFavorite: Boolean,
    overTiles: Boolean = true
): List<Pair<InputButton, String>> =
    if (overlayShown() || (overTiles && isShortScreen())) emptyList() else gameButtonHints(view, focusedIsFavorite)

@Composable
fun overlayShown(): Boolean = LocalModalPresence.current?.isModalShown() == true

/**
 * [hints] drawn inline at the size of a row's supporting text. A tap presses the button.
 */
@Composable
fun InlineHints(hints: List<Pair<InputButton, String>>, modifier: Modifier = Modifier) {
    val onTap = LocalHintTapDispatch.current
    val color = LocalArgosyTheme.current.textSecondary
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        hints.forEach { (button, label) ->
            Row(
                modifier = Modifier.clickableNoFocus(enabled = onTap != null) { onTap?.invoke(button) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
            ) {
                InputGlyph(button = button, size = Dimens.iconXs, tint = color)
                Text(text = label, style = LocalArgosyType.current.fact, color = color, maxLines = 1)
            }
        }
    }
}
