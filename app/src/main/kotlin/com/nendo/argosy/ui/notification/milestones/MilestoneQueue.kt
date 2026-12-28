package com.nendo.argosy.ui.notification.milestones

import com.nendo.argosy.data.preferences.MilestoneNoticeRecord
import com.nendo.argosy.data.social.milestones.Milestone
import com.nendo.argosy.data.social.milestones.MilestoneList
import com.nendo.argosy.data.social.milestones.MilestoneStepKey
import com.nendo.argosy.data.social.milestones.ReachedMilestone

/**
 * Where a milestone notice can be right now.
 */
enum class MilestonePlace { LAUNCHER, BUILT_IN_GAME, OVER_GAME }

/**
 * What decides where milestone notices may be. [gameOnOtherScreen] is a game running beside a
 * launcher screen, [otherGameRunning] a game outside Argosy in front, and [afterBuiltInGame] true
 * from the start of a built-in game until [AFTER_BUILT_IN_GAME_MS] after it.
 */
data class MilestoneStage(
    val argosyVisible: Boolean = false,
    val builtInGameInFront: Boolean = false,
    val otherGameRunning: Boolean = false,
    val gameOnOtherScreen: Boolean = false,
    val afterBuiltInGame: Boolean = false,
    val hasRoot: Boolean = false,
    val canDrawOverApps: Boolean = false
) {
    /**
     * Whether a milestone the server pushes now gets a notice. Any other stays in the collection
     * with its new mark.
     */
    val takesPushes: Boolean get() = hasRoot || builtInGameInFront || afterBuiltInGame
}

/**
 * With root, every game counts. Without it, only built-in games do, and the launcher right after
 * one.
 */
fun milestonePlace(stage: MilestoneStage): MilestonePlace? = when {
    stage.builtInGameInFront -> MilestonePlace.BUILT_IN_GAME
    !stage.hasRoot -> MilestonePlace.LAUNCHER.takeIf {
        stage.argosyVisible && stage.afterBuiltInGame && !stage.otherGameRunning
    }
    stage.otherGameRunning && (stage.gameOnOtherScreen || !stage.argosyVisible) ->
        MilestonePlace.OVER_GAME.takeIf { stage.canDrawOverApps }
    stage.argosyVisible -> MilestonePlace.LAUNCHER
    else -> null
}

/**
 * What the server still has to hear about a waiting milestone. A missed one is marked as seen
 * before it shows, so two devices never both show it. A live one is marked once it was shown.
 */
enum class MilestoneMarking { BEFORE, AFTER, DONE }

data class WaitingMilestone(
    val milestone: ReachedMilestone,
    val marking: MilestoneMarking,
    val steps: List<MilestoneStepKey> = emptyList(),
    val waitsForLauncher: Boolean = false
)

/**
 * The milestones whose notice is still to come, oldest first, with at most one entry per
 * milestone. Not thread safe.
 */
class MilestoneQueue {
    private var waiting: List<WaitingMilestone> = emptyList()
    private var showing: List<WaitingMilestone> = emptyList()
    private val shownUpTo = HashMap<String, Int>()
    private val skippedUpTo = HashMap<String, Int>()

    /**
     * What to keep for the next start of the app, and to give back with [restore].
     */
    val record: MilestoneNoticeRecord get() = MilestoneNoticeRecord(shownUpTo.toMap(), skippedUpTo.toMap())

    fun restore(record: MilestoneNoticeRecord) {
        record.shown.forEach { (key, amount) -> shownUpTo.merge(key, amount, ::maxOf) }
        record.skipped.forEach { (key, amount) -> skippedUpTo.merge(key, amount, ::maxOf) }
    }

    fun clear() {
        waiting = emptyList()
        showing = emptyList()
        shownUpTo.clear()
        skippedUpTo.clear()
    }

    /**
     * Gives up on the pushed milestones that never got a notice.
     */
    fun leaveForCollection() {
        waiting.filter { it.marking == MilestoneMarking.AFTER }
            .forEach { skippedUpTo.merge(it.milestone.key, it.milestone.amount, ::maxOf) }
        waiting = waiting.filterNot { it.marking == MilestoneMarking.AFTER }
    }

