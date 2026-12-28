package com.nendo.argosy.ui.common

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.social.FeedEventType

@get:StringRes
val FeedEventType.labelRes: Int
    get() = when (this) {
        FeedEventType.STARTED_PLAYING -> R.string.social_post_kind_first_play
        FeedEventType.PLAY_MILESTONE -> R.string.social_post_kind_play_milestone
        FeedEventType.MARATHON_SESSION -> R.string.milestone_name_deep_dive
        FeedEventType.COMPLETED -> R.string.milestone_name_finished
        FeedEventType.ACHIEVEMENT_UNLOCKED -> R.string.social_post_kind_unlock
        FeedEventType.ACHIEVEMENT_MILESTONE -> R.string.social_post_kind_unlock_batch
        FeedEventType.PERFECT_GAME -> R.string.milestone_name_completionist
        FeedEventType.ACHIEVEMENTS_REACHED -> R.string.milestone_post_label
        FeedEventType.GAME_ADDED -> R.string.social_post_kind_game_added
        FeedEventType.GAME_FAVORITED -> R.string.social_post_kind_favorited
        FeedEventType.GAME_RATED -> R.string.social_post_kind_rated
        FeedEventType.GAME_REVIEWED -> R.string.social_post_kind_review
        FeedEventType.FRIEND_ADDED -> R.string.social_post_kind_friend_added
        FeedEventType.COLLECTION_SHARED,
        FeedEventType.COLLECTION_SAVED,
        FeedEventType.COLLECTION_CREATED,
        FeedEventType.COLLECTION_UPDATED -> R.string.social_post_kind_collection
        FeedEventType.DOODLE -> R.string.social_post_kind_doodle
        FeedEventType.DISCUSSION -> R.string.social_post_kind_text
    }
