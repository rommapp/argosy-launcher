package com.nendo.argosy.ui.inputtour

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.components.QuickSettingsGroup
import com.nendo.argosy.ui.components.QuickSettingsPage
import com.nendo.argosy.ui.components.formatPlayTime
import com.nendo.argosy.ui.quickmenu.QuickMenuLayout
import com.nendo.argosy.ui.quickmenu.QuickMenuOrb
import com.nendo.argosy.ui.quickmenu.components.icon
import com.nendo.argosy.ui.quickmenu.components.labelRes
import com.nendo.argosy.ui.quickmenu.layout
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LOWEST_OVERLAY_DEPTH
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.overlayDim
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.bottomEdgeFade
import com.nendo.argosy.ui.util.loopEdgeFade
import com.nendo.argosy.ui.util.verticalEdgeFade

private const val COVER_ASPECT = 3f / 4f
private const val STRIP_TOP_SHARE = 0.05f
private const val STRIP_HEIGHT_SHARE = 0.13f
private const val STRIP_PILL_SHARE = 0.26f
private const val STRIP_FADE_SHARE = 0.16f
private const val TILE_COLUMNS = 4
private const val TILE_ROWS = 2
private const val LIST_ROW_SHARE = 0.12f
private const val LIST_RAIL_SHARE = 0.15f
private const val LIST_FADE_SHARE = 0.2f
private const val LIST_COVER_SHARE = 0.8f
private const val RAIL_WINDOW = 12
private const val PREVIEW_START_SCALE = 0.97f
private const val PANEL_WIDTH_SHARE = 0.6f
private const val PANEL_SLIDER_SHARE = 0.5f
private const val PANEL_SECOND_SLIDER_SHARE = 0.33f
private const val PANEL_HAPTICS_SHARE = 0.7f
private const val PANEL_LED_SHARE = 0.8f
private const val QUICK_MENU_ROWS = 6
private const val QUICK_MENU_RANDOM_COVER_SHARE = 0.35f

/**
 * A small sample screen that a card's demo plays on. It takes no input of its own and nothing in
 * it is read aloud.
 */
@Composable
internal fun DemoScreen(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(Dimens.radiusContainer))
            .background(LocalArgosyTheme.current.surfaceSunken)
            .clipToBounds()
            .clearAndSetSemantics {},
    ) {
        content()
    }
}

/**
 * A game's cover at 3:4 through the app's image loader, or its title on a plain tile when it has
 * none.
 */
@Composable
private fun TourCover(game: TourGame, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(Dimens.radiusSmall))
            .background(theme.surfaceRaised),
        contentAlignment = Alignment.Center,
    ) {
        if (game.coverPath != null) {
            AsyncImage(
                model = rememberFileImageModel(game.coverPath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = game.title,
                style = LocalArgosyType.current.caption,
                color = theme.textSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(Dimens.spacingXs),
            )
        }
    }
}

/**
 * How a demo grid of [TILE_ROWS] rows lays out whole 3:4 covers: [columns] of them per row, each
 * [coverWidth] wide.
 */
internal data class CoverGridLayout(val columns: Int, val coverWidth: Float)

/**
 * The most columns, up to [maxColumns], whose covers at full row height fit [width] with [gap]
 * between them; when even one does not, a single column sized to the width. Covers never overlap
 * and never exceed either bound.
 */
internal fun coverGridLayout(
    width: Float,
    height: Float,
    gap: Float,
    maxColumns: Int = TILE_COLUMNS,
    rows: Int = TILE_ROWS,
): CoverGridLayout {
    val byHeight = ((height - gap * (rows - 1)) / rows).coerceAtLeast(0f) * COVER_ASPECT
    val columns = if (byHeight.isFinite()) {
        (maxColumns downTo 1).firstOrNull { count -> byHeight * count + gap * (count - 1) <= width } ?: 1
    } else {
        maxColumns
    }
    val byWidth = ((width - gap * (columns - 1)) / columns).coerceAtLeast(0f)
    return CoverGridLayout(columns, minOf(byHeight, byWidth))
}

