package com.nendo.argosy.ui.screens.settings.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.nendo.argosy.ui.primitives.rowRestFill
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

@Composable
internal fun SettingsRowsSkeleton(modifier: Modifier = Modifier, label: String? = null) {
    val fill = rowRestFill()
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val described = if (label == null) Modifier else Modifier.semantics { contentDescription = label }
    Column(
        modifier = modifier.fillMaxWidth().then(described),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        repeat(ComponentDefaults.SettingsFrame.skeletonRows) {
            Box(modifier = Modifier.fillMaxWidth().height(Dimens.menuRowHeight).background(fill, shape))
        }
    }
}
