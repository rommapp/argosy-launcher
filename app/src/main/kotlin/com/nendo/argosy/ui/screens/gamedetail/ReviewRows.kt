package com.nendo.argosy.ui.screens.gamedetail

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.social.GameReview
import com.nendo.argosy.data.social.GameReviewsPage

/**
 * One focus stop of the Reviews section. A null [review] is the row that stands where the
 * reader's own review would sit until one exists. [headingRes] heads the group the row opens.
 */
data class ReviewRow(
    val review: GameReview?,
    @StringRes val headingRes: Int?
) {
    val key: String get() = review?.let { "${it.userId}:${it.igdbId}" } ?: WRITE_ROW_KEY
}

private const val WRITE_ROW_KEY = "write"

/**
 * The rows of the Reviews section in the order the server sends them: the reader's own, then
 * friends, then everyone else.
 */
fun reviewRows(page: GameReviewsPage?, showWriteRow: Boolean): List<ReviewRow> = buildList {
    if (showWriteRow) add(ReviewRow(null, R.string.reviews_heading_yours))
    if (page == null) return@buildList
    page.myReview?.let { add(ReviewRow(it, R.string.reviews_heading_yours)) }
    page.friends.forEachIndexed { index, review ->
        add(ReviewRow(review, R.string.reviews_heading_friends.takeIf { index == 0 }))
    }
    page.public.forEachIndexed { index, review ->
        add(ReviewRow(review, R.string.reviews_heading_everyone.takeIf { index == 0 }))
    }
}

/**
 * Where the row at [focusIndex] sits in the drawn list, which holds a heading above the first row
 * of each group.
 */
fun reviewListIndex(rows: List<ReviewRow>, focusIndex: Int): Int {
    if (focusIndex !in rows.indices) return -1
    return focusIndex + (0..focusIndex).count { rows[it].headingRes != null }
}
