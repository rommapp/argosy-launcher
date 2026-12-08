package com.nendo.argosy.ui.components

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import coil.compose.AsyncImage
import com.nendo.argosy.domain.model.RaTileContent
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus

@Composable
internal fun RaTileBox(
    placement: Modifier,
    rect: TileRect,
    ra: RaTileUi,
    coverGradient: Pair<Color, Color>?,
    isFocused: Boolean,
    isOverlapped: Boolean,
    editModeLabel: String?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onBadgeTap: ((Int) -> Unit)?,
    onBandTap: (() -> Unit)?,
    onCoverLoaded: ((Long, Bitmap) -> Unit)?
) {
    val theme = LocalArgosyTheme.current
    val boxArtStyle = LocalBoxArtStyle.current
    val shape = RoundedCornerShape(boxArtStyle.cornerRadiusDp)
    val accent = boxArtStyle.accentColor ?: theme.focusAccent
    val panel = theme.surfaceBase.copy(alpha = ComponentDefaults.RaTile.panelAlpha)
    val solidTextTheme = theme.copy(textDim = theme.textDim.compositeOver(theme.surfaceBase))
    val borderBrush = wideTileBorderBrush(
        style = boxArtStyle.borderStyle,
        gradientColors = coverGradient,
        accent = accent,
        secondary = boxArtStyle.secondaryColor ?: accent
    ).takeIf { isFocused && boxArtStyle.borderThicknessDp.value > 0f }
    val size = raTileSizeOf(rect)

    Box(modifier = placement) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .boxArtFrame(
                    isFocused = isFocused,
                    focusScale = focusScaleForSpan(rect),
                    alphaOverride = if (isOverlapped) OVERLAPPED_ALPHA else ComponentDefaults.Focus.alphaFocused,
                    artworkGradient = coverGradient,
                    background = SolidColor(panel)
                )
                .then(
                    if (borderBrush != null) {
                        Modifier.border(boxArtStyle.borderThicknessDp, borderBrush, shape)
                    } else {
                        Modifier
                    }
                )
                .then(
                    if (onLongClick == null) {
                        Modifier.clickableNoFocus(onClick = onClick)
                    } else {
                        Modifier.clickableNoFocus(onClick = onClick, onLongClick = onLongClick)
                    }
                )
        ) {
            if (ra.content is RaTileContent.TrackedGame) {
                RaCoverGround(ra = ra, wash = panel, onCoverLoaded = onCoverLoaded)
            }
            CompositionLocalProvider(LocalArgosyTheme provides solidTextTheme) {
                RaTileBody(
                    ra = ra,
                    size = size,
                    onBadgeTap = onBadgeTap,
                    onBandTap = raBandTap(isFocused = isFocused, onBandTap = onBandTap, onTileTap = onClick)
                )
            }
        }
        if (editModeLabel != null && isFocused) {
            TileModeTab(label = editModeLabel, modifier = Modifier.align(Alignment.TopEnd))
        }
    }
}

@Composable
private fun RaCoverGround(ra: RaTileUi, wash: Color, onCoverLoaded: ((Long, Bitmap) -> Unit)?) {
    val game = ra.groundGame
    val cover = rememberFileImageModel(game?.coverPath) ?: return
    AsyncImage(
        model = cover,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
        onSuccess = { state ->
            val gameId = game?.id ?: return@AsyncImage
            val bitmap = (state.result.drawable as? BitmapDrawable)?.bitmap
            if (bitmap != null) onCoverLoaded?.invoke(gameId, bitmap)
        }
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(wash.copy(alpha = raCoverWashAlpha(LocalArgosyTheme.current.isDark)))
    )
}

internal fun raBandTap(isFocused: Boolean, onBandTap: (() -> Unit)?, onTileTap: () -> Unit): (() -> Unit)? = when {
    onBandTap == null -> null
    isFocused -> onBandTap
    else -> onTileTap
}

internal fun raCoverWashAlpha(isDark: Boolean): Float =
    if (isDark) {
        ComponentDefaults.RaTile.coverWashAlpha
    } else {
        maxOf(ComponentDefaults.RaTile.coverWashAlpha, ComponentDefaults.SurfaceMaterial.lightGroundFloorAlpha)
    }

