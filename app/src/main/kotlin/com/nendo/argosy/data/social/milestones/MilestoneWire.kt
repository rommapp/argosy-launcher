package com.nendo.argosy.data.social.milestones

import org.json.JSONArray
import org.json.JSONObject

/**
 * The milestone messages of the Social server. An entry that lacks what it needs is left out.
 */
object MilestoneWire {
    const val GET = "get_milestones"
    const val LIST = "milestones"
    const val MARK_SEEN = "mark_milestones_seen"
    const val SEEN = "milestones_seen"
    const val SET_PINS = "set_milestone_pins"
    const val PINS_SET = "milestone_pins_set"
    const val PINS_CHANGED = "milestone_pins_changed"
    const val REACHED = "milestones_reached"

    /**
     * The message types the server sends about milestones.
     */
    val INCOMING: Set<String> = setOf(LIST, SEEN, PINS_SET, PINS_CHANGED, REACHED)

    fun list(payload: JSONObject): MilestoneList? {
        val milestones = payload.optJSONArray(MILESTONES)?.objects() ?: return null
        return MilestoneList(
            milestones = milestones.mapNotNull(::milestone).distinctBy { it.key },
            pinned = payload.optJSONArray(PINNED).strings(),
            recent = payload.optJSONArray(RECENT).strings(),
            maxPins = payload.optInt(MAX_PINS)
        )
    }

    fun toJson(list: MilestoneList): JSONObject = JSONObject()
        .put(MILESTONES, JSONArray(list.milestones.map(::toJson)))
        .put(PINNED, JSONArray(list.pinned))
        .put(RECENT, JSONArray(list.recent))
        .put(MAX_PINS, list.maxPins)

    /**
     * Null when the message lists no pins, which an empty list does.
     */
    fun pins(payload: JSONObject): List<String>? = payload.optJSONArray(PINNED)?.strings()

    fun pinsPayload(keys: List<String>): Map<String, Any?> = mapOf(PINNED to JSONArray(keys))

    fun steps(payload: JSONObject): List<MilestoneStepKey>? =
        payload.optJSONArray(MILESTONES)?.objects()?.mapNotNull { entry ->
            val key = entry.text(KEY) ?: return@mapNotNull null
            entry.optInt(STEP).takeIf { it > 0 }?.let { MilestoneStepKey(key, it) }
        }

    fun stepsPayload(steps: Collection<MilestoneStepKey>): Map<String, Any?> = mapOf(
        MILESTONES to JSONArray(steps.map { JSONObject().put(KEY, it.key).put(STEP, it.step) })
    )

    fun reached(payload: JSONObject): List<ReachedMilestone> =
        payload.optJSONArray(MILESTONES)?.objects().orEmpty().mapNotNull { entry ->
            val key = entry.text(KEY) ?: return@mapNotNull null
            val step = entry.optInt(STEP)
            val amount = entry.optInt(AMOUNT)
            if (step <= 0 || amount <= 0) return@mapNotNull null
            ReachedMilestone(
                key = key,
                name = entry.text(NAME) ?: key,
                step = step,
                amount = amount,
                totalSteps = entry.optInt("total_steps").coerceAtLeast(step)
            )
        }

    private fun milestone(entry: JSONObject): Milestone? {
        val key = entry.text(KEY) ?: return null
        val steps = entry.optJSONArray(STEPS)?.objects().orEmpty().mapNotNull(::step)
        if (steps.isEmpty()) return null
        return Milestone(
            key = key,
            name = entry.text(NAME) ?: key,
            purpose = entry.text(PURPOSE).orEmpty(),
            unit = entry.text(UNIT).orEmpty(),
            count = if (entry.isNull(COUNT)) null else entry.optInt(COUNT),
            steps = steps
        )
    }

    private fun step(entry: JSONObject): MilestoneStep? {
        val step = entry.optInt(STEP)
        val amount = entry.optInt(AMOUNT)
        if (step <= 0 || amount <= 0) return null
        return MilestoneStep(
            step = step,
            amount = amount,
            isReached = entry.optBoolean(REACHED_FLAG),
            reachedOn = entry.text(REACHED_ON),
            isNew = entry.optBoolean(NEW)
        )
    }

    private fun toJson(milestone: Milestone): JSONObject = JSONObject()
        .put(KEY, milestone.key)
        .put(NAME, milestone.name)
        .put(PURPOSE, milestone.purpose)
        .put(UNIT, milestone.unit)
        .put(COUNT, milestone.count)
        .put(STEPS, JSONArray(milestone.steps.map(::toJson)))

    private fun toJson(step: MilestoneStep): JSONObject = JSONObject()
        .put(STEP, step.step)
        .put(AMOUNT, step.amount)
        .put(REACHED_FLAG, step.isReached)
        .put(REACHED_ON, step.reachedOn)
        .put(NEW, step.isNew)

    private fun JSONObject.text(name: String): String? = (opt(name) as? String)?.ifBlank { null }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull(::optJSONObject)

    private fun JSONArray?.strings(): List<String> =
        this?.let { array -> (0 until array.length()).mapNotNull { array.opt(it) as? String } }.orEmpty()

    private const val MILESTONES = "milestones"
    private const val PINNED = "pinned"
    private const val RECENT = "recent"
    private const val MAX_PINS = "max_pins"
    private const val KEY = "key"
    private const val NAME = "name"
    private const val PURPOSE = "purpose"
    private const val UNIT = "unit"
    private const val COUNT = "count"
    private const val STEPS = "steps"
    private const val STEP = "step"
    private const val AMOUNT = "amount"
    private const val REACHED_FLAG = "reached"
    private const val REACHED_ON = "reached_on"
    private const val NEW = "new"
}
