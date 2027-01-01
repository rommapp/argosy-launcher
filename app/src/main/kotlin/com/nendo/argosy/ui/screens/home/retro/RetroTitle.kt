package com.nendo.argosy.ui.screens.home.retro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.formatPlayTime
import com.nendo.argosy.ui.retro.LocalPixelLines
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.RetroSkin
import com.nendo.argosy.ui.retro.fadedTo
import com.nendo.argosy.ui.retro.pixelWidth
import com.nendo.argosy.ui.retro.titlePlate
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.screens.home.HomeRowItem

const val RETRO_TITLE_HEIGHT = 48

private const val MARGIN = 20
private const val FACTS_TOP = 39
private const val FACT_GAP = "  ·  "
private const val PERCENT = 100

/**
 * The focused game's name on its plate, with a line of facts under it. [facts] may be blank. The
 * facts go away and the plate closes in on the name as [leave] goes to 1 for a starting game.
 */
@Composable
fun RetroTitle(title: String, facts: String, skin: RetroSkin, leave: () -> Float, modifier: Modifier = Modifier) {
    val lines = LocalPixelLines.current
    val ink = LocalRetroAccent.current.ink
    Canvas(modifier.fillMaxWidth().height(RETRO_TITLE_HEIGHT.dp).graphicsLayer()) {
        val left = leave()
        titlePlate(title, 0, lines, lerp(skin.ink, RetroColors.well, left), hug = left)
        fadedTo(1 - left) {
            val line = lines.fitting(facts, PixelFont.LABEL, pixelWidth - 2 * MARGIN)
            line.drawShadowed(this, (pixelWidth - line.width) / 2, FACTS_TOP, ink.text)
        }
    }
}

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
        indicator.isConverting -> stringResource(R.string.retro_home_fact_converting)
        indicator.isDownloading || indicator.isExtracting -> stringResource(R.string.retro_home_fact_downloading, percent)
        indicator.isQueued -> stringResource(R.string.retro_home_fact_queued)
        else -> stringResource(R.string.retro_home_fact_not_downloaded)
    }
}
