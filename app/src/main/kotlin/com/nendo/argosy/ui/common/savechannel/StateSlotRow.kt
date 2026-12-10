package com.nendo.argosy.ui.common.savechannel

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.UnifiedStateEntry
import com.nendo.argosy.ui.common.ScreenshotImage
import com.nendo.argosy.ui.common.displayName
import com.nendo.argosy.ui.common.sizeFormatted
import com.nendo.argosy.ui.common.slotLabel
import com.nendo.argosy.ui.primitives.rowFrameModifier
import com.nendo.argosy.ui.primitives.rowGap
import com.nendo.argosy.ui.primitives.rowLabelColor
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.DimensionTokens
import com.nendo.argosy.util.formatSaveTimestamp
import java.io.File
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row

private const val STATE_THUMB_ASPECT = 4f / 3f

@Composable
fun StateSlotRow(
    entry: UnifiedStateEntry,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    clickModifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val isEmpty = entry.localCacheId == null && entry.serverStateId == null
    val thumbShape = RoundedCornerShape(Dimens.radiusSmall)

    Row(
        modifier = modifier
            .then(clickModifier)
            .then(rowFrameModifier(focused = isSelected, minHeight = Dimens.menuRowHeightLg)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(rowGap)
    ) {
        val screenshotFile = entry.screenshotPath?.let { File(it) }?.takeIf { it.exists() }

        Box(
            modifier = Modifier
                .width(DimensionTokens.Layout.saveHistoryThumbWidth.dp)
                .aspectRatio(STATE_THUMB_ASPECT)
                .clip(thumbShape)
                .background(theme.surfaceSunken),
            contentAlignment = Alignment.Center
        ) {
            if (screenshotFile != null) {
                ScreenshotImage(
                    model = screenshotFile,
                    contentDescription = entry.displayName(context),
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(text = entry.slotLabel(context), style = type.caption, color = theme.textFaint)
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.displayName(context),
                style = type.row,
                color = if (isEmpty) theme.textDisabled else rowLabelColor(isSelected),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (isEmpty) {
                Text(
                    text = stringResource(R.string.ui_state_slot_row_empty),
                    style = type.fact,
                    color = theme.textDisabled,
                    maxLines = 1
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
                    Text(
                        text = formatSaveTimestamp(context, entry.timestamp.toEpochMilli()),
                        style = type.fact,
                        color = theme.textSecondary,
                        maxLines = 1
                    )
                    Text(
                        text = entry.sizeFormatted(context),
                        style = type.fact,
                        color = theme.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        if (!isEmpty) {
            Text(
                text = stringResource(
                    when (entry.syncStatus) {
                        UnifiedStateEntry.SyncStatus.SYNCED -> R.string.ui_state_slot_row_tag_synced
                        UnifiedStateEntry.SyncStatus.PENDING_UPLOAD -> R.string.ui_state_slot_row_tag_pending
                        UnifiedStateEntry.SyncStatus.SERVER_ONLY -> R.string.ui_state_slot_row_tag_server
                        UnifiedStateEntry.SyncStatus.LOCAL_ONLY -> R.string.ui_state_slot_row_tag_local
                    }
                ),
                style = type.caption,
                color = if (entry.syncStatus == UnifiedStateEntry.SyncStatus.SYNCED) {
                    theme.statusGood
                } else {
                    theme.textSecondary
                },
                maxLines = 1
            )
        }
    }
}
