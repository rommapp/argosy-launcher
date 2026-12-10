package com.nendo.argosy.ui.components.recap

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.data.model.PlayDay
import com.nendo.argosy.domain.model.MonthlyDigest
import com.nendo.argosy.domain.model.RecapAwardKind
import com.nendo.argosy.domain.model.SessionUnlock
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.common.tierColor
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.playtime.PlayShareBand
import com.nendo.argosy.ui.components.playtime.ShareEntry
import com.nendo.argosy.ui.components.playtime.buildShareSegments
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.OverlayPanel
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.util.formatMonthDay
import com.nendo.argosy.util.formatMonthName
import com.nendo.argosy.util.formatMonthYear
import java.time.YearMonth
import java.time.ZoneId

private const val TOP_GAMES = 3
private const val SHORT_TOP_GAMES = 2
private val RANK_STRENGTHS = listOf(
    ComponentDefaults.RecapRank.firstAlpha,
    ComponentDefaults.RecapRank.secondAlpha,
    ComponentDefaults.RecapRank.thirdAlpha
)

@Composable
fun MonthlyRecapCard(
    state: MonthlyRecapCardState,
    cursor: RecapCursor,
    onClose: () -> Unit,
    onCurrent: (Int) -> Unit
) {
    BoxWithConstraints(contentAlignment = Alignment.Center) {
        val short = RecapLayout.isShort(maxHeight.value)
        RecapCardFrame(
            maxWidth = ComponentDefaults.UnlockRecap.monthlyCardMaxWidthDp.dp,
            cursor = cursor,
            header = { MonthHeading(state.month) },
            actions = null,
            headerAction = { DoneButton(onClose) }
        ) {
            when (state) {
                is MonthlyRecapCardState.Empty ->
                    StatusLine(stringResource(R.string.ui_monthly_recap_empty, formatMonthName(state.month)))
                is MonthlyRecapCardState.Failed ->
                    StatusLine(stringResource(R.string.ui_monthly_recap_failed, formatMonthName(state.month)))
                is MonthlyRecapCardState.Ready -> DigestContent(state.digest, cursor, short, onCurrent)
            }
        }
    }
}

@Composable
private fun DoneButton(onClose: () -> Unit) {
    ActionButton(
        label = stringResource(R.string.ui_monthly_recap_done),
        onClick = onClose,
        primary = true,
        glyph = InputButton.A,
        icon = Icons.Default.Check
    )
}

/**
 * The card the surface not holding [MonthlyRecapCard] shows: the month, its three numbers, and
 * the close action.
 */
@Composable
fun MonthlyRecapCompactCard(state: MonthlyRecapCardState, onClose: () -> Unit) {
    OverlayPanel(
        modifier = Modifier
            .padding(Dimens.spacingLg)
            .widthIn(max = ComponentDefaults.UnlockRecap.cardMaxWidthDp.dp)
            .fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(Dimens.spacingLg)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) { MonthHeading(state.month) }
                DoneButton(onClose)
            }
            val digest = (state as? MonthlyRecapCardState.Ready)?.digest
            if (digest != null && digest.sessionCount > 0) {
                Spacer(modifier = Modifier.height(Dimens.spacingMd))
                HeadlineNumbers(digest)
            }
        }
    }
}

@Composable
private fun MonthHeading(month: YearMonth) {
    Text(
        text = formatMonthYear(month),
        style = LocalArgosyType.current.screenTitle,
        color = LocalArgosyTheme.current.textPrimary,
        maxLines = 1
    )
}

@Composable
private fun StatusLine(text: String) {
    Text(
        text = text,
        style = LocalArgosyType.current.body,
        color = LocalArgosyTheme.current.textSecondary,
        modifier = Modifier.padding(horizontal = Dimens.spacingLg, vertical = Dimens.spacingLg)
    )
}

@Composable
private fun DigestContent(digest: MonthlyDigest, cursor: RecapCursor, short: Boolean, onCurrent: (Int) -> Unit) {
    val topUnlocks = remember(digest.unlocks) { RecapTopUnlocks.pick(digest.unlocks) }
    if (digest.sessionCount > 0) {
        Spacer(modifier = Modifier.height(Dimens.spacingLg))
        Headline(digest)
    }
    if (digest.topGames.isNotEmpty() || topUnlocks.isNotEmpty()) {
        Spacer(modifier = Modifier.height(Dimens.spacingLg))
        TopLists(digest, topUnlocks, short)
    }
    val hasAchievements = digest.unlocks.isNotEmpty() || digest.awards.isNotEmpty()
    if (hasAchievements || digest.music != null) {
        FullMonthHeading(digest)
    }
    if (hasAchievements) {
        AchievementsSection(digest, cursor, short, onCurrent)
    }
    digest.music?.let { music ->
        FullMonthSectionHeading(stringResource(R.string.ui_monthly_recap_music_heading), playTime(music.listenedMs))
        RecapMusicSection(music, short)
    }
}

