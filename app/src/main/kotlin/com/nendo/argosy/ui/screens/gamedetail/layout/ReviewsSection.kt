package com.nendo.argosy.ui.screens.gamedetail.layout

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.social.GameReview
import com.nendo.argosy.data.social.GameReviewsPage
import com.nendo.argosy.data.social.SocialUser
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.friends.SocialAvatar
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.RowIcon
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.rowSupportingColor
import com.nendo.argosy.ui.screens.gamedetail.GameDetailUi
import com.nendo.argosy.ui.screens.gamedetail.reviewListIndex
import com.nendo.argosy.ui.screens.gamedetail.reviewRows
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.scrollEdgeFade
import com.nendo.argosy.util.formatPlayTime

@Composable
internal fun ReviewsSection(
    game: GameDetailUi,
    page: GameReviewsPage?,
    showWriteRow: Boolean,
    focusedIndex: Int,
    onTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val rows = remember(page, showWriteRow) { reviewRows(page, showWriteRow) }
    val sentiment = page?.sentiment?.allTime
    val listState = rememberLazyListState()
    FocusedScroll(listState = listState, focusedIndex = reviewListIndex(rows, focusedIndex))
    Column(modifier = modifier.fillMaxSize()) {
        SectionHeader(game = game) {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = stringResource(sentiment?.labelRes ?: R.string.reviews_summary_none),
                    style = type.row.copy(fontWeight = FontWeight.Bold),
                    color = theme.textPrimary,
                    maxLines = 1
                )
                if (sentiment != null && sentiment.total > 0) {
                    Text(
                        text = pluralStringResource(R.plurals.reviews_count, sentiment.total, sentiment.total),
                        style = type.fact,
                        color = theme.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(ComponentDefaults.GameDetail.miniHeaderGapDp.dp))
        if (rows.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.reviews_summary_none),
                    style = type.body,
                    color = theme.textSecondary
                )
            }
            return@Column
        }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = Dimens.spacingXl),
            modifier = Modifier
                .weight(1f)
                .scrollEdgeFade(listState)
        ) {
            rows.forEachIndexed { index, row ->
                val headingRes = row.headingRes
                if (headingRes != null) {
                    item(key = "heading:$headingRes:$index", contentType = "heading") {
                        GroupHeader(
                            title = stringResource(headingRes),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = Dimens.spacingSm, bottom = Dimens.spacingXs)
                        )
                    }
                }
                item(key = row.key, contentType = "row") {
                    val review = row.review
                    if (review == null) {
                        ArgosyRow(focused = index == focusedIndex, onClick = { onTap(index) }) {
                            RowIcon(icon = Icons.Default.Edit, focused = index == focusedIndex)
                            RowText(
                                label = stringResource(R.string.reviews_reader_write_row),
                                focused = index == focusedIndex,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        ReviewListRow(
                            review = review,
                            author = page?.users?.get(review.userId),
                            focused = index == focusedIndex,
                            onClick = { onTap(index) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewListRow(review: GameReview, author: SocialUser?, focused: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    ArgosyRow(focused = focused, onClick = onClick) {
        RowIcon(
            icon = if (review.recommended) Icons.Default.ThumbUp else Icons.Default.ThumbDown,
            focused = focused,
            tint = if (review.recommended) theme.statusGood else theme.statusCritical
        )
        SocialAvatar(
            displayName = author?.displayName.orEmpty(),
            avatarColor = author?.avatarColor,
            avatarUrl = author?.avatarUrl,
            userId = review.userId,
            size = Dimens.iconMd
        )
        RowText(
            label = author?.displayName?.takeIf { it.isNotBlank() }
                ?: author?.username?.takeIf { it.isNotBlank() }
                ?: stringResource(R.string.reviews_reader_unknown_author),
            supporting = review.body?.takeIf { review.hasBody },
            focused = focused,
            labelMaxLines = 1,
            modifier = Modifier.weight(1f)
        )
        Column(horizontalAlignment = Alignment.End) {
            if (review.playMinutes > 0) {
                Text(
                    text = formatPlayTime(LocalContext.current, review.playMinutes),
                    style = LocalArgosyType.current.fact,
                    color = rowSupportingColor(),
                    maxLines = 1
                )
            }
            if (review.helpfulCount > 0 || review.unhelpfulCount > 0) {
                Text(
                    text = pluralStringResource(
                        R.plurals.reviews_helpful_count,
                        review.helpfulCount,
                        review.helpfulCount
                    ),
                    style = LocalArgosyType.current.caption,
                    color = rowSupportingColor(),
                    maxLines = 1
                )
            }
        }
    }
}