@Composable
private fun RaTileBody(
    ra: RaTileUi,
    size: RaTileSize,
    onBadgeTap: ((Int) -> Unit)?,
    onBandTap: (() -> Unit)?
) {
    val content = ra.content
    val shelf = ra.entries.take(size.shelfCapacity(content is RaTileContent.TrackedGame))
    val band = if (onBandTap != null) Modifier.clickableNoFocus { onBandTap() } else Modifier
    when {
        content == null -> RaSignedOut(labels = ra.labels, size = size)
        content is RaTileContent.Account && content.recentUnlocks.isEmpty() ->
            RaNothingEarned(content = content, labels = ra.labels)
        content is RaTileContent.TrackedGame && content.total == 0 ->
            RaNothingEarned(content = content, labels = ra.labels)
        content is RaTileContent.Account -> RaAccountShelf(
            content = content,
            ra = ra,
            shelf = shelf,
            size = size,
            band = band
        )
        content is RaTileContent.TrackedGame -> RaGameShelf(
            content = content,
            ra = ra,
            shelf = shelf,
            size = size,
            band = band,
            onBadgeTap = onBadgeTap
        )
    }
}

@Composable
private fun RaAccountShelf(
    content: RaTileContent.Account,
    ra: RaTileUi,
    shelf: List<RaBrowseEntry>,
    size: RaTileSize,
    band: Modifier
) {
    val theme = LocalArgosyTheme.current
    val mode = content.featuredMode
    val ledge = theme.hairlineHigh
    val bigNumber = MaterialTheme.typography.displaySmall
    when (size) {
        RaTileSize.SMALL -> RaTally(
            content = content,
            labels = ra.labels,
            numberStyle = bigNumber,
            modifier = Modifier
                .fillMaxSize()
                .then(band)
                .padding(Dimens.spacingSm)
        )
        RaTileSize.WIDE -> Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(Dimens.spacingSm),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
        ) {
            RaTally(
                content = content,
                labels = ra.labels,
                numberStyle = bigNumber,
                modifier = Modifier
                    .fillMaxHeight()
                    .then(band)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs, Alignment.Bottom)
            ) {
                RaShelfRow(
                    entries = shelf,
                    firstIndex = 0,
                    slots = ComponentDefaults.RaTile.accountShelfWide,
                    badgeSize = raTokenDp(ComponentDefaults.RaTile.wideAccountBadgeDp),
                    ra = ra,
                    ledge = ledge,
                    onBadgeTap = null
                )
                content.latestUnlock?.let { latest ->
                    Text(
                        text = rememberRelativeAge(latest.unlockedAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.textDim,
                        maxLines = 1
                    )
                }
            }
        }
        RaTileSize.TALL -> Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(Dimens.spacingSm),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            RaTally(content = content, labels = ra.labels, numberStyle = bigNumber, modifier = band)
            RaShelfGrid(
                shelf = shelf,
                columns = TALL_SHELF_COLUMNS,
                badgeCap = raTokenDp(ComponentDefaults.RaTile.tallBadgeDp),
                rowGap = Dimens.spacingSm,
                ra = ra,
                ledge = ledge,
                onBadgeTap = null,
                modifier = Modifier.weight(1f)
            )
        }
        RaTileSize.LARGE -> Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(Dimens.spacingMd),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(band),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg),
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = content.username,
                        style = MaterialTheme.typography.titleMedium,
                        color = theme.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(mode.labelIn(ra.labels)),
                        style = MaterialTheme.typography.labelMedium,
                        color = mode.ink(),
                        maxLines = 1
                    )
                }
                RaTotal(value = content.points, caption = ra.labels.tallyPoints, color = mode.ink())
                RaTotal(value = content.unlocks, caption = ra.labels.tallyUnlocks, color = theme.textPrimary)
            }
            RaShelfRow(
                entries = shelf,
                firstIndex = 0,
                slots = shelf.size.coerceAtLeast(1),
                badgeSize = raTokenDp(ComponentDefaults.RaTile.largeBadgeDp),
                ra = ra,
                ledge = ledge,
                onBadgeTap = null
            )
            shelf.firstOrNull()?.let { latest ->
                RaEntryDescription(
                    entry = latest,
                    labels = ra.labels,
                    ink = mode.ink(),
                    showGame = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(band)
                )
            }
        }
    }
}

internal const val TALL_SHELF_COLUMNS = 2