@Composable
private fun CoverGrid(games: List<TourGame>, modifier: Modifier = Modifier) {
    val gap = Dimens.spacingMd
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val layout = coverGridLayout(maxWidth.value, maxHeight.value, gap.value)
        val coverWidth = layout.coverWidth.dp
        val tile = Modifier.size(width = coverWidth, height = coverWidth / COVER_ASPECT)
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            repeat(TILE_ROWS) { rowIndex ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    repeat(layout.columns) { column ->
                        val game = games.getOrNull(rowIndex * layout.columns + column)
                        if (game != null) TourCover(game, tile) else Spacer(modifier = tile)
                    }
                }
            }
        }
    }
}

/**
 * A strip of the player's Home rows over the covers of the focused row, which changes as the row
 * steps.
 */
@Composable
internal fun SectionStripDemo(sections: List<TourSection>, section: Int, direction: Int) {
    if (sections.isEmpty()) return
    val reduced = reducedMotion()
    val focused = section.coerceIn(0, sections.lastIndex)
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val pill = maxWidth * STRIP_PILL_SHARE
        val gap = Dimens.spacingSm
        val target = maxWidth / 2 - (pill + gap) * focused - pill / 2
        val shift by animateDpAsState(
            targetValue = target,
            animationSpec = if (reduced) snap() else tween(Motion.durationSlide, easing = Motion.argosyEase),
            label = "tour-strip",
        )
        Box(
            modifier = Modifier
                .offset(y = maxHeight * STRIP_TOP_SHARE)
                .height(maxHeight * STRIP_HEIGHT_SHARE)
                .fillMaxWidth()
                .loopEdgeFade(STRIP_FADE_SHARE),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                modifier = Modifier
                    .wrapContentWidth(Alignment.Start, unbounded = true)
                    .offset(x = shift),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                sections.forEachIndexed { index, entry ->
                    SectionPill(entry, width = pill, selected = index == focused)
                }
            }
        }
        AnimatedContent(
            targetState = focused,
            transitionSpec = {
                if (reduced || direction == 0) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (fadeIn(tween(Motion.durationSlide)) + slideInHorizontally(tween(Motion.durationSlide)) { it * direction / TILE_COLUMNS })
                        .togetherWith(fadeOut(tween(Motion.durationMicro)))
                }
            },
            modifier = Modifier
                .padding(horizontal = Dimens.spacingLg)
                .offset(y = maxHeight * (STRIP_TOP_SHARE * 2 + STRIP_HEIGHT_SHARE))
                .fillMaxWidth()
                .height(maxHeight * (1f - STRIP_TOP_SHARE * 3 - STRIP_HEIGHT_SHARE)),
            label = "tour-tiles",
        ) { shown ->
            CoverGrid(sections[shown].games, Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun SectionPill(section: TourSection, width: Dp, selected: Boolean) {
    val theme = LocalArgosyTheme.current
    Box(
        modifier = Modifier
            .width(width)
            .clip(RoundedCornerShape(Dimens.radiusPill))
            .background(if (selected) theme.accent.copy(alpha = ComponentDefaults.Overlay.focusFillAlpha) else Color.Transparent)
            .padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingSm),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = section.labelRes?.let { stringResource(it) } ?: section.name,
            style = LocalArgosyType.current.caption.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold),
            color = if (selected) theme.textPrimary else theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The player's games in letter order beside a letter rail, centred on [row]. It plays a jump by
 * letter and a step by page.
 */
@Composable
internal fun LetterListDemo(games: List<TourGame>, rail: List<Char>, row: Int) {
    if (games.isEmpty()) return
    val theme = LocalArgosyTheme.current
    val reduced = reducedMotion()
    val focused = row.coerceIn(0, games.lastIndex)
    val letter = games[focused].letter
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val rowHeight = maxHeight * LIST_ROW_SHARE
        val shift by animateDpAsState(
            targetValue = maxHeight / 2 - rowHeight * focused - rowHeight / 2,
            animationSpec = if (reduced) snap() else tween(Motion.durationSlide, easing = Motion.argosyEase),
            label = "tour-list",
        )
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(1f - LIST_RAIL_SHARE)
                .clipToBounds()
                .verticalEdgeFade(LIST_FADE_SHARE),
        ) {
            Column(
                modifier = Modifier
                    .wrapContentHeight(Alignment.Top, unbounded = true)
                    .offset(y = shift)
                    .padding(horizontal = Dimens.spacingMd),
            ) {
                games.forEachIndexed { index, game ->
                    ListGameRow(game = game, height = rowHeight, selected = index == focused)
                }
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(maxWidth * LIST_RAIL_SHARE)
                .padding(end = Dimens.spacingSm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
        ) {
            railWindow(rail, letter).forEach { railLetter ->
                val on = railLetter == letter
                Text(
                    text = railLetter.toString(),
                    style = LocalArgosyType.current.caption.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.Normal),
                    color = if (on) theme.onAccent else theme.textFaint,
                    modifier = Modifier
                        .clip(RoundedCornerShape(Dimens.radiusSmall))
                        .background(if (on) theme.accent else Color.Transparent)
                        .padding(horizontal = Dimens.spacingSm),
                )
            }
        }
    }
}

/**
 * At most [RAIL_WINDOW] letters of [rail] around [current], so a long rail still fits.
 */
internal fun railWindow(rail: List<Char>, current: Char): List<Char> {
    if (rail.size <= RAIL_WINDOW) return rail
    val start = (rail.indexOf(current) - RAIL_WINDOW / 2).coerceIn(0, rail.size - RAIL_WINDOW)
    return rail.subList(start, start + RAIL_WINDOW)
}

@Composable
private fun ListGameRow(game: TourGame, height: Dp, selected: Boolean) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(Dimens.radiusControl))
            .background(if (selected) theme.accent.copy(alpha = ComponentDefaults.Overlay.focusFillAlpha) else Color.Transparent)
            .padding(horizontal = Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
    ) {
        TourCover(game, Modifier.fillMaxHeight(LIST_COVER_SHARE).aspectRatio(COVER_ASPECT))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = game.title,
                style = type.caption.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold),
                color = if (selected) theme.textPrimary else theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = game.platform,
                style = type.caption,
                color = theme.textFaint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun rememberPreviewOpening(serial: Int): () -> Float {
    val reduced = reducedMotion()
    val opening = remember { Animatable(1f) }
    LaunchedEffect(serial, reduced) {
        if (reduced) {
            opening.snapTo(1f)
            return@LaunchedEffect
        }
        opening.snapTo(0f)
        opening.animateTo(1f, tween(Motion.durationSlide, easing = Motion.argosyEase))
    }
    return { opening.value }
}

