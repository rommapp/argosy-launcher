package com.nendo.argosy.ui.components.recap

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.SessionUnlock
import com.nendo.argosy.ui.common.recapTierColor
import com.nendo.argosy.ui.common.recapTierLabelRes
import com.nendo.argosy.ui.common.recapTypeLabelRes
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.util.formatMonthDay

private const val UNLOCK_FACT_SEPARATOR = " · "

@Composable
private fun unlockTierInk(unlock: SessionUnlock): Color {
    val dark = LocalArgosyTheme.current.isDark
    return when {
        unlock.isHardcore && dark -> ColorTokens.Domain.AchievementTier.HardcoreInk.dark
        unlock.isHardcore -> ColorTokens.Domain.AchievementTier.HardcoreInk.light
        dark -> ColorTokens.Domain.AchievementTier.SoftcoreInk.dark
        else -> ColorTokens.Domain.AchievementTier.SoftcoreInk.light
    }
}

@Composable
private fun unlockPointsAndDate(unlock: SessionUnlock): String = listOfNotNull(
    unlock.points?.let { stringResource(R.string.ui_recap_unlock_points, it) },
    formatMonthDay(unlock.unlockedAt)
).joinToString(UNLOCK_FACT_SEPARATOR)

@Composable
internal fun unlockFactLine(unlock: SessionUnlock): AnnotatedString {
    val tier = stringResource(
        if (unlock.isHardcore) unlock.recapTierLabelRes else R.string.ui_recap_unlock_tier_unlocked
    )
    val ink = unlockTierInk(unlock)
    val rest = listOfNotNull(
        unlockPointsAndDate(unlock),
        unlock.recapTypeLabelRes?.let { stringResource(it) }
    ).joinToString(UNLOCK_FACT_SEPARATOR)
    return buildAnnotatedString {
        withStyle(SpanStyle(color = ink)) { append(tier) }
        append(UNLOCK_FACT_SEPARATOR)
        append(rest)
    }
}

@Composable
internal fun RecapRowSurface(
    modifier: Modifier = Modifier,
    narrow: Boolean = false,
    content: @Composable RowScope.() -> Unit
) {
    val theme = LocalArgosyTheme.current
    val recap = ComponentDefaults.UnlockRecap
    val inset = if (narrow) recap.rowPaddingNarrowDp.dp else recap.rowPaddingDp.dp
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = recap.rowMinHeightDp.dp)
            .background(
                theme.textPrimary.copy(alpha = ComponentDefaults.RowFrame.restFillAlpha),
                RoundedCornerShape(Dimens.radiusControl)
            )
            .padding(horizontal = inset, vertical = Dimens.spacingXs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(inset),
        content = content
    )
}

@Composable
internal fun RecapTopUnlockRow(unlock: SessionUnlock, modifier: Modifier = Modifier, narrow: Boolean = false) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(ComponentDefaults.UnlockRecap.rowBadgeRadiusDp.dp)
    RecapRowSurface(modifier = modifier, narrow = narrow) {
        AsyncImage(
            model = unlock.badgePath,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(ComponentDefaults.UnlockRecap.rowBadgeSizeDp.dp)
                .border(Dimens.borderMedium, unlock.recapTierColor, shape)
                .padding(Dimens.borderMedium)
                .clip(shape)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = unlock.title.orEmpty(),
                style = type.row.copy(fontWeight = FontWeight.SemiBold),
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            unlock.gameTitle?.takeIf { it.isNotBlank() }?.let { game ->
                Text(
                    text = game,
                    style = type.caption,
                    color = theme.textFaint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Text(
            text = unlockPointsAndDate(unlock),
            style = type.fact,
            color = theme.textSecondary,
            maxLines = 1
        )
    }
}
