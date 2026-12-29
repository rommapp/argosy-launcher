package com.nendo.argosy.libretro.touch

import android.content.res.Configuration
import com.nendo.argosy.data.local.entity.HotkeyAction

data class GroupPlacement(
    val anchorX: Float,
    val anchorY: Float,
    val scale: Float = 1.0f,
    val disabled: Boolean = false
)

data class ResolvedLayout(
    val placements: Map<GroupId, GroupPlacement>,
    val buttonOverrides: Map<String, GroupPlacement> = emptyMap(),
    val hotkeys: Map<HotkeyAction, GroupPlacement> = emptyMap()
) {
    fun get(id: GroupId): GroupPlacement? = placements[id]
    fun getButton(key: String): GroupPlacement? = buttonOverrides[key]
}

object LayoutDefaults {

    fun forOrientation(spec: TouchLayoutSpec, orientation: Int): ResolvedLayout =
        if (orientation == Configuration.ORIENTATION_PORTRAIT) portraitFor(spec) else landscapeFor(spec)

    /**
     * The defaults that layouts stored under schema 2 or older were based on.
     */
    fun ofSchema2(spec: TouchLayoutSpec, orientation: Int): ResolvedLayout {
        val upright = orientation == Configuration.ORIENTATION_PORTRAIT
        val hasDpad = GroupId.DPAD in forOrientation(spec, orientation).placements
        val before = if (upright) {
            mapOf(
                GroupId.LEFT_ANALOG to if (hasDpad) GroupPlacement(0.22f, 0.80f) else GroupPlacement(0.12f, 0.62f),
                GroupId.RIGHT_ANALOG to GroupPlacement(0.78f, 0.80f),
                GroupId.FACE to GroupPlacement(0.88f, 0.40f),
                GroupId.SHOULDERS to GroupPlacement(0.5f, 0.10f)
            )
        } else {
            mapOf(
                GroupId.LEFT_ANALOG to if (hasDpad) GroupPlacement(0.18f, 0.85f) else GroupPlacement(0.10f, 0.78f),
                GroupId.RIGHT_ANALOG to GroupPlacement(0.82f, 0.85f)
            )
        }
        val now = forOrientation(spec, orientation).placements
        return ResolvedLayout(now.mapValues { (id, placement) -> before[id] ?: placement })
    }

    private fun landscapeFor(spec: TouchLayoutSpec): ResolvedLayout {
        val placements = mutableMapOf<GroupId, GroupPlacement>()
        val hasDpad = spec.dpad != DpadStyle.None && spec.dpad != DpadStyle.AnalogOnly
        val hasLeftStick = spec.analog != AnalogConfig.None
        val hasRightStick = spec.analog == AnalogConfig.LeftAndRight
        if (hasDpad) {
            placements[GroupId.DPAD] = GroupPlacement(0.10f, 0.55f)
        }
        if (hasLeftStick) {
            val stickAnchorX = if (hasDpad) 0.24f else 0.10f
            val stickAnchorY = if (hasDpad) 0.85f else 0.78f
            placements[GroupId.LEFT_ANALOG] = GroupPlacement(stickAnchorX, stickAnchorY)
        }
        placements[GroupId.FACE] = GroupPlacement(0.90f, 0.55f)
        if (hasRightStick) {
            placements[GroupId.RIGHT_ANALOG] = GroupPlacement(0.76f, 0.85f)
        }
        if (spec.shoulders != ShoulderShape.None) {
            placements[GroupId.SHOULDERS] = GroupPlacement(0.5f, 0.12f)
        }
        placements[GroupId.SYSTEM] = GroupPlacement(0.5f, 0.95f)
        return ResolvedLayout(placements)
    }

    private fun portraitFor(spec: TouchLayoutSpec): ResolvedLayout {
        val placements = mutableMapOf<GroupId, GroupPlacement>()
        val hasDpad = spec.dpad != DpadStyle.None && spec.dpad != DpadStyle.AnalogOnly
        val hasLeftStick = spec.analog != AnalogConfig.None
        val hasRightStick = spec.analog == AnalogConfig.LeftAndRight
        if (hasDpad) {
            placements[GroupId.DPAD] = GroupPlacement(0.12f, 0.40f)
        }
        if (hasLeftStick) {
            val stickAnchorX = if (hasDpad) 0.20f else 0.12f
            val stickAnchorY = if (hasDpad) 0.80f else 0.62f
            placements[GroupId.LEFT_ANALOG] = GroupPlacement(stickAnchorX, stickAnchorY)
        }
        val hasThirdShoulder = spec.shoulders == ShoulderShape.TopPairPlusZ
        val faceAnchorY = when {
            spec.face == FaceShape.Row6 -> 0.15f
            hasThirdShoulder -> 0.43f
            else -> 0.40f
        }
        placements[GroupId.FACE] = GroupPlacement(0.88f, faceAnchorY)
        if (hasRightStick) {
            placements[GroupId.RIGHT_ANALOG] = GroupPlacement(0.80f, if (hasThirdShoulder) 0.83f else 0.80f)
        }
        if (spec.shoulders != ShoulderShape.None) {
            placements[GroupId.SHOULDERS] = GroupPlacement(0.5f, if (hasThirdShoulder) 0.09f else 0.10f)
        }
        placements[GroupId.SYSTEM] = GroupPlacement(0.5f, 0.95f)
        return ResolvedLayout(placements)
    }
}

fun GroupPlacement.mirrored(): GroupPlacement = copy(anchorX = 1f - anchorX)

fun ResolvedLayout.applyHandedness(swap: Boolean): ResolvedLayout =
    if (!swap) {
        this
    } else {
        ResolvedLayout(
            placements = placements.mapValues { (_, placement) -> placement.mirrored() },
            buttonOverrides = buttonOverrides.mapValues { (_, placement) -> placement.mirrored() },
            hotkeys = hotkeys.mapValues { (_, placement) -> placement.mirrored() }
        )
    }

/**
 * Whether the controls draw on the opposite side from where the layout stores them: the hands are
 * swapped, or the screen is turned half way round from [baseline] with [mirror180] on, but not both.
 */
fun controlsMirrored(swapHanded: Boolean, mirror180: Boolean, rotation: Int, baseline: Int): Boolean =
    swapHanded != (mirror180 && (rotation - baseline).mod(4) == 2)
