package com.nendo.argosy.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.domain.model.RaFeaturedMode
import com.nendo.argosy.domain.model.RaTileContent
import com.nendo.argosy.ui.primitives.ArgosyProgressBar
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalUiScale
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.util.formatRelativeTimeShort
import java.time.Instant

@Composable
internal fun raTokenDp(value: Int): Dp = value.dp * LocalUiScale.current.scale

@Composable
internal fun RaFeaturedMode.ink(): Color {
    val dark = LocalArgosyTheme.current.isDark
    return when (this) {
        RaFeaturedMode.HARDCORE ->
            if (dark) ColorTokens.Domain.AchievementTier.HardcoreInk.dark else ColorTokens.Domain.AchievementTier.HardcoreInk.light
        RaFeaturedMode.SOFTCORE ->
            if (dark) ColorTokens.Domain.AchievementTier.SoftcoreInk.dark else ColorTokens.Domain.AchievementTier.SoftcoreInk.light
    }
}

internal fun RaFeaturedMode.fill(): Color = when (this) {
    RaFeaturedMode.HARDCORE -> ColorTokens.Domain.AchievementTier.hardcore
    RaFeaturedMode.SOFTCORE -> ColorTokens.Domain.AchievementTier.softcore
}

@StringRes
internal fun RaFeaturedMode.labelIn(labels: RaTileLabels): Int = when (this) {
    RaFeaturedMode.HARDCORE -> labels.modeHardcore
    RaFeaturedMode.SOFTCORE -> labels.modeSoftcore
}

@Composable
internal fun RaShelfRow(
    entries: List<RaBrowseEntry>,
    firstIndex: Int,
    slots: Int,
    badgeSize: Dp,
    ra: RaTileUi,
    ledge: Color,
    onBadgeTap: ((Int) -> Unit)?,
    modifier: Modifier = Modifier,
    dividerAfterFirst: Boolean = false,
    ledged: Boolean = true
) {
    val gap = raShelfGap()
    val ledgeThickness = Dimens.borderMedium
    val chrome = if (ledged) raShelfRowChrome() else 0.dp
    val divides = dividerAfterFirst && entries.size > 1
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val children = slots + if (divides) 1 else 0
        val rules = if (divides) Dimens.borderThin else 0.dp
        val room = maxWidth - gap * (children - 1) - rules
        val tall = if (constraints.hasBoundedHeight) maxHeight - chrome else badgeSize
        val side = minOf(badgeSize, room / slots.coerceAtLeast(1), tall).coerceAtLeast(0.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    if (!ledged) return@drawBehind
                    val stroke = ledgeThickness.toPx()
                    drawLine(
                        color = ledge,
                        start = Offset(0f, size.height - stroke / 2),
                        end = Offset(size.width, size.height - stroke / 2),
                        strokeWidth = stroke
                    )
                }
                .padding(bottom = chrome),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            entries.forEachIndexed { offset, entry ->
                val badge = @Composable {
                    RaShelfBadge(
                        entry = entry,
                        index = firstIndex + offset,
                        side = side,
                        isNew = (entry as? RaBrowseEntry.Unlocked)?.unlock?.unlockedAt?.let { it >= ra.newSince } == true,
                        onBadgeTap = onBadgeTap
                    )
                }
                if (divides) {
                    badge()
                    if (offset == 0) RaVerticalRule(height = side)
                } else {
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) { badge() }
                }
            }
            if (!divides) {
                repeat(slots - entries.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun raShelfGap(): Dp = Dimens.spacingSm

@Composable
private fun raShelfRowChrome(): Dp = Dimens.spacingXs + Dimens.borderMedium

@Composable
internal fun RaShelfGrid(
    shelf: List<RaBrowseEntry>,
    columns: Int,
    badgeCap: Dp,
    rowGap: Dp,
    ra: RaTileUi,
    ledge: Color,
    onBadgeTap: ((Int) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val rows = remember(shelf, columns) { shelf.chunked(columns.coerceAtLeast(1)) }
    val gap = raShelfGap()
    val ruleThickness = Dimens.borderMedium
    val ruleGap = raShelfRowChrome()
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val stroke = ruleThickness.toPx()
                drawLine(
                    color = ledge,
                    start = Offset(0f, stroke / 2),
                    end = Offset(size.width, stroke / 2),
                    strokeWidth = stroke
                )
            }
            .padding(top = ruleGap),
        contentAlignment = Alignment.BottomStart
    ) {
        val side = raShelfBadgeSide(
            width = maxWidth,
            height = if (constraints.hasBoundedHeight) maxHeight else Dp.Infinity,
            rows = rows.size,
            columns = columns,
            columnGap = gap,
            rowGap = rowGap,
            rowChrome = 0.dp,
            cap = badgeCap
        )
        Column(
            modifier = if (constraints.hasBoundedHeight) {
                Modifier.fillMaxSize()
            } else {
                Modifier.wrapContentHeight(align = Alignment.Bottom, unbounded = true)
            },
            verticalArrangement = if (constraints.hasBoundedHeight) {
                Arrangement.SpaceEvenly
            } else {
                Arrangement.spacedBy(rowGap)
            }
        ) {
            rows.forEachIndexed { row, entries ->
                RaShelfRow(
                    entries = entries,
                    firstIndex = row * columns,
                    slots = columns,
                    badgeSize = side,
                    ra = ra,
                    ledge = ledge,
                    onBadgeTap = onBadgeTap,
                    ledged = false
                )
            }
        }
    }
}

@Composable
private fun RaShelfBadge(
    entry: RaBrowseEntry,
    index: Int,
    side: Dp,
    isNew: Boolean,
    onBadgeTap: ((Int) -> Unit)?
) {
    Box {
        AchievementBadge(
            badgePath = entry.badgePath,
            tier = entry.tier,
            size = side,
            contentDescription = entry.title,
            filterQuality = FilterQuality.None,
            modifier = if (onBadgeTap != null) Modifier.clickableNoFocus { onBadgeTap(index) } else Modifier
        )
        if (isNew) {
            NewBadge(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = Dimens.spacingXs, y = -Dimens.spacingXs),
                width = Dimens.avatarMd,
                height = Dimens.iconMd
            )
        }
    }
}

