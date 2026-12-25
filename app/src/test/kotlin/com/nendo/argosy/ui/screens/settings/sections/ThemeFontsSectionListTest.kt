package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.data.preferences.FontSlot
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.routeRevertFont
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

private const val FONT_ROUTER_KT = "com.nendo.argosy.ui.screens.settings.SettingsFontRouterKt"

class ThemeFontsSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val scope = settingsTestScope
    private val custom = DisplayState(displayFontName = "Display A", bodyFontName = "Body A")
    private val previewItems = listOf("previewSpacer", "previewHeader", "fontGuidelines", "fontPreview")

    private fun keys(display: DisplayState) = themeFontsSettings.visibleKeys(SettingsUiState(display = display))

    private fun row(key: String, display: DisplayState = custom) = SectionListHarness(
        SettingsSection.THEME_FONTS,
        themeFontsSettings,
        key,
        SettingsUiState(display = display),
        parent = SettingsSection.THEME
    )

    @Test
    fun `the default fonts have no revert row`() {
        assertEquals(
            listOf("displayHeader", "displayFont", "displayScale", "bodySpacer", "bodyHeader", "bodyFont", "bodyScale") +
                previewItems,
            keys(DisplayState())
        )
    }

    @Test
    fun `a custom font adds the revert row of its own slot`() {
        assertEquals(
            listOf("displayFont", "displayScale", "displayRevert", "bodyFont", "bodyScale"),
            themeFontsSettings.focusableKeys(SettingsUiState(display = custom.copy(bodyFontName = null)))
        )
        assertEquals(
            listOf("displayFont", "displayScale", "bodyFont", "bodyScale", "bodyRevert"),
            themeFontsSettings.focusableKeys(SettingsUiState(display = custom.copy(displayFontName = null)))
        )
    }

    @Test
    fun `the preview shows at the end and takes no focus`() {
        assertEquals(previewItems, keys(custom).takeLast(previewItems.size))
        assertEquals(
            emptyList<String>(),
            themeFontsSettings.focusableKeys(SettingsUiState(display = custom)).filter { it in previewItems }
        )
    }

    @Test
    fun `font rows open the picker on A and ignore Right`() {
        listOf("displayFont" to FontSlot.DISPLAY, "bodyFont" to FontSlot.BODY).forEach { (key, slot) ->
            row(key).confirms(openListResult) { verify(exactly = 1) { vm.openFontPicker(slot) } }
            assertEquals(key, InputResult.UNHANDLED, row(key).handler.onRight())
        }
    }

    @Test
    fun `revert rows restore the default font on A and ignore Right`() {
        withStaticMock(FONT_ROUTER_KT) {
            every { routeRevertFont(any(), any()) } returns Unit
            listOf("displayRevert" to FontSlot.DISPLAY, "bodyRevert" to FontSlot.BODY).forEach { (key, slot) ->
                row(key).confirms(InputResult.HANDLED) { verify(exactly = 1) { routeRevertFont(vm, slot) } }
                assertEquals(key, InputResult.UNHANDLED, row(key).handler.onRight())
            }
        }
    }

    @Test
    fun `sizes move five percent in edit mode only and A alone changes nothing`() {
        listOf("displayScale" to FontSlot.DISPLAY, "bodyScale" to FontSlot.BODY).forEach { (key, slot) ->
            row(key).adjusts(1, InputResult.HANDLED) {
                verify(exactly = 1) { delegate.adjustFontScale(scope, slot, 5) }
            }
            row(key).adjusts(-1, InputResult.HANDLED) {
                verify(exactly = 1) { delegate.adjustFontScale(scope, slot, -5) }
            }
            row(key).confirms(silentResult) { confirmVerified(delegate) }

            val focused = row(key)
            focused.claim(ValueRowKind.Adjust)
            assertEquals(key, InputResult.UNHANDLED, focused.handler.onRight())
            assertEquals(key, InputResult.HANDLED, focused.handler.onLeft())
            confirmVerified(focused.delegate)
        }
    }

    @Test
    fun `sizes stop at both ends with the boundary sound`() {
        listOf("displayScale", "bodyScale").forEach { key ->
            row(key, custom.copy(displayFontScale = 50, bodyFontScale = 50)).adjusts(-1, boundaryResult) {
                confirmVerified(delegate)
            }
            row(key, custom.copy(displayFontScale = 150, bodyFontScale = 150)).adjusts(1, boundaryResult) {
                confirmVerified(delegate)
            }
        }
    }

    @Test
    fun `a group jump past either end is swallowed`() {
        row("displayFont").swallowsGroupJumpsPastTheEnds()
    }
}
