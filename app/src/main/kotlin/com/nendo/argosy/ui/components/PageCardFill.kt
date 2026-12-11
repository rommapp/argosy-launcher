package com.nendo.argosy.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

/**
 * The see-through fill of a card, shelf, selected tab or chosen filter sitting on a page's
 * backdrop, shared by the Library, Collections and Social pages.
 */
@Composable
fun pageCardFill(): Color = LocalArgosyTheme.current.surfaceRaised.copy(alpha = ComponentDefaults.PageCard.fillAlpha)
