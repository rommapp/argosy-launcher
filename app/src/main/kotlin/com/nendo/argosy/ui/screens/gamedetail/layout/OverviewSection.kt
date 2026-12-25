package com.nendo.argosy.ui.screens.gamedetail.layout

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.CompletionStatus
import com.nendo.argosy.ui.common.color
import com.nendo.argosy.ui.common.icon
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.common.supersedesCommunityRating
import com.nendo.argosy.ui.detail.FactLine
import com.nendo.argosy.ui.components.GameTitle
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.RunningLineLabels
import com.nendo.argosy.ui.components.RunningSubLine
import com.nendo.argosy.ui.components.friends.FriendStack
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.screens.gamedetail.DetailFocus
import com.nendo.argosy.ui.screens.gamedetail.DetailLayout
import com.nendo.argosy.ui.screens.gamedetail.GameDetailUi
import com.nendo.argosy.ui.screens.gamedetail.GameDetailUiState
import com.nendo.argosy.ui.screens.gamedetail.GameDownloadStatus
import com.nendo.argosy.ui.screens.gamedetail.OverviewStop
import com.nendo.argosy.ui.screens.gamedetail.components.RunningFramePanel
import com.nendo.argosy.ui.screens.gamedetail.components.SaveStatusRow
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.scrollEdgeFade
import com.nendo.argosy.util.formatBytes

private const val SEPARATOR = "  •  "
private const val TITLE_WRAP_MAX_LINES = 3
private const val HERO_ELSEWHERE_TITLE_MAX_LINES = 2

private val RUNNING_STATE_LABELS = RunningLineLabels(
    running = R.string.gamedetail_menu_play_sub_running,
    runningIn = R.string.gamedetail_menu_play_sub_running_in,
    saving = R.string.gamedetail_menu_play_sub_closing,
    runningWithTime = R.string.gamedetail_menu_play_sub_running_with_time
)

