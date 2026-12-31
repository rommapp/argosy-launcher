package com.nendo.argosy.ui.screens.home.retro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.input.LocalHintTapDispatch
import com.nendo.argosy.ui.navigation.LocalAppPages
import com.nendo.argosy.ui.navigation.NavRing
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.PIXEL_GRID_HEIGHT
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelGrid
import com.nendo.argosy.ui.retro.PixelSprite
import com.nendo.argosy.ui.retro.PixelText
import com.nendo.argosy.ui.retro.RETRO_BOTTOM_BAR_HEIGHT
import com.nendo.argosy.ui.retro.RetroBackdrop
import com.nendo.argosy.ui.retro.RetroBarPage
import com.nendo.argosy.ui.retro.RetroBarState
import com.nendo.argosy.ui.retro.RetroBarTap
import com.nendo.argosy.ui.retro.RetroBottomBar
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.RetroJump
import com.nendo.argosy.ui.retro.RetroSkin
import com.nendo.argosy.ui.retro.RetroTopBar
import com.nendo.argosy.ui.retro.pixelAligned
import com.nendo.argosy.ui.retro.rememberFadedSkin
import com.nendo.argosy.ui.retro.rememberRetroAccent
import com.nendo.argosy.ui.retro.retroSkinFor
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.HomeRow
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.screens.home.HomeUiState
import com.nendo.argosy.ui.screens.home.carousel.CarouselFocusRow
import com.nendo.argosy.ui.screens.home.carousel.carouselSectionLabel
import com.nendo.argosy.ui.screens.home.homeRowFallback
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private const val STRIP_TOP = 36
private const val TITLE_TOP = 56
private const val CARDS_CENTER = 191
private const val LIST_TOP = 275
private const val HINTS_TOP = 306
private const val MEDIA_SKIN = "media"
private const val LONGEST_PLATFORM = 17
private const val LOADING_SHOWS_AFTER_MS = 400L

/**
 * What touch does on the 16-bit Home.
 */
data class RetroHomeActions(
    val onSection: (Int) -> Unit,
    val onTap: (Int) -> Unit,
    val onHold: (Int) -> Unit,
    val onSwipe: (delta: Int) -> Unit,
    val onJump: (delta: Int) -> Unit,
    val onCoverFailed: (gameId: Long, path: String) -> Unit
)

/**
 * The 16-bit Home: the console's bars, the platforms, and one row of games.
 */
@Composable
fun RetroHomeSurface(
    uiState: HomeUiState,
    input: RetroHomeInput,
    bar: RetroBarFocus,
    indicatorFor: (HomeRowItem) -> GameDownloadIndicator,
    actions: RetroHomeActions,
    modifier: Modifier = Modifier
) {
    val accent = rememberRetroAccent()
    val slot by bar.slot.collectAsState()
    val skin = rememberFadedSkin(retroSkinFor(uiState.skinSlug))
    val press: (InputButton) -> Unit = LocalHintTapDispatch.current ?: {}
    PixelGrid(modifier.background(skin.ground)) {
        CompositionLocalProvider(LocalRetroAccent provides accent) {
            val spare = maxHeight.value.roundToInt() - PIXEL_GRID_HEIGHT
            val covers = rememberRetroCovers(uiState.repairedCoverPaths, actions.onCoverFailed)
            RetroBackdrop(skin)
            Games(uiState, covers, slot == null, input.triggersJump(), indicatorFor, actions, skin)
            RetroSectionStrip(
                sections = retroSections(uiState),
                current = uiState.availableRows.indexOf(uiState.currentRow).coerceAtLeast(0),
                focused = uiState.carouselRow == CarouselFocusRow.SECTIONS && slot == null,
                onSelect = actions.onSection,
                modifier = Modifier.offset(y = STRIP_TOP.dp)
            )
            RetroTopBar(
                state = barState(uiState, slot, input),
                skin = skin,
                onTap = { tap ->
                    when (tap) {
                        is RetroBarTap.Page -> input.openSlot(tap.index)
                        RetroBarTap.Clock -> input.openSlot(Int.MAX_VALUE)
                        RetroBarTap.Previous -> actions.onSectionStep(uiState, -1)
                        RetroBarTap.Next -> actions.onSectionStep(uiState, 1)
                    }
                }
            )
            RetroBottomBar(
                hints = retroHomeButtons(uiState, slot != null, uiState.focusedItem?.let(indicatorFor) ?: GameDownloadIndicator.NONE),
                skin = skin,
                onPress = press,
                modifier = Modifier.offset(y = (PIXEL_GRID_HEIGHT + spare - RETRO_BOTTOM_BAR_HEIGHT).dp)
            )
        }
    }
}

private fun RetroHomeActions.onSectionStep(uiState: HomeUiState, delta: Int) {
    val rows = uiState.availableRows
    if (rows.isNotEmpty()) onSection((rows.indexOf(uiState.currentRow) + delta).mod(rows.size))
}

