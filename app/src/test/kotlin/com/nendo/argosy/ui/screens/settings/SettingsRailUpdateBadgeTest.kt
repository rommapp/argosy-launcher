package com.nendo.argosy.ui.screens.settings

import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.ui.screens.settings.frame.settingsRailBadgeCount
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsRailUpdateBadgeTest {

    private val gameCube = PlatformEmulatorConfig(
        platform = PlatformEntity(
            id = 1,
            slug = "ngc",
            name = "GameCube",
            shortName = "GameCube",
            romExtensions = "",
            syncEnabled = true
        ),
        selectedEmulator = null,
        isUserConfigured = false,
        availableEmulators = emptyList(),
        effectiveEmulatorId = "dolphin"
    )

    @Test
    fun `only built-in core updates badge the Settings rail`() {
        val state = SettingsUiState(
            emulators = EmulatorState(
                platforms = listOf(gameCube),
                coreUpdatesAvailable = 2,
                emulatorUpdateVersions = mapOf("dolphin" to "2512")
            )
        )
        assertEquals(0, settingsRailBadgeCount(SettingsRailEntry.PLATFORMS, state))
        assertEquals(2, settingsRailBadgeCount(SettingsRailEntry.BUILTIN_EMULATOR, state))
    }
}
