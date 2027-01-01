package com.nendo.argosy.ui.screens.library.retro

import android.text.format.Formatter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.PlayerCount
import com.nendo.argosy.ui.common.GameListDetails
import com.nendo.argosy.ui.common.LocalRunningGames
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.formatPlayTime
import com.nendo.argosy.ui.gamesview.GamesViewDetails
import com.nendo.argosy.ui.input.LocalHintTapDispatch
import com.nendo.argosy.ui.retro.LocalPixelLines
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelMark
import com.nendo.argosy.ui.retro.PixelSprite
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.SpriteInk
import com.nendo.argosy.ui.retro.pixelMark
import com.nendo.argosy.ui.retro.pixelSprite
import com.nendo.argosy.ui.retro.pixelWidth
import com.nendo.argosy.ui.retro.retroGauge
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.retro.RetroHint
import com.nendo.argosy.ui.screens.home.retro.RetroHintLine
import com.nendo.argosy.ui.screens.library.LibraryGameUi
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import kotlin.math.roundToInt

private const val LEFT = 14
private const val RIGHT = 12
private const val FIRST_LINE = 5
private const val LINE = 15
private const val STARS = 5
private const val STAR_PITCH = 10
private const val STAR_TOP = 9
private const val POINTS_PER_STAR = 20
private const val HEART_ROOM = 14
private const val GAUGE_WIDTH = 92
private const val GAUGE_TOP = 37
private const val CUP_ROOM = 16
private const val PERCENT = 100
private const val HINT_TOP = 38
private const val HINT_WIDTH = 160

private class StateLine(val text: String, val color: Color)

/**
 * The game under the cursor in the bottom window. [showsPlatform] names its console too.
 */
@Composable
fun RetroGameInfo(
    game: LibraryGameUi,
    details: GamesViewDetails?,
    showsPlatform: Boolean,
    indicatorFor: (Long) -> GameDownloadIndicator,
    modifier: Modifier = Modifier
) {
    val lines = LocalPixelLines.current
    val accent = LocalRetroAccent.current
    val theme = LocalArgosyTheme.current
    val indicator by remember(game.id, indicatorFor) { derivedStateOf { indicatorFor(game.id) } }
    val list = game.listDetails
    val facts = gameFacts(game, details, showsPlatform)
    val state = stateLine(game, details?.sizeBytes, indicator)
    Canvas(modifier) {
        val right = pixelWidth - RIGHT
        val starsLeft = if (list.rating != null) right - STARS * STAR_PITCH else right
        val titleEnd = if (game.isFavorite) starsLeft - HEART_ROOM else starsLeft
        val gaugeLeft = right - GAUGE_WIDTH
        val stateEnd = if (list.achievementCount > 0) gaugeLeft - CUP_ROOM else right
        lines.fitting(game.title, PixelFont.BODY, titleEnd - LEFT - 4).drawShadowed(this, LEFT, FIRST_LINE, theme.textPrimary)
        lines.fitting(facts, PixelFont.BODY, right - LEFT).drawShadowed(this, LEFT, FIRST_LINE + LINE, theme.textSecondary)
        lines.fitting(state.text, PixelFont.BODY, stateEnd - LEFT - 4).drawShadowed(this, LEFT, FIRST_LINE + 2 * LINE, state.color)
        if (game.isFavorite) pixelMark(PixelMark.HEART, titleEnd + 4, STAR_TOP, accent.ink.low)
        list.rating?.let { stars(it, starsLeft, accent.ink.signal, theme.surfaceOverlay) }
        if (list.achievementCount > 0) {
            pixelSprite(PixelSprite.CUP, gaugeLeft - CUP_ROOM, GAUGE_TOP, SpriteInk(accent = accent.block))
            val share = list.earnedAchievementCount / list.achievementCount.toFloat()
            retroGauge(gaugeLeft, GAUGE_TOP, GAUGE_WIDTH, share, RetroColors.signalLight, RetroColors.signal)
        }
    }
}

