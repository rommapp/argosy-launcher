package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.ui.components.tuning.ClockLimitRow
import com.nendo.argosy.ui.screens.settings.PerformanceProfileEditorState
import com.nendo.argosy.ui.screens.settings.PerformanceProfileRow
import com.nendo.argosy.ui.screens.settings.PerformancePlatformRow
import com.nendo.argosy.ui.screens.settings.PerformanceProfilesState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PerformanceProfilesLayoutTest {

    private val quiet = row("quiet")
    private val fast = row("fast")
    private val tuned = PerformanceProfilesState(available = true, tuningEnabled = true, profiles = listOf(quiet, fast))

    @Test
    fun `focus on the first profile skips the heading and lands on its row`() {
        val info = createPerformanceProfilesLayoutInfo(tuned)

        assertEquals(PerformanceProfilesItem.Profile(quiet), performanceProfilesItemAtFocusIndex(2, tuned))
        assertEquals(3, info.layout.focusToListIndex(2, info.state))
        assertEquals(PerformanceProfilesItem.NewProfile, performanceProfilesItemAtFocusIndex(4, tuned))
        assertEquals(5, info.layout.focusToListIndex(4, info.state))
        assertEquals(4, performanceProfilesMaxFocusIndex(tuned))
    }

    @Test
    fun `with no profiles the empty note takes no focus and new profile follows the default`() {
        val empty = tuned.copy(profiles = emptyList())
        val info = createPerformanceProfilesLayoutInfo(empty)

        assertEquals(
            listOf(
                PerformanceProfilesItem.Tuning,
                PerformanceProfilesItem.DefaultProfile,
                PerformanceProfilesItem.ProfilesHeader,
                PerformanceProfilesItem.Empty,
                PerformanceProfilesItem.NewProfile
            ),
            info.layout.visibleItems(info.state)
        )
        assertEquals(PerformanceProfilesItem.NewProfile, performanceProfilesItemAtFocusIndex(2, empty))
        assertEquals(4, info.layout.focusToListIndex(2, info.state))
        assertEquals(2, performanceProfilesMaxFocusIndex(empty))
    }

    @Test
    fun `platforms sit between the default and the profiles, and a profile's row moves down past them`() {
        val nes = PerformancePlatformRow("nes", "Nintendo Entertainment System")
        val snes = PerformancePlatformRow("snes", "Super Nintendo Entertainment System")
        val withPlatforms = tuned.copy(platforms = listOf(nes, snes))

        assertEquals(PerformanceProfilesItem.Platform(nes), performanceProfilesItemAtFocusIndex(2, withPlatforms))
        assertEquals(PerformanceProfilesItem.Platform(snes), performanceProfilesItemAtFocusIndex(3, withPlatforms))
        assertEquals(PerformanceProfilesItem.Profile(quiet), performanceProfilesItemAtFocusIndex(4, withPlatforms))
        assertEquals(4, performanceProfilesFocusIndexOfProfile("quiet", withPlatforms))
        assertEquals(6, performanceProfilesMaxFocusIndex(withPlatforms))
    }

    @Test
    fun `tuning off shows only the tuning switch`() {
        val off = tuned.copy(tuningEnabled = false)
        val info = createPerformanceProfilesLayoutInfo(off)

        assertEquals(listOf(PerformanceProfilesItem.Tuning), info.layout.visibleItems(info.state))
        assertEquals(0, performanceProfilesMaxFocusIndex(off))
        assertNull(performanceProfilesItemAtFocusIndex(1, off))
        assertNull(performanceProfilesFocusIndexOfProfile("quiet", off))
    }

    @Test
    fun `leaving the editor returns focus to the row of that profile`() {
        assertEquals(2, performanceProfilesFocusIndexOfProfile("quiet", tuned))
        assertEquals(3, performanceProfilesFocusIndexOfProfile("fast", tuned))
        assertNull(performanceProfilesFocusIndexOfProfile("gone", tuned))
    }

    @Test
    fun `editor focus walks the limits in order then save`() {
        val limits = listOf(
            ClockLimitRow(listOf(0), steps = listOf(300_000, 1_459_200), index = 1),
            ClockLimitRow(emptyList(), steps = listOf(220_000_000, 401_000_000), index = 1)
        )
        val editor = PerformanceProfileEditorState("quiet", "Quiet", limits, limits.map { it.index })

        assertEquals(PerformanceEditorItem.Limit(1, limits[1]), performanceEditorItemAtFocusIndex(1, editor))
        assertEquals(PerformanceEditorItem.Save, performanceEditorItemAtFocusIndex(2, editor))
        assertEquals(2, performanceEditorMaxFocusIndex(editor))
        assertEquals(0, performanceEditorMaxFocusIndex(null))
        assertNull(performanceEditorItemAtFocusIndex(0, null))
    }

    private fun row(id: String) = PerformanceProfileRow(
        id = id,
        name = id,
        deviceModel = "Retroid Pocket 6",
        cpuMaxKhz = listOf(1_459_200),
        gpuMaxHz = 401_000_000,
        usable = true
    )
}
