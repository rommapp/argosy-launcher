package com.nendo.argosy.libretro.touch

import android.content.res.Configuration
import com.nendo.argosy.data.local.entity.HotkeyAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResolvedLayoutTest {

    private val sample = TouchLayoutRegistry.forPlatform("snes")

    @Test
    fun `landscape defaults include face system shoulders and dpad`() {
        val r = LayoutDefaults.forOrientation(sample, Configuration.ORIENTATION_LANDSCAPE)
        assertNotNull(r.get(GroupId.DPAD))
        assertNotNull(r.get(GroupId.FACE))
        assertNotNull(r.get(GroupId.SYSTEM))
        assertNotNull(r.get(GroupId.SHOULDERS))
        assertNull(r.get(GroupId.LEFT_ANALOG))
    }

    @Test
    fun `psx landscape defaults include left analog`() {
        val r = LayoutDefaults.forOrientation(
            TouchLayoutRegistry.forPlatform("psx"),
            Configuration.ORIENTATION_LANDSCAPE
        )
        assertNotNull(r.get(GroupId.LEFT_ANALOG))
    }

    @Test
    fun `ps2 landscape defaults include both analogs`() {
        val r = LayoutDefaults.forOrientation(
            TouchLayoutRegistry.forPlatform("ps2"),
            Configuration.ORIENTATION_LANDSCAPE
        )
        assertNotNull(r.get(GroupId.LEFT_ANALOG))
        assertNotNull(r.get(GroupId.RIGHT_ANALOG))
    }

    @Test
    fun `applyHandedness mirrors X anchors`() {
        val r = LayoutDefaults.forOrientation(sample, Configuration.ORIENTATION_LANDSCAPE)
        val swapped = r.applyHandedness(swap = true)
        r.placements.forEach { (id, p) ->
            val s = swapped.placements[id]!!
            assertEquals(1f - p.anchorX, s.anchorX, 0.0001f)
            assertEquals(p.anchorY, s.anchorY, 0.0001f)
        }
    }

    @Test
    fun `applyHandedness with false is identity`() {
        val r = LayoutDefaults.forOrientation(sample, Configuration.ORIENTATION_LANDSCAPE)
        val swapped = r.applyHandedness(swap = false)
        assertEquals(r.placements, swapped.placements)
    }

    @Test
    fun `applySizeScale multiplies all group scales uniformly`() {
        val r = LayoutDefaults.forOrientation(sample, Configuration.ORIENTATION_LANDSCAPE)
        val scaled = r.applySizeScale(1.5f)
        r.placements.forEach { (id, p) ->
            val s = scaled.placements[id]!!
            assertEquals(p.scale * 1.5f, s.scale, 0.0001f)
            assertEquals(p.anchorX, s.anchorX, 0.0001f)
        }
    }

    @Test
    fun `applySizeScale of 1 is identity`() {
        val r = LayoutDefaults.forOrientation(sample, Configuration.ORIENTATION_LANDSCAPE)
        val scaled = r.applySizeScale(1.0f)
        assertEquals(r.placements, scaled.placements)
    }

    @Test
    fun `mirror on flip applies only half a turn from the baseline`() {
        for (baseline in 0..3) {
            for (rotation in 0..3) {
                val halfTurn = (rotation + 2) % 4 == baseline
                assertEquals(
                    "rotation=$rotation baseline=$baseline",
                    halfTurn,
                    controlsMirrored(swapHanded = false, mirror180 = true, rotation = rotation, baseline = baseline)
                )
            }
        }
    }

    @Test
    fun `mirror on flip off never mirrors`() {
        assertFalse(controlsMirrored(swapHanded = false, mirror180 = false, rotation = 3, baseline = 1))
    }

    @Test
    fun `swapped hands and a flipped screen cancel out`() {
        assertTrue(controlsMirrored(swapHanded = true, mirror180 = true, rotation = 1, baseline = 1))
        assertFalse(controlsMirrored(swapHanded = true, mirror180 = true, rotation = 3, baseline = 1))
    }

    @Test
    fun `mirroring and sizing cover moved buttons and hotkey buttons`() {
        val layout = ResolvedLayout(
            placements = emptyMap(),
            buttonOverrides = mapOf("face_0" to GroupPlacement(0.2f, 0.3f, scale = 1.5f)),
            hotkeys = mapOf(HotkeyAction.REWIND to GroupPlacement(0.1f, 0.4f, scale = 0.5f))
        )
        val changed = layout.applyHandedness(swap = true).applySizeScale(2f)
        assertEquals(GroupPlacement(0.8f, 0.3f, scale = 3f), changed.buttonOverrides["face_0"])
        assertEquals(GroupPlacement(0.9f, 0.4f, scale = 1f), changed.hotkeys[HotkeyAction.REWIND])
    }
}
