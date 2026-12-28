package com.nendo.argosy.ui.gamesview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.primitives.actionButtonIconColor
import com.nendo.argosy.ui.primitives.actionButtonLabelColor
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

/**
 * What a header's Search and Filter buttons show: the search in effect, blank for none, and how
 * many other filters are on.
 */
data class GamesViewHeaderFilters(val searchTerm: String = "", val activeCount: Int = 0)

/**
 * Search and Filter as header buttons. A search in effect takes the place of the Search label, and
 * the number of filters sits on Filter. [labelled] is false where the header has no room for words,
 * and [showsTerm] where it has none for the search either.
 */
@Composable
fun GamesViewFilterButtons(
    filters: GamesViewHeaderFilters,
    focusedRegion: GamesViewRegion?,
    labelled: Boolean,
    onSearchClick: () -> Unit,
    onFilterClick: () -> Unit,
    showsTerm: Boolean = true
) {
    val term = filters.searchTerm.trim()
    val searchLabel = stringResource(R.string.gamesview_header_search)
    val filterLabel = stringResource(R.string.gamesview_header_filter)
    Row(horizontalArrangement = Arrangement.spacedBy(if (showsTerm) Dimens.spacingSm else 0.dp)) {
        HeaderFilterButton(
            icon = Icons.Default.Search,
            description = searchLabel,
            label = term.takeIf { it.isNotEmpty() && showsTerm } ?: searchLabel.takeIf { labelled },
            isOn = term.isNotEmpty(),
            focused = focusedRegion == GamesViewRegion.SEARCH_BUTTON,
            onClick = onSearchClick,
            compact = !showsTerm
        )
        HeaderFilterButton(
            icon = Icons.Default.FilterList,
            description = filterLabel,
            label = filterLabel.takeIf { labelled },
            isOn = filters.activeCount > 0,
            focused = focusedRegion == GamesViewRegion.FILTER_BUTTON,
            onClick = onFilterClick,
            compact = !showsTerm,
            count = filters.activeCount
        )
    }
}

@Composable
private fun HeaderFilterButton(
    icon: ImageVector,
    description: String,
    label: String?,
    isOn: Boolean,
    focused: Boolean,
    onClick: () -> Unit,
    compact: Boolean,
    count: Int = 0
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val tokens = ComponentDefaults.ActionButton
    if (compact && label == null && count == 0) {
        IconActionButton(
            icon = icon,
            contentDescription = description,
            onClick = onClick,
            focused = focused,
            tint = theme.accent.takeIf { isOn }
        )
        return
    }
    ActionButton(onClick = onClick, focused = focused) {
        Icon(
            imageVector = icon,
            contentDescription = description.takeIf { it != label },
            tint = if (isOn) theme.accent else actionButtonIconColor(focused = focused),
            modifier = Modifier.size(tokens.iconSize.dp)
        )
        if (label != null) {
            Spacer(modifier = Modifier.width(tokens.iconGap.dp))
            Text(
                text = label,
                style = type.body.copy(fontWeight = FontWeight.Bold),
                color = if (isOn) theme.textPrimary else actionButtonLabelColor(focused = focused),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = ComponentDefaults.GamesView.searchTermMaxWidthDp.dp)
            )
        }
        if (count > 0) {
            Spacer(modifier = Modifier.width(tokens.iconGap.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .background(theme.accent, CircleShape)
                    .widthIn(min = Dimens.iconSm)
                    .padding(horizontal = Dimens.spacingXs)
            ) {
                Text(
                    text = count.toString(),
                    style = type.caption.copy(fontWeight = FontWeight.Bold),
                    color = theme.onAccent,
                    maxLines = 1
                )
            }
        }
    }
}