    fun addReached(reached: List<ReachedMilestone>) {
        val fresh = reached
            .filter { it.amount > (shownUpTo[it.key] ?: 0) }
            .map { WaitingMilestone(it, MilestoneMarking.AFTER) }
        val replaced = fresh.mapTo(HashSet()) { it.milestone.key }
        waiting = waiting.filterNot { it.milestone.key in replaced } + fresh
    }

    /**
     * Takes the server's word for what is unseen. The answer is the steps that were shown here
     * already and are still to be marked.
     */
    fun onList(list: MilestoneList): List<MilestoneStepKey> {
        val live = (waiting + showing).filter { it.marking != MilestoneMarking.BEFORE }.associateBy { it.milestone.key }
        val shownUnmarked = mutableListOf<MilestoneStepKey>()
        val missed = list.milestones.mapNotNull { milestone ->
            val unseen = milestone.reached.filter { it.isNew }
            val shown = shownUpTo[milestone.key] ?: 0
            unseen.filter { it.amount <= shown }.mapTo(shownUnmarked) { MilestoneStepKey(milestone.key, it.step) }
            val known = maxOf(shown, skippedUpTo[milestone.key] ?: 0, live[milestone.key]?.milestone?.amount ?: 0)
            val highest = unseen.lastOrNull()?.takeIf { it.amount > known } ?: return@mapNotNull null
            WaitingMilestone(
                milestone = milestone.reachedAt(highest.amount),
                marking = MilestoneMarking.BEFORE,
                steps = unseen.filter { it.amount > shown }.map { MilestoneStepKey(milestone.key, it.step) }
            )
        }
        val renewed = missed.mapTo(HashSet()) { it.milestone.key }
        waiting = waiting.filterNot { it.marking == MilestoneMarking.BEFORE || it.milestone.key in renewed } + missed
        return shownUnmarked
    }

    /**
     * What a notice at [place] would be about.
     */
    fun waitingFor(place: MilestonePlace): List<WaitingMilestone> =
        if (place == MilestonePlace.LAUNCHER) waiting else waiting.filterNot { it.waitsForLauncher }

    fun remove(entries: Collection<WaitingMilestone>) {
        waiting = waiting - entries.toSet()
    }

    fun beginShowing(entries: List<WaitingMilestone>) {
        remove(entries)
        showing = entries
    }

    /**
     * Ends the notice after it named the first [named] of its milestones. The rest wait for the
     * launcher, or are dropped unmarked when the player [closed] the notice.
     */
    fun endShowing(named: Int, closed: Boolean) {
        val shown = showing.take(named)
        val rest = showing.drop(named)
        showing = emptyList()
        shown.filter { it.marking == MilestoneMarking.AFTER }
            .forEach { shownUpTo.merge(it.milestone.key, it.milestone.amount, ::maxOf) }
        if (closed) {
            rest.forEach { skippedUpTo.merge(it.milestone.key, it.milestone.amount, ::maxOf) }
            return
        }
        val newer = waiting.mapTo(HashSet()) { it.milestone.key }
        waiting = rest.filterNot { it.milestone.key in newer }.map { it.copy(waitsForLauncher = true) } + waiting
    }
}

/**
 * The milestones reached before the server kept track of what is new, each at its highest such step.
 */
fun MilestoneList.alreadyReached(): List<ReachedMilestone> = milestones.mapNotNull { milestone ->
    milestone.reached.lastOrNull { !it.isNew }?.let { milestone.reachedAt(it.amount) }
}

private fun Milestone.reachedAt(amount: Int): ReachedMilestone = ReachedMilestone(
    key = key,
    name = name,
    step = byAmount.count { it.amount <= amount },
    amount = amount,
    totalSteps = steps.size,
    unit = unit.ifBlank { null }
)

internal fun keepMarked(claimed: List<WaitingMilestone>, marked: Collection<MilestoneStepKey>): List<WaitingMilestone> =
    claimed.filter { it.steps.last() in marked }.map { it.copy(marking = MilestoneMarking.DONE) }
