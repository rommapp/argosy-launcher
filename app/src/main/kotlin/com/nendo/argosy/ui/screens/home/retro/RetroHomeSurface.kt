package com.nendo.argosy.ui.screens.home.retro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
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
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.retro.indexOf
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelGrid
import com.nendo.argosy.ui.retro.PixelText
import com.nendo.argosy.ui.retro.RETRO_BOTTOM_BAR_HEIGHT
import com.nendo.argosy.ui.retro.RETRO_TOP_BAR_HEIGHT
import com.nendo.argosy.ui.retro.ReportConsole
import com.nendo.argosy.ui.retro.RetroBackdrop
import com.nendo.argosy.ui.retro.RetroBarPage
import com.nendo.argosy.ui.retro.RetroBarState
import com.nendo.argosy.ui.retro.RetroBarTap
import com.nendo.argosy.ui.retro.RetroBottomBar
import com.nendo.argosy.ui.retro.RetroJump
import com.nendo.argosy.ui.retro.RetroSkin
import com.nendo.argosy.ui.retro.RetroLaunchScene
import com.nendo.argosy.ui.retro.RetroLaunchSpot
import com.nendo.argosy.ui.retro.RetroTopBar
import com.nendo.argosy.ui.retro.pageSprite
import com.nendo.argosy.ui.retro.pixelAligned
import com.nendo.argosy.ui.retro.pixelDown
import com.nendo.argosy.ui.retro.rememberRetroLeave
import com.nendo.argosy.ui.retro.PatternGame
import com.nendo.argosy.ui.retro.rememberFadedSkin
import com.nendo.argosy.ui.retro.rememberPageSkin
import com.nendo.argosy.ui.retro.rememberRetroAccent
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
private const val HEAD_LEAVE = 120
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
    val onCoverFailed: (gameId: Long, path: String) -> Unit,
    val onDrawerTap: (Int) -> Unit,
    val onCountSaves: (gameIds: List<Long>) -> Unit
)

/**
 * What the row under the platforms and the bar under it need beside Home's own state. The bar
 * [holdsDock] on the screen that has the app dock.
 */
class RetroRowState(
    val drawer: RetroDrawer?,
    val saveCounts: Map<Long, Int>,
    val hasFocus: Boolean,
    val triggersJump: Boolean,
    val holdsDock: Boolean = false,
    val indicatorFor: (HomeRowItem) -> GameDownloadIndicator
)

/**
 * The 16-bit Home: the console's bars, the platforms, and one row of games.
 */
@Composable
fun RetroHomeSurface(
    uiState: HomeUiState,
    input: RetroHomeInput,
    slot: Int?,
    row: RetroRowState,
    buttons: List<Pair<InputButton, String>>,
    actions: RetroHomeActions,
    modifier: Modifier = Modifier
) {
    val accent = rememberRetroAccent()
    val motion = rememberRetroDrawerMotion(row.drawer)
    val leave = rememberRetroLeave()
    val skin = rememberFadedSkin(rememberPageSkin(uiState.skinSlug, uiState.patternGame))
    ReportConsole(uiState.skinSlug)
    val press: (InputButton) -> Unit = LocalHintTapDispatch.current ?: {}
    PixelGrid(modifier.background(skin.ground)) {
        CompositionLocalProvider(LocalRetroAccent provides accent) {
            val height = maxHeight.value.roundToInt()
            val stripLift = RetroHomeSpots(height).titleLift
            val lift = { (motion.lift.value * stripLift + leave() * HEAD_LEAVE).roundToInt() }
            val covers = rememberRetroCovers(uiState.repairedCoverPaths, actions.onCoverFailed)
            val gameId = (uiState.focusedItem as? HomeRowItem.Game)?.game?.id
            RetroBackdrop(skin, gameId)
            RetroLaunchScene(gameId, leave)
            Games(uiState, row, RetroHomeMotion(motion, leave), covers, actions, skin)
            RetroSectionStrip(
                sections = retroSections(uiState),
                current = uiState.availableRows.indexOf(uiState.currentRow).coerceAtLeast(0),
                focused = uiState.carouselRow == CarouselFocusRow.SECTIONS && slot == null,
                onSelect = actions.onSection,
                modifier = Modifier.pixelDown { STRIP_TOP - lift() }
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
                },
                modifier = Modifier.pixelDown { -(leave() * RETRO_TOP_BAR_HEIGHT).roundToInt() }
            )
            RetroBottomBar(
                hints = buttons,
                skin = skin,
                onPress = press,
                dockApps = uiState.homeApps.size.takeIf { row.holdsDock },
                modifier = Modifier.pixelDown { height - ((1 - leave()) * RETRO_BOTTOM_BAR_HEIGHT).roundToInt() }
            )
        }
    }
}

private fun RetroHomeActions.onSectionStep(uiState: HomeUiState, delta: Int) {
    val rows = uiState.availableRows
    if (rows.isNotEmpty()) onSection((rows.indexOf(uiState.currentRow) + delta).mod(rows.size))
}

private class RetroHomeMotion(val drawer: RetroDrawerMotion, val leave: () -> Float)