/**
 * The quick menu in miniature: the real tabs in their real order, [tab] selected, and the player's
 * games laid out as that tab lays them out. [serial] replays its opening.
 */
@Composable
internal fun QuickMenuPreview(tab: Int, serial: Int, library: TourLibrary) {
    val theme = LocalArgosyTheme.current
    val opening = rememberPreviewOpening(serial)
    val orb = QuickMenuOrb.entries[tab.coerceIn(0, QuickMenuOrb.entries.lastIndex)]
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(Dimens.spacingMd)
            .graphicsLayer {
                val shown = opening()
                alpha = shown
                val scale = PREVIEW_START_SCALE + (1f - PREVIEW_START_SCALE) * shown
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(Dimens.radiusContainer))
            .background(theme.surfaceBase)
            .padding(Dimens.spacingMd),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
                QuickMenuOrb.entries.forEach { entry ->
                    val selected = entry == orb
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(Dimens.radiusControl))
                            .background(if (selected) theme.surfaceRaised else Color.Transparent)
                            .padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingXs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
                    ) {
                        Icon(
                            imageVector = entry.icon,
                            contentDescription = null,
                            tint = if (selected) theme.textPrimary else theme.textSecondary,
                            modifier = Modifier.size(Dimens.iconSm),
                        )
                        if (selected) {
                            Text(
                                text = stringResource(entry.labelRes),
                                style = LocalArgosyType.current.caption.copy(fontWeight = FontWeight.Bold),
                                color = theme.textPrimary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            AnimatedContent(targetState = orb, label = "tour-quick-menu-tab") { shown ->
                QuickMenuBody(shown, library)
            }
        }
    }
}

