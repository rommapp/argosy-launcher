package com.nendo.argosy.ui.primitives

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import java.util.Locale

internal fun groupHeaderLabel(title: String, locale: Locale): String = title.uppercase(locale)

/**
 * The one group header. It capitalises [title] for the current locale and draws it in the group
 * header type step at secondary strength, or at disabled strength when [dimmed]. [ruled] fills the
 * offered width and draws a hairline from the label to [trailing]. [inset] pads the header to
 * line its label up with the rows beneath it.
 */
@Composable
fun GroupHeader(
    title: String,
    modifier: Modifier = Modifier,
    ruled: Boolean = false,
    dimmed: Boolean = false,
    inset: Boolean = true,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    val theme = LocalArgosyTheme.current
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()
    Row(
        modifier = modifier
            .then(if (ruled) Modifier.fillMaxWidth() else Modifier)
            .padding(horizontal = if (inset) Dimens.spacingSm else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Text(
            text = groupHeaderLabel(title, locale),
            style = LocalArgosyType.current.groupHeader,
            color = if (dimmed) theme.textDisabled else theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (ruled) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(Dimens.borderThin)
                    .background(theme.hairlineHigh)
            )
        }
        trailing()
    }
}
