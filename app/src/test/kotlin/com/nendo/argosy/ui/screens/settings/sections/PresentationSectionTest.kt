package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.domain.model.PRESENTATION_SCRIM_MAX
import com.nendo.argosy.domain.model.PRESENTATION_SCRIM_MIN
import com.nendo.argosy.domain.model.PresentationArt
import com.nendo.argosy.domain.model.PresentationLayout
import com.nendo.argosy.domain.model.PresentationScrim
import com.nendo.argosy.domain.model.PresentationStat
import com.nendo.argosy.domain.model.PresentationStyle
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import io.mockk.confirmVerified
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PresentationSectionTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val scope = settingsTestScope

    private val statKeys = listOf(
        "DEVELOPER", "RELEASE_YEAR", "PLAYERS", "GENRE", "COMMUNITY_RATING", "USER_RATING", "DIFFICULTY",
        "PLAY_TIME", "TIME_TO_BEAT", "ACHIEVEMENTS", "FRIENDS"
    ).map { "presentationStat_$it" }

    private fun ui(style: PresentationStyle) = SettingsUiState(display = DisplayState(presentationStyle = style))

    private fun keys(style: PresentationStyle) = presentationSettings.visibleKeys(ui(style))

    private fun row(key: String, style: PresentationStyle = PresentationStyle()) = SectionListHarness(
        SettingsSection.PRESENTATION,
        presentationSettings,
        key,
        ui(style),
        parent = SettingsSection.INTERFACE
    )

    private fun SectionListHarness.stores(style: PresentationStyle) =
        verify(exactly = 1) { delegate.setPresentationStyle(scope, style) }

    @Test
    fun `cinematic shows every group`() {
        assertEquals(
            listOf(
                "presentationLayout", "backgroundHeader", "presentationScrim", "presentationScrimStrength",
                "presentationBackgroundBlur", "artworkHeader", "presentationArt", "statsHeader"
            ) + statKeys,
            keys(PresentationStyle())
        )
    }

    @Test
    fun `logo drops the artwork and stat rows with their headers`() {
        assertEquals(
            listOf(
                "presentationLayout", "backgroundHeader", "presentationScrim", "presentationScrimStrength",
                "presentationBackgroundBlur"
            ),
            keys(PresentationStyle(layout = PresentationLayout.LOGO))
        )
    }

    @Test
    fun `strength needs a shade and blur needs the gradient`() {
        PresentationScrim.entries.forEach { scrim ->
            val shown = keys(PresentationStyle(scrim = scrim))
            assertEquals(scrim != PresentationScrim.NONE, "presentationScrimStrength" in shown)
            assertEquals(scrim == PresentationScrim.GRADIENT, "presentationBackgroundBlur" in shown)
        }
    }

    @Test
    fun `the choices step in edit mode and stop at both ends`() {
        val first = PresentationStyle()
        val last = PresentationStyle(scrim = PresentationScrim.NONE, art = PresentationArt.TITLE)
        val logo = PresentationStyle(layout = PresentationLayout.LOGO)

        row("presentationLayout", first).adjusts(1, InputResult.HANDLED) {
            stores(first.copy(layout = PresentationLayout.LOGO))
        }
        row("presentationScrim", first).adjusts(1, InputResult.HANDLED) {
            stores(first.copy(scrim = PresentationScrim.SOLID))
        }
        row("presentationArt", first).adjusts(1, InputResult.HANDLED) {
            stores(first.copy(art = PresentationArt.BOX_3D))
        }
        row("presentationLayout", logo).adjusts(-1, InputResult.HANDLED) {
            stores(logo.copy(layout = PresentationLayout.CINEMATIC))
        }
        listOf("presentationLayout", "presentationScrim", "presentationArt").forEach { key ->
            row(key, first).adjusts(-1, boundaryResult) { confirmVerified(delegate) }
        }
        row("presentationLayout", logo).adjusts(1, boundaryResult) { confirmVerified(delegate) }
        listOf("presentationScrim", "presentationArt").forEach { key ->
            row(key, last).adjusts(1, boundaryResult) { confirmVerified(delegate) }
        }
    }

    @Test
    fun `strength steps by ten and stops at both ends`() {
        fun strength(value: Int) = PresentationStyle(scrimStrength = value)
        val key = "presentationScrimStrength"

        row(key, strength(PRESENTATION_SCRIM_MAX)).adjusts(-1, InputResult.HANDLED) { stores(strength(90)) }
        row(key, strength(95)).adjusts(1, InputResult.HANDLED) { stores(strength(PRESENTATION_SCRIM_MAX)) }
        row(key, strength(PRESENTATION_SCRIM_MAX)).adjusts(1, boundaryResult) { confirmVerified(delegate) }
        row(key, strength(PRESENTATION_SCRIM_MIN)).adjusts(-1, boundaryResult) { confirmVerified(delegate) }
    }

    @Test
    fun `background blur moves ten percent and is not a style change`() {
        row("presentationBackgroundBlur").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.adjustPresentationBackgroundBlur(scope, 10) }
            confirmVerified(delegate)
        }
    }

    @Test
    fun `an A press that reaches a value row changes nothing`() {
        listOf(
            "presentationLayout", "presentationScrim", "presentationArt", "presentationBackgroundBlur"
        ).forEach { key -> row(key).confirms(silentResult) { confirmVerified(delegate) } }
        row("presentationScrimStrength").confirms(InputResult.HANDLED) { confirmVerified(delegate) }
    }

    @Test
    fun `every stat flips on A and ignores Right`() {
        PresentationStat.entries.forEach { stat ->
            val key = "presentationStat_${stat.name}"
            val shown = PresentationStyle(hiddenStats = emptySet())
            val hidden = PresentationStyle(hiddenStats = setOf(stat))

            row(key, shown).confirms(toggleResult) { stores(hidden) }
            row(key, hidden).confirms(toggleResult) { stores(shown) }
            assertEquals(key, InputResult.UNHANDLED, row(key).handler.onRight())
        }
    }

    @Test
    fun `Left and Right outside edit mode never reach a value row`() {
        listOf(
            "presentationLayout", "presentationScrim", "presentationScrimStrength", "presentationBackgroundBlur",
            "presentationArt"
        ).forEach { key ->
            val harness = row(key)
            harness.claim(ValueRowKind.Adjust)
            assertEquals(key, InputResult.UNHANDLED, harness.handler.onRight())
            assertEquals(key, InputResult.HANDLED, harness.handler.onLeft())
            confirmVerified(harness.delegate)
            assertFalse(harness.edit.editing)
        }
    }

    @Test
    fun `touch focuses the row it changes`() {
        assertTrue(presentationSettings.focusesOnTouch)
    }

    @Test
    fun `a group jump past either end is swallowed`() {
        row("presentationLayout").swallowsGroupJumpsPastTheEnds()
    }
}
