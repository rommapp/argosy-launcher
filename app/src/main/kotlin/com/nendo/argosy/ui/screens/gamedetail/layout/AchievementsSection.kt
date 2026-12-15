package com.nendo.argosy.ui.screens.gamedetail.layout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.core.game.AchievementType
import com.nendo.argosy.core.game.AchievementUi
import com.nendo.argosy.ui.common.achievementTypeLabelRes
import com.nendo.argosy.ui.common.achievements.AchievementCommentsController
import com.nendo.argosy.ui.common.achievements.AchievementCommentsPane
import com.nendo.argosy.ui.common.achievements.CommentsKeyEntry
import com.nendo.argosy.ui.common.achievements.rememberAchievementCommentsInput
import com.nendo.argosy.ui.common.descriptionText
import com.nendo.argosy.ui.common.titleText
import com.nendo.argosy.ui.common.worthText
import com.nendo.argosy.ui.components.AchievementBadge
import com.nendo.argosy.ui.components.AchievementBadgeTier
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.accentColor
import com.nendo.argosy.ui.components.achievementBadgeTier
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.ChoiceChip
import com.nendo.argosy.ui.primitives.RowIcon
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.rowSupportingColor
import com.nendo.argosy.ui.screens.gamedetail.ACHIEVEMENT_FILTER_STOPS
import com.nendo.argosy.ui.screens.gamedetail.AchievementFilter
import com.nendo.argosy.ui.screens.gamedetail.GameDetailUi
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.scrollEdgeFade

private const val PERCENT = 100

