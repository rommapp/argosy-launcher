package com.nendo.argosy.ui.screens.home.retro

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.AppStyle
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeLayoutSettings
import com.nendo.argosy.ui.components.HomeLayoutPreview
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.HomeRow
import com.nendo.argosy.ui.screens.home.HomeUiState
import com.nendo.argosy.ui.screens.home.carousel.CarouselFocusRow
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import kotlinx.coroutines.delay

private const val DWELL_MS = 1_900L
private const val GAMES_SHOWN = 6

private val noActions = RetroHomeActions(
    onSection = {},
    onTap = {},
    onHold = {},
    onSwipe = {},
    onJump = {},
    onCoverFailed = { _, _ -> },
    onDrawerTap = {},
    onCountSaves = {}
)

/**
 * The 16-bit Home in small, going through the games played last in [uiState]. It takes no input.
 * Without any games played it is a sketch of that Home.
 */
@Composable
fun RetroHomePreview(uiState: HomeUiState, input: RetroHomeInput, modifier: Modifier = Modifier) {
    val opening = remember {
        uiState.copy(
            layoutKind = HomeLayoutKind.RETRO,
            currentRow = HomeRow.Continue,
            focusedGameIndex = 0,
            carouselRow = CarouselFocusRow.COVERS,
            appBarFocused = false
        )
    }
    val games = opening.currentItems.size.coerceAtMost(GAMES_SHOWN)
    if (games == 0) {
        HomeLayoutPreview(remember { HomeLayoutSettings().styled(AppStyle.CLASSIC) }, modifier)
        return
    }
    var focused by remember { mutableIntStateOf(0) }
    val still = reducedMotion()
    LaunchedEffect(still, games) {
        while (!still) {
            delay(DWELL_MS)
            focused = (focused + 1).mod(games)
        }
    }
    val window = LocalView.current.rootView
    val screen = with(LocalDensity.current) { DpSize(window.width.toDp(), window.height.toDp()) }
    val shape = RoundedCornerShape(Dimens.radiusContainer)
    BoxWithConstraints(
        modifier
            .aspectRatio(screen.width / screen.height)
            .clip(shape)
            .border(Dimens.borderThin, LocalArgosyTheme.current.hairlineHigh, shape),
        contentAlignment = Alignment.Center
    ) {
        val shrunk = maxWidth / screen.width
        Box(
            Modifier
                .requiredSize(screen)
                .graphicsLayer {
                    scaleX = shrunk
                    scaleY = shrunk
                }
        ) {
            RetroHomeSurface(
                uiState = opening.copy(focusedGameIndex = focused),
                input = input,
                slot = null,
                row = RetroRowState(
                    drawer = null,
                    saveCounts = emptyMap(),
                    hasFocus = true,
                    triggersJump = false,
                    indicatorFor = { GameDownloadIndicator.NONE }
                ),
                buttons = listOf(
                    InputButton.A to stringResource(R.string.retro_home_action_play),
                    InputButton.Y to stringResource(R.string.retro_home_action_details)
                ),
                actions = noActions
            )
        }
        Box(Modifier.fillMaxSize().clickableNoFocus {})
    }
}
