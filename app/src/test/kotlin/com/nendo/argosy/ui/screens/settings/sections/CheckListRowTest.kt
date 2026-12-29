package com.nendo.argosy.ui.screens.settings.sections

import android.content.Context
import android.content.res.Resources
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.PresentationStat
import com.nendo.argosy.domain.model.PresentationStyle
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class CheckListRowTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val scope = settingsTestScope
    private val context = mockk<Context>()

    private fun rest(args: List<Any?>): String =
        args.flatMap { if (it is Array<*>) it.toList() else listOf(it) }.joinToString(",")

    @Before
    fun nameEveryString() {
        val resources = mockk<Resources>()
        every { context.resources } returns resources
        every { context.getString(any<Int>()) } answers { "res:${firstArg<Int>()}" }
        every { context.getString(any<Int>(), *anyVararg()) } answers {
            "res:${firstArg<Int>()}:" + rest(call.invocation.args.drop(1))
        }
        every { resources.getQuantityString(any<Int>(), any<Int>(), *anyVararg()) } answers {
            "plural:${firstArg<Int>()}:" + rest(call.invocation.args.drop(2))
        }
    }

    private fun statsUi(hidden: Set<PresentationStat> = emptySet()) =
        SettingsUiState(display = DisplayState(presentationStyle = PresentationStyle(hiddenStats = hidden)))

    private fun regionUi(chosen: Set<String> = emptySet(), offered: List<String> = listOf("Europe", "Japan", "USA")) =
        SettingsUiState(display = DisplayState(libraryRegionOptions = offered, libraryDefaultRegions = chosen))

    private fun stats(ui: SettingsUiState = statsUi()) = SectionListHarness(
        SettingsSection.PRESENTATION, presentationSettings, "presentationStats", ui, SettingsSection.DISPLAYS
    )

    private fun region(ui: SettingsUiState = regionUi()) = SectionListHarness(
        SettingsSection.LIBRARY_VIEW, librarySettings, "libraryDefaultRegion", ui, SettingsSection.PRESENTATION_PAGES
    )

    private fun SettingsSectionList.checkList(key: String) = item(key) as SettingsRow.CheckList<*>

    private fun SectionListHarness.toggleAt(index: Int) {
        (list.focusedRow(state.value) as SettingsRow.CheckList<*>).toggleAt(vm, state.value, index)
    }

    private fun count(on: Int, total: Int) = "res:${R.string.settings_row_check_list_count}:$on,$total"

    @Test
    fun `A opens the list, changes nothing, and Right does nothing`() {
        listOf<Pair<String, () -> SectionListHarness>>(
            "presentationStats" to { stats() },
            "libraryDefaultRegion" to { region() }
        ).forEach { (key, harness) ->
            harness().confirms(openListResult) {
                verify(exactly = 1) { vm.requestEnumPicker(key) }
                confirmVerified(delegate)
                verify(exactly = 0) { vm.setHomeLayout(any()) }
            }
            assertEquals(key, InputResult.UNHANDLED, harness().handler.onRight())
        }
    }

    @Test
    fun `the row shows how many are on`() {
        val stats = presentationSettings.checkList("presentationStats")

        assertEquals(count(11, 11), stats.valueText(context, statsUi()))
        assertEquals(count(0, 11), stats.valueText(context, statsUi(PresentationStat.entries.toSet())))
        assertEquals(count(10, 11), stats.valueText(context, statsUi(PresentationStyle.DEFAULT_HIDDEN_STATS)))
    }

    @Test
    fun `check marks sit on the options that are on`() {
        assertEquals(
            setOf(1),
            librarySettings.checkList("libraryDefaultRegion").checkedIndices(regionUi(setOf("Japan", "Gone")))
        )
    }

    @Test
    fun `every stat can be switched off and on again, the last one included`() {
        val all = PresentationStat.entries.toSet()
        val options = presentationSettings.checkList("presentationStats").options(statsUi())
        assertEquals(all, options.toSet())

        options.forEachIndexed { index, stat ->
            val off = stats(statsUi(all - (stat as PresentationStat)))
            off.toggleAt(index)
            verify(exactly = 1) { off.delegate.setPresentationStyle(scope, PresentationStyle(hiddenStats = all)) }

            val on = stats(statsUi(all))
            on.toggleAt(index)
            verify(exactly = 1) {
                on.delegate.setPresentationStyle(scope, PresentationStyle(hiddenStats = all - stat))
            }
        }
    }

    @Test
    fun `two flips in a row both count`() {
        val harness = stats()
        every { harness.delegate.setPresentationStyle(any(), any()) } answers {
            val style = secondArg<PresentationStyle>()
            harness.state.value = harness.state.value.let { it.copy(display = it.display.copy(presentationStyle = style)) }
        }
        val options = presentationSettings.checkList("presentationStats").options(statsUi())

        harness.toggleAt(0)
        harness.toggleAt(1)

        assertEquals(options.take(2).toSet(), harness.state.value.display.presentationStyle.hiddenStats)
    }

    @Test
    fun `default region keeps its own value text, empty text and toggle`() {
        val row = librarySettings.checkList("libraryDefaultRegion")

        assertEquals("res:${R.string.settings_library_default_region_any}", row.valueText(context, regionUi()))
        assertEquals("Japan", row.valueText(context, regionUi(setOf("Japan"))))
        assertEquals(
            "plural:${R.plurals.settings_library_default_region_count}:2",
            row.valueText(context, regionUi(setOf("Japan", "USA")))
        )
        assertEquals(R.string.settings_library_default_region_none_available, row.emptyTextRes)

        val harness = region()
        harness.toggleAt(2)
        verify(exactly = 1) { harness.delegate.toggleLibraryDefaultRegion(scope, "USA") }
    }

    @Test
    fun `a flip on an option that is gone does nothing`() {
        val harness = region(regionUi(offered = emptyList()))
        harness.toggleAt(0)
        confirmVerified(harness.delegate)
    }
}
