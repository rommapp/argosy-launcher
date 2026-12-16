package com.nendo.argosy.libretro

import android.content.res.Configuration
import com.nendo.argosy.data.preferences.DsScreenLayout
import com.nendo.argosy.data.preferences.DsScreenLayouts
import com.nendo.argosy.data.preferences.DsScreenOrientation
import com.nendo.argosy.data.preferences.step
import com.nendo.argosy.libretro.coreoptions.CoreOptionManifest
import com.nendo.argosy.libretro.coreoptions.manifests.MelondsDsManifest
import com.nendo.argosy.libretro.coreoptions.manifests.MelondsManifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DsScreenLayoutOptionsTest {

    private fun valuesOf(manifest: CoreOptionManifest, key: String): List<String> =
        manifest.options.single { it.key == key }.values

    @Test
    fun `every layout is a value the melonds ds core offers`() {
        val slotValues = valuesOf(MelondsDsManifest, DsScreenLayoutOptions.MELONDS_DS_FIRST_LAYOUT_KEY)
        val countValues = valuesOf(MelondsDsManifest, DsScreenLayoutOptions.MELONDS_DS_LAYOUT_COUNT_KEY)
        DsScreenLayout.entries.forEach { layout ->
            val variables = DsScreenLayoutOptions.variablesFor(DsScreenLayoutOptions.MELONDS_DS_CORE_ID, layout)
            assertTrue(layout.name, variables.getValue(DsScreenLayoutOptions.MELONDS_DS_FIRST_LAYOUT_KEY) in slotValues)
            assertTrue(layout.name, variables.getValue(DsScreenLayoutOptions.MELONDS_DS_LAYOUT_COUNT_KEY) in countValues)
        }
    }

    @Test
    fun `every layout is a value the melonds core offers`() {
        val values = valuesOf(MelondsManifest, DsScreenLayoutOptions.MELONDS_LAYOUT_KEY)
        DsScreenLayout.entries.forEach { layout ->
            val variables = DsScreenLayoutOptions.variablesFor(DsScreenLayoutOptions.MELONDS_CORE_ID, layout)
            assertTrue(layout.name, variables.getValue(DsScreenLayoutOptions.MELONDS_LAYOUT_KEY) in values)
        }
    }

    @Test
    fun `the eight layouts map to eight different core values on each core`() {
        listOf(DsScreenLayoutOptions.MELONDS_DS_CORE_ID, DsScreenLayoutOptions.MELONDS_CORE_ID).forEach { core ->
            val distinct = DsScreenLayout.entries.map { DsScreenLayoutOptions.variablesFor(core, it) }.toSet()
            assertEquals(core, DsScreenLayout.entries.size, distinct.size)
        }
    }

    @Test
    fun `melonds ds gets one layout slot holding the chosen layout`() {
        assertEquals(
            mapOf(
                "melonds_number_of_screen_layouts" to "1",
                "melonds_screen_layout1" to "right-left"
            ),
            DsScreenLayoutOptions.variablesFor("melondsds", DsScreenLayout.SIDE_BY_SIDE_SWAPPED)
        )
    }

    @Test
    fun `melonds gets its single layout key`() {
        assertEquals(
            mapOf("melonds_screen_layout" to "Hybrid Bottom"),
            DsScreenLayoutOptions.variablesFor("melonds", DsScreenLayout.HYBRID_BOTTOM)
        )
    }

    @Test
    fun `other cores get no layout variables`() {
        assertEquals(emptyMap<String, String>(), DsScreenLayoutOptions.variablesFor("azahar", DsScreenLayout.TOP_BOTTOM))
        assertEquals(emptyMap<String, String>(), DsScreenLayoutOptions.variablesFor(null, DsScreenLayout.TOP_BOTTOM))
    }

    @Test
    fun `stepping wraps forward and backward`() {
        assertEquals(DsScreenLayout.TOP_BOTTOM, DsScreenLayout.HYBRID_BOTTOM.step(1))
        assertEquals(DsScreenLayout.HYBRID_BOTTOM, DsScreenLayout.TOP_BOTTOM.step(-1))
        assertEquals(DsScreenLayout.BOTTOM_TOP, DsScreenLayout.TOP_BOTTOM.step())
    }

    @Test
    fun `portrait picks the upright layout and landscape the sideways one`() {
        assertEquals(
            DsScreenOrientation.UPRIGHT,
            DsScreenLayoutOptions.orientationOf(Configuration.ORIENTATION_PORTRAIT)
        )
        assertEquals(
            DsScreenOrientation.SIDEWAYS,
            DsScreenLayoutOptions.orientationOf(Configuration.ORIENTATION_LANDSCAPE)
        )
        val layouts = DsScreenLayouts(upright = DsScreenLayout.TOP_ONLY, sideways = DsScreenLayout.HYBRID_TOP)
        assertEquals(DsScreenLayout.TOP_ONLY, layouts.layoutFor(DsScreenOrientation.UPRIGHT))
        assertEquals(DsScreenLayout.HYBRID_TOP, layouts.layoutFor(DsScreenOrientation.SIDEWAYS))
    }

    @Test
    fun `defaults are top bottom upright and side by side sideways`() {
        assertEquals(DsScreenLayouts(DsScreenLayout.TOP_BOTTOM, DsScreenLayout.SIDE_BY_SIDE), DsScreenLayouts())
    }

    @Test
    fun `updating one orientation leaves the other alone`() {
        val updated = DsScreenLayouts().with(DsScreenOrientation.SIDEWAYS, DsScreenLayout.BOTTOM_ONLY)
        assertEquals(DsScreenLayout.TOP_BOTTOM, updated.upright)
        assertEquals(DsScreenLayout.BOTTOM_ONLY, updated.sideways)
    }

    @Test
    fun `melonds ds hides the slot count and all eight slots`() {
        val expected = setOf("melonds_number_of_screen_layouts") + (1..8).map { "melonds_screen_layout$it" }
        assertEquals(expected, DsScreenLayoutOptions.hiddenKeys("melondsds"))
        val manifestKeys = MelondsDsManifest.options.map { it.key }.toSet()
        assertTrue(manifestKeys.containsAll(expected))
    }

    @Test
    fun `melonds hides only its layout key and other cores hide nothing`() {
        assertEquals(setOf("melonds_screen_layout"), DsScreenLayoutOptions.hiddenKeys("melonds"))
        assertEquals(emptySet<String>(), DsScreenLayoutOptions.hiddenKeys("azahar"))
    }

    @Test
    fun `stored tokens round trip`() {
        DsScreenLayout.entries.forEach { assertEquals(it, DsScreenLayout.fromToken(it.token)) }
        assertEquals(null, DsScreenLayout.fromToken("rotate-left"))
    }
}
