package com.nendo.argosy.ui.common

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.MilestoneNoticeMode
import com.nendo.argosy.data.social.milestones.Milestone
import com.nendo.argosy.data.social.milestones.MilestoneCatalog
import com.nendo.argosy.data.social.milestones.ReachedMilestone

/**
 * What a milestone is called in the app's languages, or null for a key the app doesn't know.
 */
@StringRes
fun milestoneNameRes(key: String): Int? = when (key) {
    "game_hours" -> R.string.milestone_name_game_hours
    "deep_dive" -> R.string.milestone_name_deep_dive
    "day_streak" -> R.string.milestone_name_day_streak
    "after_dark" -> R.string.milestone_name_after_dark
    "weeks" -> R.string.milestone_name_weeks
    "comebacks" -> R.string.milestone_name_comebacks
    "finished" -> R.string.milestone_name_finished
    "completionist" -> R.string.milestone_name_completionist
    "collector" -> R.string.milestone_name_collector
    "decades" -> R.string.milestone_name_decades
    "genres" -> R.string.milestone_name_genres
    "studio" -> R.string.milestone_name_studio
    "month_platforms" -> R.string.milestone_name_month_platforms
    "platforms" -> R.string.milestone_name_platforms
    "trendsetter" -> R.string.milestone_name_trendsetter
    "reviews" -> R.string.milestone_name_reviews
    "track_lists" -> R.string.milestone_name_track_lists
    "quaypass" -> R.string.milestone_name_quaypass
    "netplay_hosted" -> R.string.milestone_name_netplay_hosted
    "netplay_played" -> R.string.milestone_name_netplay_played
    "netplay_watched" -> R.string.milestone_name_netplay_watched
    "netplay_passed" -> R.string.milestone_name_netplay_passed
    "years" -> R.string.milestone_name_years
    else -> null
}

/**
 * What to do for a milestone, or null for a key the app doesn't know.
 */
@StringRes
fun milestonePurposeRes(key: String): Int? = when (key) {
    "game_hours" -> R.string.milestone_purpose_game_hours
    "deep_dive" -> R.string.milestone_purpose_deep_dive
    "day_streak" -> R.string.milestone_purpose_day_streak
    "after_dark" -> R.string.milestone_purpose_after_dark
    "weeks" -> R.string.milestone_purpose_weeks
    "comebacks" -> R.string.milestone_purpose_comebacks
    "finished" -> R.string.milestone_purpose_finished
    "completionist" -> R.string.milestone_purpose_completionist
    "collector" -> R.string.milestone_purpose_collector
    "decades" -> R.string.milestone_purpose_decades
    "genres" -> R.string.milestone_purpose_genres
    "studio" -> R.string.milestone_purpose_studio
    "month_platforms" -> R.string.milestone_purpose_month_platforms
    "platforms" -> R.string.milestone_purpose_platforms
    "trendsetter" -> R.string.milestone_purpose_trendsetter
    "reviews" -> R.string.milestone_purpose_reviews
    "track_lists" -> R.string.milestone_purpose_track_lists
    "quaypass" -> R.string.milestone_purpose_quaypass
    "netplay_hosted" -> R.string.milestone_purpose_netplay_hosted
    "netplay_played" -> R.string.milestone_purpose_netplay_played
    "netplay_watched" -> R.string.milestone_purpose_netplay_watched
    "netplay_passed" -> R.string.milestone_purpose_netplay_passed
    "years" -> R.string.milestone_purpose_years
    else -> null
}

/**
 * An amount in a unit the server counts in, or null for one the app doesn't know.
 */
@PluralsRes
fun milestoneUnitRes(unit: String): Int? = when (unit) {
    "hours" -> R.plurals.milestone_unit_hours
    "dives" -> R.plurals.milestone_unit_dives
    "days" -> R.plurals.milestone_unit_days
    "nights" -> R.plurals.milestone_unit_nights
    "weeks" -> R.plurals.milestone_unit_weeks
    "games" -> R.plurals.milestone_unit_games
    "decades" -> R.plurals.milestone_unit_decades
    "genres" -> R.plurals.milestone_unit_genres
    "platforms" -> R.plurals.milestone_unit_platforms
    "reviews" -> R.plurals.milestone_unit_reviews
    "lists" -> R.plurals.milestone_unit_lists
    "people" -> R.plurals.milestone_unit_people
    "rooms" -> R.plurals.milestone_unit_rooms
    "years" -> R.plurals.milestone_unit_years
    else -> null
}

@get:StringRes
val MilestoneNoticeMode.labelRes: Int
    get() = when (this) {
        MilestoneNoticeMode.OFF -> R.string.settings_social_milestones_off
        MilestoneNoticeMode.FULL -> R.string.settings_social_milestones_full
        MilestoneNoticeMode.COMPACT -> R.string.settings_social_milestones_compact
    }

@Composable
fun milestoneName(key: String, serverName: String): String = milestoneNameRes(key)?.let { stringResource(it) } ?: serverName

@Composable
fun Milestone.localName(): String = milestoneName(key, name)

@Composable
fun Milestone.localPurpose(): String = milestonePurposeRes(key)?.let { stringResource(it) } ?: purpose

/**
 * [amount] with its [unit], such as "25 games". An unknown unit keeps the server's word, and no
 * unit leaves the number alone.
 */
@Composable
fun milestoneAmount(amount: Int, unit: String?): String {
    val known = unit?.let(::milestoneUnitRes)
    return when {
        known != null -> pluralStringResource(known, amount, amount)
        unit.isNullOrBlank() -> amount.toString()
        else -> stringResource(R.string.milestone_unit_other, amount, unit)
    }
}

/**
 * Where [step] stands among [total], or null for a milestone with a single step.
 */
@Composable
fun milestoneStepText(step: Int, total: Int): String? = when {
    total <= 1 -> null
    step >= total -> stringResource(R.string.milestone_step_final)
    else -> stringResource(R.string.milestone_step_of, step, total)
}

/**
 * The amount reached and the step it is, such as "25 games · Step 2 of 4".
 */
@Composable
fun milestoneFact(amount: Int, unit: String?, step: Int, total: Int): String {
    val reached = milestoneAmount(amount, unit)
    return milestoneStepText(step, total)?.let { stringResource(R.string.milestone_fact, reached, it) } ?: reached
}

@Composable
fun ReachedMilestone.fact(): String = milestoneFact(amount, unit ?: MilestoneCatalog[key]?.unit, step, totalSteps)
