package com.nendo.argosy.libretro.touch

import android.content.res.Configuration.ORIENTATION_LANDSCAPE
import android.content.res.Configuration.ORIENTATION_PORTRAIT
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
