package com.nendo.argosy.ui.screens.gamedetail.layout

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.res.pluralStringResource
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
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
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
import com.nendo.argosy.util.formatPlayTime
import com.nendo.argosy.util.formatTimeToBeat

private const val SEPARATOR = "  •  "
private const val MAX_FRIENDS_NAMED = 2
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
    modifier: Modifier = Modifier
) {
    val tokens = ComponentDefaults.GameDetail
    val focusedStop = layout.overviewStop(focus)
    val reduced = reducedMotion()
    val descriptionBounds = remember { IntArray(2) }
    LaunchedEffect(focusedStop) {
        val target = when (focusedStop) {
            null -> return@LaunchedEffect
            OverviewStop.DESCRIPTION -> descriptionBounds[0]
            else -> 0
        }
        if (reduced) scrollState.scrollTo(target) else scrollState.animateScrollTo(target)
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .scrollEdgeFade(scrollState)
            .verticalScroll(scrollState)
            .padding(bottom = Dimens.spacingXl)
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
        Row(
            modifier = Modifier.onGloballyPositioned {
                descriptionBounds[0] = it.positionInParent().y.toInt()
                onDescriptionPositioned(descriptionBounds[0], descriptionBounds[1])
            },
            horizontalArrangement = Arrangement.spacedBy(tokens.bodyGapDp.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                OverviewDescription(
                    game = game,
                    focused = focusedStop == OverviewStop.DESCRIPTION,
                    onClick = { onStop(OverviewStop.DESCRIPTION) },
                    onMeasured = { height ->
                        descriptionBounds[1] = height
                        onDescriptionPositioned(descriptionBounds[0], descriptionBounds[1])
                    }
                )
            }
            if (!narrow && !heroOnOtherScreen) {
                OverviewSideColumn(
                    game = game,
                    uiState = uiState,
                    modifier = Modifier.width(tokens.sideColumnWidthDp.dp)
                )
            }
        }
        if (narrow && !heroOnOtherScreen) {
            Spacer(modifier = Modifier.height(tokens.bodyTopDp.dp))
            OverviewSideColumn(game = game, uiState = uiState, modifier = Modifier.fillMaxWidth())
        }
    }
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
        game.players != null || status != null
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
        if (uiState.friendsActivity.isNotEmpty()) {
            val named = uiState.friendsActivity.take(MAX_FRIENDS_NAMED).joinToString { it.displayName }
            val unnamed = (uiState.friendsActivity.size - MAX_FRIENDS_NAMED).takeIf { it > 0 }?.let { "+$it" }
            FactLine(
                icon = Icons.Default.Group,
                text = unnamed,
                strong = named,
                iconTint = theme.statusGood.takeIf { uiState.friendsActivity.any { it.playingNow } }
            )
        }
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
    onClick: () -> Unit,
    onMeasured: (height: Int) -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    if (!game.description.isNullOrBlank()) {
        Text(
            text = game.description,
            style = type.body,
            color = theme.textSecondary,
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { onMeasured(it.size.height) }
                .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.ListRow, onArt = true, shape = shape)
                .clickableNoFocus(onClick = onClick)
                .padding(Dimens.spacingSm)
        )
    }
    val credits = listOfNotNull(game.developer, game.publisher?.takeIf { it != game.developer }).joinToString(SEPARATOR)
    if (credits.isNotEmpty()) {
        Text(
            text = credits,
            style = type.body.copy(fontWeight = FontWeight.SemiBold),
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = Dimens.spacingSm, top = Dimens.spacingMd)
        )
    }
}

@Composable
private fun OverviewSideColumn(game: GameDetailUi, uiState: GameDetailUiState, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val tokens = ComponentDefaults.GameDetail
    val earned = remember(game.achievements) { game.achievements.count { it.isUnlocked } }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(tokens.sideColumnGapDp.dp)) {
        uiState.running?.let { running ->
            RunningFramePanel(
                running = running,
                savedAt = uiState.saveStatusInfo?.displayTime(context),
                raEarned = earned,
                raTotal = game.achievements.size
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(tokens.playRowGapDp.dp)) {
            val timesToBeat = listOf(
                R.string.gamedetail_chip_main_story_label to game.timeToBeatMainSec,
                R.string.gamedetail_chip_main_extras_label to game.timeToBeatExtraSec,
                R.string.gamedetail_chip_completionist_label to game.timeToBeatCompletionistSec
            )
            timesToBeat.forEach { (labelRes, seconds) ->
                val time = formatTimeToBeat(context, seconds)
                if (seconds != null && seconds > 0 && time != null) {
                    PlayBlockRow(
                        label = stringResource(labelRes),
                        progress = (game.playTimeMinutes * SECONDS_PER_MINUTE / seconds.toFloat()).coerceIn(0f, 1f),
                        value = time
                    )
                }
            }
            if (game.achievements.isNotEmpty()) {
                PlayBlockRow(
                    label = stringResource(R.string.gamedetail_overview_play_achievements),
                    progress = earned / game.achievements.size.toFloat(),
                    value = stringResource(R.string.gamedetail_section_achievements_count, earned, game.achievements.size)
                )
            }
            val played = buildList {
                if (game.playTimeMinutes > 0) add(formatPlayTime(context, game.playTimeMinutes))
                if (game.playCount > 0) {
                    add(pluralStringResource(R.plurals.gamedetail_collapsed_header_play_count, game.playCount, game.playCount))
                }
            }
            Text(
                text = played.joinToString(SEPARATOR).ifEmpty { stringResource(R.string.gamedetail_overview_not_played) },
                style = type.body,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private const val SECONDS_PER_MINUTE = 60

@Composable
private fun PlayBlockRow(label: String, progress: Float, value: String) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val tokens = ComponentDefaults.GameDetail
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        Text(
            text = label,
            style = type.caption.copy(fontWeight = FontWeight.Bold),
            color = theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(tokens.playRowLabelWidthDp.dp)
        )
        ArgosyProgressBar(
            progress = progress,
            modifier = Modifier
                .weight(1f)
                .height(tokens.progressHeightDp.dp)
        )
        Text(
            text = value,
            style = type.body.copy(fontWeight = FontWeight.SemiBold),
            color = theme.textPrimary,
            maxLines = 1
        )
    }
}
