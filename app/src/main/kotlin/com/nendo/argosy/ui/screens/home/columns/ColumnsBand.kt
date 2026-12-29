package com.nendo.argosy.ui.screens.home.columns

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.data.social.FriendActivity
import com.nendo.argosy.domain.model.CompletionStatus
import com.nendo.argosy.ui.common.color
import com.nendo.argosy.ui.common.icon
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.common.playerCountGlyph
import com.nendo.argosy.ui.common.rememberCoverAspectRatio
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.common.rememberResolvedCoverPath
import com.nendo.argosy.ui.components.GameTitle
import com.nendo.argosy.ui.components.StatBadge
import com.nendo.argosy.ui.components.StatBadgeItem
import com.nendo.argosy.ui.components.WholeGameTitle
import com.nendo.argosy.ui.components.friends.FriendsActivityBadge
import com.nendo.argosy.ui.components.gameStatBadges
import com.nendo.argosy.ui.components.mediaPosterAspectRatio
import com.nendo.argosy.ui.screens.home.BAND_FACT_SEPARATOR
import com.nendo.argosy.ui.screens.home.ColumnsGameProgress
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.screens.home.carousel.homeTitleComesFirst
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.theme.LocalMotionTier
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private val Tokens = ComponentDefaults.HomeColumns

/**
 * What the Columns band shows for the focused item. [columnId] and [itemIndex] say where it sits;
 * they tell a change of game within one column from a change of column.
 */
data class ColumnsBandContent(
    val columnId: String,
    val itemIndex: Int,
    val item: HomeRowItem,
    val progress: ColumnsGameProgress?,
    val friends: List<FriendActivity>
) {
    val game: HomeGameUi? get() = (item as? HomeRowItem.Game)?.game

    val title: String
        get() = when (item) {
            is HomeRowItem.Game -> item.game.title
            is HomeRowItem.Media -> item.media.title
            is HomeRowItem.ViewAll -> ""
        }

    val subtitle: String? get() = (item as? HomeRowItem.Media)?.media?.subtitle

    val key: String
        get() = when (item) {
            is HomeRowItem.Game -> "$KEY_GAME${item.game.id}"
            is HomeRowItem.Media -> "$KEY_MEDIA${item.media.itemId}"
            is HomeRowItem.ViewAll -> columnId
        }

    private companion object {
        const val KEY_GAME = "game:"
        const val KEY_MEDIA = "media:"
    }
}

/**
 * Which way the band's cover enters when [next] replaces [previous]: 1 from below when the cursor
 * moved up within one column, else -1 from above.
 */
fun bandCoverEntry(previous: ColumnsBandContent?, next: ColumnsBandContent?): Int =
    if (previous != null && next != null && previous.columnId == next.columnId && next.itemIndex < previous.itemIndex) {
        1
    } else {
        -1
    }

@Composable
internal fun ColumnsBand(
    content: ColumnsBandContent,
    stacked: Boolean,
    titleFirst: Boolean,
    playWidth: Dp?,
    onCoverLoadFailed: (Long, String) -> Unit,
    onCoverLoaded: (Long, Bitmap) -> Unit,
    modifier: Modifier = Modifier
) {
    val gap = Tokens.bandGapDp.dp
    val padded = modifier.padding(horizontal = Tokens.bandPadHDp.dp).padding(top = Tokens.bandPadTopDp.dp)
    if (stacked) {
        Column(modifier = padded, verticalArrangement = Arrangement.spacedBy(Tokens.bandLineGapDp.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                BandCover(content, Tokens.bandStackedCoverWidthDp.dp, onCoverLoadFailed, onCoverLoaded)
                BandSwap(content, Tokens.textLagMs, Modifier.weight(1f)) { shown ->
                    BandTitleBlock(shown, Modifier.fillMaxWidth())
                }
            }
            BandSwap(content, Tokens.playLagMs, Modifier.fillMaxWidth().weight(1f)) { shown ->
                BandPlay(shown, Modifier.fillMaxSize())
            }
        }
        return
    }
    Row(modifier = padded, horizontalArrangement = Arrangement.spacedBy(gap)) {
        BandCover(content, Tokens.bandCoverWidthDp.dp, onCoverLoadFailed, onCoverLoaded)
        BandSwap(content, Tokens.textLagMs, Modifier.weight(1f).fillMaxHeight()) { shown ->
            if (titleFirst) {
                BandWholeTitle(shown, Modifier.fillMaxSize())
            } else {
                BandTitleBlock(shown, Modifier.fillMaxSize())
            }
        }
        if (playWidth != null) {
            BandSwap(content, Tokens.playLagMs, Modifier.width(playWidth).fillMaxHeight()) { shown ->
                BandPlay(shown, Modifier.fillMaxSize())
            }
        }
    }
}

