package com.nendo.argosy.ui.components.recap

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.data.model.PlayDay
import com.nendo.argosy.domain.model.DigestGame
import com.nendo.argosy.domain.model.MonthlyDigest
import com.nendo.argosy.domain.model.RecapAwardKind
import com.nendo.argosy.domain.model.SessionUnlock
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.common.tierColor
import com.nendo.argosy.ui.components.GameTitle
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.OverlayPanel
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.LocalUiScale
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.util.formatMonthDay
import com.nendo.argosy.util.formatMonthName
import com.nendo.argosy.util.formatMonthYear
import java.time.YearMonth
import java.time.ZoneId

private const val TOP_GAMES = 3
private const val SHORT_TOP_GAMES = 2
private const val UNLOCK_COLUMNS = 2
private const val RECAP_FACT_SEPARATOR = " · "

private val MonthlyInset: Dp get() = Dimens.spacingXl

@Composable
fun MonthlyRecapCard(
    state: MonthlyRecapCardState,
    cursor: RecapCursor,
    onClose: () -> Unit,
    onCurrent: (Int) -> Unit
) {
    BoxWithConstraints(contentAlignment = Alignment.Center) {
        val short = RecapLayout.isShort(maxHeight.value)
        val narrow = !LocalUiScale.current.aspectRatioClass.isWide
        val recap = ComponentDefaults.UnlockRecap
        RecapCardFrame(
            maxWidth = recap.monthlyCardMaxWidthDp.dp,
            cursor = cursor,
            header = { MonthHeading(state.month) },
            actions = null,
            headerAction = { DoneButton(onClose) },
            margin = recap.monthlyCardMarginDp.dp,
            inset = MonthlyInset,
            verticalPadding = recap.monthlyCardPaddingVerticalDp.dp
        ) {
            when (state) {
                is MonthlyRecapCardState.Empty ->
                    StatusLine(stringResource(R.string.ui_monthly_recap_empty, formatMonthName(state.month)))
                is MonthlyRecapCardState.Failed ->
                    StatusLine(stringResource(R.string.ui_monthly_recap_failed, formatMonthName(state.month)))
                is MonthlyRecapCardState.Ready -> DigestContent(
                    digest = state.digest,
                    cursor = cursor,
                    short = short,
                    narrow = narrow,
                    onCurrent = onCurrent
                )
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
                HeadlineNumbers(digest, large = false)
            }
        }
    }
}

@Composable
private fun MonthHeading(month: YearMonth) {
    GroupHeader(title = stringResource(R.string.ui_monthly_recap_eyebrow), inset = false)
    Spacer(modifier = Modifier.height(Dimens.spacingSm))
    Text(
        text = formatMonthYear(month),
        style = LocalArgosyType.current.hero,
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
        modifier = Modifier.padding(horizontal = MonthlyInset, vertical = Dimens.spacingLg)
    )
}

@Composable
private fun PartHeading(text: String, first: Boolean, trailing: String? = null) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val top = if (first) Dimens.spacingMd else ComponentDefaults.UnlockRecap.monthlyPartGapDp.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MonthlyInset)
            .padding(top = top, bottom = Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        Text(
            text = text,
            style = type.sectionTitle.copy(fontWeight = FontWeight.Bold),
            color = theme.textPrimary,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) {
            Text(text = trailing, style = type.fact, color = theme.textSecondary, maxLines = 1)
        }
    }
}

@Composable
private fun DigestContent(
    digest: MonthlyDigest,
    cursor: RecapCursor,
    short: Boolean,
    narrow: Boolean,
    onCurrent: (Int) -> Unit
) {
    val topUnlocks = remember(digest.unlocks) { RecapTopUnlocks.pick(digest.unlocks) }
    val topGames = remember(digest.topGames, short) {
        digest.topGames.take(if (short) SHORT_TOP_GAMES else TOP_GAMES)
    }
    val hasHighlights = digest.sessionCount > 0 || topGames.isNotEmpty() || topUnlocks.isNotEmpty()
    if (hasHighlights) {
        PartHeading(stringResource(R.string.ui_monthly_recap_highlights), first = true)
    }
    if (digest.sessionCount > 0) Headline(digest, narrow)
    if (topGames.isNotEmpty() || topUnlocks.isNotEmpty()) {
        Spacer(modifier = Modifier.height(Dimens.spacingLg))
        TopLists(topGames, topUnlocks, narrow)
    }
    val hasAchievements = digest.unlocks.isNotEmpty() || digest.awards.isNotEmpty()
    if (hasAchievements || digest.music != null) {
        PartHeading(
            text = stringResource(R.string.ui_monthly_recap_full_month),
            first = !hasHighlights,
            trailing = digest.longestSessionMs.takeIf { it > 0L }?.let {
                stringResource(R.string.ui_monthly_recap_longest_session_fact, playTime(it))
            }
        )
    }
    if (hasAchievements) UnlocksSection(digest, cursor, short, narrow, onCurrent)
    digest.music?.let { music ->
        Spacer(modifier = Modifier.height(Dimens.spacingLg))
        ListHeading(
            title = stringResource(R.string.ui_monthly_recap_music_heading),
            trailing = playTime(music.listenedMs),
            modifier = Modifier.padding(horizontal = MonthlyInset)
        )
        Spacer(modifier = Modifier.height(Dimens.spacingSm))
        Box(modifier = Modifier.padding(horizontal = MonthlyInset - Dimens.spacingLg)) {
            RecapMusicSection(music, short)
        }
    }
}

