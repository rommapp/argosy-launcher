package com.nendo.argosy.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.data.preferences.CardArt
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.isShortScreen
import com.nendo.argosy.ui.util.clickableNoFocus
import kotlin.math.ceil

private const val INITIALS_LENGTH = 3
private const val MIN_CARD_COLUMNS = 2

/**
 * What a card shows for a platform or another set of games. [covers] fan out front cover first, and
 * without any the [glyph] takes their place. A [picture] of the player's own fills the card instead,
 * with the name and count over it only when [namesPicture].
 */
@Immutable
data class SectionCardUi(
    val name: String,
    val countText: String?,
    val glyph: ImageVector? = null,
    val platformSlug: String = "",
    val logoPath: String? = null,
    val covers: List<String> = emptyList(),
    val picture: String? = null,
    val namesPicture: Boolean = false
) {
    val hidesName: Boolean get() = picture != null && !namesPicture
}

fun SectionCardUi.withArt(art: CardArt?): SectionCardUi =
    if (art == null) this else copy(picture = art.path, namesPicture = art.showName)

/**
 * How many cards fit a row [contentWidthDp] wide at their minimum width.
 */
fun sectionCardColumns(contentWidthDp: Float): Int {
    val tokens = ComponentDefaults.LibraryLanding
    val fit = (ceil(contentWidthDp).toInt() + tokens.cellGapDp) / (tokens.cellMinWidthDp + tokens.cellGapDp)
    return fit.coerceAtLeast(MIN_CARD_COLUMNS)
}

@Composable
fun SectionCard(
    card: SectionCardUi,
    isFocused: Boolean,
    isHeld: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    corner: (@Composable BoxScope.() -> Unit)? = null
) {
    val tokens = ComponentDefaults.LibraryLanding
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusContainer)
    val rest = pageCardFill()
    val fill = if (isFocused) {
        theme.accent.copy(alpha = ComponentDefaults.Overlay.focusFillAlpha).compositeOver(rest)
    } else {
        rest
    }
    val heldScale = if (isHeld) tokens.heldScale else 1f
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(tokens.cellHeightDp.dp)
            .graphicsLayer {
                scaleX = heldScale
                scaleY = heldScale
            }
            .argosyFocusIndicators(focused = isFocused || isHeld, indicators = FocusIndicators.Ring, shape = shape)
            .clip(shape)
            .background(fill)
            .then(
                if (onLongClick == null) {
                    Modifier.clickableNoFocus(onClick = onClick)
                } else {
                    Modifier.clickableNoFocus(onClick = onClick, onLongClick = onLongClick)
                }
            )
    ) {
        var unreadable by remember(card.picture) { mutableStateOf(false) }
        val picture = card.picture?.takeUnless { unreadable }
        if (picture == null) {
            CardFan(card = card, modifier = Modifier.align(Alignment.BottomEnd))
        } else {
            CardPicture(path = picture, shaded = card.namesPicture, onUnreadable = { unreadable = true })
        }
        if (picture == null || card.namesPicture) {
            CardHeading(
                card = card,
                nameWraps = corner != null,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(end = if (corner == null) 0.dp else ComponentDefaults.ActionButton.iconOnlySize.dp)
            )
        }
        corner?.invoke(this)
    }
}

@Composable
private fun CardPicture(path: String, shaded: Boolean, onUnreadable: () -> Unit) {
    val tokens = ComponentDefaults.LibraryLanding
    val shade = LocalArgosyTheme.current.surfaceBase
    AsyncImage(
        model = rememberFileImageModel(path),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        onError = { onUnreadable() },
        modifier = Modifier.fillMaxSize()
    )
    if (shaded) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to shade.copy(alpha = tokens.pictureShadeAlpha),
                        tokens.pictureShadeHeightRatio to shade.copy(alpha = 0f)
                    )
                )
        )
    }
}