@Composable
private fun SectionHeading(title: String, trailing: String? = null, modifier: Modifier = Modifier) {
    GroupHeader(
        title = title,
        modifier = modifier,
        ruled = true,
        inset = false,
        trailing = {
            if (trailing != null) {
                Text(
                    text = trailing,
                    style = LocalArgosyType.current.fact,
                    color = LocalArgosyTheme.current.textSecondary,
                    maxLines = 1
                )
            }
        }
    )
}

@Composable
private fun FullMonthSectionHeading(title: String, trailing: String?) {
    Spacer(modifier = Modifier.height(Dimens.spacingLg))
    SectionHeading(title = title, trailing = trailing, modifier = Modifier.padding(horizontal = Dimens.spacingLg))
    Spacer(modifier = Modifier.height(Dimens.spacingSm))
}

@Composable
private fun FullMonthHeading(digest: MonthlyDigest) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Spacer(modifier = Modifier.height(Dimens.spacingLg + Dimens.spacingSm))
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.spacingLg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        Text(
            text = stringResource(R.string.ui_monthly_recap_full_month),
            style = type.sectionTitle,
            color = theme.textPrimary,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        if (digest.longestSessionMs > 0L) {
            Text(
                text = stringResource(
                    R.string.ui_monthly_recap_longest_session_fact,
                    playTime(digest.longestSessionMs)
                ),
                style = type.fact,
                color = theme.textSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun Headline(digest: MonthlyDigest) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacingLg)
    ) {
        if (maxWidth >= ComponentDefaults.UnlockRecap.monthlyStackWidthDp.dp) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HeadlineNumbers(digest, modifier = Modifier.weight(1f))
                MonthCalendar(digest)
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingLg)) {
                HeadlineNumbers(digest)
                MonthCalendar(digest)
            }
        }
    }
}

@Composable
private fun HeadlineNumbers(digest: MonthlyDigest, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
        HeadlineNumber(
            label = stringResource(R.string.ui_monthly_recap_number_time),
            value = playTime(digest.totalActiveMs),
            modifier = Modifier.weight(1f)
        )
        HeadlineNumber(
            label = stringResource(R.string.ui_monthly_recap_number_sessions),
            value = digest.sessionCount.toString(),
            modifier = Modifier.weight(1f)
        )
        HeadlineNumber(
            label = stringResource(R.string.ui_monthly_recap_number_days),
            value = stringResource(R.string.ui_monthly_recap_days_value, digest.daysPlayed, digest.days.size),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun HeadlineNumber(label: String, value: String, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(modifier = modifier) {
        Text(text = label, style = type.caption, color = theme.textSecondary, maxLines = 1)
        Text(
            text = value,
            style = type.fact.copy(
                fontSize = type.sectionTitle.fontSize,
                lineHeight = type.sectionTitle.lineHeight
            ),
            color = theme.textPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun MonthCalendar(digest: MonthlyDigest) {
    val busiest = digest.busiestDayIndex
    val gap = ComponentDefaults.UnlockRecap.calendarGapDp.toFloat()
    BoxWithConstraints {
        val cell = MonthGridLayout.cellDp(
            availableDp = maxWidth.value,
            gapDp = gap,
            minDp = ComponentDefaults.UnlockRecap.calendarCellMinDp.toFloat(),
            maxDp = ComponentDefaults.UnlockRecap.calendarCellMaxDp.toFloat()
        )
        Column(modifier = Modifier.width(MonthGridLayout.widthDp(cell, gap).dp)) {
            MonthPlayGrid(
                month = digest.month,
                days = digest.days,
                busiestIndex = busiest,
                cellSize = cell.dp
            )
            busiest?.let { BusiestDayCaption(digest.days[it]) }
        }
    }
}

@Composable
private fun BusiestDayCaption(day: PlayDay) {
    Spacer(modifier = Modifier.height(Dimens.spacingXs))
    Text(
        text = stringResource(
            R.string.ui_monthly_recap_busiest_day,
            formatMonthDay(day.date.atStartOfDay(ZoneId.systemDefault()).toInstant()),
            playTime(day.activeMs)
        ),
        style = LocalArgosyType.current.fact,
        color = LocalArgosyTheme.current.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun TopLists(digest: MonthlyDigest, topUnlocks: List<SessionUnlock>, short: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.spacingLg),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg)
    ) {
        if (digest.topGames.isNotEmpty()) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
                SectionHeading(title = stringResource(R.string.ui_monthly_recap_top_games_heading))
                if (!short) TopGameCovers(digest)
                TopGamesBand(digest, short)
            }
        }
        if (topUnlocks.isNotEmpty()) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
                SectionHeading(title = stringResource(R.string.ui_monthly_recap_top_unlocks_heading))
                topUnlocks.forEach { unlock -> RecapTopUnlockRow(unlock) }
            }
        }
    }
}

