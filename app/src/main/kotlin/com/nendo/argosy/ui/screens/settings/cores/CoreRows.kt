package com.nendo.argosy.ui.screens.settings.cores

import android.icu.text.ListFormatter
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.reasonRes
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.Icon
import com.nendo.argosy.ui.primitives.RowIcon
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.rowLabelColor
import com.nendo.argosy.ui.primitives.rowValueColor
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.cautionColor

internal data class CoreRowText(val label: String, val supporting: String? = null, val note: CoreNote? = null)

@Composable
internal fun CoreRow(
    text: CoreRowText,
    focused: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    progress: Float? = (text.note as? CoreNote.Downloading)?.let { it.percent / PERCENT },
    isInPopup: Boolean = false,
    trailing: @Composable RowScope.() -> Unit
) {
    ArgosyRow(
        focused = focused,
        restFill = !isInPopup,
        minHeight = if (isInPopup) Dimens.menuRowHeight else Dimens.settingsItemMinHeight,
        onClick = onClick,
        below = progress?.let { fraction ->
            { ArgosyProgressBar(progress = fraction, modifier = Modifier.padding(top = Dimens.spacingXs)) }
        }
    ) {
        if (icon != null) RowIcon(icon = icon, focused = focused)
        RowText(
            label = text.label,
            supporting = text.supporting,
            supportingColor = coreNoteColor(text.note),
            focused = focused,
            modifier = Modifier.weight(1f)
        )
        trailing()
    }
}

@Composable
internal fun CoreRowAction(label: String, focused: Boolean) {
    Text(text = label, style = LocalArgosyType.current.body, color = rowLabelColor(focused), maxLines = 1)
}

@Composable
internal fun CoreMissingMark(focused: Boolean) {
    Icon(
        imageVector = Icons.Default.Download,
        contentDescription = stringResource(R.string.settings_cores_not_downloaded_desc),
        tint = rowValueColor(focused),
        modifier = Modifier.size(Dimens.iconXs)
    )
}

@Composable
private fun coreNoteColor(note: CoreNote?): Color? = when (note) {
    is CoreNote.Failed -> LocalArgosyTheme.current.statusCritical
    CoreNote.Damaged, CoreNote.NeedsBios -> LocalArgosyTheme.current.cautionColor
    is CoreNote.Downloading, is CoreNote.Waiting, null -> null
}

@Composable
internal fun platformNoteText(note: CoreNote): String = when (note) {
    is CoreNote.Downloading -> stringResource(R.string.settings_cores_platform_downloading, note.coreName, note.percent)
    is CoreNote.Waiting -> stringResource(R.string.settings_cores_platform_waiting, note.coreName)
    is CoreNote.Failed ->
        stringResource(R.string.settings_cores_platform_failed, note.coreName, stringResource(note.failure.reasonRes))
    CoreNote.Damaged -> stringResource(R.string.settings_cores_platform_damaged)
    CoreNote.NeedsBios -> stringResource(R.string.settings_cores_platform_needs_bios)
}

@Composable
internal fun downloadedNoteText(note: CoreNote): String = when (note) {
    is CoreNote.Downloading -> stringResource(R.string.settings_cores_downloaded_downloading, note.percent)
    is CoreNote.Waiting -> stringResource(R.string.settings_cores_downloaded_waiting)
    is CoreNote.Failed ->
        stringResource(R.string.settings_cores_downloaded_failed, stringResource(note.failure.reasonRes))
    CoreNote.Damaged, CoreNote.NeedsBios -> stringResource(R.string.settings_cores_downloaded_damaged)
}

@Composable
internal fun joinedNames(names: List<String>): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(names, locale) { ListFormatter.getInstance(locale).format(names) }
}

private const val PERCENT = 100f
