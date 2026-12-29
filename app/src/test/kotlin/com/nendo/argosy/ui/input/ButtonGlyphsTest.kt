package com.nendo.argosy.ui.input

import com.nendo.argosy.R
import com.nendo.argosy.core.input.ActivePad
import com.nendo.argosy.core.input.ControllerProfile
import com.nendo.argosy.core.input.ControllerProfiles
import com.nendo.argosy.core.input.DetectedLayout
import com.nendo.argosy.data.model.GameButton
import com.nendo.argosy.data.preferences.ControlsPreferences
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.gamebuttons.labelRes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ButtonGlyphsTest {

    private val none = ButtonGlyphSwaps(ab = false, xy = false, startSelect = false)

    private val all = listOf(false, true).flatMap { ab ->
        listOf(false, true).flatMap { xy ->
            listOf(false, true).map { startSelect -> ButtonGlyphSwaps(ab, xy, startSelect) }
        }
    }

    @Test
    fun `xbox layout puts A at the bottom and Y at the top`() {
        assertEquals(ControllerPosition.BOTTOM, InputButton.A.positionUnder(none))
        assertEquals(ControllerPosition.RIGHT, InputButton.B.positionUnder(none))
        assertEquals(ControllerPosition.LEFT, InputButton.X.positionUnder(none))
        assertEquals(ControllerPosition.TOP, InputButton.Y.positionUnder(none))
        assertEquals(ControllerPosition.MENU_RIGHT, InputButton.START.positionUnder(none))
        assertEquals(ControllerPosition.MENU_LEFT, InputButton.SELECT.positionUnder(none))
    }

    @Test
    fun `nintendo layout puts A on the right and X at the top`() {
        val nintendo = ButtonGlyphSwaps(ab = true, xy = true, startSelect = false)
        assertEquals(ControllerPosition.RIGHT, InputButton.A.positionUnder(nintendo))
        assertEquals(ControllerPosition.BOTTOM, InputButton.B.positionUnder(nintendo))
        assertEquals(ControllerPosition.TOP, InputButton.X.positionUnder(nintendo))
        assertEquals(ControllerPosition.LEFT, InputButton.Y.positionUnder(nintendo))
    }

    @Test
    fun `swapping start and select trades the menu pills`() {
        val swapped = none.copy(startSelect = true)
        assertEquals(ControllerPosition.MENU_LEFT, InputButton.START.positionUnder(swapped))
        assertEquals(ControllerPosition.MENU_RIGHT, InputButton.SELECT.positionUnder(swapped))
    }

    @Test
    fun `the diagram reads the inverse of the glyph mapping under every swap`() {
        all.forEach { swaps ->
            ControllerPosition.entries.forEach { position ->
                assertEquals("$position under $swaps", position, position.intentButton(swaps).positionUnder(swaps))
            }
        }
    }

    @Test
    fun `buttons without a face or menu position have none`() {
        assertNull(InputButton.DPAD.positionUnder(none))
        assertNull(InputButton.LB.positionUnder(none))
    }

    private fun marksByAction(layout: String, icons: String, swap: Boolean): List<FaceMark?> {
        val profile = ControllerProfile(controllerLayout = layout, swapAB = swap, swapXY = swap, buttonIcons = icons)
        val glyphs = profile.buttonGlyphs(null)
        return listOf(InputButton.A, InputButton.B, InputButton.X, InputButton.Y).map { it.printedMark(glyphs) }
    }

    @Test
    fun `without swaps each action shows its own letter on either layout`() {
        val letters = listOf(FaceMark.A, FaceMark.B, FaceMark.X, FaceMark.Y)
        assertEquals(letters, marksByAction("xbox", ControllerProfile.ICONS_LETTERS, swap = false))
        assertEquals(letters, marksByAction("nintendo", ControllerProfile.ICONS_LETTERS, swap = false))
    }

    @Test
    fun `swaps move the actions and leave the printed letters alone`() {
        val traded = listOf(FaceMark.B, FaceMark.A, FaceMark.Y, FaceMark.X)
        assertEquals(traded, marksByAction("xbox", ControllerProfile.ICONS_LETTERS, swap = true))
        assertEquals(traded, marksByAction("nintendo", ControllerProfile.ICONS_LETTERS, swap = true))

        listOf(false, true).forEach { swap ->
            val xbox = ControllerProfile(controllerLayout = "xbox", swapAB = swap, swapXY = swap).buttonGlyphs(null)
            val nintendo = ControllerProfile(controllerLayout = "nintendo", swapAB = swap, swapXY = swap).buttonGlyphs(null)
            assertEquals(FaceMark.A, ControllerPosition.BOTTOM.printedMark(xbox))
            assertEquals(FaceMark.Y, ControllerPosition.TOP.printedMark(xbox))
            assertEquals(FaceMark.B, ControllerPosition.BOTTOM.printedMark(nintendo))
            assertEquals(FaceMark.X, ControllerPosition.TOP.printedMark(nintendo))
        }
    }

    @Test
    fun `shapes follow the position whatever the pad is lettered with`() {
        val plain = listOf(FaceMark.CROSS, FaceMark.CIRCLE, FaceMark.SQUARE, FaceMark.TRIANGLE)
        val traded = listOf(FaceMark.CIRCLE, FaceMark.CROSS, FaceMark.TRIANGLE, FaceMark.SQUARE)
        assertEquals(plain, marksByAction("xbox", ControllerProfile.ICONS_SHAPES, swap = false))
        assertEquals(traded, marksByAction("xbox", ControllerProfile.ICONS_SHAPES, swap = true))
        assertEquals(traded, marksByAction("nintendo", ControllerProfile.ICONS_SHAPES, swap = false))
    }

    @Test
    fun `menu buttons carry no face mark`() {
        assertNull(InputButton.START.printedMark(ButtonGlyphs()))
        assertNull(InputButton.SELECT.printedMark(ButtonGlyphs(icons = FaceIcons.SHAPES)))
    }

    @Test
    fun `the system Back key keeps its own glyph under every swap and icon style`() {
        all.forEach { swaps ->
            assertNull(InputButton.SYSTEM_BACK.positionUnder(swaps))
            FaceIcons.entries.forEach { icons ->
                assertNull(InputButton.SYSTEM_BACK.printedMark(ButtonGlyphs(swaps = swaps, icons = icons)))
            }
        }
        assertNull(InputButton.SYSTEM_BACK.toGamepadEvent())
    }

    @Test
    fun `a Joy-Con held sideways never shows the letters printed on it`() {
        val letters = ControlsPreferences(
            controllerProfiles = ControllerProfiles(ControllerProfile(buttonIcons = ControllerProfile.ICONS_LETTERS))
        )
        val upright = ActivePad("1406:8199:bb", DetectedLayout.NINTENDO)

        assertEquals(FaceMark.A, InputButton.A.printedMark(letters.buttonGlyphs(upright)))
        assertEquals(FaceIcons.LETTERS, letters.buttonGlyphs(upright).icons)
        assertEquals(FaceIcons.POSITION, letters.buttonGlyphs(upright.copy(isTurned = true)).icons)
    }

    @Test
    fun `the game button rows name the button as printed`() {
        val swapped = ControllerProfile(controllerLayout = "xbox", swapAB = true, swapStartSelect = true)
        assertEquals(R.string.game_buttons_slot_a, GameButton.A.labelRes(ButtonGlyphs()))
        assertEquals(R.string.game_buttons_slot_select, GameButton.SELECT.labelRes(ButtonGlyphs()))
        assertEquals(R.string.game_buttons_slot_b, GameButton.A.labelRes(swapped.buttonGlyphs(null)))
        assertEquals(R.string.game_buttons_slot_start, GameButton.SELECT.labelRes(swapped.buttonGlyphs(null)))
        assertEquals(
            R.string.game_buttons_slot_triangle,
            GameButton.Y.labelRes(ButtonGlyphs(icons = FaceIcons.SHAPES))
        )
    }
}