@Composable
private fun ListHeading(title: String, modifier: Modifier = Modifier, trailing: String? = null) {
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
private fun Headline(digest: MonthlyDigest, narrow: Boolean) {
    val recap = ComponentDefaults.UnlockRecap
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MonthlyInset)
    ) {
        if (maxWidth >= recap.monthlyStackWidthDp.dp) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(if (narrow) Dimens.spacingXl else Dimens.spacingXxl),
                verticalAlignment = Alignment.Top
            ) {
                HeadlineNumbers(
                    digest = digest,
                    large = true,
                    modifier = Modifier.weight(1f).padding(top = recap.monthlyNumbersTopDp.dp)
                )
                MonthCalendar(
                    digest = digest,
                    modifier = Modifier.width(
                        if (narrow) recap.monthlyCalendarColumnNarrowDp.dp else recap.monthlyCalendarColumnDp.dp
                    )
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingLg)) {
                HeadlineNumbers(digest, large = false)
                MonthCalendar(digest)
            }
        }
    }
}

@Composable
private fun HeadlineNumbers(digest: MonthlyDigest, large: Boolean, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
        HeadlineNumber(
            label = stringResource(R.string.ui_monthly_recap_number_time),
            value = playTime(digest.totalActiveMs),
            large = large,
            modifier = Modifier.weight(1f)
        )
        HeadlineNumber(
            label = stringResource(R.string.ui_monthly_recap_number_sessions),
            value = digest.sessionCount.toString(),
            large = large,
            modifier = Modifier.weight(1f)
        )
        HeadlineNumber(
            label = stringResource(R.string.ui_monthly_recap_number_days),
            value = digest.daysPlayed.toString(),
            suffix = stringResource(R.string.ui_monthly_recap_days_of, digest.days.size),
            large = large,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun HeadlineNumber(
    label: String,
    value: String,
    large: Boolean,
    modifier: Modifier = Modifier,
    suffix: String? = null
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val size = if (large) type.hero else type.sectionTitle
    val suffixSize = if (large) type.sectionTitle else type.fact
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
        Text(text = label, style = type.caption, color = theme.textFaint, maxLines = 1)
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
            Text(
                text = value,
                style = type.fact.copy(fontSize = size.fontSize, lineHeight = size.lineHeight),
                color = theme.textPrimary,
                maxLines = 1,
                modifier = Modifier.alignByBaseline()
            )
            if (suffix != null) {
                Text(
                    text = suffix,
                    style = type.fact.copy(fontSize = suffixSize.fontSize, lineHeight = suffixSize.lineHeight),
                    color = theme.textFaint,
                    maxLines = 1,
                    modifier = Modifier.alignByBaseline()
                )
            }
        }
    }
}

