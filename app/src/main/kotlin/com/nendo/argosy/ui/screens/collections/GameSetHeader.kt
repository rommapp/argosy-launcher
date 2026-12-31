package com.nendo.argosy.ui.screens.collections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.gamesview.GamesViewHeaderAction
import com.nendo.argosy.ui.gamesview.GamesViewHeaderActionButton
import com.nendo.argosy.ui.gamesview.GamesViewRegion
import com.nendo.argosy.ui.gamesview.GamesViewViewButton
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

@Composable
internal fun GameSetHeader(
    title: String,
    facts: String,
    backDescription: String,
    searchDescription: String,
    onBack: () -> Unit,
    onSearchOpen: () -> Unit,
    onViewClick: () -> Unit,
    focusedStop: GamesViewRegion?,
    modifier: Modifier = Modifier,
    action: GamesViewHeaderAction? = null,
    onActionClick: () -> Unit = {}
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val tokens = ComponentDefaults.GamesView
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = tokens.headerInsetStartDp.dp,
                top = tokens.headerInsetTopDp.dp,
                end = tokens.headerInsetStartDp.dp
            ),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        IconActionButton(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = backDescription,
            onClick = onBack
        )
        Column(modifier = Modifier.weight(1f).padding(start = Dimens.spacingXs)) {
            Text(
                text = title,
                style = type.screenTitle,
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = facts,
                style = type.fact,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconActionButton(
            icon = Icons.Default.Search,
            contentDescription = searchDescription,
            onClick = onSearchOpen
        )
        if (action != null) {
            GamesViewHeaderActionButton(
                action = action,
                focused = focusedStop == GamesViewRegion.ACTION_BUTTON,
                onClick = onActionClick
            )
        }
        GamesViewViewButton(focused = focusedStop == GamesViewRegion.VIEW_BUTTON, onClick = onViewClick)
    }
}

@Composable
internal fun GameSetEmpty(icon: ImageVector, title: String, subtitle: String? = null) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = theme.textFaint,
                modifier = Modifier.size(Dimens.iconXl)
            )
            Text(text = title, style = type.row, color = theme.textSecondary, textAlign = TextAlign.Center)
            if (subtitle != null) {
                Text(text = subtitle, style = type.body, color = theme.textFaint, textAlign = TextAlign.Center)
            }
        }
    }
}
