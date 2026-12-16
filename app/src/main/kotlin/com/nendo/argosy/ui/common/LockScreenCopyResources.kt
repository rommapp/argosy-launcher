package com.nendo.argosy.ui.common

import android.content.Context
import com.nendo.argosy.R
import com.nendo.argosy.data.wallpaper.LockScreenCopy
import com.nendo.argosy.data.wallpaper.LockScreenFact
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

private const val MS_PER_MINUTE = 60_000L
private const val MINUTES_PER_HOUR = 60

class LockScreenCopyResources @Inject constructor(
    @ApplicationContext private val context: Context
) : LockScreenCopy {

    override fun sessionTime(activeMs: Long): String {
        val total = (activeMs / MS_PER_MINUTE).toInt()
        val hours = total / MINUTES_PER_HOUR
        val minutes = total % MINUTES_PER_HOUR
        return when {
            hours == 0 -> context.getString(R.string.lockscreen_session_minutes, minutes)
            minutes == 0 -> context.getString(R.string.lockscreen_session_hours, hours)
            else -> context.getString(R.string.lockscreen_session_hours_minutes, hours, minutes)
        }
    }

    override fun fact(fact: LockScreenFact): String = when (fact) {
        is LockScreenFact.Trophy -> fact.title
        is LockScreenFact.Place -> fact.text
        LockScreenFact.FirstTime -> context.getString(R.string.lockscreen_fact_first_time)
        is LockScreenFact.BackAfter -> plural(R.plurals.lockscreen_fact_back_after_weeks, fact.weeks)
        is LockScreenFact.PassedHours -> plural(R.plurals.lockscreen_fact_passed_hours, fact.hours)
        LockScreenFact.LongestSession -> context.getString(R.string.lockscreen_fact_longest_session)
        is LockScreenFact.DaysInARow -> plural(R.plurals.lockscreen_fact_days_in_a_row, fact.days)
    }

    override fun newTrophies(count: Int): String = context.getString(R.string.lockscreen_new_trophies, count)

    override fun trophiesEarned(count: Int): String = context.getString(R.string.lockscreen_trophies_earned, count)

    override fun trophiesInAll(count: Int): String = context.getString(R.string.lockscreen_trophies_in_all, count)

    private fun plural(id: Int, count: Int): String = context.resources.getQuantityString(id, count, count)
}
