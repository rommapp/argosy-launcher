package com.nendo.argosy.ui.screens.social.milestones

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.social.milestones.Milestone
import com.nendo.argosy.ui.components.milestones.LockedMilestoneMedal
import com.nendo.argosy.ui.components.milestones.MilestoneMedal
import com.nendo.argosy.ui.components.milestones.rememberMilestoneColors
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private val Tokens = ComponentDefaults.Milestone

@Composable
internal fun MilestoneBadge(milestone: Milestone, size: Dp, showsPin: Boolean = false, showsNew: Boolean = false) {
    val theme = LocalArgosyTheme.current
    val gap = Tokens.markGapDp.dp
    Box {
        if (milestone.isEarned) {
            MilestoneMedal(key = milestone.key, total = milestone.steps.size, reached = milestone.reached.size, size = size)
        } else {
            LockedMilestoneMedal(key = milestone.key, size = size)
        }
        if (showsNew) {
            val label = stringResource(R.string.milestone_list_new_desc)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = gap / 2, y = -gap / 2)
                    .background(theme.surfaceBase, CircleShape)
                    .padding(gap)
                    .size(Tokens.newDotDp.dp)
                    .background(rememberMilestoneColors().accent, CircleShape)
                    .semantics { contentDescription = label }
            )
        }
        if (showsPin) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = gap * 2, y = gap * 2)
                    .background(theme.surfaceBase, CircleShape)
                    .padding(gap)
                    .size(Tokens.pinMarkDp.dp)
                    .background(theme.surfaceOverlay, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PushPin,
                    contentDescription = stringResource(R.string.milestone_list_pinned_desc),
                    tint = theme.textPrimary,
                    modifier = Modifier.size(Tokens.pinIconDp.dp)
                )
            }
        }
    }
}
