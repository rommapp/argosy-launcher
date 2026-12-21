package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.ui.screens.settings.ConnectionStatus
import com.nendo.argosy.ui.screens.settings.ExtraSavePathEntry
import com.nendo.argosy.ui.screens.settings.PlatformDetailState
import com.nendo.argosy.ui.screens.settings.PlatformEmulatorConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class PlatformDetailExtraSavePathLayoutTest {

    private val platform = PlatformEntity(id = 2, slug = "3ds", name = "Nintendo 3DS", shortName = "3DS", romExtensions = "")

    private fun entry(id: String) = ExtraSavePathEntry(
        emulatorId = id,
        saveConfigId = id,
        emulatorPackage = "pkg.$id",
        emulatorName = id,
        effectiveSavePath = null,
        isUserOverride = false,
        gameCount = 1
    )

    private fun config(extras: List<ExtraSavePathEntry>) = PlatformEmulatorConfig(
        platform = platform,
        selectedEmulator = null,
        isUserConfigured = false,
        availableEmulators = emptyList(),
        effectiveEmulatorId = EmulatorRegistry.BUILTIN_ID,
        showSavePath = true,
        extraSavePaths = extras
    )

    private fun focusable(config: PlatformEmulatorConfig): List<PlatformDetailItem> {
        val visibility = PlatformDetailVisibility.from(
            config, PlatformDetailState(), true, -1, ConnectionStatus.NOT_CONFIGURED
        )
        return createPlatformDetailLayout(config).focusableItems(visibility)
    }

    @Test
    fun `each extra save folder gets a focusable row right after the save path row`() {
        val rows = focusable(config(listOf(entry("azahar"), entry("citra"))))
        val anchor = rows.indexOf(PlatformDetailItem.SavePath)
        assertEquals(PlatformDetailItem.ExtraSavePath(0), rows[anchor + 1])
        assertEquals(PlatformDetailItem.ExtraSavePath(1), rows[anchor + 2])
    }

    @Test
    fun `a platform with no extra save folders keeps the plain item list`() {
        val rows = focusable(config(emptyList()))
        assertEquals(0, rows.count { it is PlatformDetailItem.ExtraSavePath })
        assertSame(
            PlatformDetailItem.SavePath,
            rows.first { it.key.startsWith("save_path") }
        )
    }

    @Test
    fun `an extra row resolves to its own entry and nothing past the list`() {
        val extras = listOf(entry("azahar"))
        val cfg = config(extras)
        assertEquals(extras[0], cfg.extraSavePathAt(PlatformDetailItem.ExtraSavePath(0)))
        assertNull(cfg.extraSavePathAt(PlatformDetailItem.ExtraSavePath(1)))
    }
}
