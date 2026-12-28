package com.nendo.argosy.ui.screens.social

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.pageCardFill
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus

private const val MOST_UNREAD_SHOWN = 99

@Composable
internal fun SocialTabStrip(
    selectedTab: SocialTab,
    focused: Boolean,
    unreadCount: Int,
    onTabSelected: (SocialTab) -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Row(
        modifier = Modifier.fillMaxWidth().height(ComponentDefaults.Social.stripHeightDp.dp),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        SocialTab.entries.forEach { tab ->
            val isSelected = tab == selectedTab
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(if (isSelected) pageCardFill() else Color.Transparent, shape)
                    .argosyFocusIndicators(focused = focused && isSelected, indicators = FocusIndicators.TabRow, shape = shape)
                    .clip(shape)
                    .clickableNoFocus { onTabSelected(tab) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm, Alignment.CenterHorizontally)
            ) {
                Text(
                    text = stringResource(
                        when (tab) {
                            SocialTab.FEED -> R.string.social_tabbar_feed
                            SocialTab.FRIENDS -> R.string.social_tabbar_friends
                            SocialTab.NOTIFICATIONS -> R.string.social_tabbar_alerts
                            SocialTab.PROFILE -> R.string.social_tabbar_profile
                        }
                    ),
                    style = type.body.copy(fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold),
                    color = if (isSelected) theme.textPrimary else theme.textFaint,
                    maxLines = 1
                )
                if (tab == SocialTab.NOTIFICATIONS && unreadCount > 0) {
                    CountBadge(
                        text = if (unreadCount > MOST_UNREAD_SHOWN) {
                            stringResource(R.string.social_tabbar_unread_overflow)
                        } else {
                            unreadCount.toString()
                        }
                    )
                }
            }
        }
    }
}
