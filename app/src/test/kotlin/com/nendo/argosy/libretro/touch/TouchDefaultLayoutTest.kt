package com.nendo.argosy.libretro.touch

import android.content.res.Configuration.ORIENTATION_LANDSCAPE
import android.content.res.Configuration.ORIENTATION_PORTRAIT
import androidx.compose.ui.unit.DpOffset
import com.nendo.argosy.libretro.LibretroCoreRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class TouchDefaultLayoutTest {

    private val specs = LibretroCoreRegistry.getSupportedPlatforms().associateWith { TouchLayoutRegistry.forPlatform(it) } +
        ("genesis with six buttons" to TouchLayoutRegistry.forPlatform("genesis", genesis6Button = true)) +
        ("unknown system" to TouchLayoutRegistry.forPlatform("__no_such_platform__"))

    private fun controls(spec: TouchLayoutSpec, phone: TestPhone, orientation: Int, sizeScale: Float = 1f) =
        layoutTouchControls(spec, LayoutDefaults.forOrientation(spec, orientation), phone.stage(orientation, sizeScale))

    private val TouchControl.isRound: Boolean
        get() = kind != TouchControlKind.DPAD && kind != TouchControlKind.SYSTEM

    private fun TouchControl.touches(other: TouchControl): Boolean {
        val dx = abs((centerX - other.centerX).value)
        val dy = abs((centerY - other.centerY).value)
        if (isRound && other.isRound) return hypot(dx, dy) < (size.width + other.size.width).value / 2f
        if (!isRound && !other.isRound) return sharedArea(other) > 0f
        val (round, box) = if (isRound) this to other else other to this
        val gapX = (dx - box.size.width.value / 2f).coerceAtLeast(0f)
        val gapY = (dy - box.size.height.value / 2f).coerceAtLeast(0f)
        return hypot(gapX, gapY) < round.size.width.value / 2f
    }

    private fun overlaps(controls: List<TouchControl>): List<String> =
        controls.flatMapIndexed { index, control ->
            controls.drop(index + 1).filter { control.touches(it) }.map { "${control.key} and ${it.key}" }
        }

    @Test
    fun `no default layout has two controls on top of each other`() {
        val found = specs.flatMap { (slug, spec) ->
            (SMALL_PHONES + DRAWN_PHONES).flatMap { phone ->
                SIDES.flatMap { (orientation, side) ->
                    overlaps(controls(spec, phone, orientation)).map { "$slug, ${phone.name} $side: $it" }
                }
            }
        }
        assertEquals("", found.joinToString("\n"))
    }

    private fun savedBy314(spec: TouchLayoutSpec, orientation: Int, change: (String) -> String = { it }): String {
        val upright = orientation == ORIENTATION_PORTRAIT
        val dpad = spec.dpad != DpadStyle.None && spec.dpad != DpadStyle.AnalogOnly
        val leftStick = when {
            upright -> if (dpad) "0.22f 0.80f" else "0.12f 0.62f"
            else -> if (dpad) "0.18f 0.85f" else "0.10f 0.78f"
        }
        val groups = listOfNotNull(
            (if (upright) "DPAD 0.12f 0.40f" else "DPAD 0.10f 0.55f").takeIf { dpad },
            "LEFT_ANALOG $leftStick".takeIf { spec.analog != AnalogConfig.None },
            if (upright) "FACE 0.88f 0.40f" else "FACE 0.90f 0.55f",
            (if (upright) "RIGHT_ANALOG 0.78f 0.80f" else "RIGHT_ANALOG 0.82f 0.85f")
                .takeIf { spec.analog == AnalogConfig.LeftAndRight },
            (if (upright) "SHOULDERS 0.5f 0.10f" else "SHOULDERS 0.5f 0.12f")
                .takeIf { spec.shoulders != ShoulderShape.None },
            "SYSTEM 0.5f 0.95f"
        ).map(change).joinToString(",") { group ->
            val (name, x, y) = group.split(" ")
            """{"group":"$name","x":${x.toFloat().toDouble()},"y":${y.toFloat().toDouble()},"scale":1,"disabled":false}"""
        }
        return """{"schemaVersion":2,"groups":[$groups],"buttons":[]}"""
    }

    private fun load(spec: TouchLayoutSpec, orientation: Int, json: String) = TouchLayoutSerializer.fromJson(
        json,
        default = LayoutDefaults.forOrientation(spec, orientation),
        schema2Default = LayoutDefaults.ofSchema2(spec, orientation)
    )

    @Test
    fun `an unmoved layout saved by 3-14-0 loads as the default of today`() {
        for ((slug, spec) in specs) for ((orientation, side) in SIDES) {
            val loaded = load(spec, orientation, savedBy314(spec, orientation))
            assertEquals("$slug $side", LayoutDefaults.forOrientation(spec, orientation), loaded)
        }
    }

    @Test
    fun `a layout saved by 3-14-0 loads without overlaps`() {
        val found = specs.flatMap { (slug, spec) ->
            SIDES.flatMap { (orientation, side) ->
                val loaded = load(spec, orientation, savedBy314(spec, orientation))
                (SMALL_PHONES + DRAWN_PHONES).flatMap { phone ->
                    overlaps(layoutTouchControls(spec, loaded, phone.stage(orientation)))
                        .map { "$slug, ${phone.name} $side: $it" }
                }
            }
        }
        assertEquals("", found.joinToString("\n"))
    }

    @Test
    fun `a group the player moved keeps its place, and a layout saved now is left alone`() {
        val spec = specs.getValue("psx")
        val json = savedBy314(spec, ORIENTATION_LANDSCAPE) { group ->
            if (group.startsWith("RIGHT_ANALOG")) "RIGHT_ANALOG 0.82f 0.84f" else group
        }
        val loaded = load(spec, ORIENTATION_LANDSCAPE, json)
        assertEquals(GroupPlacement(0.82f, 0.84f), loaded.get(GroupId.RIGHT_ANALOG))
        assertEquals(GroupPlacement(0.24f, 0.85f), loaded.get(GroupId.LEFT_ANALOG))

        val saved = ResolvedLayout(loaded.placements + (GroupId.RIGHT_ANALOG to GroupPlacement(0.82f, 0.85f)))
        assertEquals(saved, load(spec, ORIENTATION_LANDSCAPE, TouchLayoutSerializer.toJson(saved)))
    }

    private fun TouchControl.shows(point: DpOffset, slack: Float = 0f): Boolean {
        val x = (point.x - centerX).value
        val y = (point.y - centerY).value
        val inBox = abs(x) <= size.width.value / 2f + slack && abs(y) <= size.height.value / 2f + slack
        return if (isRound) hypot(x, y) <= size.width.value / 2f + slack else inBox
    }

    private fun strays(controls: List<TouchControl>): List<String> {
        val areas = touchAreasOf(controls)
        return controls.filter { it.slot != null || it.hotkey != null }.flatMap { button ->
            val area = areas.getValue(button.key)
            val points = (0..12).flatMap { column ->
                (0..12).map { row ->
                    DpOffset(area.offset.x + area.size.width * (column / 12f), area.offset.y + area.size.height * (row / 12f))
                }
            }.filter { it in area && !button.shows(it, slack = 0.01f) }
            controls.filter { other -> other.key != button.key && points.any { other.shows(it) } }
                .map { "${button.key} catches touches on ${it.key}" }
        }
    }

    @Test
    fun `no button catches touches on another control at any button size`() {
        val found = specs.flatMap { (slug, spec) ->
            (SMALL_PHONES + DRAWN_PHONES).flatMap { phone ->
                SIDES.flatMap { (orientation, side) ->
                    listOf(0.7f, 1f, 1.4f).flatMap { sizeScale ->
                        strays(controls(spec, phone, orientation, sizeScale))
                            .map { "$slug, ${phone.name} $side at $sizeScale: $it" }
                    }
                }
            }
        }
        assertEquals("", found.joinToString("\n"))
    }

    @Test
    fun `a button answers wherever it is drawn, and a small one a little beyond`() {
        val phone = DRAWN_PHONES.first()
        val controls = controls(specs.getValue("snes"), phone, ORIENTATION_LANDSCAPE, sizeScale = 0.7f)
        val areas = touchAreasOf(controls)
        controls.filter { it.slot != null }.forEach { button ->
            val area = areas.getValue(button.key)
            assertTrue(button.key, DpOffset(button.centerX, button.centerY) in area)
            assertTrue(button.key, DpOffset(button.offset.x, button.centerY) in area)
            assertTrue(button.key, area.size.height > button.size.height)
        }
    }

    @Test
    fun `every control stays on the screen at every button size`() {
        for ((slug, spec) in specs) for (phone in SMALL_PHONES + DRAWN_PHONES) for ((orientation, side) in SIDES) {
            for (sizeScale in listOf(0.7f, 1f, 1.4f)) {
                val stage = phone.stage(orientation, sizeScale)
                controls(spec, phone, orientation, sizeScale).forEach { control ->
                    val label = "$slug, ${phone.name} $side at $sizeScale: ${control.key}"
                    assertTrue(label, control.offset.x.value >= 0f && control.offset.y.value >= 0f)
                    assertTrue(label, (control.offset.x + control.size.width).value <= stage.size.width.value + 0.01f)
                    assertTrue(label, (control.offset.y + control.size.height).value <= stage.size.height.value + 0.01f)
                }
            }
        }
    }

    @Test
    fun `the button size setting is applied once, to moved buttons and hotkey buttons too`() {
        val spec = specs.getValue("psx").copy(hotkeys = TOUCH_HOTKEY_ACTIONS)
        val layout = LayoutDefaults.forOrientation(spec, ORIENTATION_LANDSCAPE).copy(
            buttonOverrides = mapOf("face_0" to GroupPlacement(0.5f, 0.5f, scale = 1.25f)),
            hotkeys = mapOf(TOUCH_HOTKEY_ACTIONS.first() to GroupPlacement(0.5f, 0.2f))
        )
        val phone = DRAWN_PHONES.first()
        val normal = layoutTouchControls(spec, layout, phone.stage(ORIENTATION_LANDSCAPE))
        val large = layoutTouchControls(spec, layout, phone.stage(ORIENTATION_LANDSCAPE, sizeScale = 1.4f))
        normal.zip(large).forEach { (before, after) ->
            assertEquals(before.key, before.size.width.value * 1.4f, after.size.width.value, 0.01f)
            assertEquals(before.key, before.size.height.value * 1.4f, after.size.height.value, 0.01f)
        }
    }

    private companion object {
        val SIDES = listOf(ORIENTATION_PORTRAIT to "portrait", ORIENTATION_LANDSCAPE to "landscape")
    }
}
