package com.nendo.argosy.ui.quickmenu.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import com.nendo.argosy.ui.theme.LocalArgosyType
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.nativeCover
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.common.rememberResolvedCoverPath
import com.nendo.argosy.ui.quickmenu.PLAY_STRIP_MIN_WEEKS
import com.nendo.argosy.ui.quickmenu.QuickMenuOrb
import com.nendo.argosy.ui.quickmenu.QuickMenuPreview
import com.nendo.argosy.ui.quickmenu.SaveStatusUi
import com.nendo.argosy.ui.quickmenu.SaveSyncState
import com.nendo.argosy.ui.screens.home.BAND_FACT_SEPARATOR
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.util.formatMonthDay
import com.nendo.argosy.util.formatPlayTime
import com.nendo.argosy.util.formatRelativeTime
import java.time.Instant
import java.time.ZoneId

private val QuickMenuTokens = ComponentDefaults.QuickMenu
private val RandomTokens = ComponentDefaults.QuickMenuRandom

/**
 * The focused game of a quick menu section: the presentation screen draws it [large], and the
 * single-screen sheet draws it beside its list. [onPrimary] is the section's A action.
 * [contentTopInset] keeps the details and cover below chrome drawn over the pane's top edge.
 */
@Composable
fun QuickMenuPreviewPane(
    preview: QuickMenuPreview,
    large: Boolean,
    onPrimary: () -> Unit,
    modifier: Modifier = Modifier,
    showPrimaryButton: Boolean = false,
    contentTopInset: Dp = 0.dp
) {
    AnimatedContent(
        targetState = preview,
        contentKey = { it.section to it.game.id },
        transitionSpec = {
            fadeIn(animationSpec = tween(Motion.durationContent)) togetherWith
                fadeOut(animationSpec = tween(Motion.durationContent))
        },
        modifier = modifier.clip(RoundedCornerShape(if (large) Dimens.radiusSmall else Dimens.radiusContainer)),
        label = "quickMenuPreview"
    ) { shown ->
        val screenshot = shown.extras?.screenshotPath?.takeIf { shown.section == QuickMenuOrb.RECENT }
        val surface = if (large) Modifier else Modifier.background(LocalArgosyTheme.current.surfaceRaised)
        Box(modifier = Modifier.fillMaxSize().then(surface)) {
            if (large) {
                QuickMenuBackdrop(
                    path = shown.game.backdropPath,
                    isScreenshot = shown.game.backdropIsScreenshotOrArt,
                    modifier = Modifier.fillMaxSize()
                )
            }
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = contentTopInset)
                    .padding(if (large) Dimens.spacingXl else Dimens.spacingLg)
            ) {
                val sideWidth = maxWidth * QuickMenuTokens.previewCoverWidthRatio
                val tap = if (large) Modifier.clickableNoFocus(onClick = onPrimary) else Modifier
                val art: @Composable () -> Unit = {
                    if (screenshot != null) {
                        AsyncImage(
                            model = rememberFileImageModel(screenshot),
                            contentDescription = shown.game.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(sideWidth * 2)
                                .aspectRatio(SCREENSHOT_ASPECT)
                                .clip(RoundedCornerShape(Dimens.radiusContainer))
                                .then(tap)
                        )
                    } else {
                        QuickMenuCover(
                            path = rememberResolvedCoverPath(shown.game.id, shown.game.coverPath),
                            title = shown.game.title,
                            modifier = Modifier
                                .width(sideWidth)
                                .aspectRatio(RandomTokens.coverAspectRatio)
                                .nativeCover(shown.game.coverPath, shown.game.id)
                                .then(tap)
                        )
                    }
                }
                if (large) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
                        ) {
                            PreviewHeading(preview = shown, large = true)
                            SectionBody(preview = shown, large = true)
                        }
                        art()
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg)) {
                            PreviewHeading(preview = shown, large = false, modifier = Modifier.weight(1f))
                            art()
                        }
                        SectionBody(preview = shown, large = false)
                    }
                }
            }
        }
    }
}

private const val SCREENSHOT_ASPECT = 4f / 3f

