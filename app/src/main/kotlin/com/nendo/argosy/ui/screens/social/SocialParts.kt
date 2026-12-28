package com.nendo.argosy.ui.screens.social

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Comment
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.data.repository.RA_BADGE_BASE_URL
import com.nendo.argosy.data.social.FeedEventDto
import com.nendo.argosy.data.social.FeedEventType
import com.nendo.argosy.data.social.SocialUser
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.pageCardFill
import com.nendo.argosy.ui.components.friends.UserAvatar
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.InputGlyph
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.screens.doodle.CanvasSize
import com.nendo.argosy.ui.screens.doodle.DoodlePreview
import com.nendo.argosy.ui.screens.doodle.feedPixelGap
import com.nendo.argosy.ui.screens.doodle.rememberDecodedDoodle
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.util.formatPlayTime
import com.nendo.argosy.util.formatRelativeTime

private const val COVER_ASPECT = 3f / 4f
private const val MAX_BADGES = 3
private val HEX_COLOR = Regex("#[0-9a-fA-F]{6,8}")

internal val SocialTokens get() = ComponentDefaults.Social

@Composable
internal fun rememberThumb(base64: String?): ImageBitmap? = remember(base64) {
    base64?.let {
        runCatching {
            val bytes = Base64.decode(it, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }
}

internal fun parseGradient(colors: String?): List<Color> =
    colors?.let { raw ->
        HEX_COLOR.findAll(raw).mapNotNull { match ->
            runCatching { Color(match.value.toColorInt()) }.getOrNull()
        }.toList()
    }.orEmpty()

@Composable
internal fun playTimeText(minutes: Int): String = formatPlayTime(LocalContext.current, minutes)

internal const val MINUTES_PER_HOUR = 60

@Composable
internal fun GameCover(
    thumb: String?,
    modifier: Modifier = Modifier,
    path: String? = null,
    contentDescription: String? = null
) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusSmall)
    val bitmap = rememberThumb(thumb)
    Box(
        modifier = modifier.aspectRatio(COVER_ASPECT).clip(shape).background(theme.surfaceSunken),
        contentAlignment = Alignment.Center
    ) {
        when {
            bitmap != null -> Image(
                bitmap = bitmap,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            path != null -> AsyncImage(
                model = rememberFileImageModel(path),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            else -> Icon(
                imageVector = Icons.Default.SportsEsports,
                contentDescription = contentDescription,
                tint = theme.textFaint,
                modifier = Modifier.size(Dimens.iconMd)
            )
        }
    }
}

@Composable
internal fun ArtSide(
    gradient: String?,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val theme = LocalArgosyTheme.current
    val colors = remember(gradient) { parseGradient(gradient) }
    val alpha = SocialTokens.artTintAlpha
    val brush = if (colors.size >= 2) {
        Brush.linearGradient(colors.map { it.copy(alpha = alpha) })
    } else {
        val sunken = theme.surfaceSunken.copy(alpha = alpha)
        Brush.linearGradient(listOf(sunken, sunken))
    }
    Box(modifier = modifier.background(brush), contentAlignment = Alignment.Center, content = content)
}

@Composable
internal fun SocialPanel(
    modifier: Modifier = Modifier,
    focused: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(Dimens.radiusContainer)
    Box(
        modifier = modifier
            .background(pageCardFill(), shape)
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.ListRow, shape = shape)
            .clip(shape)
            .then(if (onClick != null) Modifier.clickableNoFocus(onClick = onClick) else Modifier),
        content = content
    )
}

@Composable
internal fun SocialHeader(title: String, modifier: Modifier = Modifier, count: String? = null, glyph: InputButton? = null) {
    val theme = LocalArgosyTheme.current
    GroupHeader(title = title, modifier = modifier, ruled = true, inset = false) {
        if (count != null) {
            Text(text = count, style = LocalArgosyType.current.fact, color = theme.textSecondary, maxLines = 1)
        }
        if (glyph != null) InputGlyph(button = glyph)
    }
}

@Composable
internal fun CountBadge(text: String, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    Box(
        modifier = modifier
            .background(theme.surfaceSunken, RoundedCornerShape(Dimens.radiusSmall))
            .padding(horizontal = Dimens.spacingSm),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, style = LocalArgosyType.current.caption, color = theme.textPrimary, maxLines = 1)
    }
}