/**
 * The width of the play data in the band on a surface [width] by [height] units, or null where it
 * would leave the title too little.
 */
fun bandPlayWidth(width: Float, height: Float): Float? {
    val play = width * Tokens.playWidthRatio
    val title = width - (Tokens.edgeDp + Tokens.bandPadHDp + Tokens.bandGapDp) * 2 - Tokens.bandCoverWidthDp - play
    return play.takeIf { !homeTitleComesFirst(width, height) || title >= Tokens.titleFirstMinWidthDp }
}

@Composable
private fun BandSwap(
    content: ColumnsBandContent,
    lagMs: Int,
    modifier: Modifier,
    block: @Composable (ColumnsBandContent) -> Unit
) {
    val tier = LocalMotionTier.current
    val travelPx = with(LocalDensity.current) { Tokens.textSwapTravelDp.dp.roundToPx() }
    AnimatedContent(
        targetState = content,
        contentKey = { it.key },
        transitionSpec = { Motion.tierContent(tier, textSwap(lagMs, travelPx)) },
        label = "columns-band-text",
        modifier = modifier
    ) { shown -> block(shown) }
}

private fun textSwap(lagMs: Int, travelPx: Int): ContentTransform = ContentTransform(
    targetContentEnter = fadeIn(tween(Tokens.moveMs, delayMillis = lagMs, easing = Motion.argosyEase)) +
        slideInVertically(tween(Tokens.moveMs, delayMillis = lagMs, easing = Motion.argosyEase)) { travelPx },
    initialContentExit = fadeOut(tween(Tokens.textSwapOutMs, easing = LinearEasing)),
    sizeTransform = SizeTransform(clip = false)
)

@Composable
private fun BandCover(
    content: ColumnsBandContent,
    width: Dp,
    onCoverLoadFailed: (Long, String) -> Unit,
    onCoverLoaded: (Long, Bitmap) -> Unit
) {
    val tier = LocalMotionTier.current
    val travelPx = with(LocalDensity.current) { Tokens.bandCoverTravelDp.dp.roundToPx() }
    AnimatedContent(
        targetState = content,
        contentKey = { it.key },
        transitionSpec = {
            val entry = bandCoverEntry(initialState, targetState)
            Motion.tierContent(tier, coverSwap(entry * travelPx))
        },
        label = "columns-band-cover",
        modifier = Modifier
            .width(width)
            .offset(y = -Tokens.bandCoverRiseDp.dp)
            .wrapContentHeight(Alignment.Top, unbounded = true)
    ) { shown ->
        ColumnCover(
            item = shown.item,
            onCoverLoadFailed = onCoverLoadFailed,
            onCoverLoaded = onCoverLoaded,
            modifier = Modifier.width(width)
        )
    }
}

private fun coverSwap(fromPx: Int): ContentTransform = ContentTransform(
    targetContentEnter = slideInVertically(tween(Tokens.bandCoverMoveMs, easing = Motion.argosyEase)) { fromPx } +
        fadeIn(tween(Tokens.bandCoverMoveMs, easing = LinearEasing)),
    initialContentExit = fadeOut(tween(Tokens.textSwapOutMs, easing = LinearEasing)),
    sizeTransform = SizeTransform(clip = false)
)