/**
 * The games a quick menu tab lists in the preview, falling back to the whole sample when the
 * player has none of that kind.
 */
internal fun quickMenuGames(orb: QuickMenuOrb, library: TourLibrary): List<TourGame> = when (orb) {
    QuickMenuOrb.SEARCH, QuickMenuOrb.RANDOM -> library.games
    QuickMenuOrb.MOST_PLAYED -> library.mostPlayed
    QuickMenuOrb.RECENT -> library.recent
    QuickMenuOrb.FAVORITES -> library.favorites
    QuickMenuOrb.TOP_UNPLAYED -> library.games.filter { it.playMinutes == 0 }
}.ifEmpty { library.games }

@Composable
private fun QuickMenuBody(orb: QuickMenuOrb, library: TourLibrary) {
    val games = quickMenuGames(orb, library)
    if (games.isEmpty()) return
    when (orb.layout) {
        QuickMenuLayout.GRID -> CoverGrid(games, Modifier.fillMaxSize())
        QuickMenuLayout.RANDOM -> RandomBody(games[games.size / 2])
        QuickMenuLayout.SEARCH -> Column(
            modifier = Modifier.bottomEdgeFade(ComponentDefaults.InputTour.cropFadeRatio),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
        ) {
            SearchField()
            games.take(QUICK_MENU_ROWS - 1).forEachIndexed { index, game ->
                QuickMenuRow(game, selected = index == 0, showPlayTime = false)
            }
        }
        QuickMenuLayout.LIST -> Column(
            modifier = Modifier.bottomEdgeFade(ComponentDefaults.InputTour.cropFadeRatio),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
        ) {
            games.take(QUICK_MENU_ROWS).forEachIndexed { index, game ->
                QuickMenuRow(game, selected = index == 0, showPlayTime = orb == QuickMenuOrb.MOST_PLAYED)
            }
        }
    }
}

@Composable
private fun SearchField() {
    val theme = LocalArgosyTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.radiusControl))
            .background(theme.surfaceRaised)
            .padding(Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            tint = theme.textSecondary,
            modifier = Modifier.size(Dimens.iconSm),
        )
    }
}

