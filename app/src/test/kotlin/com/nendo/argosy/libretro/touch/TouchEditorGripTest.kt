package com.nendo.argosy.libretro.touch

import android.content.res.Configuration.ORIENTATION_LANDSCAPE
import android.content.res.Configuration.ORIENTATION_PORTRAIT
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.nendo.argosy.data.local.entity.HotkeyAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchEditorGripTest {

    private val spec = TouchLayoutRegistry.forPlatform("psx").copy(hotkeys = listOf(HotkeyAction.REWIND))
    private val density = Density(1f)

    private fun controls(layout: ResolvedLayout, stage: TouchStage) = layoutTouchControls(spec, layout, stage)

    private fun grip(layout: ResolvedLayout, stage: TouchStage) =
        TouchEditorGrip(stage, controls(layout, stage), density) { storedScale(layout, it) }

    private fun ResolvedLayout.placing(control: TouchControl, placement: GroupPlacement): ResolvedLayout =
        TouchLayoutDraft(this, this).also { it.place(control, placement) }.layout

    @Test
    fun `every control takes a pinch, within the limits`() {
        val stage = TouchStage(DpSize(1400.dp, 640.dp))
        val layout = LayoutDefaults.forOrientation(spec, ORIENTATION_LANDSCAPE)
            .copy(hotkeys = mapOf(HotkeyAction.REWIND to GroupPlacement(0.5f, 0.3f)))
        controls(layout, stage).forEach { control ->
            val grip = grip(layout, stage)
            assertEquals(control.key, 1.5f, grip.placementAfter(control, Offset.Zero, 1.5f).scale, 0f)
            assertEquals(control.key, 2f, grip.placementAfter(control, Offset.Zero, 9f).scale, 0f)
            assertEquals(control.key, 0.5f, grip.placementAfter(control, Offset.Zero, 0.01f).scale, 0f)
            val grown = layout.placing(control, grip.placementAfter(control, Offset.Zero, 1.5f))
            assertEquals(
                control.size.width.value * 1.5f,
                controls(grown, stage).first { it.key == control.key }.size.width.value,
                0.01f
            )
        }
    }

    @Test
    fun `dragging a control does not change its size at any button size`() {
        for (sizeScale in listOf(0.7f, 1f, 1.4f)) {
            val stage = TouchStage(DpSize(1400.dp, 640.dp), sizeScale)
            val layout = LayoutDefaults.forOrientation(spec, ORIENTATION_LANDSCAPE)
            controls(layout, stage).forEach { control ->
                val placement = grip(layout, stage).placementAfter(control, Offset(30f, -20f), 1f)
                val moved = controls(layout.placing(control, placement), stage).first { it.key == control.key }
                assertEquals("${control.key} at $sizeScale", control.size.width.value, moved.size.width.value, 0.01f)
            }
        }
    }

    @Test
    fun `a pinch or a drag saves the same scale whatever the button size is`() {
        val layout = LayoutDefaults.forOrientation(spec, ORIENTATION_LANDSCAPE)
            .copy(hotkeys = mapOf(HotkeyAction.REWIND to GroupPlacement(0.5f, 0.3f)))
        val saved = listOf(0.7f, 1f, 1.4f).map { sizeScale ->
            val stage = TouchStage(DpSize(1400.dp, 640.dp), sizeScale)
            controls(layout, stage).associate { control ->
                val pinched = grip(layout, stage).placementAfter(control, Offset.Zero, 1.25f)
                val dragged = grip(layout, stage).placementAfter(control, Offset(30f, 10f), 1f)
                control.key to (pinched.scale to dragged.scale)
            }
        }
        assertTrue(saved.first().values.all { it == 1.25f to 1f })
        assertEquals(saved.first(), saved[1])
        assertEquals(saved.first(), saved[2])
    }

    @Test
    fun `a control stays inside the edges however large it is pinched`() {
        val stage = TouchStage(DpSize(640.dp, 700.dp), 1.4f)
        val layout = LayoutDefaults.forOrientation(spec, ORIENTATION_PORTRAIT)
        controls(layout, stage).forEach { control ->
            val placement = grip(layout, stage).placementAfter(control, Offset(-900f, 900f), 3f)
            val moved = controls(layout.placing(control, placement), stage).first { it.key == control.key }
            assertTrue(control.key, moved.offset.x.value >= 7.99f)
            assertTrue(control.key, (moved.offset.x + moved.size.width).value <= 632.01f)
            assertTrue(control.key, (moved.offset.y + moved.size.height).value <= 692.01f)
            assertEquals(control.key, placement.anchorX * 640f, moved.centerX.value, 0.01f)
            assertEquals(control.key, placement.anchorY * 700f, moved.centerY.value, 0.01f)
        }
    }

    @Test
    fun `a dragged control lines up with one close to its row`() {
        val stage = TouchStage(DpSize(1400.dp, 640.dp))
        val layout = LayoutDefaults.forOrientation(spec, ORIENTATION_LANDSCAPE)
        val all = controls(layout, stage)
        val dpad = all.first { it.kind == TouchControlKind.DPAD }
        val stick = all.first { it.kind == TouchControlKind.RIGHT_STICK }
        val down = (stick.centerY - dpad.centerY).value - 2f
        val placement = grip(layout, stage).placementAfter(dpad, Offset(300f, down), 1f)
        assertEquals(stick.centerY.value / 640f, placement.anchorY, 0.0001f)
    }
}
