package com.nendo.argosy.core.notification

import android.os.Bundle
import com.nendo.argosy.data.preferences.MilestoneNoticeMode
import com.nendo.argosy.data.social.milestones.ReachedMilestone

/**
 * One notice about [items], drawn as [mode] says. With [isIntroduction] it stands for milestones
 * the player had before the app knew them, and names none.
 */
data class MilestoneNotice(
    val id: String,
    val items: List<ReachedMilestone>,
    val mode: MilestoneNoticeMode = MilestoneNoticeMode.DEFAULT,
    val isIntroduction: Boolean = false
) {
    fun toBundle(): Bundle = Bundle().apply {
        putString(KEY_ID, id)
        putString(KEY_MODE, mode.name)
        putBoolean(KEY_INTRODUCTION, isIntroduction)
        putInt(KEY_COUNT, items.size)
        items.forEachIndexed { index, item ->
            putBundle(
                KEY_ITEM + index,
                Bundle().apply {
                    putString(KEY_MILESTONE, item.key)
                    putString(KEY_NAME, item.name)
                    putInt(KEY_STEP, item.step)
                    putInt(KEY_AMOUNT, item.amount)
                    putInt(KEY_TOTAL, item.totalSteps)
                    putString(KEY_UNIT, item.unit)
                }
            )
        }
    }

    companion object {
        private const val KEY_ID = "milestoneNoticeId"
        private const val KEY_MODE = "milestoneNoticeMode"
        private const val KEY_INTRODUCTION = "milestoneIntroduction"
        private const val KEY_COUNT = "milestoneCount"
        private const val KEY_ITEM = "milestone"
        private const val KEY_MILESTONE = "key"
        private const val KEY_NAME = "name"
        private const val KEY_STEP = "step"
        private const val KEY_AMOUNT = "amount"
        private const val KEY_TOTAL = "total"
        private const val KEY_UNIT = "unit"

        fun fromBundle(bundle: Bundle?): MilestoneNotice? {
            val id = bundle?.getString(KEY_ID) ?: return null
            val items = (0 until bundle.getInt(KEY_COUNT)).mapNotNull { index ->
                val item = bundle.getBundle(KEY_ITEM + index) ?: return@mapNotNull null
                val key = item.getString(KEY_MILESTONE) ?: return@mapNotNull null
                ReachedMilestone(
                    key = key,
                    name = item.getString(KEY_NAME) ?: key,
                    step = item.getInt(KEY_STEP),
                    amount = item.getInt(KEY_AMOUNT),
                    totalSteps = item.getInt(KEY_TOTAL),
                    unit = item.getString(KEY_UNIT)
                )
            }
            if (items.isEmpty()) return null
            return MilestoneNotice(
                id = id,
                items = items,
                mode = MilestoneNoticeMode.fromName(bundle.getString(KEY_MODE)),
                isIntroduction = bundle.getBoolean(KEY_INTRODUCTION)
            )
        }
    }
}

/**
 * Where the surface that drew a [MilestoneNotice] says how many of its items it named, once it has
 * left the screen. One listener per process: Argosy's own, or a game's line to it.
 */
object MilestoneNoticeReports {
    @Volatile
    private var listener: ((noticeId: String, named: Int) -> Unit)? = null

    fun listen(onEnded: (noticeId: String, named: Int) -> Unit) {
        listener = onEnded
    }

    fun ended(noticeId: String, named: Int) {
        listener?.invoke(noticeId, named)
    }
}