@Composable
internal fun OverviewSection(
    game: GameDetailUi,
    uiState: GameDetailUiState,
    focus: DetailFocus,
    layout: DetailLayout,
    narrow: Boolean,
    heroOnOtherScreen: Boolean,
    downloadProgress: State<Float>,
    scrollState: ScrollState,
    onStop: (OverviewStop) -> Unit,
    onDescriptionPositioned: (top: Int, height: Int) -> Unit,
    onButtonsStacked: (Boolean) -> Unit,
    onBodyStacked: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = ComponentDefaults.GameDetail
    val focusedStop = layout.overviewStop(focus)
    val reduced = reducedMotion()
    val descriptionBounds = remember { IntArray(2) }
    val figureTop = remember { IntArray(1) }
    val figureLead = with(LocalDensity.current) { tokens.bodyTopDp.dp.roundToPx() }
    LaunchedEffect(focusedStop) {
        val target = when (focusedStop) {
            null -> return@LaunchedEffect
            OverviewStop.DESCRIPTION -> descriptionBounds[0]
            OverviewStop.PLAY_FIGURE -> (descriptionBounds[0] + figureTop[0] - figureLead).coerceAtLeast(0)
            else -> 0
        }
        if (reduced) scrollState.scrollTo(target) else scrollState.animateScrollTo(target)
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .scrollEdgeFade(scrollState)
            .verticalScroll(scrollState)
            .padding(bottom = if (uiState.overviewStacking.body) tokens.stackedEndDp.dp else Dimens.spacingXl)
    ) {
        if (heroOnOtherScreen) {
            Text(
                text = game.title,
                style = LocalArgosyType.current.sectionTitle,
                color = LocalArgosyTheme.current.textPrimary,
                maxLines = HERO_ELSEWHERE_TITLE_MAX_LINES,
                overflow = TextOverflow.Ellipsis
            )
            OverviewStates(game = game, uiState = uiState, focusedStop = focusedStop, onStop = onStop)
            OverviewButtons(uiState, game, focusedStop, downloadProgress, onStop, onButtonsStacked)
        } else {
            BoxWithConstraints {
                val coverWidth = (maxWidth - tokens.coverGapDp.dp - tokens.infoMinWidthDp.dp)
                    .coerceIn(tokens.coverMinWidthDp.dp, tokens.coverWidthDp.dp)
                val cramped = maxWidth - tokens.coverGapDp.dp - coverWidth < tokens.infoMinWidthDp.dp
                val coverHeight = coverWidth * (tokens.coverHeightDp / tokens.coverWidthDp.toFloat())
                Row(horizontalArrangement = Arrangement.spacedBy(tokens.coverGapDp.dp)) {
                    DetailCover(game = game, width = coverWidth, height = coverHeight, isInteractive = true)
                    Column(modifier = Modifier.weight(1f)) {
                        OverviewTitle(game = game, cramped = cramped)
                        OverviewFacts(game = game, uiState = uiState)
                        OverviewStates(game = game, uiState = uiState, focusedStop = focusedStop, onStop = onStop)
                        OverviewButtons(uiState, game, focusedStop, downloadProgress, onStop, onButtonsStacked)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(tokens.bodyTopDp.dp))
        OverviewBody(
            figureWidth = if (narrow) tokens.playFigureWidthNarrowDp.dp else tokens.playFigureWidthDp.dp,
            onStacked = onBodyStacked,
            description = if (game.hasWords) {
                {
                    OverviewDescription(
                        game = game,
                        focused = focusedStop == OverviewStop.DESCRIPTION,
                        maxLines = when {
                            heroOnOtherScreen -> tokens.descriptionLinesHeroElsewhere
                            narrow -> tokens.descriptionLinesNarrow
                            else -> tokens.descriptionLines
                        },
                        onClick = { onStop(OverviewStop.DESCRIPTION) },
                        onMeasured = { height ->
                            descriptionBounds[1] = height
                            onDescriptionPositioned(descriptionBounds[0], descriptionBounds[1])
                        }
                    )
                }
            } else {
                null
            },
            figure = if (uiState.hasPlayFigure(game)) {
                {
                    OverviewPlayFigure(
                        game = game,
                        uiState = uiState,
                        focused = focusedStop == OverviewStop.PLAY_FIGURE,
                        onClick = { onStop(OverviewStop.PLAY_FIGURE) },
                        modifier = Modifier.onGloballyPositioned { figureTop[0] = it.positionInParent().y.toInt() }
                    )
                }
            } else {
                null
            },
            modifier = Modifier.onGloballyPositioned {
                descriptionBounds[0] = it.positionInParent().y.toInt()
                onDescriptionPositioned(descriptionBounds[0], descriptionBounds[1])
            }
        )
    }
}

private val GameDetailUi.hasWords: Boolean
    get() = !description.isNullOrBlank() || credits.isNotEmpty()

internal val GameDetailUi.credits: String
    get() = listOfNotNull(developer, publisher?.takeIf { it != developer }).joinToString(SEPARATOR)

private fun GameDetailUiState.hasPlayFigure(game: GameDetailUi): Boolean =
    showsRunningFrame || playedMinutes(game, playHistory) > 0 || game.finishTimes().isNotEmpty()

@Composable
private fun OverviewBody(
    figureWidth: Dp,
    onStacked: (Boolean) -> Unit,
    description: (@Composable () -> Unit)?,
    figure: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier
) {
    val tokens = ComponentDefaults.GameDetail
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val stacked = maxWidth < figureWidth + tokens.bodyGapDp.dp + tokens.descriptionMinWidthDp.dp
        LaunchedEffect(stacked) { onStacked(stacked) }
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(tokens.bodyTopDp.dp)) {
                description?.invoke()
                figure?.invoke()
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(tokens.bodyGapDp.dp)) {
                description?.let { words -> Box(modifier = Modifier.weight(1f)) { words() } }
                figure?.let { Box(modifier = Modifier.width(figureWidth)) { it() } }
            }
        }
    }
}

@Composable
private fun OverviewPlayFigure(
    game: GameDetailUi,
    uiState: GameDetailUiState,
    focused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val running = uiState.running
    if (running != null && uiState.showsRunningFrame) {
        RunningFramePanel(
            running = running,
            savedAt = uiState.saveStatusInfo?.displayTime(context),
            raEarned = game.achievements.count { it.isUnlocked },
            raTotal = game.achievements.size,
            modifier = modifier
        )
        return
    }
    val opens = uiState.playHistory.days.isNotEmpty()
    val shape = RoundedCornerShape(Dimens.radiusControl)
    PlayFigure(
        game = game,
        history = uiState.playHistory,
        modifier = modifier
            .fillMaxWidth()
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.ListRow, onArt = true, shape = shape)
            .then(if (opens) Modifier.clickableNoFocus(onClick = onClick) else Modifier)
            .padding(Dimens.spacingSm)
    )
}

