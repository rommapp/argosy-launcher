package com.nendo.argosy.ui.retro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.navigation.AppPages
import com.nendo.argosy.ui.navigation.LocalAppPages
import com.nendo.argosy.ui.navigation.NavRing
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.util.observeTouchDown
import kotlin.math.roundToInt

/**
 * What the console around a page shows: the [route] the page belongs to in the top bar, what the
 * shoulder buttons change, and up to two [buttons] at the bottom. [gameId] is the game selected on
 * the page.
 */
data class RetroPageBars(
    val route: String,
    val jump: RetroJump?,
    val buttons: List<Pair<InputButton, String>>,
    val gameId: Long? = null
)

/**
 * A page in the 16-bit console: its bars, the drifting pattern, and [content] on the pixel grid
 * between them. The content's height is what is left between the bars.
 */
@Composable
fun RetroPage(
    bars: RetroPageBars,
    skin: RetroSkin,
    onJump: (delta: Int) -> Unit,
    onPress: (InputButton) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxWithConstraintsScope.() -> Unit
) {
    val accent = rememberRetroAccent()
    val shown = rememberFadedSkin(skin)
    val leave = rememberRetroLeave()
    val pages = LocalAppPages.current
    val over = LocalRetroBarOver.current
    PixelGrid(modifier.background(shown.ground)) {
        CompositionLocalProvider(LocalRetroAccent provides accent) {
            val height = maxHeight.value.roundToInt()
            RetroBackdrop(shown, bars.gameId)
            BoxWithConstraints(
                Modifier
                    .offset(y = RETRO_TOP_BAR_HEIGHT.dp)
                    .fillMaxWidth()
                    .height((height - RETRO_TOP_BAR_HEIGHT - RETRO_BOTTOM_BAR_HEIGHT).dp)
                    .fadesInSteps(leave)
                    .observeTouchDown { over.release() },
                content = content
            )
            CompositionLocalProvider(LocalRetroBarOver provides RetroBarOver()) {
                RetroTopBar(
                    state = RetroBarState(
                        pages = pages.items.map { RetroBarPage(pageSprite(it.route), stringResource(it.labelRes)) },
                        current = pages.items.indexOfFirst { NavRing.routeMatches(it.route, bars.route) },
                        focused = over.slot,
                        clockName = stringResource(R.string.retro_top_bar_quick_panel),
                        jump = bars.jump
                    ),
                    skin = shown,
                    onTap = { tap ->
                        over.release()
                        pages.follow(tap, onJump)
                    },
                    modifier = Modifier.pixelDown { -(leave() * RETRO_TOP_BAR_HEIGHT).roundToInt() }
                )
            }
            Box(Modifier.align(Alignment.TopStart).pixelDown { height - ((1 - leave()) * RETRO_BOTTOM_BAR_HEIGHT).roundToInt() }) {
                RetroBottomBar(if (over.slot != null) barButtons() else bars.buttons, shown, onPress)
            }
        }
    }
}

@Composable
private fun barButtons(): List<Pair<InputButton, String>> = listOf(
    InputButton.A to stringResource(R.string.retro_home_action_open),
    InputButton.B to stringResource(R.string.retro_home_action_back)
)

private val retroPages = setOf(
    Screen.Home.route,
    Screen.Library.route,
    Screen.Music.route,
    Screen.Audiobooks.route,
    Screen.Audiobook.route
).map(NavRing::token)

/**
 * Whether the page at [route] draws the console's bars itself, as it does while the 16-bit look is on.
 */
fun isRetroPage(route: String?): Boolean =
    PixelLook.isOn && route != null && NavRing.token(route) in retroPages

private fun AppPages.follow(tap: RetroBarTap, onJump: (Int) -> Unit) {
    when (tap) {
        is RetroBarTap.Page -> items.getOrNull(tap.index)?.let { open(it.route) }
        RetroBarTap.Clock -> openQuickPanel()
        RetroBarTap.Previous -> onJump(-1)
        RetroBarTap.Next -> onJump(1)
    }
}

/**
 * The top bar's picture for the page at [route].
 */
fun pageSprite(route: String): PixelSprite = when (NavRing.token(route)) {
    NavRing.token(Screen.Home.route) -> PixelSprite.HOME
    NavRing.token(Screen.Social.route) -> PixelSprite.FRIENDS
    NavRing.token(Screen.QuayPass.route) -> PixelSprite.PIN
    NavRing.token(Screen.Collections.route) -> PixelSprite.STACK
    NavRing.token(Screen.Library.route) -> PixelSprite.BOOKS
    NavRing.token(Screen.MediaLibrary.route) -> PixelSprite.TV
    NavRing.token(Screen.Music.route) -> PixelSprite.NOTE
    NavRing.token(Screen.Audiobooks.route) -> PixelSprite.OPEN_BOOK
    NavRing.token(Screen.Downloads.route) -> PixelSprite.TRAY
    NavRing.token(Screen.SyncMonitor.route) -> PixelSprite.CYCLE
    NavRing.token(Screen.SaveSync.route) -> PixelSprite.FLOPPY
    NavRing.token(Screen.Running.route) -> PixelSprite.RESUME
    NavRing.token(Screen.Settings.route) -> PixelSprite.GEAR
    else -> PixelSprite.APPS
}