@Composable
internal fun ColumnCover(
    item: HomeRowItem,
    onCoverLoadFailed: (Long, String) -> Unit,
    onCoverLoaded: (Long, Bitmap) -> Unit,
    modifier: Modifier = Modifier
) {
    val boxArt = LocalBoxArtStyle.current
    val game = (item as? HomeRowItem.Game)?.game
    val path = when (item) {
        is HomeRowItem.Game -> rememberResolvedCoverPath(item.game.id, item.game.coverPath)
        is HomeRowItem.Media -> item.media.posterUrl
        is HomeRowItem.ViewAll -> null
    }
    val ratio = if (boxArt.nativeAspectRatio) nativeCoverRatio(item, path, boxArt.aspectRatio) else boxArt.aspectRatio
    Box(modifier.aspectRatio(boxArt.aspectRatio), contentAlignment = Alignment.BottomStart) {
        AsyncImage(
            model = rememberFileImageModel(path),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .aspectRatio(ratio, matchHeightConstraintsFirst = ratio < boxArt.aspectRatio)
                .clip(RoundedCornerShape(boxArt.cornerRadiusDp))
                .background(LocalArgosyTheme.current.surfaceRaised),
            onSuccess = { result ->
                val bitmap = (result.result.drawable as? BitmapDrawable)?.bitmap
                if (game != null && bitmap != null) onCoverLoaded(game.id, bitmap)
            },
            onError = { if (game != null && path != null) onCoverLoadFailed(game.id, path) }
        )
    }
}

@Composable
private fun nativeCoverRatio(item: HomeRowItem, path: String?, fallback: Float): Float {
    val known = when (item) {
        is HomeRowItem.Game -> item.game.coverAspectRatio
        is HomeRowItem.Media -> mediaPosterAspectRatio
        is HomeRowItem.ViewAll -> fallback
    }
    return known?.takeIf { it > 0f } ?: rememberCoverAspectRatio(path, fallback)
}