private fun DrawScope.stars(rating: Float, left: Int, lit: Color, unlit: Color) {
    val count = (rating / POINTS_PER_STAR).roundToInt()
    repeat(STARS) { pixelMark(PixelMark.STAR, left + it * STAR_PITCH, STAR_TOP, if (it < count) lit else unlit) }
}

@Composable
private fun gameFacts(game: LibraryGameUi, details: GamesViewDetails?, showsPlatform: Boolean): String {
    val list: GameListDetails = game.listDetails
    val players = PlayerCount.parse(details?.players)?.max
    return listOfNotNull(
        game.platformDisplayName.takeIf { showsPlatform && it.isNotBlank() },
        list.releaseYear?.toString(),
        players?.let { pluralStringResource(R.plurals.retro_library_players, it, it) },
        if (list.playTimeMinutes > 0) {
            stringResource(R.string.retro_home_fact_played, formatPlayTime(LocalContext.current, list.playTimeMinutes))
        } else {
            stringResource(R.string.retro_home_fact_not_played)
        },
        list.genre
    ).joinToString(stringResource(R.string.gamesview_fact_separator))
}

@Composable
private fun stateLine(game: LibraryGameUi, sizeBytes: Long?, indicator: GameDownloadIndicator): StateLine {
    val theme = LocalArgosyTheme.current
    val percent = (indicator.progress * PERCENT).toInt()
    return when {
        LocalRunningGames.current.isRunning(game.id) ->
            StateLine(stringResource(R.string.gamesview_pane_running), theme.statusGood)
        indicator.isPaused -> StateLine(stringResource(R.string.retro_home_fact_paused, percent), theme.statusInfo)
        indicator.isQueued -> StateLine(stringResource(R.string.retro_home_fact_queued), theme.statusInfo)
        indicator.isConverting -> StateLine(stringResource(R.string.retro_home_fact_converting), theme.statusInfo)
        indicator.isShown -> StateLine(stringResource(R.string.retro_home_fact_downloading, percent), theme.statusInfo)
        game.isDownloaded -> StateLine(withSize(R.string.gamesview_pane_downloaded, sizeBytes), theme.statusGood)
        game.needsInstall -> StateLine(stringResource(R.string.retro_library_ready_to_install), theme.statusInfo)
        else -> StateLine(withSize(R.string.retro_home_fact_not_downloaded, sizeBytes), theme.textFaint)
    }
}

@Composable
private fun withSize(state: Int, sizeBytes: Long?): String {
    val size = sizeBytes?.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(LocalContext.current, it) }
    return listOfNotNull(stringResource(state), size).joinToString(stringResource(R.string.gamesview_fact_separator))
}

/**
 * The console under the hand in the bottom window: its whole [name], what it holds, and a button
 * that has no room at the bottom of the page.
 */
@Composable
fun RetroConsoleInfo(name: String, countText: String, hint: Pair<InputButton, String>?, modifier: Modifier = Modifier) {
    val lines = LocalPixelLines.current
    val ink = LocalRetroAccent.current.ink
    val press: (InputButton) -> Unit = LocalHintTapDispatch.current ?: {}
    Box(modifier) {
        Canvas(Modifier.matchParentSize()) {
            val room = pixelWidth - LEFT - RIGHT
            lines.fitting(name, PixelFont.BODY, room).drawShadowed(this, LEFT, FIRST_LINE, ink.signal)
            lines.fitting(countText, PixelFont.BODY, room).drawShadowed(this, LEFT, FIRST_LINE + LINE, ink.text)
        }
        if (hint != null) {
            RetroHintLine(
                hints = listOf(RetroHint(listOf(hint.first), hint.second)),
                onPress = press,
                modifier = Modifier.offset(LEFT.dp, HINT_TOP.dp).width(HINT_WIDTH.dp),
                alignment = Alignment.Start
            )
        }
    }
}
