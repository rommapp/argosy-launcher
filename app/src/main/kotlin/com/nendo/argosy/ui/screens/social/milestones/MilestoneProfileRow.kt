package com.nendo.argosy.ui.screens.social.milestones

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.social.milestones.Milestone
import com.nendo.argosy.data.social.milestones.MilestoneList
import com.nendo.argosy.ui.common.localName
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.screens.social.SocialHeader
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus

private val Tokens = ComponentDefaults.Milestone
private const val RECENT_BESIDE_PINS = 2

/**
 * Somebody's milestones on their profile. [isOwn] adds the marks only their owner sees.
 * [offlineSinceMillis] is when the server last sent them, while it is out of reach.
 */
data class ProfileMilestones(
    val list: MilestoneList,
    val isOwn: Boolean,
    val offlineSinceMillis: Long? = null,
    val onOpen: () -> Unit
)

internal fun profileRowCells(widthDp: Float, isSmall: Boolean): Int =
    if (isSmall) Tokens.rowSmallMax else maxOf(Tokens.rowMin, (widthDp / Tokens.rowCellDp).toInt())

internal fun profileRowMilestones(list: MilestoneList, cells: Int, isSmall: Boolean): List<Milestone> {
    val pinned = list.pinnedEarned
    val most = if (isSmall) minOf(pinned.size + RECENT_BESIDE_PINS, cells) else cells
    return (pinned + list.unpinnedEarned).take(most)
}

@Composable
internal fun MilestoneProfileRow(milestones: ProfileMilestones, focused: Boolean, isSmall: Boolean, onClick: () -> Unit) {
    val list = milestones.list
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
        SocialHeader(
            title = stringResource(R.string.milestone_list_title),
            count = stringResource(R.string.milestone_list_total, list.earnedCount, list.milestones.size)
        )
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.ListRow, shape = shape)
                .clip(shape)
                .clickableNoFocus(onClick = onClick)
                .padding(vertical = Dimens.spacingSm)
        ) {
            val cells = profileRowCells(maxWidth.value, isSmall)
            val shown = profileRowMilestones(list, cells, isSmall)
            if (shown.isEmpty()) {
                Text(
                    text = stringResource(R.string.milestone_list_empty),
                    style = LocalArgosyType.current.body,
                    color = LocalArgosyTheme.current.textSecondary,
                    modifier = Modifier.padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingSm)
                )
            }
            Row {
                shown.forEach { milestone ->
                    ProfileCell(
                        milestone = milestone,
                        isSmall = isSmall,
                        isPinned = milestones.isOwn && milestone.key in list.pinned,
                        isNew = milestones.isOwn && milestone.isNew,
                        modifier = Modifier.width(this@BoxWithConstraints.maxWidth / cells)
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileCell(milestone: Milestone, isSmall: Boolean, isPinned: Boolean, isNew: Boolean, modifier: Modifier) {
    val name = milestone.localName()
    Column(
        modifier = if (isSmall) modifier.semantics { contentDescription = name } else modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        MilestoneBadge(
            milestone = milestone,
            size = if (isSmall) Tokens.rowMedalSmallDp.dp else Tokens.rowMedalDp.dp,
            showsPin = isPinned,
            showsNew = isNew
        )
        if (!isSmall) MilestoneName(name = name, isEarned = true)
    }
}

@Composable
internal fun MilestoneName(name: String, isEarned: Boolean) {
    val theme = LocalArgosyTheme.current
    Text(
        text = name,
        style = LocalArgosyType.current.caption.copy(fontWeight = if (isEarned) FontWeight.SemiBold else FontWeight.Normal),
        color = if (isEarned) theme.textPrimary else theme.textSecondary,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.spacingXs / 2)
    )
}