@Composable
internal fun SocialMessage(title: String, body: String? = null, modifier: Modifier = Modifier, busy: Boolean = false) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
            if (busy) BusyIndicator()
            Text(text = title, style = if (busy) type.body else type.sectionTitle, color = theme.textSecondary, textAlign = TextAlign.Center)
            if (body != null) {
                Text(text = body, style = type.body, color = theme.textFaint, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
internal fun PosterLine(
    user: SocialUser?,
    createdAt: String,
    modifier: Modifier = Modifier,
    avatarSize: Dp = Dimens.avatarXs,
    focused: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.ListRow, shape = shape)
            .clip(shape)
            .then(if (onClick != null) Modifier.clickableNoFocus(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        if (user != null) {
            UserAvatar(user = user, size = avatarSize)
            Text(
                text = user.displayName,
                style = type.body.copy(fontWeight = FontWeight.Bold),
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }
        Text(
            text = formatRelativeTime(LocalContext.current, createdAt),
            style = type.fact,
            color = theme.textFaint,
            maxLines = 1
        )
    }
}

@Composable
internal fun Reactions(
    likeCount: Int,
    commentCount: Int,
    liked: Boolean,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        Icon(
            imageVector = if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            contentDescription = stringResource(R.string.social_post_likes_desc),
            tint = if (liked) theme.textPrimary else theme.textFaint,
            modifier = Modifier.size(Dimens.iconSm)
        )
        Text(text = likeCount.toString(), style = type.fact, color = if (liked) theme.textPrimary else theme.textFaint)
        Spacer(modifier = Modifier.width(Dimens.spacingMd))
        Icon(
            imageVector = Icons.Filled.Comment,
            contentDescription = stringResource(R.string.social_post_comments_desc),
            tint = theme.textFaint,
            modifier = Modifier.size(Dimens.iconSm)
        )
        Text(text = commentCount.toString(), style = type.fact, color = theme.textFaint)
    }
}

internal data class PostLines(
    val label: String,
    val main: String?,
    val fact: String?,
    val body: String?,
    val rating: Int?
)

@Composable
internal fun postLines(event: FeedEventDto): PostLines {
    val label = stringResource(event.eventType?.labelRes ?: R.string.social_post_kind_other)
    val game = event.gameTitle
    val payload = event.payload
    val text = (payload?.get("caption") as? String)?.takeIf { it.isNotBlank() }
        ?: (payload?.get("body") as? String)?.takeIf { it.isNotBlank() }
    return when (val type = event.eventType) {
        FeedEventType.DOODLE -> PostLines(label, text ?: game, game.takeIf { text != null }, null, null)
        FeedEventType.DISCUSSION -> PostLines(label, null, game, text ?: stringResource(R.string.social_feed_desc_discussion_shared_post), null)
        FeedEventType.ACHIEVEMENT_UNLOCKED -> PostLines(
            label = label,
            main = payload?.get("achievement_name") as? String
                ?: stringResource(R.string.social_feed_desc_achievement_unlocked_fallback_name),
            fact = game,
            body = payload?.get("achievement_description") as? String,
            rating = null
        )
        FeedEventType.GAME_RATED -> PostLines(label, game, null, null, (payload?.get("rating") as? Number)?.toInt())
        FeedEventType.GAME_REVIEWED -> PostLines(label, game, feedEventDescription(event), event.reviewPreview, null)
        FeedEventType.ACHIEVEMENTS_REACHED -> milestonePostLines(event, label, game, caption = text)
        null -> PostLines(label, game ?: feedEventDescription(event), null, text, null)
        else -> {
            val description = feedEventDescription(event)
            val fact = description.takeIf { game != null && !type.descriptionRepeatsLabel }
            PostLines(label, game ?: description, fact, null, null)
        }
    }
}

private val FeedEventType.descriptionRepeatsLabel: Boolean
    get() = when (this) {
        FeedEventType.STARTED_PLAYING,
        FeedEventType.COMPLETED,
        FeedEventType.PERFECT_GAME,
        FeedEventType.GAME_ADDED,
        FeedEventType.GAME_FAVORITED -> true
        else -> false
    }

internal fun badgeUrls(event: FeedEventDto): List<String> {
    val payload = event.payload ?: return emptyList()
    val single = payload["badge_name"] as? String
    val batch = (payload["achievements"] as? List<*>).orEmpty().mapNotNull { (it as? Map<*, *>)?.get("badge_name") as? String }
    return (listOfNotNull(single) + batch).filter { it.isNotBlank() }.distinct().take(MAX_BADGES).map { "$RA_BADGE_BASE_URL$it.png" }
}

@Composable
private fun UnlockBadges(event: FeedEventDto, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusSmall)
    val urls = remember(event.id, event.payload) { badgeUrls(event) }
    val size = SocialTokens.feedBadgeDp.dp
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(-(size / 2))) {
        if (urls.isEmpty()) {
            Box(modifier = Modifier.size(size).clip(shape).background(theme.surfaceOverlay), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = ColorTokens.Domain.trophyAmber, modifier = Modifier.size(Dimens.iconMd))
            }
        }
        urls.forEach { url ->
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size).clip(shape).background(theme.surfaceOverlay)
            )
        }
    }
}

