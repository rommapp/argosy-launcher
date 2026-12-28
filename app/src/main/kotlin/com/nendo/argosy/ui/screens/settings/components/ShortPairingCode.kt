package com.nendo.argosy.ui.screens.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.components.QrCodeWithOverlay
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

@Composable
internal fun ShortPairingCode(url: String?, code: String?) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
        verticalAlignment = Alignment.CenterVertically
    ) {
        url?.let { QrCodeWithOverlay(data = it, size = ComponentDefaults.Setup.shortQrSizeDp.dp) }
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
            code?.let {
                Text(
                    text = it,
                    style = type.sectionTitle.copy(fontFamily = FontFamily.Monospace),
                    color = theme.textPrimary,
                    maxLines = 1
                )
            }
            url?.let { Text(text = it, style = type.caption, color = theme.textSecondary) }
        }
    }
}