@Composable
private fun OverviewTitle(game: GameDetailUi, cramped: Boolean) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    OverviewMeta(game = game)
    GameTitle(
        title = game.title,
        titleStyle = if (cramped) type.screenTitle else type.hero,
        titleColor = theme.textPrimary,
        adaptiveSize = true,
        maxLines = 2,
        wrapMaxLines = TITLE_WRAP_MAX_LINES,
        modifier = Modifier.padding(top = Dimens.spacingXs)
    )
}

@Composable
private fun OverviewMeta(game: GameDetailUi) {
    val style = LocalArgosyType.current.body.copy(fontWeight = FontWeight.SemiBold)
    val measurer = rememberTextMeasurer()
    val platform = game.platformName
    val year = game.releaseYear?.toString()
    val candidates = remember(platform, year, game.genre) {
        listOf(
            listOfNotNull(platform, year, game.genre),
            listOfNotNull(platform, year),
            listOfNotNull(platform)
        )
            .map { it.joinToString(SEPARATOR) }
            .filter { it.isNotEmpty() }
            .distinct()
            .ifEmpty { listOf("") }
    }
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val maxWidthPx = constraints.maxWidth
        val meta = remember(candidates, style, maxWidthPx) {
            candidates.firstOrNull { candidate ->
                !measurer.measure(
                    text = candidate,
                    style = style,
                    maxLines = 1,
                    constraints = Constraints(maxWidth = maxWidthPx)
                ).hasVisualOverflow
            } ?: candidates.last()
        }
        Text(
            text = meta,
            style = style,
            color = LocalArgosyTheme.current.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OverviewFacts(game: GameDetailUi, uiState: GameDetailUiState) {
    val sentiment = uiState.reviewSummary?.sentiment?.allTime
    val status = CompletionStatus.fromApiValue(game.status)
    val hasFacts = sentiment != null || game.rating != null || game.userRating > 0 || game.userDifficulty > 0 ||
        game.players != null || status != null || game.achievements.isNotEmpty()
    if (!hasFacts) return
    FlowRow(
        modifier = Modifier.padding(top = Dimens.spacingMd),
        horizontalArrangement = Arrangement.spacedBy(ComponentDefaults.GameDetail.factGapDp.dp),
        verticalArrangement = Arrangement.spacedBy(ComponentDefaults.GameDetail.stateGapDp.dp)
    ) {
        val sentimentLabel = sentiment?.takeIf { it.supersedesCommunityRating() }?.labelRes
        if (sentimentLabel != null) {
            FactLine(icon = Icons.Default.ThumbUp, text = stringResource(sentimentLabel))
        } else if (game.rating != null) {
            FactLine(
                icon = Icons.Default.Public,
                text = stringResource(R.string.gamedetail_chip_community_rating_value, game.rating.toInt())
            )
        }
        if (game.userRating > 0) {
            FactLine(
                icon = Icons.Default.Star,
                text = stringResource(R.string.gamedetail_chip_rating_value, game.userRating),
                iconTint = ColorTokens.Domain.ratingStar
            )
        }
        if (game.userDifficulty > 0) {
            FactLine(
                icon = Icons.Default.Whatshot,
                text = stringResource(R.string.gamedetail_chip_rating_value, game.userDifficulty),
                iconTint = ColorTokens.Domain.difficulty
            )
        }
        game.players?.let { players -> FactLine(icon = Icons.Default.Group, text = players) }
        if (status != null) {
            FactLine(icon = status.icon, text = stringResource(status.labelRes), iconTint = status.color)
        }
        if (game.achievements.isNotEmpty()) {
            val earned = remember(game.achievements) { game.achievements.count { it.isUnlocked } }
            FactLine(
                icon = Icons.Default.EmojiEvents,
                text = stringResource(R.string.gamedetail_overview_achievements, earned, game.achievements.size)
            )
        }
    }
}

@Composable
private fun OverviewStates(
    game: GameDetailUi,
    uiState: GameDetailUiState,
    focusedStop: OverviewStop?,
    onStop: (OverviewStop) -> Unit
) {
    val theme = LocalArgosyTheme.current
    Column(
        modifier = Modifier.padding(top = Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(ComponentDefaults.GameDetail.stateGapDp.dp)
    ) {
        uiState.running?.let { running -> RunningSubLine(running = running, labels = RUNNING_STATE_LABELS) }
        if (uiState.isSyncingSaves) {
            FactLine(icon = Icons.Default.Sync, strong = stringResource(R.string.gamedetail_menu_saves_syncing))
        } else if (uiState.canSyncSaves) {
            uiState.saveStatusInfo?.let { SaveStatusRow(status = it) }
        }
        FriendStack(
            friends = uiState.friendsActivity,
            avatarSize = ComponentDefaults.GameDetail.friendAvatarDp.dp,
            limit = ComponentDefaults.GameDetail.maxFriendAvatars,
            showsRest = true
        )
        if (uiState.downloadStatus == GameDownloadStatus.NOT_DOWNLOADED && uiState.stream?.leads != true) {
            FactLine(
                icon = Icons.Default.Download,
                text = uiState.downloadSizeBytes?.let { formatBytes(it) },
                strong = stringResource(R.string.gamedetail_overview_not_downloaded)
            )
        }
        if (game.isRemovedFromRomm) {
            FactLine(icon = Icons.Default.CloudOff, strong = stringResource(R.string.gamedetail_header_not_on_romm))
        }
        if (game.isLocalOnly) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
            ) {
                FactLine(
                    icon = Icons.Default.ErrorOutline,
                    strong = stringResource(R.string.gamedetail_overview_no_metadata),
                    iconTint = theme.statusWarning
                )
                ActionButton(
                    label = stringResource(R.string.gamedetail_overview_match),
                    onClick = { onStop(OverviewStop.MATCH) },
                    focused = focusedStop == OverviewStop.MATCH,
                    icon = Icons.Default.Search,
                    onArt = true
                )
            }
        }
    }
}

@Composable
private fun OverviewButtons(
    uiState: GameDetailUiState,
    game: GameDetailUi,
    focusedStop: OverviewStop?,
    downloadProgress: State<Float>,
    onStop: (OverviewStop) -> Unit,
    onStacked: (Boolean) -> Unit
) {
    val tokens = ComponentDefaults.GameDetail
    val favoriteLabel = if (game.isFavorite) {
        stringResource(R.string.gamedetail_overview_favorited)
    } else {
        stringResource(R.string.gamedetail_menu_favorite_label)
    }
    val favoriteIcon = if (game.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder
    val optionsLabel = stringResource(R.string.gamedetail_menu_options_label)
    val onFavorite = { onStop(OverviewStop.FAVORITE) }
    val onOptions = { onStop(OverviewStop.OPTIONS) }
    MainActionOverRest(
        gap = tokens.buttonGapDp.dp,
        onStackedChange = onStacked,
        modifier = Modifier.padding(top = tokens.buttonRowTopDp.dp),
        main = {
            PlayButton(
                uiState = uiState,
                downloadProgress = downloadProgress,
                focused = focusedStop == OverviewStop.PLAY,
                onClick = { onStop(OverviewStop.PLAY) }
            )
        },
        rest = { iconOnly ->
            if (iconOnly) {
                IconActionButton(
                    icon = favoriteIcon,
                    contentDescription = favoriteLabel,
                    onClick = onFavorite,
                    focused = focusedStop == OverviewStop.FAVORITE,
                    onArt = true
                )
                IconActionButton(
                    icon = Icons.Default.MoreHoriz,
                    contentDescription = optionsLabel,
                    onClick = onOptions,
                    focused = focusedStop == OverviewStop.OPTIONS,
                    onArt = true
                )
            } else {
                ActionButton(
                    label = favoriteLabel,
                    onClick = onFavorite,
                    focused = focusedStop == OverviewStop.FAVORITE,
                    glyph = InputButton.X,
                    icon = favoriteIcon,
                    onArt = true
                )
                ActionButton(
                    label = optionsLabel,
                    onClick = onOptions,
                    focused = focusedStop == OverviewStop.OPTIONS,
                    icon = Icons.Default.MoreHoriz,
                    onArt = true
                )
            }
        }
    )
    PlayProgress(status = uiState.downloadStatus, downloadProgress = downloadProgress)
}

private enum class ButtonSlot { MAIN, LABELLED, ICON_ONLY }

@Composable
private fun MainActionOverRest(
    gap: Dp,
    onStackedChange: (Boolean) -> Unit,
    main: @Composable () -> Unit,
    rest: @Composable (iconOnly: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val stackedState = remember { mutableStateOf(false) }
    LaunchedEffect(stackedState.value) { onStackedChange(stackedState.value) }
    SubcomposeLayout(modifier = modifier) { constraints ->
        val gapPx = gap.roundToPx()
        val mainMeasurable = subcompose(ButtonSlot.MAIN, main).first()
        val mainWidth = mainMeasurable.maxIntrinsicWidth(constraints.maxHeight)
        val labelled = subcompose(ButtonSlot.LABELLED) { rest(false) }
        val labelledWidths = labelled.map { it.maxIntrinsicWidth(constraints.maxHeight) }
        val labelledRow = mainWidth + labelledWidths.sum() + gapPx * labelledWidths.size
        val labelledStackedRest = (labelledWidths.maxOrNull() ?: 0) * labelledWidths.size +
            gapPx * (labelledWidths.size - 1).coerceAtLeast(0)
        val iconOnly = labelledRow > constraints.maxWidth && labelledStackedRest > constraints.maxWidth
        val restMeasurables = if (iconOnly) subcompose(ButtonSlot.ICON_ONLY) { rest(true) } else labelled
        val restWidths = if (iconOnly) {
            restMeasurables.map { it.maxIntrinsicWidth(constraints.maxHeight) }
        } else {
            labelledWidths
        }
        val measurables = listOf(mainMeasurable) + restMeasurables
        val natural = listOf(mainWidth) + restWidths
        val rowWidth = natural.sum() + gapPx * (natural.size - 1).coerceAtLeast(0)
        val stacked = measurables.size > 2 && rowWidth > constraints.maxWidth
        stackedState.value = stacked
        if (!stacked) {
            val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
            val height = placeables.maxOfOrNull { it.height } ?: 0
            layout(rowWidth.coerceAtMost(constraints.maxWidth), height) {
                var x = 0
                placeables.forEach { placeable ->
                    placeable.placeRelative(x, (height - placeable.height) / 2)
                    x += placeable.width + gapPx
                }
            }
        } else {
            val restCount = measurables.size - 1
            val widestRest = natural.drop(1).max()
            val width = maxOf(natural.first(), widestRest * restCount + gapPx * (restCount - 1))
                .coerceAtMost(constraints.maxWidth)
            val restWidth = (width - gapPx * (restCount - 1)) / restCount
            val mainPlaceable = mainMeasurable.measure(Constraints.fixedWidth(width))
            val restPlaceables = restMeasurables.map { it.measure(Constraints.fixedWidth(restWidth)) }
            val restHeight = restPlaceables.maxOf { it.height }
            layout(width, mainPlaceable.height + gapPx + restHeight) {
                mainPlaceable.placeRelative(0, 0)
                val top = mainPlaceable.height + gapPx
                restPlaceables.forEachIndexed { index, placeable ->
                    placeable.placeRelative(index * (restWidth + gapPx), top + (restHeight - placeable.height) / 2)
                }
            }
        }
    }
}

@Composable
private fun OverviewDescription(
    game: GameDetailUi,
    focused: Boolean,
    maxLines: Int,
    onClick: () -> Unit,
    onMeasured: (height: Int) -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Column {
        if (!game.description.isNullOrBlank()) {
            Text(
                text = game.description,
                style = type.body,
                color = theme.textSecondary,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { onMeasured(it.size.height) }
                    .argosyFocusIndicators(
                        focused = focused,
                        indicators = FocusIndicators.ListRow,
                        onArt = true,
                        shape = shape
                    )
                    .clickableNoFocus(onClick = onClick)
                    .padding(Dimens.spacingSm)
            )
        }
        if (game.credits.isNotEmpty()) {
            Text(
                text = game.credits,
                style = type.body.copy(fontWeight = FontWeight.SemiBold),
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = Dimens.spacingSm, top = Dimens.spacingMd)
            )
        }
    }
}