@Composable
internal fun AchievementsSection(
    game: GameDetailUi,
    rows: List<AchievementUi>,
    filter: AchievementFilter,
    focusedIndex: Int,
    comments: AchievementCommentsController,
    onFilter: (AchievementFilter) -> Unit,
    onRowTap: (Int) -> Unit,
    onOpenKeySettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = ComponentDefaults.GameDetail
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val tally = remember(game.achievements) { achievementTally(game.achievements) }
    val total = tally.total
    val unlocked = tally.unlocked
    val points = tally.points
    val showsPlayerShare = tally.showsPlayerShare
    val openComments by comments.state.collectAsState()
    Column(modifier = modifier.fillMaxSize()) {
        SectionHeader(game = game) {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = stringResource(
                        R.string.gamedetail_achievement_list_progress,
                        unlocked,
                        total,
                        if (total > 0) unlocked * PERCENT / total else 0
                    ),
                    style = type.row.copy(fontWeight = FontWeight.Bold),
                    color = theme.textPrimary,
                    maxLines = 1
                )
                if (!showsPlayerShare) {
                    Text(
                        text = pluralStringResource(R.plurals.gamedetail_achievement_list_points, points, points),
                        style = type.fact,
                        color = theme.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(tokens.miniHeaderGapDp.dp))
        ArgosyProgressBar(
            progress = if (total > 0) unlocked / total.toFloat() else 0f,
            tint = ColorTokens.Domain.trophyAmber,
            modifier = Modifier
                .fillMaxWidth()
                .height(tokens.progressHeightDp.dp)
        )
        val shownComments = openComments
        if (shownComments != null) {
            ModalInputEffect(
                active = true,
                handler = rememberAchievementCommentsInput(comments, CommentsKeyEntry.SETTINGS, onOpenKeySettings)
            )
            AchievementCommentsPane(
                state = shownComments,
                controller = comments,
                keyEntry = CommentsKeyEntry.SETTINGS,
                onOpenKeySettings = onOpenKeySettings,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(0.dp)
            )
            return@Column
        }
        Row(
            modifier = Modifier.padding(vertical = Dimens.spacingMd),
            horizontalArrangement = Arrangement.spacedBy(tokens.chipGapDp.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AchievementFilter.entries.forEach { entry ->
                ChoiceChip(
                    label = stringResource(
                        entry.labelRes,
                        when (entry) {
                            AchievementFilter.ALL -> total
                            AchievementFilter.UNLOCKED -> unlocked
                            AchievementFilter.LOCKED -> total - unlocked
                        }
                    ),
                    selected = entry == filter,
                    focused = focusedIndex == entry.ordinal,
                    onClick = { onFilter(entry) }
                )
            }
            if (showsPlayerShare) {
                Text(
                    text = stringResource(R.string.gamedetail_achievement_list_player_share),
                    style = type.fact,
                    color = theme.textSecondary,
                    textAlign = TextAlign.End,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        val focusedRow = focusedIndex - ACHIEVEMENT_FILTER_STOPS
        val listState = rememberLazyListState()
        FocusedScroll(listState = listState, focusedIndex = focusedRow)
        BoxWithConstraints(modifier = Modifier.weight(1f)) {
            val dateBelow = maxWidth < tokens.achievementDateInlineMinWidthDp.dp
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(bottom = Dimens.spacingXl),
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEdgeFade(listState)
            ) {
                itemsIndexed(rows, key = { _, achievement -> achievement.key }) { index, achievement ->
                    AchievementListRow(
                        achievement = achievement,
                        focused = index == focusedRow,
                        dateBelow = dateBelow,
                        onClick = { onRowTap(index) }
                    )
                }
            }
        }
    }
}

private val AchievementFilter.labelRes: Int
    get() = when (this) {
        AchievementFilter.ALL -> R.string.gamedetail_achievements_filter_all
        AchievementFilter.UNLOCKED -> R.string.gamedetail_achievements_filter_unlocked
        AchievementFilter.LOCKED -> R.string.gamedetail_achievements_filter_locked
    }

internal data class AchievementTally(
    val total: Int,
    val unlocked: Int,
    val points: Int,
    val showsPlayerShare: Boolean
)

internal fun achievementTally(achievements: List<AchievementUi>): AchievementTally {
    val unlocked = achievements.filter { it.isUnlocked }
    return AchievementTally(
        total = achievements.size,
        unlocked = unlocked.size,
        points = unlocked.sumOf { it.points ?: 0 },
        showsPlayerShare = achievements.isNotEmpty() && achievements.all { it.points == null }
    )
}

private fun achievementTypeIcon(type: String?): ImageVector? = when (type) {
    AchievementType.MISSABLE -> Icons.Default.ErrorOutline
    AchievementType.PROGRESSION -> Icons.Default.Flag
    AchievementType.WIN_CONDITION -> Icons.Default.EmojiEvents
    else -> null
}

@Composable
private fun AchievementListRow(
    achievement: AchievementUi,
    focused: Boolean,
    dateBelow: Boolean,
    onClick: () -> Unit
) {
    val tokens = ComponentDefaults.GameDetail
    val tier = achievementBadgeTier(achievement.isUnlocked, achievement.isUnlockedHardcore)
    val locked = tier == AchievementBadgeTier.LOCKED
    val context = LocalContext.current
    val unlockedDate = achievement.unlockedAtMillis?.let { unlockedAt ->
        android.text.format.DateFormat.getMediumDateFormat(context).format(java.util.Date(unlockedAt))
    }
    ArgosyRow(focused = focused, onClick = onClick) {
        AchievementBadge(
            badgePath = achievement.badgeUrl.takeUnless { achievement.isConcealed },
            tier = tier,
            size = tokens.achievementBadgeDp.dp,
            contentDescription = null
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .alpha(if (locked) tokens.lockedContentAlpha else 1f)
        ) {
            RowText(
                label = achievement.titleText(),
                supporting = achievement.descriptionText(),
                focused = focused,
                labelMaxLines = 1,
                supportingMaxLines = 2
            )
            if (dateBelow && unlockedDate != null) {
                AchievementDate(date = unlockedDate)
            }
        }
        achievementTypeIcon(achievement.type)?.let { icon ->
            RowIcon(
                icon = icon,
                focused = focused,
                size = Dimens.iconSm,
                contentDescription = achievementTypeLabelRes(achievement.type)?.let { stringResource(it) }
            )
        }
        if (!dateBelow && unlockedDate != null) {
            AchievementDate(date = unlockedDate)
        }
        if (achievement.raId != null) {
            RowIcon(icon = Icons.AutoMirrored.Filled.Chat, focused = focused, size = Dimens.iconSm)
        }
        Text(
            text = achievement.points?.toString() ?: achievement.worthText().orEmpty(),
            style = LocalArgosyType.current.fact,
            color = tier.accentColor(),
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.widthIn(min = tokens.pointsMinWidthDp.dp)
        )
    }
}

@Composable
private fun AchievementDate(date: String) {
    Text(
        text = date,
        style = LocalArgosyType.current.body,
        color = rowSupportingColor(),
        maxLines = 1
    )
}
