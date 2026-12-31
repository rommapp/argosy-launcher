package com.nendo.argosy.ui.screens.library.retro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.gamesview.GamesViewHeaderFilters
import com.nendo.argosy.ui.gamesview.GamesViewRegion
import com.nendo.argosy.ui.retro.LocalPixelLines
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelLine
import com.nendo.argosy.ui.retro.PixelLines
import com.nendo.argosy.ui.retro.PixelMark
import com.nendo.argosy.ui.retro.RetroAccent
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.pixelMark
import com.nendo.argosy.ui.retro.pixelRound
import com.nendo.argosy.ui.retro.pixelWidth
import com.nendo.argosy.ui.retro.rememberRetroPulse
import com.nendo.argosy.ui.screens.library.LibraryUiState
import com.nendo.argosy.ui.screens.library.headerChips
import com.nendo.argosy.ui.screens.library.landingCountLine
import com.nendo.argosy.ui.screens.library.librarySetFacts
import com.nendo.argosy.ui.screens.library.librarySetName
import com.nendo.argosy.ui.theme.LocalArgosyTheme

private const val PAD = 6
private const val BUTTON_GAP = 4
private const val LABEL_TOP = 4
private const val SWITCH_ROOM = 13
private const val SWITCH_TOP = 6
private const val BACK_WIDTH = 16
private const val WIDEST_LABEL = 84
private const val NARROWEST_FACTS = 40

/**
 * One button of the header. [isOn] while a search or a filter it opened is in effect.
 */
data class RetroHeaderButton(val region: GamesViewRegion, val label: String, val isOn: Boolean = false)

/**
 * The strip above the windows: the set of games with its [facts], and the buttons at its end. The
 * name opens the list of sets while [hasSwitcher], and an arrow before it goes back while [hasBack].
 */
data class RetroHeaderUi(
    val title: String,
    val facts: String,
    val buttons: List<RetroHeaderButton>,
    val focused: GamesViewRegion?,
    val hasSwitcher: Boolean,
    val hasBack: Boolean
)

@Composable
fun retroHeaderUi(uiState: LibraryUiState, hasBack: Boolean): RetroHeaderUi {
    val filterButtons = filterButtons(uiState.activeFilters.headerFilters)
    if (uiState.isPlatformGrid) {
        return RetroHeaderUi(
            title = stringResource(R.string.library_landing_screen_title),
            facts = landingCountLine(uiState.platformCellCount, uiState.mediaCellCount),
            buttons = filterButtons,
            focused = uiState.landingHeaderStop,
            hasSwitcher = false,
            hasBack = false
        )
    }
    val facts = listOf(librarySetFacts(uiState)) + uiState.activeFilters.headerChips()
    return RetroHeaderUi(
        title = librarySetName(uiState),
        facts = facts.joinToString(stringResource(R.string.gamesview_fact_separator)),
        buttons = filterButtons + RetroHeaderButton(GamesViewRegion.VIEW_BUTTON, stringResource(R.string.gamesview_view_button)),
        focused = uiState.gamesFocus.region,
        hasSwitcher = uiState.platforms.isNotEmpty(),
        hasBack = hasBack
    )
}

@Composable
private fun filterButtons(filters: GamesViewHeaderFilters): List<RetroHeaderButton> {
    val term = filters.searchTerm.trim()
    val filter = stringResource(R.string.gamesview_header_filter)
    return listOf(
        RetroHeaderButton(
            region = GamesViewRegion.SEARCH_BUTTON,
            label = term.ifEmpty { stringResource(R.string.gamesview_header_search) },
            isOn = term.isNotEmpty()
        ),
        RetroHeaderButton(
            region = GamesViewRegion.FILTER_BUTTON,
            label = if (filters.activeCount > 0) "$filter ${filters.activeCount}" else filter,
            isOn = filters.activeCount > 0
        )
    )
}

private class PlacedButton(val button: RetroHeaderButton, val label: PixelLine, val left: Int) {
    val width: Int = label.width + 2 * PAD
}

