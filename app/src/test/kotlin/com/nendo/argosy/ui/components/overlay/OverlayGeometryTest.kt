package com.nendo.argosy.ui.components.overlay

import com.nendo.argosy.data.model.OverlayGroupPlacement
import com.nendo.argosy.data.preferences.NoticeCorner
import com.nendo.argosy.data.preferences.NoticeCorner.BOTTOM_END
import com.nendo.argosy.data.preferences.NoticeCorner.BOTTOM_START
import com.nendo.argosy.data.preferences.NoticeCorner.TOP_END
import com.nendo.argosy.data.preferences.NoticeCorner.TOP_START
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayGeometryTest {

    private val width = 1000
    private val height = 600
    private val margin = 8
    private val snap = 32
    private val geometry = OverlayGeometry(width, height, margin)

    @Test
    fun `a floating group sits a margin in from its corner`() {
        assertEquals(GroupRect(8, 8, 100, 40), geometry.place(OverlayGroupPlacement(TOP_START), 100, 40))
        assertEquals(GroupRect(892, 8, 100, 40), geometry.place(OverlayGroupPlacement(TOP_END), 100, 40))
        assertEquals(GroupRect(8, 552, 100, 40), geometry.place(OverlayGroupPlacement(BOTTOM_START), 100, 40))
        assertEquals(GroupRect(892, 552, 100, 40), geometry.place(OverlayGroupPlacement(BOTTOM_END), 100, 40))
    }

    @Test
    fun `a snapped group stands against its wall`() {
        assertEquals(0, geometry.place(OverlayGroupPlacement(TOP_START, floating = false), 60, 200).x)
        assertEquals(940, geometry.place(OverlayGroupPlacement(BOTTOM_END, floating = false), 60, 200).x)
    }

    @Test
    fun `a snapped group ignores its sideways offset and keeps its vertical one`() {
        val rect = geometry.place(OverlayGroupPlacement(TOP_START, floating = false, offsetX = 0.3f, offsetY = 0.1f), 60, 100)
        assertEquals(0, rect.x)
        assertEquals(68, rect.y)
    }

    @Test
    fun `offsets move a group toward the middle from its own corner`() {
        val topStart = geometry.place(OverlayGroupPlacement(TOP_START, offsetX = 0.1f, offsetY = 0.1f), 100, 40)
        val bottomEnd = geometry.place(OverlayGroupPlacement(BOTTOM_END, offsetX = 0.1f, offsetY = 0.1f), 100, 40)
        assertEquals(GroupRect(108, 68, 100, 40), topStart)
        assertEquals(GroupRect(792, 492, 100, 40), bottomEnd)
    }

    @Test
    fun `a group never leaves the screen`() {
        val rect = geometry.place(OverlayGroupPlacement(TOP_START, offsetX = 1f, offsetY = 1f), 100, 40)
        assertEquals(900, rect.x)
        assertEquals(560, rect.y)
    }

    @Test
    fun `start corners sit on the right in a right-to-left layout`() {
        val rtl = OverlayGeometry(width, height, margin, rtl = true)
        assertEquals(892, rtl.place(OverlayGroupPlacement(TOP_START), 100, 40).x)
        assertEquals(8, rtl.place(OverlayGroupPlacement(TOP_END), 100, 40).x)
        assertEquals(TOP_START, rtl.placementFor(GroupRect(700, 100, 100, 40), snap).corner)
    }

    @Test
    fun `a drop lands in the corner of the quarter its middle is in`() {
        assertEquals(TOP_START, geometry.placementFor(GroupRect(200, 100, 100, 40), snap).corner)
        assertEquals(TOP_END, geometry.placementFor(GroupRect(700, 100, 100, 40), snap).corner)
        assertEquals(BOTTOM_START, geometry.placementFor(GroupRect(200, 400, 100, 40), snap).corner)
        assertEquals(BOTTOM_END, geometry.placementFor(GroupRect(700, 400, 100, 40), snap).corner)
    }

    @Test
    fun `a drop within the snap distance of either wall snaps to it`() {
        val left = geometry.placementFor(GroupRect(snap, 100, 100, 40), snap)
        val right = geometry.placementFor(GroupRect(width - 100 - snap, 100, 100, 40), snap)
        assertFalse(left.floating)
        assertFalse(right.floating)
        assertEquals(0f, left.offsetX, 0f)
        assertTrue(geometry.placementFor(GroupRect(snap + 1, 100, 100, 40), snap).floating)
        assertTrue(geometry.placementFor(GroupRect(width - 100 - snap - 1, 100, 100, 40), snap).floating)
    }

    @Test
    fun `a dropped group placed again lands where it was dropped`() {
        listOf(
            OverlayGroupPlacement(TOP_START, offsetX = 0.1f, offsetY = 0.05f),
            OverlayGroupPlacement(TOP_END, offsetX = 0.2f, offsetY = 0.1f),
            OverlayGroupPlacement(BOTTOM_START, offsetX = 0.15f, offsetY = 0.2f),
            OverlayGroupPlacement(BOTTOM_END, floating = false, offsetY = 0.1f)
        ).forEach { placement ->
            val rect = geometry.place(placement, 100, 40)
            val dropped = geometry.placementFor(rect, snap)
            assertEquals("$placement", rect, geometry.place(dropped, 100, 40))
            assertEquals("$placement", placement.corner, dropped.corner)
            assertEquals("$placement", placement.floating, dropped.floating)
        }
    }

    @Test
    fun `an overlapping group moves below a top group and above a bottom one`() {
        val fixed = GroupRect(8, 8, 200, 40)
        val moving = GroupRect(8, 20, 300, 80)
        assertEquals(56, geometry.separate(fixed, moving, TOP_START, margin).y)
        val bottomFixed = GroupRect(8, 552, 200, 40)
        val bottomMoving = GroupRect(8, 500, 300, 80)
        assertEquals(464, geometry.separate(bottomFixed, bottomMoving, BOTTOM_START, margin).y)
    }

    @Test
    fun `groups that do not overlap stay put`() {
        val fixed = GroupRect(8, 8, 200, 40)
        val moving = GroupRect(600, 8, 300, 80)
        assertEquals(moving, geometry.separate(fixed, moving, TOP_END, margin))
    }

    @Test
    fun `notice clearance is the furthest reach of the groups in each corner`() {
        val clearance = geometry.noticeClearance(
            listOf(
                TOP_START to GroupRect(8, 8, 100, 40),
                TOP_START to GroupRect(8, 56, 100, 80),
                BOTTOM_END to GroupRect(892, 552, 100, 40)
            ),
            maxRatio = 0.5f
        )
        assertEquals(mapOf(TOP_START to 136, BOTTOM_END to 48), clearance)
    }

    @Test
    fun `a group reaching past the limit claims no clearance`() {
        val clearance = geometry.noticeClearance(
            listOf(TOP_START to GroupRect(0, 0, 60, 400), TOP_END to GroupRect(892, 8, 100, 40)),
            maxRatio = 0.5f
        )
        assertEquals(mapOf<NoticeCorner, Int>(TOP_END to 48), clearance)
    }
}
