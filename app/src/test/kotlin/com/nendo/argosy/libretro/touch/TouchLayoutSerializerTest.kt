package com.nendo.argosy.libretro.touch

import com.nendo.argosy.data.local.entity.HotkeyAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class TouchLayoutSerializerTest {

    private val baseline = ResolvedLayout(
        mapOf(
            GroupId.DPAD to GroupPlacement(0.10f, 0.78f, 1.0f),
            GroupId.FACE to GroupPlacement(0.90f, 0.78f, 1.0f),
            GroupId.SYSTEM to GroupPlacement(0.50f, 0.92f, 1.0f)
        )
    )

    @Test
    fun `round-trip preserves placements`() {
        val json = TouchLayoutSerializer.toJson(baseline)
        val parsed = TouchLayoutSerializer.fromJson(json, default = baseline)
        baseline.placements.forEach { (id, p) ->
            val q = parsed.placements[id]!!
            assertEquals(p.anchorX, q.anchorX, 0.0001f)
            assertEquals(p.anchorY, q.anchorY, 0.0001f)
            assertEquals(p.scale, q.scale, 0.0001f)
        }
    }

    @Test
    fun `unknown group ids in saved json are dropped silently`() {
        val rogue = """{"schemaVersion":1,"groups":[{"group":"NOPE","x":0.5,"y":0.5,"scale":1.0},{"group":"DPAD","x":0.2,"y":0.8,"scale":1.0}]}"""
        val parsed = TouchLayoutSerializer.fromJson(rogue, default = baseline)
        assertEquals(0.2f, parsed.placements[GroupId.DPAD]!!.anchorX, 0.0001f)
    }

    @Test
    fun `missing groups in saved json are filled from default`() {
        val partial = """{"schemaVersion":1,"groups":[{"group":"FACE","x":0.5,"y":0.5,"scale":1.0}]}"""
        val parsed = TouchLayoutSerializer.fromJson(partial, default = baseline)
        // DPAD is missing in the saved JSON; should be merged from baseline
        assertNotNull(parsed.placements[GroupId.DPAD])
        assertEquals(0.10f, parsed.placements[GroupId.DPAD]!!.anchorX, 0.0001f)
        // FACE comes from the saved payload
        assertEquals(0.5f, parsed.placements[GroupId.FACE]!!.anchorX, 0.0001f)
    }

    @Test
    fun `round-trip keeps hotkey buttons and moved buttons`() {
        val layout = baseline.copy(
            buttonOverrides = mapOf("face_1" to GroupPlacement(0.7f, 0.3f, scale = 1.25f)),
            hotkeys = mapOf(
                HotkeyAction.FAST_FORWARD to GroupPlacement(0.4f, 0.2f, scale = 1.5f),
                HotkeyAction.NEXT_SCREEN_LAYOUT to GroupPlacement(0.6f, 0.2f, disabled = true)
            )
        )
        val parsed = TouchLayoutSerializer.fromJson(TouchLayoutSerializer.toJson(layout), default = baseline)
        assertEquals(layout, parsed)
    }

    @Test
    fun `a layout saved without hotkey buttons loads as it was`() {
        val saved = """{"schemaVersion":2,"groups":[{"group":"DPAD","x":0.25,"y":0.5,"scale":1,"disabled":false},""" +
            """{"group":"FACE","x":0.75,"y":0.5,"scale":1,"disabled":true}],""" +
            """"buttons":[{"key":"face_0","x":0.5,"y":0.25,"scale":1.5,"disabled":false}]}"""
        val parsed = TouchLayoutSerializer.fromJson(saved, default = baseline)
        assertEquals(
            ResolvedLayout(
                placements = mapOf(
                    GroupId.DPAD to GroupPlacement(0.25f, 0.5f),
                    GroupId.FACE to GroupPlacement(0.75f, 0.5f, disabled = true),
                    GroupId.SYSTEM to baseline.placements.getValue(GroupId.SYSTEM)
                ),
                buttonOverrides = mapOf("face_0" to GroupPlacement(0.5f, 0.25f, scale = 1.5f))
            ),
            parsed
        )
    }

    @Test
    fun `an unknown hotkey is skipped and the rest of the layout stays`() {
        val saved = """{"schemaVersion":2,"groups":[{"group":"DPAD","x":0.25,"y":0.5,"scale":1.5}],""" +
            """"hotkeys":[{"action":"TELEPORT","x":0.1,"y":0.1,"scale":1},{"x":0.3,"y":0.3},7,""" +
            """{"action":"RESET_GAME","x":0.2,"y":0.2,"scale":1},""" +
            """{"action":"REWIND","x":0.5,"y":0.25,"scale":1}]}"""
        val parsed = TouchLayoutSerializer.fromJson(saved, default = baseline)
        assertEquals(mapOf(HotkeyAction.REWIND to GroupPlacement(0.5f, 0.25f)), parsed.hotkeys)
        assertEquals(1.5f, parsed.placements.getValue(GroupId.DPAD).scale, 0f)
    }

    @Test
    fun `malformed json falls back to default`() {
        val parsed = TouchLayoutSerializer.fromJson("not actually json", default = baseline)
        assertEquals(baseline.placements, parsed.placements)
    }

    @Test
    fun `empty json falls back to default`() {
        val parsed = TouchLayoutSerializer.fromJson("{}", default = baseline)
        assertEquals(baseline.placements, parsed.placements)
    }
}