@Composable
private fun MonthCalendar(digest: MonthlyDigest, modifier: Modifier = Modifier) {
    val busiest = digest.busiestDayIndex
    val gap = ComponentDefaults.UnlockRecap.calendarGapDp.toFloat()
    BoxWithConstraints(modifier = modifier) {
        val cell = MonthGridLayout.cellDp(
            availableDp = maxWidth.value,
            gapDp = gap,
            minDp = ComponentDefaults.UnlockRecap.calendarCellMinDp.toFloat(),
            maxDp = ComponentDefaults.UnlockRecap.calendarCellMaxDp.toFloat()
        )
        Column {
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
    Spacer(modifier = Modifier.height(Dimens.spacingSm))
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
private fun TopLists(topGames: List<DigestGame>, topUnlocks: List<SessionUnlock>, narrow: Boolean) {
    val recap = ComponentDefaults.UnlockRecap
    val gamesWeight = RecapLayout.topGamesShare(narrow, recap.monthlyTopGamesNarrowShareRatio)
    val rowGap = Arrangement.spacedBy(recap.rowGapDp.dp)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = MonthlyInset),
        horizontalArrangement = Arrangement.spacedBy(if (narrow) Dimens.spacingMd else Dimens.spacingXl)
    ) {
        if (topGames.isNotEmpty()) {
            Column(modifier = Modifier.weight(gamesWeight), verticalArrangement = rowGap) {
                ListHeading(title = stringResource(R.string.ui_monthly_recap_top_games_heading))
                Spacer(modifier = Modifier.height(Dimens.spacingXs))
                topGames.forEach { game -> TopGameRow(game, narrow) }
            }
        }
        if (topUnlocks.isNotEmpty()) {
            Column(modifier = Modifier.weight(1f - gamesWeight), verticalArrangement = rowGap) {
                ListHeading(title = stringResource(R.string.ui_monthly_recap_top_unlocks_heading))
                Spacer(modifier = Modifier.height(Dimens.spacingXs))
                topUnlocks.forEach { unlock -> RecapTopUnlockRow(unlock, narrow = narrow) }
            }
        }
    }
}

@Composable
private fun TopGameRow(game: DigestGame, narrow: Boolean) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    RecapRowSurface(narrow = narrow) {
        val coverModifier = Modifier
            .size(
                ComponentDefaults.UnlockRecap.rowCoverWidthDp.dp,
                ComponentDefaults.UnlockRecap.rowCoverHeightDp.dp
            )
            .clip(RoundedCornerShape(Dimens.radiusSmall))
            .background(theme.surfaceSunken)
        if (game.coverPath != null) {
            AsyncImage(
                model = game.coverPath,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = coverModifier
            )
        } else {
            Box(modifier = coverModifier)
        }
        Column(modifier = Modifier.weight(1f)) {
            GameTitle(
                title = game.gameTitle,
                titleStyle = type.row.copy(fontWeight = FontWeight.SemiBold),
                titleColor = theme.textPrimary,
                maxLines = 1
            )
            if (game.isNewFavorite) {
                Text(
                    text = stringResource(R.string.ui_monthly_recap_top_games_new),
                    style = type.fact.copy(fontStyle = FontStyle.Italic),
                    color = theme.textFaint,
                    maxLines = 1
                )
            }
        }
        Text(
            text = playTime(game.activeMs),
            style = type.body.copy(
                fontFamily = type.fact.fontFamily,
                fontFeatureSettings = type.fact.fontFeatureSettings
            ),
            color = theme.textPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun UnlocksSection(
    digest: MonthlyDigest,
    cursor: RecapCursor,
    short: Boolean,
    narrow: Boolean,
    onCurrent: (Int) -> Unit
) {
    val recap = ComponentDefaults.UnlockRecap
    val masteries = digest.awards.count { it.kind == RecapAwardKind.MASTERED }
    val points = digest.unlocks.sumOf { it.points ?: 0 }
    val trailing = listOfNotNull(
        pluralStringResource(R.plurals.ui_monthly_recap_unlocked_count, digest.unlocks.size, digest.unlocks.size),
        stringResource(R.string.ui_recap_unlock_points, points).takeIf { points > 0 },
        pluralStringResource(R.plurals.ui_monthly_recap_mastery_count, masteries, masteries).takeIf { masteries > 0 }
    ).joinToString(RECAP_FACT_SEPARATOR)
    ListHeading(
        title = stringResource(R.string.ui_monthly_recap_unlocks_heading),
        trailing = trailing,
        modifier = Modifier.padding(horizontal = MonthlyInset)
    )
    RecapSpotlight.of(digest.unlocks, cursor.currentIndex)?.let { spotlight ->
        Spacer(modifier = Modifier.height(Dimens.spacingSm))
        UnlockRevealRow(
            unlocks = digest.unlocks,
            currentIndex = spotlight.position - 1,
            scrubs = cursor.scrubs,
            onCurrent = onCurrent,
            short = short,
            revealOnVisible = true,
            large = !narrow
        )
        Spacer(modifier = Modifier.height(Dimens.spacingSm))
        UnlockDetailPanel(spotlight, short, showGame = true)
        Spacer(modifier = Modifier.height(Dimens.spacingSm))
    }
    Spacer(modifier = Modifier.height(Dimens.spacingSm))
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = MonthlyInset),
        verticalArrangement = Arrangement.spacedBy(recap.rowGapDp.dp)
    ) {
        digest.unlocks.chunked(UNLOCK_COLUMNS).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(if (narrow) Dimens.spacingMd else Dimens.spacingXl)) {
                pair.forEach { unlock ->
                    RecapTopUnlockRow(unlock, modifier = Modifier.weight(1f), narrow = narrow)
                }
                repeat(UNLOCK_COLUMNS - pair.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
    if (digest.awards.isNotEmpty()) {
        val awards = digest.awards.map { award ->
            val kind = stringResource(award.kind.labelRes)
            RecapAwardLine(
                text = stringResource(R.string.ui_monthly_recap_award_line, kind, award.gameTitle),
                kind = kind,
                color = award.kind.tierColor
            )
        }
        Spacer(modifier = Modifier.height(Dimens.spacingMd))
        Text(
            text = recapAwardsLine(awards, RECAP_FACT_SEPARATOR),
            style = LocalArgosyType.current.fact,
            color = LocalArgosyTheme.current.textSecondary,
            modifier = Modifier.fillMaxWidth().padding(horizontal = MonthlyInset)
        )
    }
}

@Composable
private fun playTime(ms: Long): String = RecapPlayTime.of(LocalContext.current, ms)
