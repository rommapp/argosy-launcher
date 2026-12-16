package com.nendo.argosy.ui.screens.collections

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.util.clickableNoFocus

@Composable
internal fun CollectionSearchButton(
    isFocused: Boolean,
    contentDescription: String,
    onClick: () -> Unit
) {
    Icon(
        Icons.Default.Search,
        contentDescription = contentDescription,
        tint = LocalArgosyTheme.current.textPrimary,
        modifier = Modifier
            .clip(CircleShape)
            .argosyFocusIndicators(
                focused = isFocused,
                indicators = FocusIndicators.Button,
                shape = CircleShape
            )
            .clickableNoFocus(onClick = onClick)
            .padding(Dimens.spacingMd)
    )
}
