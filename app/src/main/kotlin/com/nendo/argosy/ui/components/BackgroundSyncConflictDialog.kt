package com.nendo.argosy.ui.components

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.nendo.argosy.R
import com.nendo.argosy.data.sync.ConflictInfo
import com.nendo.argosy.domain.model.SnapshotConflictChoice
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.common.subtitleRes
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.RowIcon
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.rowValueColor
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyType
import java.time.Duration
import java.time.Instant

@Composable
fun BackgroundSyncConflictDialog(
    conflictInfo: ConflictInfo,
    focusIndex: Int,
    onKeepLocal: () -> Unit,
    onKeepServer: () -> Unit,
    onSkip: () -> Unit,
    versionName: String? = null,
    snapshotConflict: Boolean = false,
    onSnapshotChoice: (SnapshotConflictChoice) -> Unit = {}
) {
    val context = LocalContext.current
    val localTimeStr = conflictInfo.localTimestamp.toRelativeString(context)
    val serverTimeStr = conflictInfo.serverTimestamp.toRelativeString(context)
    val localIsNewer = conflictInfo.localTimestamp.isAfter(conflictInfo.serverTimestamp)

    Modal(
        baseWidth = Dimens.modalWidth,
        onDismiss = onSkip,
        titleContent = {
            ConflictHeading(
                gameName = conflictInfo.gameName,
                channel = conflictInfo.channelName
                    ?: stringResource(R.string.ui_background_conflict_default_slot),
                versionName = versionName
            )
        }
    ) {
        ConflictMessage(
            if (conflictInfo.isHashConflict) {
                stringResource(R.string.ui_background_conflict_message_local_changed)
            } else {
                stringResource(R.string.ui_background_conflict_message_server_newer)
            }
        )

        Spacer(modifier = Modifier.height(Dimens.spacingMd))

        if (snapshotConflict) Column {
            SnapshotConflictChoice.entries.forEachIndexed { index, choice ->
                ConflictChoiceRow(
                    label = stringResource(choice.labelRes),
                    subtitle = stringResource(choice.subtitleRes),
                    isFocused = focusIndex == index,
                    onClick = { onSnapshotChoice(choice) }
                )
            }
            ConflictChoiceRow(
                label = stringResource(R.string.ui_background_conflict_choice_skip),
                subtitle = stringResource(R.string.ui_background_conflict_choice_skip_subtitle),
                isFocused = focusIndex == SnapshotConflictChoice.entries.size,
                onClick = onSkip,
                icon = Icons.AutoMirrored.Filled.ArrowForward
            )
        } else Column {
            ConflictChoiceRow(
                icon = Icons.Default.PhoneAndroid,
                label = stringResource(R.string.ui_background_conflict_choice_local),
                timestamp = localTimeStr,
                isNewer = localIsNewer,
                isFocused = focusIndex == 0,
                onClick = onKeepLocal
            )
            ConflictChoiceRow(
                icon = Icons.Default.Cloud,
                label = stringResource(R.string.ui_background_conflict_choice_server),
                subtitle = conflictInfo.serverDeviceName,
                timestamp = serverTimeStr,
                isNewer = !localIsNewer,
                isFocused = focusIndex == 1,
                onClick = onKeepServer
            )
            ConflictChoiceRow(
                icon = Icons.AutoMirrored.Filled.ArrowForward,
                label = stringResource(R.string.ui_background_conflict_choice_skip),
                subtitle = stringResource(R.string.ui_background_conflict_choice_skip_subtitle),
                isFocused = focusIndex == 2,
                onClick = onSkip
            )
        }
    }
}

@Composable
internal fun ConflictChoiceRow(
    label: String,
    isFocused: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    subtitle: String? = null,
    timestamp: String? = null,
    isNewer: Boolean = false
) {
    val type = LocalArgosyType.current
    ArgosyRow(
        focused = isFocused,
        minHeight = if (subtitle != null) Dimens.menuRowHeightLg else Dimens.menuRowHeight,
        onClick = onClick
    ) {
        if (icon != null) RowIcon(icon = icon, focused = isFocused, size = Dimens.iconSm)
        RowText(
            label = label,
            supporting = subtitle,
            focused = isFocused,
            labelStyle = if (isNewer) type.row.copy(fontWeight = FontWeight.Bold) else type.row,
            supportingStyle = type.caption,
            modifier = Modifier.weight(1f)
        )
        if (timestamp != null) {
            Text(text = timestamp, style = type.fact, color = rowValueColor(isFocused), maxLines = 1)
        }
    }
}

private fun Instant.toRelativeString(context: Context): String {
    val now = Instant.now()
    val duration = Duration.between(this, now)
    val resources = context.resources
    return when {
        duration.isNegative -> context.getString(R.string.ui_background_conflict_age_future)
        duration.toMinutes() < 1 -> context.getString(R.string.ui_background_conflict_age_now)
        duration.toHours() < 1 -> resources.getQuantityString(
            R.plurals.ui_background_conflict_age_minutes,
            duration.toMinutes().toInt(),
            duration.toMinutes().toInt()
        )
        duration.toDays() < 1 -> resources.getQuantityString(
            R.plurals.ui_background_conflict_age_hours,
            duration.toHours().toInt(),
            duration.toHours().toInt()
        )
        duration.toDays() < 30 -> resources.getQuantityString(
            R.plurals.ui_background_conflict_age_days,
            duration.toDays().toInt(),
            duration.toDays().toInt()
        )
        else -> resources.getQuantityString(
            R.plurals.ui_background_conflict_age_months,
            (duration.toDays() / 30).toInt(),
            (duration.toDays() / 30).toInt()
        )
    }
}
