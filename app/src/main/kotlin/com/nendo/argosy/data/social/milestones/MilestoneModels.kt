package com.nendo.argosy.data.social.milestones

/**
 * One step of a milestone. [reachedOn] is an ISO date. It and [isNew] are only known for the
 * player's own steps.
 */
data class MilestoneStep(
    val step: Int,
    val amount: Int,
    val isReached: Boolean,
    val reachedOn: String? = null,
    val isNew: Boolean = false
)

/**
 * A milestone as the server lists it. [name], [purpose] and [unit] are the server's English.
 * [count] is null for anybody but the player.
 */
data class Milestone(
    val key: String,
    val name: String,
    val purpose: String,
    val unit: String,
    val count: Int?,
    val steps: List<MilestoneStep>
) {
    val byAmount: List<MilestoneStep> get() = steps.sortedBy { it.amount }

    val reached: List<MilestoneStep> get() = byAmount.filter { it.isReached }

    val isEarned: Boolean get() = steps.any { it.isReached }

    val isNew: Boolean get() = steps.any { it.isReached && it.isNew }

    val next: MilestoneStep? get() = byAmount.firstOrNull { !it.isReached }
}

/**
 * Somebody's milestones. [recent] has the latest first and includes the pinned ones.
 */
data class MilestoneList(
    val milestones: List<Milestone>,
    val pinned: List<String> = emptyList(),
    val recent: List<String> = emptyList(),
    val maxPins: Int = 0
) {
    private val byKey = milestones.associateBy { it.key }

    operator fun get(key: String): Milestone? = byKey[key]

    val pinnedEarned: List<Milestone> get() = pinned.mapNotNull(byKey::get).filter { it.isEarned }

    /**
     * The earned milestones that aren't pinned, latest first, then any [recent] doesn't name.
     */
    val unpinnedEarned: List<Milestone>
        get() {
            val named = recent.distinct().mapNotNull(byKey::get)
            return (named + milestones.filterNot { it in named }).filter { it.isEarned && it.key !in pinned }
        }

    val notEarned: List<Milestone> get() = milestones.filterNot { it.isEarned }

    val earnedCount: Int get() = milestones.count { it.isEarned }

    /**
     * Every unseen step that was reached.
     */
    val unseen: List<MilestoneStepKey>
        get() = milestones.flatMap { milestone ->
            milestone.reached.filter { it.isNew }.map { MilestoneStepKey(milestone.key, it.step) }
        }

    fun withSeen(seen: Collection<MilestoneStepKey>): MilestoneList = copy(
        milestones = milestones.map { milestone ->
            milestone.copy(
                steps = milestone.steps.map { step ->
                    if (step.isNew && MilestoneStepKey(milestone.key, step.step) in seen) step.copy(isNew = false) else step
                }
            )
        }
    )
}

data class MilestoneStepKey(val key: String, val step: Int)

/**
 * A step the player reached, ready for a notice. [unit] is null when only the push described it.
 */
data class ReachedMilestone(
    val key: String,
    val name: String,
    val step: Int,
    val amount: Int,
    val totalSteps: Int,
    val unit: String? = null
)

/**
 * The player's own list with when the server last sent it. [isLive] is false for a stored copy.
 */
data class OwnMilestones(val list: MilestoneList, val updatedAtMillis: Long, val isLive: Boolean)
