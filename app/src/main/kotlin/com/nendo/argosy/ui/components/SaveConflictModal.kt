package com.nendo.argosy.ui.components

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.PhoneAndroid
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.domain.model.SnapshotConflictChoice
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.common.subtitleRes
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import java.time.Duration
import java.time.Instant

data class SaveConflictInfo(
    val version: SaveVersion,
    val gameName: String,
    val emulatorId: String,
    val channelName: String?,
    val localTimestamp: Instant,
    val serverTimestamp: Instant,
    val serverDeviceName: String? = null,
    val conflictId: Long? = null,
    val isHardcoreDowngrade: Boolean = false,
    val snapshotConflict: Boolean = false,
    val versionName: String? = null
) {
    val optionCount: Int
        get() = if (snapshotConflict) SnapshotConflictChoice.entries.size + 1 else 2
}

@Composable
fun SaveConflictModal(
    info: SaveConflictInfo,
    focusedButton: Int,
    onKeepLocal: () -> Unit,
    onOverwrite: () -> Unit,
    onSnapshotChoice: (SnapshotConflictChoice) -> Unit
) {
    val localIsNewer = info.localTimestamp.isAfter(info.serverTimestamp)
    val context = LocalContext.current
    val buttons: @Composable RowScope.() -> Unit = {
        ActionButton(
            label = stringResource(R.string.ui_save_conflict_skip),
            onClick = onKeepLocal,
            icon = Icons.AutoMirrored.Filled.ArrowForward,
            focused = focusedButton == 0
        )
        ActionButton(
            label = stringResource(
                if (info.isHardcoreDowngrade) R.string.ui_save_conflict_hardcore_replace else R.string.ui_save_conflict_overwrite
            ),
            onClick = onOverwrite,
            icon = Icons.Default.CloudUpload,
            focused = focusedButton == 1,
            primary = true,
            destructive = true
        )
    }

    Modal(
        baseWidth = Dimens.modalWidth,
        onDismiss = onKeepLocal,
        titleContent = {
            ConflictHeading(
                gameName = info.gameName,
                channel = info.channelName ?: stringResource(R.string.ui_save_conflict_default_slot),
                versionName = info.versionName
            )
        },
        actions = if (info.snapshotConflict) null else buttons
    ) {
        ConflictMessage(
            stringResource(
                if (info.isHardcoreDowngrade) R.string.ui_save_conflict_hardcore_message else R.string.ui_save_conflict_message
            )
        )

        Spacer(modifier = Modifier.height(Dimens.spacingMd))

        if (!info.isHardcoreDowngrade) Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
            SaveSourceRow(
                icon = Icons.Default.PhoneAndroid,
                label = stringResource(R.string.ui_save_conflict_source_local),
                timestamp = info.localTimestamp.toRelativeString(context),
                isNewer = localIsNewer
            )
            SaveSourceRow(
                icon = Icons.Default.Cloud,
                label = stringResource(R.string.ui_save_conflict_source_server),
                subtitle = info.serverDeviceName,
                timestamp = info.serverTimestamp.toRelativeString(context),
                isNewer = !localIsNewer
            )
        }

        if (info.snapshotConflict) {
            Spacer(modifier = Modifier.height(Dimens.spacingMd))
            Column {
                SnapshotConflictChoice.entries.forEachIndexed { index, choice ->
                    ConflictChoiceRow(
                        label = stringResource(choice.labelRes),
                        subtitle = stringResource(choice.subtitleRes),
                        isFocused = focusedButton == index,
                        onClick = { onSnapshotChoice(choice) }
                    )
                }
                ConflictChoiceRow(
                    label = stringResource(R.string.ui_save_conflict_skip),
                    isFocused = focusedButton == SnapshotConflictChoice.entries.size,
                    onClick = onKeepLocal,
                    icon = Icons.AutoMirrored.Filled.ArrowForward
                )
            }
        }
    }
}

@Composable
internal fun ConflictHeading(gameName: String, channel: String, versionName: String?) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ComponentDefaults.Overlay.modalTitleInsetDp.dp),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
        verticalAlignment = Alignment.Bottom
    ) {
        GameTitle(
            title = gameName,
            titleStyle = type.sectionTitle,
            titleColor = theme.textPrimary,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = versionName?.let { stringResource(R.string.save_channels_row_fact_joined, it, channel) } ?: channel,
            style = type.fact,
            color = theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun ConflictMessage(text: String) {
    Text(
        text = text,
        style = LocalArgosyType.current.body,
        color = LocalArgosyTheme.current.textSecondary,
        modifier = Modifier.padding(horizontal = ComponentDefaults.Overlay.modalTitleInsetDp.dp)
    )
}

@Composable
private fun SaveSourceRow(
    icon: ImageVector,
    label: String,
    timestamp: String,
    isNewer: Boolean,
    subtitle: String? = null
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val strength = if (isNewer) theme.textPrimary else theme.textSecondary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ComponentDefaults.Overlay.modalTitleInsetDp.dp, vertical = Dimens.spacingXs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = strength,
            modifier = Modifier.size(Dimens.iconSm)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = type.body,
                fontWeight = if (isNewer) FontWeight.Bold else FontWeight.Normal,
                color = strength
            )
            if (subtitle != null) {
                Text(text = subtitle, style = type.caption, color = theme.textFaint)
            }
        }
        Text(text = timestamp, style = type.fact, color = strength)
    }
}

private fun Instant.toRelativeString(context: Context): String {
    val now = Instant.now()
    val duration = Duration.between(this, now)
    val resources = context.resources
    return when {
        duration.isNegative -> context.getString(R.string.ui_save_conflict_age_future)
        duration.toMinutes() < 1 -> context.getString(R.string.ui_save_conflict_age_now)
        duration.toHours() < 1 -> resources.getQuantityString(
            R.plurals.ui_save_conflict_age_minutes,
            duration.toMinutes().toInt(),
            duration.toMinutes().toInt()
        )
        duration.toDays() < 1 -> resources.getQuantityString(
            R.plurals.ui_save_conflict_age_hours,
            duration.toHours().toInt(),
            duration.toHours().toInt()
        )
        duration.toDays() < 30 -> resources.getQuantityString(
            R.plurals.ui_save_conflict_age_days,
            duration.toDays().toInt(),
            duration.toDays().toInt()
        )
        else -> resources.getQuantityString(
            R.plurals.ui_save_conflict_age_months,
            (duration.toDays() / 30).toInt(),
            (duration.toDays() / 30).toInt()
        )
    }
}