@Composable
internal fun RaVerticalRule(height: Dp) {
    Box(
        modifier = Modifier
            .height(height)
            .width(Dimens.borderThin)
            .background(LocalArgosyTheme.current.hairlineHigh)
    )
}

@Composable
internal fun RaTally(content: RaTileContent, labels: RaTileLabels, numberStyle: TextStyle, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val ink = content.featuredMode.ink()
    Column(modifier = modifier, verticalArrangement = Arrangement.Bottom) {
        Text(
            text = stringResource(content.featuredMode.labelIn(labels)),
            style = MaterialTheme.typography.labelMedium,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(text = content.points.toString(), style = numberStyle, color = ink, maxLines = 1)
        Text(
            text = stringResource(labels.tallyPoints),
            style = MaterialTheme.typography.bodyMedium,
            color = theme.textPrimary,
            maxLines = 1
        )
        Text(
            text = pluralStringResource(labels.unlocks, content.unlocks, content.unlocks),
            style = MaterialTheme.typography.bodySmall,
            color = theme.textDim,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun RaTotal(value: Int, @StringRes caption: Int, color: Color) {
    Column(horizontalAlignment = Alignment.End) {
        Text(text = value.toString(), style = MaterialTheme.typography.headlineMedium, color = color, maxLines = 1)
        Text(
            text = stringResource(caption),
            style = MaterialTheme.typography.bodySmall,
            color = LocalArgosyTheme.current.textDim,
            maxLines = 1
        )
    }
}

@Composable
internal fun RaCount(
    content: RaTileContent.TrackedGame,
    labels: RaTileLabels,
    color: Color,
    numberStyle: TextStyle = MaterialTheme.typography.headlineMedium
) {
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
        Text(
            text = content.unlocks.toString(),
            style = numberStyle,
            color = color,
            maxLines = 1,
            modifier = Modifier.alignByBaseline()
        )
        Text(
            text = stringResource(labels.ofTotal, content.total),
            style = MaterialTheme.typography.bodyMedium,
            color = LocalArgosyTheme.current.textDim,
            maxLines = 1,
            modifier = Modifier.alignByBaseline()
        )
    }
}

@Composable
internal fun RaProgressBar(content: RaTileContent.TrackedGame) {
    val fraction = if (content.total > 0) content.unlocks.toFloat() / content.total else 0f
    ArgosyProgressBar(
        progress = fraction,
        tint = content.featuredMode.fill(),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
internal fun RaRail(content: RaTileContent.TrackedGame) {
    val fill = content.featuredMode.fill()
    val track = LocalArgosyTheme.current.hairlineHigh
    val gap = raTokenDp(ComponentDefaults.RaTile.railGapDp)
    val total = content.total
    val earned = content.unlocks
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(raTokenDp(ComponentDefaults.RaTile.railHeightDp))
    ) {
        val gapPx = gap.toPx()
        val segment = ((size.width - gapPx * (total - 1)) / total).coerceAtLeast(0f)
        val corner = CornerRadius(gapPx, gapPx)
        for (i in 0 until total) {
            drawRoundRect(
                color = if (i < earned) fill else track,
                topLeft = Offset(i * (segment + gapPx), 0f),
                size = Size(segment, size.height),
                cornerRadius = corner
            )
        }
    }
}

@Composable
internal fun RaEntryDescription(
    entry: RaBrowseEntry,
    labels: RaTileLabels,
    ink: Color,
    showGame: Boolean,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val unlock = (entry as? RaBrowseEntry.Unlocked)?.unlock
    val points = pluralStringResource(labels.points, entry.points, entry.points)
    val meta = if (unlock != null) {
        stringResource(labels.unlockMeta, points, rememberRelativeAge(unlock.unlockedAt))
    } else {
        stringResource(labels.lockedMeta, points)
    }
    val description = entry.description
        ?: if (entry.tier == AchievementBadgeTier.LOCKED) stringResource(labels.locked) else null
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.titleMedium,
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(text = meta, style = MaterialTheme.typography.bodySmall, color = ink, maxLines = 1)
        }
        if (description != null) {
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = theme.textDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (showGame && unlock != null) {
            Text(
                text = unlock.gameTitle,
                style = MaterialTheme.typography.bodySmall,
                color = theme.textDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun RaDashedSlot(side: Dp) {
    val color = LocalArgosyTheme.current.textDim
    val stroke = Dimens.borderMedium
    val dash = Dimens.spacingXs
    val radius = Dimens.radiusSm
    Box(
        modifier = Modifier
            .size(side)
            .drawBehind {
                val strokePx = stroke.toPx()
                val dashPx = dash.toPx()
                drawRoundRect(
                    color = color,
                    topLeft = Offset(strokePx / 2, strokePx / 2),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    cornerRadius = CornerRadius(radius.toPx(), radius.toPx()),
                    style = Stroke(width = strokePx, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashPx, dashPx)))
                )
            }
    )
}

@Composable
internal fun RaSignedOut(labels: RaTileLabels, size: RaTileSize) {
    val theme = LocalArgosyTheme.current
    val slot = raTokenDp(ComponentDefaults.RaTile.smallBadgeDp)
    val text: @Composable () -> Unit = {
        Text(
            text = stringResource(labels.signedOut),
            style = if (size == RaTileSize.SMALL) MaterialTheme.typography.bodySmall else MaterialTheme.typography.titleSmall,
            color = theme.textPrimary,
            textAlign = if (size == RaTileSize.SMALL) TextAlign.Center else TextAlign.Start,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
    if (size == RaTileSize.SMALL) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(Dimens.spacingSm),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            RaDashedSlot(slot)
            text()
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(Dimens.spacingMd),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RaDashedSlot(slot)
            text()
        }
    }
}

@Composable
internal fun RaNothingEarned(content: RaTileContent, labels: RaTileLabels) {
    val theme = LocalArgosyTheme.current
    val slot = raTokenDp(ComponentDefaults.RaTile.smallBadgeDp)
    val ledgeThickness = Dimens.borderMedium
    val ledge = theme.hairlineHigh
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(Dimens.spacingSm),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        Text(
            text = stringResource(content.featuredMode.labelIn(labels)),
            style = MaterialTheme.typography.labelMedium,
            color = content.featuredMode.ink(),
            maxLines = 1
        )
        Box(modifier = Modifier.weight(1f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val stroke = ledgeThickness.toPx()
                    drawLine(
                        color = ledge,
                        start = Offset(0f, size.height - stroke / 2),
                        end = Offset(size.width, size.height - stroke / 2),
                        strokeWidth = stroke
                    )
                }
                .padding(bottom = Dimens.spacingXs + ledgeThickness),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            RaDashedSlot(slot)
            RaDashedSlot(slot)
        }
        Text(
            text = stringResource(labels.empty),
            style = MaterialTheme.typography.bodyMedium,
            color = theme.textDim,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun rememberRelativeAge(unlockedAtMillis: Long): String {
    val context = LocalContext.current
    return remember(unlockedAtMillis) {
        formatRelativeTimeShort(context, Instant.ofEpochMilli(unlockedAtMillis))
    }
}