@Composable
private fun CardHeading(card: SectionCardUi, nameWraps: Boolean, modifier: Modifier) {
    val tokens = ComponentDefaults.LibraryLanding
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val short = isShortScreen()
    val sideInset = if (short) Dimens.spacingSm else tokens.textInsetStartDp.dp
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = sideInset, top = tokens.textInsetTopDp.dp, end = sideInset),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(tokens.textGapDp.dp)
    ) {
        CardIcon(card)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = card.name,
                style = type.row.copy(fontWeight = FontWeight.Bold),
                color = theme.textPrimary,
                maxLines = if (short || nameWraps) 2 else 1,
                overflow = TextOverflow.Ellipsis
            )
            if (card.countText != null) {
                Text(
                    text = card.countText,
                    style = type.fact,
                    color = theme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CardIcon(card: SectionCardUi) {
    val theme = LocalArgosyTheme.current
    val context = LocalContext.current
    val iconUri = remember(card.platformSlug) { PlatformIconAssets.resolveAssetUri(context, card.platformSlug) }
    val size = Modifier.size(ComponentDefaults.LibraryLanding.iconDp.dp)
    when {
        card.glyph != null -> Icon(imageVector = card.glyph, contentDescription = null, tint = theme.textPrimary, modifier = size)
        iconUri != null || card.logoPath != null -> AsyncImage(
            model = iconUri ?: card.logoPath,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = size
        )
        else -> Box(modifier = size, contentAlignment = Alignment.Center) {
            Text(
                text = card.name.take(INITIALS_LENGTH).uppercase(),
                style = LocalArgosyType.current.fact.copy(fontWeight = FontWeight.Bold),
                color = theme.textPrimary,
                maxLines = 1
            )
        }
    }
}

private class FanSlot(val offsetEndDp: Int, val rotation: Int, val dimAlpha: Float)

@Composable
private fun CardFan(card: SectionCardUi, modifier: Modifier = Modifier) {
    val tokens = ComponentDefaults.LibraryLanding
    val theme = LocalArgosyTheme.current
    val coverShape = RoundedCornerShape(LocalBoxArtStyle.current.cornerRadiusDp)
    val slots = remember {
        listOf(
            FanSlot(tokens.fanFrontOffsetEndDp, tokens.fanFrontRotation, 0f),
            FanSlot(tokens.fanMiddleOffsetEndDp, tokens.fanMiddleRotation, tokens.fanMiddleDimAlpha),
            FanSlot(tokens.fanBackOffsetEndDp, tokens.fanBackRotation, tokens.fanBackDimAlpha)
        )
    }
    Box(
        modifier = modifier
            .offset(x = tokens.fanOverhangEndDp.dp, y = tokens.fanOverhangBottomDp.dp)
            .width(tokens.fanWidthDp.dp)
            .fillMaxHeight()
            .padding(top = tokens.fanInsetTopDp.dp)
    ) {
        val covers = card.covers.take(slots.size)
        if (covers.isEmpty()) {
            val glyph = card.glyph ?: return@Box
            Icon(
                imageVector = glyph,
                contentDescription = null,
                tint = theme.textPrimary.copy(alpha = tokens.fanGlyphAlpha),
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(tokens.fanGlyphDp.dp)
            )
            return@Box
        }
        covers.indices.reversed().forEach { rank ->
            val slot = slots[rank]
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = -slot.offsetEndDp.dp)
                    .size(width = tokens.fanCoverWidthDp.dp, height = tokens.fanCoverHeightDp.dp)
                    .graphicsLayer { rotationZ = slot.rotation.toFloat() }
                    .clip(coverShape)
                    .background(theme.surfaceSunken)
            ) {
                AsyncImage(
                    model = rememberFileImageModel(covers[rank]),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (slot.dimAlpha > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(theme.surfaceBase.copy(alpha = slot.dimAlpha))
                    )
                }
            }
        }
    }
}