@Composable
private fun TopGameCovers(digest: MonthlyDigest) {
    val covers = remember(digest.topGames) {
        digest.topGames.take(TOP_GAMES).filter { it.coverPath != null }
    }
    if (covers.isEmpty()) return
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
        covers.forEach { game ->
            AsyncImage(
                model = game.coverPath,
                contentDescription = game.gameTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(
                        ComponentDefaults.UnlockRecap.favoriteCoverWidthDp.dp,
                        ComponentDefaults.UnlockRecap.favoriteCoverHeightDp.dp
                    )
                    .clip(RoundedCornerShape(Dimens.radiusSmall))
            )
        }
    }
}

@Composable
private fun TopGamesBand(digest: MonthlyDigest, short: Boolean) {
    val theme = LocalArgosyTheme.current
    val context = LocalContext.current
    val newBadge = stringResource(R.string.ui_monthly_recap_top_games_new)
    val othersLabel = stringResource(R.string.ui_monthly_recap_top_games_others)
    val rankColors: List<Color> = remember(theme.accent) { RANK_STRENGTHS.map { theme.accent.copy(alpha = it) } }
    val othersColor = theme.surfaceOverlay
    val segments = remember(digest.topGames, short, rankColors, othersColor, newBadge, othersLabel, context) {
        buildShareSegments(
            entries = digest.topGames.map { game ->
                ShareEntry(
                    label = game.gameTitle,
                    activeMs = game.activeMs,
                    badge = newBadge.takeIf { game.isNewFavorite }
                )
            },
            limit = if (short) SHORT_TOP_GAMES else TOP_GAMES,
            series = rankColors,
            othersLabel = othersLabel,
            othersColor = othersColor,
            valueLabel = { ms -> RecapPlayTime.of(context, ms) },
            shareLabel = { percent -> context.getString(R.string.ui_monthly_recap_share_percent, percent) }
        )
    }
    PlayShareBand(title = null, segments = segments)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AchievementsSection(
    digest: MonthlyDigest,
    cursor: RecapCursor,
    short: Boolean,
    onCurrent: (Int) -> Unit
) {
    val masteries = digest.awards.count { it.kind == RecapAwardKind.MASTERED }
    val unlocked = pluralStringResource(R.plurals.ui_monthly_recap_unlocked_count, digest.unlocks.size, digest.unlocks.size)
    val trailing = if (masteries > 0) {
        stringResource(
            R.string.ui_monthly_recap_achievements_trailing,
            unlocked,
            pluralStringResource(R.plurals.ui_monthly_recap_mastery_count, masteries, masteries)
        )
    } else {
        unlocked
    }
    FullMonthSectionHeading(stringResource(R.string.ui_monthly_recap_achievements_heading), trailing)
    val spotlight = RecapSpotlight.of(digest.unlocks, cursor.currentIndex)
    if (spotlight != null) {
        UnlockRevealRow(
            unlocks = digest.unlocks,
            currentIndex = spotlight.position - 1,
            scrubs = cursor.scrubs,
            onCurrent = onCurrent,
            short = short,
            revealOnVisible = true
        )
        Spacer(modifier = Modifier.height(Dimens.spacingSm))
        UnlockDetailPanel(spotlight, short, showGame = true)
    }
    if (digest.awards.isNotEmpty()) {
        Spacer(modifier = Modifier.height(Dimens.spacingMd))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.spacingLg)
        ) {
            digest.awards.forEach { award ->
                RecapChip(
                    text = stringResource(
                        R.string.ui_monthly_recap_award_line,
                        stringResource(award.kind.labelRes),
                        award.gameTitle
                    ),
                    color = award.kind.tierColor
                )
            }
        }
    }
}

@Composable
private fun playTime(ms: Long): String = RecapPlayTime.of(LocalContext.current, ms)