@Composable
private fun PreviewHeading(preview: QuickMenuPreview, large: Boolean, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val game = preview.game
    val state = stringResource(
        when {
            preview.isRunning -> R.string.ui_quick_menu_recent_running_chip
            game.isDownloaded -> R.string.ui_quick_menu_preview_installed
            else -> R.string.ui_quick_menu_preview_not_downloaded
        }
    )
    val removed = if (preview.isRemoved) {
        stringResource(
            if (preview.section == QuickMenuOrb.FAVORITES) R.string.ui_quick_menu_favorites_removed
            else R.string.ui_quick_menu_top_new_dismissed
        )
    } else {
        null
    }
    val facts = listOfNotNull(
        game.platformName ?: stringResource(R.string.ui_quick_menu_row_platform_unknown),
        game.year?.toString(),
        game.genre,
        game.rating?.let { stringResource(R.string.ui_quick_menu_preview_rating, it.toInt()) },
        state,
        removed
    ).joinToString(BAND_FACT_SEPARATOR)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
        Text(
            text = facts,
            style = type.fact,
            color = theme.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = game.title,
            style = if (large) type.hero else type.screenTitle,
            color = theme.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SectionBody(preview: QuickMenuPreview, large: Boolean) {
    val theme = LocalArgosyTheme.current
    val context = LocalContext.current
    val game = preview.game
    when (preview.section) {
        QuickMenuOrb.RANDOM, QuickMenuOrb.TOP_UNPLAYED -> {
            game.description?.let {
                Text(
                    text = it,
                    style = LocalArgosyType.current.body,
                    color = theme.textPrimary,
                    maxLines = if (large) RandomTokens.descriptionMaxLines else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (preview.section == QuickMenuOrb.TOP_UNPLAYED) {
                Text(
                    text = topNewReasonText(preview.reason),
                    style = LocalArgosyType.current.fact,
                    color = theme.textSecondary
                )
            }
        }
        QuickMenuOrb.MOST_PLAYED -> {
            val stats = preview.extras?.stats
            PlayStats(
                totalMinutes = preview.rankedMinutes ?: stats?.totalMinutes ?: game.playTimeMinutes.toLong(),
                sessionCount = stats?.sessionCount,
                lastPlayed = stats?.lastPlayed ?: game.lastPlayed,
                totalLabel = stringResource(R.string.ui_quick_menu_preview_total),
                lastPlayedLabel = stringResource(R.string.ui_quick_menu_preview_last_played)
            )
            if (stats != null && stats.playedWeeks >= PLAY_STRIP_MIN_WEEKS) {
                PlayStrip(
                    weeks = stats.weeklyMinutes,
                    busiestWeek = stats.busiestWeek,
                    modifier = Modifier.fillMaxWidth()
                )
                val busiestStart = stats.busiestWeekStart
                val busiestIndex = stats.busiestWeek
                if (busiestStart != null && busiestIndex != null) {
                    Text(
                        text = stringResource(
                            R.string.ui_quick_menu_preview_busiest_week,
                            formatMonthDay(busiestStart.atStartOfDay(ZoneId.systemDefault()).toInstant()),
                            formatPlayTime(context, stats.weeklyMinutes[busiestIndex].toInt())
                        ),
                        style = LocalArgosyType.current.fact,
                        color = theme.textSecondary
                    )
                }
            }
        }
        QuickMenuOrb.RECENT -> {
            game.lastPlayed?.let { lastPlayed ->
                Text(
                    text = stringResource(R.string.ui_quick_menu_recent_last_played, formatRelativeTime(context, lastPlayed)),
                    style = LocalArgosyType.current.body,
                    color = theme.textSecondary
                )
            }
            preview.extras?.saveStatus?.let { SaveStatusLine(it) }
        }
        QuickMenuOrb.FAVORITES, QuickMenuOrb.SEARCH -> PlayStats(
            totalMinutes = game.playTimeMinutes.toLong(),
            sessionCount = null,
            lastPlayed = game.lastPlayed,
            totalLabel = stringResource(R.string.ui_quick_menu_favorites_played),
            lastPlayedLabel = stringResource(R.string.ui_quick_menu_favorites_last_played)
        )
    }
}

@Composable
private fun PlayStats(
    totalMinutes: Long,
    sessionCount: Int?,
    lastPlayed: Instant?,
    totalLabel: String,
    lastPlayedLabel: String
) {
    val context = LocalContext.current
    val total = totalMinutes.takeIf { it > 0 }
    if (total == null && lastPlayed == null) {
        Text(
            text = stringResource(R.string.ui_quick_menu_preview_never_played),
            style = LocalArgosyType.current.fact,
            color = LocalArgosyTheme.current.textSecondary
        )
        return
    }
    val blocks = listOfNotNull(
        total?.let { formatPlayTime(context, it.toInt()) to totalLabel },
        sessionCount?.takeIf { it > 0 }?.let { it.toString() to stringResource(R.string.ui_quick_menu_preview_sessions) },
        lastPlayed?.let { formatRelativeTime(context, it) to lastPlayedLabel }
    )
    Row(
        modifier = Modifier.height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        blocks.forEachIndexed { index, (value, label) ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(Dimens.borderThin)
                        .background(LocalArgosyTheme.current.hairlineHigh)
                )
            }
            StatBlock(value = value, label = label)
        }
    }
}

@Composable
private fun SaveStatusLine(status: SaveStatusUi) {
    val context = LocalContext.current
    val semantic = LocalArgosyTheme.current
    val theme = LocalArgosyTheme.current
    val savedAt = formatRelativeTime(context, status.savedAt)
    val (textRes, color) = when (status.state) {
        SaveSyncState.SYNCED -> R.string.ui_quick_menu_recent_saved_synced to semantic.statusGood
        SaveSyncState.PENDING -> R.string.ui_quick_menu_recent_saved_pending to semantic.statusWarning
        SaveSyncState.LOCAL_ONLY -> R.string.ui_quick_menu_recent_saved_local to theme.textSecondary
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(Dimens.spacingSm)
                .background(color, CircleShape)
        )
        val saved = stringResource(textRes, savedAt)
        Text(
            text = status.versionName?.let { stringResource(R.string.save_channels_row_fact_joined, it, saved) } ?: saved,
            style = LocalArgosyType.current.body,
            color = theme.textPrimary
        )
    }
}
