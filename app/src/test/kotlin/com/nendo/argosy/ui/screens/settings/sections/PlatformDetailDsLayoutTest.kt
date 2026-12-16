package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.ui.screens.settings.PlatformDetailState
import com.nendo.argosy.ui.screens.settings.PlatformEmulatorConfig
import com.nendo.argosy.ui.screens.settings.ConnectionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformDetailDsLayoutTest {

    private fun visibility(emulatorId: String?, core: String?): PlatformDetailVisibility {
        val platform = PlatformEntity(id = 7, slug = "nds", name = "Nintendo DS", shortName = "DS", romExtensions = "")
        val config = PlatformEmulatorConfig(
            platform = platform,
            selectedEmulator = null,
            selectedCore = core,
            isUserConfigured = false,
            availableEmulators = emptyList(),
            effectiveEmulatorId = emulatorId
        )
        return PlatformDetailVisibility.from(config, PlatformDetailState(), true, -1, ConnectionStatus.NOT_CONFIGURED)
    }

    private fun rows(visibility: PlatformDetailVisibility): List<PlatformDetailItem> =
        PlatformDetailItem.ALL.filter { it.visibleWhen(visibility) }

    @Test
    fun `the built-in emulator running either ds core shows both layout rows`() {
        listOf("melondsds", "melonds").forEach { core ->
            val visible = rows(visibility(EmulatorRegistry.BUILTIN_ID, core))
            assertTrue(core, visible.contains(PlatformDetailItem.DsLayoutUpright))
            assertTrue(core, visible.contains(PlatformDetailItem.DsLayoutSideways))
            assertTrue(core, visible.any { it.key == "header_ds_layout" })
        }
    }

    @Test
    fun `another built-in core or an external emulator hides the layout rows`() {
        val otherCore = rows(visibility(EmulatorRegistry.BUILTIN_ID, "desmume"))
        val external = rows(visibility("drastic", null))
        listOf(otherCore, external).forEach { visible ->
            assertFalse(visible.contains(PlatformDetailItem.DsLayoutUpright))
            assertFalse(visible.contains(PlatformDetailItem.DsLayoutSideways))
            assertFalse(visible.any { it.key == "header_ds_layout" })
        }
    }

    @Test
    fun `the layout rows sit in their own section`() {
        assertEquals("ds_layout", PlatformDetailItem.DsLayoutUpright.section)
        assertEquals("ds_layout", PlatformDetailItem.DsLayoutSideways.section)
    }
}