@Composable
private fun QuickMenuRow(game: TourGame, selected: Boolean, showPlayTime: Boolean) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(Dimens.iconMd + Dimens.spacingSm * 2)
            .clip(RoundedCornerShape(Dimens.radiusControl))
            .background(if (selected) theme.surfaceRaised else theme.surfaceSunken)
            .padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingXs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
    ) {
        TourCover(game, Modifier.fillMaxHeight().aspectRatio(COVER_ASPECT))
        Text(
            text = game.title,
            style = type.caption.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold),
            color = if (selected) theme.textPrimary else theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (showPlayTime && game.playMinutes > 0) {
            Text(
                text = formatPlayTime(context, game.playMinutes),
                style = type.caption,
                color = theme.textSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun RandomBody(game: TourGame) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TourCover(game, Modifier.weight(QUICK_MENU_RANDOM_COVER_SHARE).aspectRatio(COVER_ASPECT))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
            Text(text = game.platform, style = type.caption, color = theme.textFaint, maxLines = 1)
            Text(
                text = game.title,
                style = type.row.copy(fontWeight = FontWeight.Bold),
                color = theme.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * The quick panel in miniature over the player's most recent game, dimmed as the panel dims a
 * running game: a drawer from the end edge with the real page rail and the Quick page's own
 * groups and rows, holding sample values. [serial] replays its opening.
 */
@Composable
internal fun QuickPanelPreview(serial: Int, library: TourLibrary) {
    val theme = LocalArgosyTheme.current
    val opening = rememberPreviewOpening(serial)
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val drawer = maxWidth * PANEL_WIDTH_SHARE
        RunningGameBackdrop(library.recent.firstOrNull())
        Row(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(drawer)
                .fillMaxHeight()
                .graphicsLayer {
                    val shown = opening()
                    alpha = shown
                    translationX = (1f - shown) * drawer.toPx() / TILE_COLUMNS
                }
                .background(theme.surfaceBase),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(Dimens.spacingSm),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
            ) {
                Text(
                    text = stringResource(R.string.ui_quick_settings_title),
                    style = LocalArgosyType.current.row.copy(fontWeight = FontWeight.Bold),
                    color = theme.textPrimary,
                    maxLines = 1,
                )
                PanelHeader(QuickSettingsGroup.DISPLAY)
                PanelSlider(R.string.ui_quick_settings_brightness, PANEL_SLIDER_SHARE, focused = true)
                PanelSlider(R.string.ui_quick_settings_led, PANEL_LED_SHARE, focused = false)
                PanelHeader(QuickSettingsGroup.SOUND)
                PanelSlider(R.string.ui_quick_settings_volume, PANEL_SECOND_SLIDER_SHARE, focused = false)
                PanelToggle(R.string.ui_quick_settings_ui_sounds, on = false)
                PanelHeader(QuickSettingsGroup.CONTROLS)
                PanelSlider(R.string.ui_quick_settings_haptics, PANEL_HAPTICS_SHARE, focused = false)
            }
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .background(theme.surfaceSunken)
                    .padding(Dimens.spacingXs),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                QuickSettingsPage.entries.forEach { page ->
                    val current = page == QuickSettingsPage.QUICK
                    Icon(
                        imageVector = if (current) page.icon else page.outlineIcon,
                        contentDescription = null,
                        tint = if (current) theme.accentInk else theme.textFaint,
                        modifier = Modifier
                            .clip(RoundedCornerShape(Dimens.radiusSmall))
                            .background(if (current) theme.surfaceRaised else Color.Transparent)
                            .padding(Dimens.spacingXs)
                            .size(Dimens.iconSm),
                    )
                }
            }
        }
    }
}

@Composable
private fun RunningGameBackdrop(game: TourGame?) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LocalArgosyTheme.current.surfaceRaised),
    ) {
        game?.coverPath?.takeIf { it.isNotBlank() }?.let { BackdropImage(it) }
        game?.backgroundPath?.takeIf { it.isNotBlank() }?.let { BackdropImage(it) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(overlayDim(isDark = true, depth = LOWEST_OVERLAY_DEPTH)),
        )
    }
}

@Composable
private fun BackdropImage(path: String) {
    AsyncImage(
        model = rememberFileImageModel(path),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun PanelHeader(group: QuickSettingsGroup) {
    Text(
        text = stringResource(group.titleRes),
        style = LocalArgosyType.current.caption.copy(fontWeight = FontWeight.SemiBold),
        color = LocalArgosyTheme.current.textSecondary,
        maxLines = 1,
    )
}

@Composable
private fun PanelSlider(label: Int, value: Float, focused: Boolean) {
    val theme = LocalArgosyTheme.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.radiusControl))
            .background(if (focused) theme.accent.copy(alpha = ComponentDefaults.Overlay.focusFillAlpha) else Color.Transparent)
            .padding(Dimens.spacingXs),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
    ) {
        Text(
            text = stringResource(label),
            style = LocalArgosyType.current.caption,
            color = theme.textPrimary,
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Dimens.spacingXs)
                .clip(RoundedCornerShape(Dimens.radiusPill))
                .background(theme.surfaceOverlay),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(value)
                    .fillMaxHeight()
                    .background(theme.accent),
            )
        }
    }
}

@Composable
private fun PanelToggle(label: Int, on: Boolean) {
    val theme = LocalArgosyTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(Dimens.spacingXs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(label),
            style = LocalArgosyType.current.caption,
            color = theme.textPrimary,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .size(width = Dimens.iconMd, height = Dimens.iconSm)
                .clip(RoundedCornerShape(Dimens.radiusSmall))
                .background(if (on) theme.accent else theme.surfaceOverlay),
            contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .padding(Dimens.borderMedium)
                    .size(width = Dimens.spacingSm, height = Dimens.iconXs)
                    .clip(RoundedCornerShape(Dimens.radiusSmall))
                    .background(if (on) theme.onAccent else theme.textSecondary),
            )
        }
    }
}
