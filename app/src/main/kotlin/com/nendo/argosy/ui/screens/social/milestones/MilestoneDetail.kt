package com.nendo.argosy.ui.screens.social.milestones

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.social.milestones.Milestone
import com.nendo.argosy.data.social.milestones.MilestoneCatalog
import com.nendo.argosy.ui.common.localName
import com.nendo.argosy.ui.common.localPurpose
import com.nendo.argosy.ui.common.milestoneAmount
import com.nendo.argosy.ui.common.milestoneStepText
import com.nendo.argosy.ui.components.milestones.rememberMilestoneColors
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.theme.ArgosyType
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.util.formatMonthDay
import java.time.LocalDate
import java.time.ZoneId

private val Tokens = ComponentDefaults.Milestone

/**
 * How big the details are: beside the grid, on a page of their own, or filling the other screen.
 */
enum class MilestoneDetailSize(val medal: Dp) {
    PANE(Tokens.detailMedalDp.dp),
    PAGE(Tokens.detailMedalSmallDp.dp),
    SCREEN(Tokens.detailMedalLargeDp.dp);

    internal fun name(type: ArgosyType): TextStyle = if (this == SCREEN) type.hero else type.sectionTitle

    internal fun purpose(type: ArgosyType): TextStyle =
        if (this == SCREEN) type.sectionTitle.copy(fontWeight = FontWeight.Normal) else type.body

    internal fun label(type: ArgosyType): TextStyle =
        if (this == SCREEN) type.row.copy(fontWeight = FontWeight.Normal) else type.body

    internal fun fact(type: ArgosyType): TextStyle =
        if (this == SCREEN) type.fact.copy(fontSize = type.row.fontSize, lineHeight = type.row.lineHeight) else type.fact
}

@Composable
internal fun MilestoneDetail(details: MilestoneDetails, size: MilestoneDetailSize, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val milestone = details.milestone
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        MilestoneBadge(milestone = milestone, size = size.medal, showsNew = details.isOwn && milestone.isNew)
        Text(
            text = milestone.localName(),
            style = size.name(type),
            color = theme.textPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Dimens.spacingSm)
        )
        if (details.showsPurpose) {
            Text(
                text = milestone.localPurpose(),
                style = size.purpose(type).copy(lineBreak = LineBreak.Heading),
                color = theme.textSecondary,
                textAlign = TextAlign.Center
            )
        }
        Text(
            text = stepLine(milestone, isNew = details.isOwn && milestone.isNew),
            style = size.fact(type),
            color = theme.textSecondary,
            textAlign = TextAlign.Center
        )
        if (details.isOwn && milestone.isEarned) {
            Progress(milestone, size)
            ReachedDays(milestone, size)
        }
    }
}

@Composable
private fun stepLine(milestone: Milestone, isNew: Boolean): String {
    if (!milestone.isEarned) return stringResource(R.string.milestone_detail_not_earned)
    val step = milestoneStepText(milestone.reached.size, milestone.steps.size) ?: stringResource(R.string.milestone_detail_earned)
    return if (isNew) stringResource(R.string.milestone_detail_new, step) else step
}

@Composable
private fun Progress(milestone: Milestone, size: MilestoneDetailSize) {
    val count = milestone.count ?: return
    val next = milestone.next
    Column(modifier = Modifier.fillMaxWidth().padding(top = Dimens.spacingMd)) {
        FactRow(stringResource(R.string.milestone_detail_count), milestoneAmount(count, milestone.unit), size)
        if (next != null) {
            Box(
                modifier = Modifier
                    .padding(vertical = Dimens.spacingXs)
                    .fillMaxWidth()
                    .height(Tokens.progressHeightDp.dp)
                    .clip(CircleShape)
                    .background(LocalArgosyTheme.current.textPrimary.copy(alpha = Tokens.stepToComeAlpha))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((count.toFloat() / next.amount).coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(rememberMilestoneColors().accent, CircleShape)
                )
            }
            FactRow(stringResource(R.string.milestone_detail_next), milestoneAmount(next.amount, milestone.unit), size)
        }
    }
}

@Composable
private fun ReachedDays(milestone: Milestone, size: MilestoneDetailSize) {
    if (MilestoneCatalog[milestone.key]?.hasDates != true) return
    val days = milestone.reached.asReversed().mapNotNull { step -> step.reachedOn?.let(::formatReachedDay)?.let { step.amount to it } }
    if (days.isEmpty()) return
    Column(modifier = Modifier.fillMaxWidth().padding(top = Dimens.spacingMd)) {
        GroupHeader(title = stringResource(R.string.milestone_detail_header_reached), ruled = true, inset = false)
        days.forEach { (amount, day) -> FactRow(milestoneAmount(amount, milestone.unit), day, size) }
    }
}

@Composable
private fun FactRow(label: String, value: String, size: MilestoneDetailSize) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = Tokens.factRowHeightDp.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Text(text = label, style = size.label(type), color = theme.textSecondary, modifier = Modifier.weight(1f))
        Text(text = value, style = size.fact(type), color = theme.textPrimary, maxLines = 1)
    }
}

private fun formatReachedDay(isoDate: String): String? = runCatching {
    formatMonthDay(LocalDate.parse(isoDate.take(ISO_DATE_LENGTH)).atStartOfDay(ZoneId.systemDefault()).toInstant())
}.getOrNull()

private const val ISO_DATE_LENGTH = 10

/**
 * The milestone in focus, on the screen that has no grid.
 */
@Composable
fun MilestoneOnPresentation(details: MilestoneDetails, bottomInset: Dp) {
    Box(
        modifier = Modifier.fillMaxSize().padding(Dimens.spacingLg).padding(bottom = bottomInset),
        contentAlignment = Alignment.Center
    ) {
        MilestoneDetail(details, MilestoneDetailSize.SCREEN, Modifier.widthIn(max = Tokens.detailLargeWidthDp.dp))
    }
}