@Composable
internal fun PostCover(event: FeedEventDto, coverHeight: Dp, modifier: Modifier = Modifier) {
    Box(modifier = modifier) {
        GameCover(thumb = event.game?.coverThumb, modifier = Modifier.height(coverHeight), contentDescription = event.gameTitle)
        val badge = event.coverBadge
        if (badge != null) {
            MilestoneCoverBadge(badge, coverHeight, Modifier.align(Alignment.BottomEnd))
        } else if (event.isUnlock) {
            UnlockBadges(
                event = event,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = SocialTokens.feedBadgeOffsetXDp.dp, y = SocialTokens.feedBadgeOffsetYDp.dp)
            )
        }
    }
}

@Composable
internal fun PostDoodle(data: String?, modifier: Modifier = Modifier) {
    val decoded = rememberDecodedDoodle(data)
    val shape = RoundedCornerShape(Dimens.radiusSmall)
    Box(modifier = modifier.aspectRatio(1f).clip(shape).background(LocalArgosyTheme.current.surfaceSunken)) {
        if (decoded != null) {
            DoodlePreview(
                canvasSize = decoded.size,
                pixels = decoded.pixels,
                pixelGap = (decoded.size).feedPixelGap,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
internal fun RatingStars(rating: Int, modifier: Modifier = Modifier) {
    Row(modifier = modifier) {
        repeat(rating.coerceIn(0, 10)) {
            Icon(Icons.Default.Star, contentDescription = null, tint = ColorTokens.Domain.ratingStar, modifier = Modifier.size(Dimens.iconSm))
        }
    }
}

@Composable
internal fun PostText(lines: PostLines, modifier: Modifier = Modifier, bodyMaxLines: Int = 3, showLabel: Boolean = true) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs / 2)) {
        if (showLabel) Text(text = lines.label, style = type.fact, color = theme.textFaint, maxLines = 1)
        if (lines.main != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
                Text(
                    text = lines.main,
                    style = type.row.copy(fontWeight = FontWeight.Bold),
                    color = theme.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (lines.rating != null) RatingStars(lines.rating)
            }
        }
        if (lines.body != null) {
            Text(text = lines.body, style = type.body, color = theme.textSecondary, maxLines = bodyMaxLines, overflow = TextOverflow.Ellipsis)
        }
        if (lines.fact != null) {
            Text(text = lines.fact, style = type.fact, color = theme.textFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun PostCard(
    event: FeedEventDto,
    focused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showPoster: Boolean = true,
    onPosterClick: ((String) -> Unit)? = null
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val lines = postLines(event)
    val doodle = event.doodleData
    val hasCover = event.game != null || event.gameTitle != null
    val milestones = event.milestones
    val sizing = if (doodle != null) {
        Modifier.height(SocialTokens.feedDoodleCardHeightDp.dp)
    } else {
        Modifier.heightIn(min = SocialTokens.feedCardMinHeightDp.dp).height(IntrinsicSize.Min)
    }
    SocialPanel(modifier = modifier.fillMaxWidth().then(sizing), focused = focused, onClick = onClick) {
        Row(modifier = Modifier.fillMaxSize()) {
            if (doodle != null) {
                ArtSide(gradient = event.game?.gradientColors, modifier = Modifier.fillMaxHeight().aspectRatio(1f)) {
                    PostDoodle(data = doodle, modifier = Modifier.size(SocialTokens.feedDoodleDp.dp))
                }
            } else if (hasCover || milestones.isNotEmpty()) {
                ArtSide(gradient = event.game?.gradientColors, modifier = Modifier.fillMaxHeight().width(SocialTokens.feedArtWidthDp.dp)) {
                    if (hasCover) PostCover(event = event, coverHeight = SocialTokens.feedCoverHeightDp.dp) else PostMedals(milestones)
                }
            }
            Column(modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingMd)) {
                if (showPoster) {
                    val user = event.user
                    PosterLine(
                        user = user,
                        createdAt = event.createdAt,
                        onClick = user?.profileId?.let { id -> onPosterClick?.let { open -> { open(id) } } }
                    )
                    Spacer(modifier = Modifier.height(Dimens.spacingSm))
                }
                Row(verticalAlignment = Alignment.Top) {
                    PostText(lines = lines, modifier = Modifier.weight(1f))
                    if (!showPoster) {
                        Text(
                            text = formatRelativeTime(LocalContext.current, event.createdAt),
                            style = type.fact,
                            color = theme.textFaint,
                            maxLines = 1
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f).heightIn(min = Dimens.spacingSm))
                Reactions(likeCount = event.likeCount, commentCount = event.commentCount, liked = event.isLikedByMe)
            }
        }
    }
}

@Composable
internal fun StateDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(Dimens.dotSm).clip(CircleShape).background(color))
}

@Composable
internal fun feedEventDescription(event: FeedEventDto): String {
    val payload = event.payload
    val collection = payload?.get("collection_name") as? String
        ?: stringResource(R.string.social_feed_desc_collection_fallback_name)
    return when (event.eventType) {
        FeedEventType.STARTED_PLAYING -> stringResource(R.string.social_feed_desc_started_playing)
        FeedEventType.PLAY_MILESTONE -> {
            val hours = (payload?.get("total_hours") as? Number)?.toInt() ?: 0
            pluralStringResource(R.plurals.social_feed_desc_play_milestone, hours, hours)
        }
        FeedEventType.MARATHON_SESSION -> {
            val hours = ((payload?.get("duration_mins") as? Number)?.toInt() ?: 0) / 60
            pluralStringResource(R.plurals.social_feed_desc_marathon_session, hours, hours)
        }
        FeedEventType.COMPLETED -> stringResource(R.string.social_feed_desc_completed)
        FeedEventType.ACHIEVEMENT_UNLOCKED -> stringResource(
            R.string.social_feed_desc_achievement_unlocked,
            payload?.get("achievement_name") as? String
                ?: stringResource(R.string.social_feed_desc_achievement_unlocked_fallback_name)
        )
        FeedEventType.ACHIEVEMENT_MILESTONE -> {
            val count = (payload?.get("total_unlocked") as? Number)?.toInt() ?: 0
            pluralStringResource(R.plurals.social_feed_desc_achievement_milestone, count, count)
        }
        FeedEventType.PERFECT_GAME -> stringResource(R.string.social_feed_desc_perfect_game)
        FeedEventType.ACHIEVEMENTS_REACHED -> payload?.get("caption") as? String ?: stringResource(R.string.social_post_other_desc)
        FeedEventType.GAME_ADDED -> stringResource(R.string.social_feed_desc_game_added)
        FeedEventType.GAME_FAVORITED -> stringResource(R.string.social_feed_desc_game_favorited)
        FeedEventType.GAME_RATED -> {
            val rating = (payload?.get("rating") as? Number)?.toInt() ?: 0
            stringResource(R.string.social_feed_desc_game_rated, "*".repeat(rating))
        }
        FeedEventType.GAME_REVIEWED -> stringResource(
            if (payload?.get("recommended") == false) R.string.social_post_review_down else R.string.social_post_review_up
        )
        FeedEventType.FRIEND_ADDED -> stringResource(
            R.string.social_feed_desc_friend_added,
            payload?.get("friend_name") as? String ?: stringResource(R.string.social_feed_desc_friend_added_fallback_name)
        )
        FeedEventType.COLLECTION_SHARED -> stringResource(R.string.social_feed_desc_collection_shared, collection)
        FeedEventType.COLLECTION_SAVED -> stringResource(R.string.social_feed_desc_collection_saved, collection)
        FeedEventType.COLLECTION_CREATED -> stringResource(R.string.social_feed_desc_collection_created, collection)
        FeedEventType.COLLECTION_UPDATED -> {
            val count = (payload?.get("game_count") as? Number)?.toInt() ?: 0
            pluralStringResource(R.plurals.social_feed_desc_collection_updated, count, count, collection)
        }
        FeedEventType.DOODLE -> stringResource(R.string.social_feed_desc_doodle)
        FeedEventType.DISCUSSION -> stringResource(R.string.social_feed_desc_discussion_shared_post)
        null -> stringResource(R.string.social_post_other_desc)
    }
}
