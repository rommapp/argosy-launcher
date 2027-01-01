package com.nendo.argosy.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import com.nendo.argosy.ui.theme.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Schedule
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.DownloadShownState
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.progressColor

private const val PERCENT = 100
private const val FULL_SWEEP = 360f
private const val RING_START_ANGLE = -90f
private const val INNER_GLYPH_RATIO = 0.5f

internal fun downloadMarkPercent(progress: Float): Int = (progress.coerceIn(0f, 1f) * PERCENT).toInt()

/**
 * The one mark for a download's shown state on a tile, a row or a button. The ring is stilled when
 * stalled or paused, and carries its percent from [ComponentDefaults.DownloadMark.labelMinSizeDp] up.
 * [DownloadShownState.NOT_DOWNLOADED] draws nothing.
 */
@Composable
fun DownloadStateMark(
    state: DownloadShownState,
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = Dimens.iconSm
) {
    val theme = LocalArgosyTheme.current
    val sized = modifier.size(size)
    when (state) {
        DownloadShownState.NOT_DOWNLOADED -> Unit
        DownloadShownState.QUEUED -> MarkIcon(
            icon = Icons.Default.Schedule,
            description = R.string.gamelist_row_cd_download_queued,
            tint = theme.textSecondary,
            modifier = sized
        )
        DownloadShownState.CONVERTING -> {
            val label = stringResource(R.string.ui_download_mark_converting)
            BusyIndicator(modifier = sized.semantics { contentDescription = label })
        }
        DownloadShownState.DOWNLOADING -> ProgressRing(
            progress = progress,
            color = theme.accent,
            labelColor = theme.textPrimary,
            description = R.string.ui_download_mark_downloading,
            size = size,
            modifier = sized
        )
        DownloadShownState.STALLED -> ProgressRing(
            progress = progress,
            color = theme.statusWarning.copy(alpha = ComponentDefaults.DownloadMark.stilledAlpha),
            labelColor = theme.statusWarning,
            description = R.string.ui_download_mark_stalled,
            size = size,
            modifier = sized
        )
        DownloadShownState.EXTRACTING -> MarkIcon(
            icon = Icons.Default.FolderZip,
            description = R.string.ui_download_mark_extracting,
            tint = theme.progressColor,
            modifier = sized
        )
        DownloadShownState.PAUSED -> ProgressRing(
            progress = progress,
            color = theme.textFaint.copy(alpha = ComponentDefaults.DownloadMark.stilledAlpha),
            labelColor = theme.textSecondary,
            description = R.string.gamelist_row_cd_download_paused,
            size = size,
            modifier = sized,
            glyph = Icons.Default.Pause
        )
        DownloadShownState.NEEDS_ATTENTION -> MarkIcon(
            icon = Icons.Default.Error,
            description = R.string.ui_download_mark_needs_attention,
            tint = theme.statusCritical,
            modifier = sized
        )
        DownloadShownState.INSTALLED -> MarkIcon(
            icon = Icons.Default.CheckCircle,
            description = R.string.gamelist_row_cd_downloaded,
            tint = theme.accentInk,
            modifier = sized
        )
    }
}

/**
 * [DownloadStateMark] on a round backing, for a cover or other artwork.
 */
@Composable
fun DownloadStateBadge(
    state: DownloadShownState,
    progress: Float,
    badgeSize: Dp,
    modifier: Modifier = Modifier
) {
    if (state == DownloadShownState.NOT_DOWNLOADED) return
    Box(
        modifier = modifier
            .size(badgeSize)
            .background(
                LocalArgosyTheme.current.surfaceOverlay.copy(alpha = ComponentDefaults.DownloadMark.badgeFillAlpha),
                CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        DownloadStateMark(state = state, progress = progress, size = badgeSize)
    }
}

@Composable
private fun MarkIcon(icon: ImageVector, @StringRes description: Int, tint: Color, modifier: Modifier) {
    Icon(
        imageVector = icon,
        contentDescription = stringResource(description),
        tint = tint,
        modifier = modifier
    )
}

@Composable
private fun ProgressRing(
    progress: Float,
    color: Color,
    labelColor: Color,
    @StringRes description: Int,
    size: Dp,
    modifier: Modifier,
    glyph: ImageVector? = null
) {
    val track = LocalArgosyTheme.current.hairlineHigh
    val label = stringResource(description)
    val showsLabel = size >= ComponentDefaults.DownloadMark.labelMinSizeDp.dp
    Box(
        modifier = modifier.semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = this.size.minDimension * ComponentDefaults.DownloadMark.ringStrokeRatio
            val inset = stroke / 2f
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = track,
                startAngle = 0f,
                sweepAngle = FULL_SWEEP,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(stroke)
            )
            drawArc(
                color = color,
                startAngle = RING_START_ANGLE,
                sweepAngle = FULL_SWEEP * progress.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
        }
        when {
            glyph != null -> Icon(
                imageVector = glyph,
                contentDescription = null,
                tint = labelColor,
                modifier = Modifier.size(size * INNER_GLYPH_RATIO)
            )
            showsLabel -> Text(
                text = stringResource(R.string.ui_download_mark_percent, downloadMarkPercent(progress)),
                style = LocalArgosyType.current.caption,
                color = labelColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