@Composable
private fun BoxWithConstraintsScope.Games(
    uiState: HomeUiState,
    covers: RetroCovers,
    active: Boolean,
    triggersJump: Boolean,
    indicatorFor: (HomeRowItem) -> GameDownloadIndicator,
    actions: RetroHomeActions,
    skin: RetroSkin
) {
    val width = maxWidth.value.roundToInt()
    val spare = maxHeight.value.roundToInt() - PIXEL_GRID_HEIGHT
    val drop = spare.coerceAtLeast(0) / 2
    val squeeze = spare.coerceAtMost(0)
    val items = uiState.currentItems
    val focused = uiState.focusedItem
    if (items.isEmpty() || focused == null || homeRowFallback(uiState) != null) {
        EmptyRow(uiState)
        return
    }
    val onSections = uiState.carouselRow == CarouselFocusRow.SECTIONS
    val cards = RetroCards(
        items = items,
        focusedIndex = uiState.focusedGameIndex,
        active = active && !onSections && !uiState.appBarFocused
    )
    val position = rememberRetroRowPosition(cards.focusedIndex, items.size, cards.loops, key = uiState.currentRow)
    RetroCoversEffect(covers, items, cards.focusedIndex, cards.around(width), indicatorFor)
    val groups = remember(uiState.currentRow, items) { retroGroups(uiState) }
    RetroCardRow(cards, position, covers, CARDS_CENTER + drop + squeeze / 2, skin, actions)
    RetroTitle(titleOf(focused), retroFacts(focused, indicatorFor(focused)), skin, Modifier.offset(y = (TITLE_TOP + drop).dp))
    RetroTinyList(cards, groups, position, covers, skin, actions, Modifier.offset(y = (LIST_TOP + drop + squeeze).dp))
    RetroHintLine(
        hints = listOfNotNull(
            RetroHint(
                listOf(InputButton.DPAD_UP),
                stringResource(if (onSections) R.string.retro_home_hint_menu else R.string.retro_home_hint_platforms)
            ).takeIf { active },
            RetroHint(listOf(InputButton.LT, InputButton.RT), stringResource(R.string.retro_home_hint_jump))
                .takeIf { groups.isNotEmpty() && triggersJump }
        ),
        onPress = LocalHintTapDispatch.current ?: {},
        modifier = Modifier.offset(y = (HINTS_TOP + drop + squeeze).dp)
    )
}

private fun titleOf(item: HomeRowItem): String = when (item) {
    is HomeRowItem.Game -> item.game.title
    is HomeRowItem.Media -> item.media.title
    is HomeRowItem.ViewAll, is HomeRowItem.Section -> ""
}

@Composable
private fun EmptyRow(uiState: HomeUiState) {
    val loading = uiState.isPlatformRowLoading || uiState.isMediaRowLoading
    var takesLong by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(LOADING_SHOWS_AFTER_MS)
        takesLong = true
    }
    if (loading && !takesLong) return
    val text = when {
        loading -> R.string.retro_home_loading
        uiState.isMediaRow -> R.string.retro_home_empty_media
        else -> R.string.retro_home_empty
    }
    Box(Modifier.fillMaxSize(), contentAlignment = pixelAligned(Alignment.Center)) {
        PixelText(stringResource(text), PixelFont.BODY, RetroColors.white, shadow = true)
    }
}

private val HomeUiState.skinSlug: String?
    get() = when {
        isMediaRow || focusedMedia != null -> MEDIA_SKIN
        else -> focusedGame?.platformSlug ?: currentPlatform?.slug
    }

@Composable
private fun retroSections(uiState: HomeUiState): List<RetroSection> = uiState.availableRows.map { row ->
    val platform = (row as? HomeRow.Platform)?.let { uiState.platforms.getOrNull(it.index) }
    if (platform != null) {
        val name = platform.displayName.takeIf { it.length <= LONGEST_PLATFORM } ?: uiState.carouselSectionLabel(row)
        RetroSection(name, platform.slug)
    } else {
        val key = uiState.sectionKeyOf(row)
        val name = (key?.theme?.labelRes ?: key?.media?.labelRes)?.let { stringResource(it) }
        RetroSection(name ?: uiState.carouselSectionLabel(row), null)
    }
}

@Composable
private fun barState(uiState: HomeUiState, slot: Int?, input: RetroHomeInput): RetroBarState {
    val pages = LocalAppPages.current
    val names = pages.items.map { RetroBarPage(iconFor(it.route), stringResource(it.labelRes)) }
    val section = retroSections(uiState).getOrNull(uiState.availableRows.indexOf(uiState.currentRow))
    val shoulders = if (input.triggersJump()) "L" to "R" else "LT" to "RT"
    return RetroBarState(
        pages = names,
        current = pages.homeIndex,
        focused = slot,
        clockName = stringResource(R.string.retro_top_bar_quick_panel),
        jump = section?.let { RetroJump(it.name, shoulders.first, shoulders.second) }
    )
}

private fun iconFor(route: String): PixelSprite = when (NavRing.token(route)) {
    NavRing.token(Screen.Home.route) -> PixelSprite.HOME
    NavRing.token(Screen.Social.route) -> PixelSprite.FRIENDS
    NavRing.token(Screen.QuayPass.route) -> PixelSprite.PIN
    NavRing.token(Screen.Collections.route) -> PixelSprite.STACK
    NavRing.token(Screen.Library.route) -> PixelSprite.BOOKS
    NavRing.token(Screen.MediaLibrary.route) -> PixelSprite.TV
    NavRing.token(Screen.Music.route) -> PixelSprite.NOTE
    NavRing.token(Screen.Downloads.route) -> PixelSprite.TRAY
    NavRing.token(Screen.SyncMonitor.route) -> PixelSprite.CYCLE
    NavRing.token(Screen.SaveSync.route) -> PixelSprite.FLOPPY
    NavRing.token(Screen.Running.route) -> PixelSprite.RESUME
    NavRing.token(Screen.Settings.route) -> PixelSprite.GEAR
    else -> PixelSprite.APPS
}
