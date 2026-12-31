package com.nendo.argosy.ui.screens.home.retro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.wallpaper.LockScreenText
import com.nendo.argosy.ui.components.formatPlayTime
import com.nendo.argosy.ui.retro.LocalPixelLines
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelLine
import com.nendo.argosy.ui.retro.PixelLines
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.RetroSkin
import com.nendo.argosy.ui.retro.pixelRect
import com.nendo.argosy.ui.retro.pixelRound
import com.nendo.argosy.ui.retro.pixelWidth
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.screens.home.HomeRowItem

const val RETRO_TITLE_HEIGHT = 48

private const val WIDEST = 504
private const val MARGIN = 20
private const val WINDOW_HEIGHT = 35
private const val PAD = 7
private const val FACTS_TOP = 39
private const val FACT_GAP = "  ·  "
private const val PERCENT = 100

/**
 * The focused game's name in a window, with a line of facts under it. [facts] may be blank.
 */
@Composable
fun RetroTitle(title: String, facts: String, skin: RetroSkin, modifier: Modifier = Modifier) {
    val lines = LocalPixelLines.current
    val ink = LocalRetroAccent.current.ink
    Canvas(modifier.fillMaxWidth().height(RETRO_TITLE_HEIGHT.dp).graphicsLayer()) {
        val width = minOf(WIDEST, pixelWidth - 2 * MARGIN)
        val left = (pixelWidth - width) / 2
        pixelRound(left + 2, 2, width, WINDOW_HEIGHT, 4, RetroColors.well)
        pixelRound(left, 0, width, WINDOW_HEIGHT, 4, skin.ink)
        pixelRound(left + 1, 1, width - 2, WINDOW_HEIGHT - 2, 4, RetroColors.paper)
        pixelRect(left + 4, 30, width - 8, 2, RetroColors.paperLow)
        val split = LockScreenText.splitTitle(title)
        val name = nameLine(lines, split.name, width - 2 * PAD)
        if (split.series != null) {
            val series = lines.fitting(split.series, PixelFont.LABEL, width - 2 * PAD)
            series.drawTo(this, (pixelWidth - series.width) / 2, 2, RetroColors.paperSeries)
        }
        val drop = if (split.series != null) 12 else 8
        name.drawTo(this, (pixelWidth - name.width) / 2, if (name.isSmall) drop + 3 else drop, RetroColors.paperInk)
        val line = lines.fitting(facts, PixelFont.LABEL, pixelWidth - 2 * MARGIN)
        line.drawShadowed(this, (pixelWidth - line.width) / 2, FACTS_TOP, ink.text)
    }
}

private val PixelLine.isSmall: Boolean get() = font != PixelFont.HEADLINE

private fun nameLine(lines: PixelLines, name: String, width: Int): PixelLine =
    lines.line(name, PixelFont.HEADLINE).takeIf { it.width <= width } ?: lines.fitting(name, PixelFont.BODY, width)

@Composable
fun retroFacts(item: HomeRowItem, indicator: GameDownloadIndicator): String = when (item) {
    is HomeRowItem.Game -> listOfNotNull(
        item.game.platformDisplayName,
        item.game.releaseYear?.toString(),
        stateFact(item.game, indicator)
    ).joinToString(FACT_GAP)
    is HomeRowItem.Media -> item.media.subtitle.orEmpty()
    is HomeRowItem.ViewAll, is HomeRowItem.Section -> ""
}

@Composable
private fun stateFact(game: HomeGameUi, indicator: GameDownloadIndicator): String {
    val percent = (indicator.progress * PERCENT).toInt()
    return when {
        game.isDownloaded && game.playTimeMinutes > 0 ->
            stringResource(R.string.retro_home_fact_played, formatPlayTime(LocalContext.current, game.playTimeMinutes))
        game.isDownloaded || game.needsInstall -> stringResource(R.string.retro_home_fact_not_played)
        indicator.isPaused -> stringResource(R.string.retro_home_fact_paused, percent)
        indicator.isDownloading || indicator.isExtracting -> stringResource(R.string.retro_home_fact_downloading, percent)
        indicator.isQueued -> stringResource(R.string.retro_home_fact_queued)
        else -> stringResource(R.string.retro_home_fact_not_downloaded)
    }
}