@Composable
private fun BoxWithConstraintsScope.Games(
    uiState: HomeUiState,
    row: RetroRowState,
    moves: RetroHomeMotion,
    covers: RetroCovers,
    actions: RetroHomeActions,
    skin: RetroSkin
) {
    val motion = moves.drawer
    val leave = moves.leave
    val width = maxWidth.value.roundToInt()
    val height = maxHeight.value.roundToInt()
    val spots = remember(height) { RetroHomeSpots(height) }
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
        active = row.hasFocus && !onSections && !uiState.appBarFocused,
        saveCounts = row.saveCounts
    )
    val position = rememberRetroRowPosition(cards.focusedIndex, items.size, cards.loops, key = uiState.currentRow)
    val nearby = cards.around(width, spots.size)
    RetroCoversEffect(covers, items, cards.focusedIndex, nearby, spots.size, row.indicatorFor)
    val uncounted = nearby.mapNotNull { (items[it] as? HomeRowItem.Game)?.game }
        .filter { it.isDownloaded && it.id !in row.saveCounts }.map { it.id }
    LaunchedEffect(uncounted) { actions.onCountSaves(uncounted) }
    val groups = remember(uiState.currentRow, items) { retroGroups(uiState) }
    val spot = RetroLaunchSpot(height)
    val stage = remember(spots, motion.lift, motion.aside, leave) {
        RetroStage(
            size = spots.size,
            centerY = spots.cardsCenter,
            launchCenterY = spot.cardCenter,
            lift = { motion.lift.value * spots.cardsLift },
            aside = { if (spots.movesAside) motion.aside.value else 0f },
            leave = leave
        )
    }
    RetroScene(motion.shown, covers, { motion.aside.value }, Modifier.offset(y = RETRO_TOP_BAR_HEIGHT.dp))
    RetroCardRow(cards, position, covers, stage, skin, actions)
    val sink = { (leave() * (height - spots.listTop)).roundToInt() }
    RetroTitle(
        title = titleOf(focused),
        facts = retroFacts(focused, row.indicatorFor(focused)),
        skin = skin,
        leave = leave,
        modifier = Modifier.pixelDown {
            val top = spots.titleTop - motion.lift.value * spots.titleLift
            (top + (spot.titleTop - top) * leave()).roundToInt()
        }
    )
    if (row.drawer == null) {
        RetroTinyList(cards, groups, position, covers, skin, actions, Modifier.pixelDown { spots.listTop + sink() })
        RetroHintLine(
            hints = rowHints(focused, onSections, row, showsJump = groups.isNotEmpty() && row.triggersJump),
            onPress = LocalHintTapDispatch.current ?: {},
            modifier = Modifier.pixelDown { spots.hintsTop + sink() }
        )
    }
    val shown = motion.shown
    val game = (focused as? HomeRowItem.Game)?.game
    if (shown != null && game != null) {
        val floor = height - RETRO_BOTTOM_BAR_HEIGHT
        RetroDrawerPanel(
            drawer = shown,
            game = game,
            indicator = row.indicatorFor(focused),
            covers = covers,
            skin = skin,
            onTap = actions.onDrawerTap,
            modifier = Modifier.pixelDown { floor - (motion.lift.value * RETRO_DRAWER_HEIGHT).roundToInt() }
        )
    }
}

@Composable
private fun rowHints(item: HomeRowItem, onSections: Boolean, row: RetroRowState, showsJump: Boolean): List<RetroHint> {
    val game = (item as? HomeRowItem.Game)?.game
    val down = when {
        onSections || game == null -> null
        game.isDownloaded && (row.saveCounts[game.id] ?: 0) > 0 -> R.string.retro_home_hint_saves
        else -> R.string.retro_home_hint_preview
    }
    val up = if (onSections) R.string.retro_home_hint_menu else R.string.retro_home_hint_platforms
    return listOfNotNull(
        down?.takeIf { row.hasFocus }?.let { RetroHint(listOf(InputButton.DPAD_DOWN), stringResource(it)) },
        RetroHint(listOf(InputButton.DPAD_UP), stringResource(up)).takeIf { row.hasFocus },
        RetroHint(listOf(InputButton.LT, InputButton.RT), stringResource(R.string.retro_home_hint_jump)).takeIf { showsJump }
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
        PixelText(stringResource(text), PixelFont.BODY, LocalRetroAccent.current.ink.text, shadow = true)
    }
}

internal val HomeUiState.skinSlug: String?
    get() = when {
        isMediaRow || focusedMedia != null -> MEDIA_SKIN
        else -> focusedGame?.platformSlug ?: currentPlatform?.slug
    }

private val HomeUiState.patternGame: PatternGame?
    get() = focusedGame?.let { PatternGame(it.id, it.title, it.franchises, it.platformSlug) }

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
    val names = pages.items.map { RetroBarPage(pageSprite(it.route), stringResource(it.labelRes)) }
    val section = retroSections(uiState).getOrNull(uiState.availableRows.indexOf(uiState.currentRow))
    val shoulders = if (input.triggersJump()) "L" to "R" else "LT" to "RT"
    return RetroBarState(
        pages = names,
        current = pages.indexOf(Screen.Home.route),
        focused = slot,
        clockName = stringResource(R.string.retro_top_bar_quick_panel),
        jump = section?.let { RetroJump(it.name, shoulders.first, shoulders.second) }
    )
}
