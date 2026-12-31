package com.nendo.argosy.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme

private const val BOLT_OVERLAP = 0.58f
private const val BOLT_STAGGER = 0.14f

enum class PowerUse { LOW, MEDIUM, HIGH }

@Composable
fun PowerMeter(use: PowerUse, description: String, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val lit = when (use) {
        PowerUse.LOW -> theme.statusGood
        PowerUse.MEDIUM -> theme.statusWarning
        PowerUse.HIGH -> theme.statusCritical
    }
    val size = Dimens.iconSm
    Row(
        modifier = modifier.semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(-size * BOLT_OVERLAP)
    ) {
        PowerUse.entries.forEach { step ->
            val shift = if (step == PowerUse.MEDIUM) -BOLT_STAGGER else BOLT_STAGGER
            Icon(
                imageVector = Icons.Default.Bolt,
                contentDescription = null,
                tint = if (step <= use) lit else theme.textDisabled,
                modifier = Modifier.offset(y = size * shift).size(size)
            )
        }
    }
}