@Composable
private fun BandTitleBlock(content: ColumnsBandContent, modifier: Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    DropColumn(gap = Tokens.bandLineGapDp.dp, modifier = modifier) {
        content.game?.let { BandMetaLine(game = it, modifier = Modifier.dropRank(DROP_FIRST)) }
        GameTitle(
            title = content.title,
            titleStyle = type.screenTitle,
            titleColor = theme.textPrimary,
            seriesScale = Tokens.titleSeriesScale,
            maxLines = TITLE_MAX_LINES,
            adaptiveSize = true,
            modifier = Modifier.dropRank(DROP_SECOND)
        )
        GameTitle(
            title = content.title,
            titleStyle = type.screenTitle,
            titleColor = theme.textPrimary,
            seriesScale = Tokens.titleSeriesScale,
            maxLines = 1,
            modifier = Modifier.squeezeRank(DROP_SECOND)
        )
        content.subtitle?.let {
            Text(
                text = it,
                style = type.body,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        content.game?.let { BandBadges(game = it, friends = content.friends) }
    }
}

@Composable
private fun BandWholeTitle(content: ColumnsBandContent, modifier: Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    BoxWithConstraints(modifier) {
        val room = maxHeight
        DropColumn(gap = Tokens.bandLineGapDp.dp, modifier = Modifier.fillMaxSize()) {
            content.game?.let { BandMetaLine(game = it, modifier = Modifier.dropRank(DROP_SECOND)) }
            WholeGameTitle(
                title = content.title,
                styles = listOf(type.screenTitle, type.sectionTitle),
                color = theme.textPrimary,
                maxHeight = room,
                modifier = Modifier.fillMaxWidth(),
                seriesScale = Tokens.titleSeriesScale
            )
            content.subtitle?.let {
                Text(
                    text = it,
                    style = type.body,
                    color = theme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.dropRank(DROP_THIRD)
                )
            }
            content.game?.let {
                Box(Modifier.dropRank(DROP_FIRST)) { BandBadges(game = it, friends = content.friends) }
            }
        }
    }
}

@Composable
private fun BandPlay(content: ColumnsBandContent, modifier: Modifier) {
    val game = content.game
    if (game == null) {
        Box(modifier)
        return
    }
    ColumnsPlayPanel(game = game, progress = content.progress, modifier = modifier)
}

@Composable
private fun BandMetaLine(game: HomeGameUi, modifier: Modifier = Modifier) {
    val fullName = game.platformDisplayName.trim()
    val shortName = game.platformShortName.trim()
    val year = game.releaseYear?.toString()
    val genre = game.genre?.split(",")?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
    val players = game.players?.trim()?.takeIf { it.isNotEmpty() }
    val parts = listOfNotNull(
        BandMetaPart.PLATFORM.takeIf { fullName.isNotEmpty() },
        BandMetaPart.YEAR.takeIf { year != null },
        BandMetaPart.GENRE.takeIf { genre != null }
    )
    if (parts.isEmpty() && players == null) return
    val color = LocalArgosyTheme.current.textSecondary
    val style = LocalArgosyType.current.fact
    val measurer = rememberTextMeasurer()
    val playersExtraPx = with(LocalDensity.current) { (Dimens.iconXs + Dimens.spacingXs * 2).roundToPx() }
    val lead = { name: String, kept: List<BandMetaPart> ->
        val joined = kept.map {
            when (it) {
                BandMetaPart.PLATFORM -> name
                BandMetaPart.YEAR -> year.orEmpty()
                BandMetaPart.GENRE -> genre.orEmpty()
            }
        }.joinToString(BAND_FACT_SEPARATOR)
        if (players != null && joined.isNotEmpty()) joined + BAND_FACT_SEPARATOR else joined
    }
    BoxWithConstraints(modifier) {
        val maxPx = constraints.maxWidth
        val bounded = constraints.hasBoundedWidth
        val fit = remember(measurer, style, maxPx, bounded, fullName, shortName, year, genre, players, parts) {
            val playersPx = players?.let {
                measurer.measure(it, style, maxLines = 1, softWrap = false).size.width + playersExtraPx
            } ?: 0
            fitBandMeta(fullName, shortName, parts) { name, kept ->
                !bounded ||
                    measurer.measure(lead(name, kept), style, maxLines = 1, softWrap = false).size.width + playersPx <= maxPx
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            val leadText = lead(fit.platformName, fit.parts)
            if (leadText.isNotEmpty()) {
                Text(
                    text = leadText,
                    style = style,
                    color = color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            players?.let {
                Icon(
                    imageVector = playerCountGlyph(it),
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(Dimens.iconXs)
                )
                Text(text = it, style = style, color = color, maxLines = 1)
            }
        }
    }
}

@Composable
private fun BandBadges(game: HomeGameUi, friends: List<FriendActivity>) {
    val theme = LocalArgosyTheme.current
    val textColor = theme.textSecondary
    val ratingColor = theme.accentInk
    val statBadge = { rating: Float?, userRating: Int, difficulty: Int ->
        gameStatBadges(rating, userRating, difficulty, 0, 0, null, textColor, ratingColor).firstOrNull()
    }
    val stats = listOfNotNull(
        statBadge(game.rating, 0, 0)?.let { BandBadgePart.COMMUNITY_RATING to it },
        statBadge(null, game.userRating, 0)?.let { BandBadgePart.USER_RATING to it },
        statBadge(null, 0, game.userDifficulty)?.let { BandBadgePart.DIFFICULTY to it }
    )
    val status = CompletionStatus.fromApiValue(game.status)
    val parts = buildList {
        if (friends.isNotEmpty()) add(BandBadgePart.FRIENDS)
        stats.forEach { add(it.first) }
        if (status != null) add(BandBadgePart.STATUS)
    }
    if (parts.isEmpty()) return
    BandBadgeRow(gap = Dimens.spacingMd, parts = parts) {
        if (friends.isNotEmpty()) {
            FriendsActivityBadge(
                friends = friends,
                modifier = Modifier.layoutId(BandBadgePart.FRIENDS),
                textColor = textColor
            )
        }
        stats.forEach { (part, badge) ->
            Box(Modifier.layoutId(part)) { StatBadgeItem(badge, badge.tint, textColor) }
        }
        status?.let {
            val label = stringResource(it.labelRes)
            Box(Modifier.layoutId(BandBadgePart.STATUS)) {
                StatBadgeItem(StatBadge(it.icon, it.color, label), it.color, textColor)
            }
            Icon(
                imageVector = it.icon,
                contentDescription = label,
                tint = it.color,
                modifier = Modifier.layoutId(BandBadgePart.STATUS_ICON).size(Dimens.iconXs)
            )
        }
    }
}

@Composable
internal fun ColumnsNameLine(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = LocalArgosyType.current.sectionTitle,
        fontWeight = FontWeight.Bold,
        color = LocalArgosyTheme.current.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

private const val TITLE_MAX_LINES = 2