private class HeaderLayout(ui: RetroHeaderUi, width: Int, lines: PixelLines) {
    val buttons: List<PlacedButton> = buildList {
        var right = width
        ui.buttons.asReversed().forEach { button ->
            val label = lines.fitting(button.label, PixelFont.LABEL, WIDEST_LABEL)
            val placed = PlacedButton(button, label, right - label.width - 2 * PAD)
            add(placed)
            right = placed.left - BUTTON_GAP
        }
    }
    private val end = (buttons.lastOrNull()?.left ?: width) - BUTTON_GAP
    private val switchRoom = if (ui.hasSwitcher) SWITCH_ROOM else 0
    val titleLeft: Int = if (ui.hasBack) BACK_WIDTH + BUTTON_GAP else 0
    val title: PixelLine = lines.fitting(ui.title, PixelFont.BODY, end - titleLeft - 2 * PAD - switchRoom)
    val titleWidth: Int = title.width + 2 * PAD + switchRoom
    val factsLeft: Int = titleLeft + titleWidth + PAD
    val facts: PixelLine? = (end - factsLeft).takeIf { it >= NARROWEST_FACTS }
        ?.let { lines.fitting(ui.facts, PixelFont.LABEL, it) }

    fun isBack(x: Int): Boolean = titleLeft > 0 && x < titleLeft

    fun regionAt(x: Int): GamesViewRegion? =
        buttons.firstOrNull { x >= it.left && x < it.left + it.width }?.button?.region
            ?: GamesViewRegion.SWITCHER.takeIf { x >= titleLeft && x < titleLeft + titleWidth }
}

/**
 * The strip above the windows, [width] grid pixels wide.
 */
@Composable
fun RetroLibraryHeader(
    ui: RetroHeaderUi,
    width: Int,
    onPress: (GamesViewRegion) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = LocalRetroAccent.current
    val lines = LocalPixelLines.current
    val factsColor = LocalArgosyTheme.current.textSecondary
    val pulse = rememberRetroPulse(accent, active = ui.focused != null && ui.focused != GamesViewRegion.GAMES)
    val layout = remember(ui, width, lines) { HeaderLayout(ui, width, lines) }
    val currentOnPress by rememberUpdatedState(onPress)
    val currentOnBack by rememberUpdatedState(onBack)
    Canvas(
        modifier.pointerInput(layout) {
            detectTapGestures { at ->
                val x = (at.x / density).toInt()
                if (layout.isBack(x)) currentOnBack() else layout.regionAt(x)?.let(currentOnPress)
            }
        }
    ) {
        pixelRound(0, 0, pixelWidth, HEADER_HEIGHT, 3, accent.ink.strip)
        if (ui.hasBack) {
            box(0, BACK_WIDTH, null, accent)
            pixelMark(PixelMark.LEFT, PAD, LABEL_TOP, RetroColors.white)
        }
        val onTitle = ui.focused == GamesViewRegion.SWITCHER
        val boxed = onTitle || ui.hasSwitcher
        if (boxed) box(layout.titleLeft, layout.titleWidth, if (onTitle) pulse() else null, accent)
        layout.title.drawShadowed(this, layout.titleLeft + PAD, 0, if (boxed) RetroColors.white else accent.ink.text)
        if (ui.hasSwitcher) {
            pixelMark(PixelMark.DOWN, layout.titleLeft + layout.titleWidth - SWITCH_ROOM, SWITCH_TOP, RetroColors.signal)
        }
        layout.facts?.drawShadowed(this, layout.factsLeft, LABEL_TOP, factsColor)
        layout.buttons.forEach { placed ->
            val isFocused = placed.button.region == ui.focused
            box(placed.left, placed.width, if (isFocused) pulse() else null, accent)
            val ink = if (placed.button.isOn) RetroColors.signal else RetroColors.white
            placed.label.drawShadowed(this, placed.left + PAD, LABEL_TOP, ink)
        }
    }
}

private fun DrawScope.box(left: Int, width: Int, ring: Color?, accent: RetroAccent) {
    pixelRound(left, 0, width, HEADER_HEIGHT, 3, ring ?: RetroColors.ink)
    val inset = if (ring != null) 2 else 1
    val face = if (ring != null) accent.button else accent.well
    pixelRound(left + inset, inset, width - 2 * inset, HEADER_HEIGHT - 2 * inset, 3, face)
}
