package com.nendo.argosy.ui.screens.settings

import com.nendo.argosy.data.steam.SteamConnectionState
import com.nendo.argosy.ui.screens.settings.sections.SteamItem
import com.nendo.argosy.ui.screens.settings.sections.buildSteamItems
import com.nendo.argosy.ui.screens.settings.sections.hasSteamLauncher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SteamLauncherRequirementTest {

    private val loggedIn = SteamSettingsState(connectionState = SteamConnectionState.LOGGED_IN)

    @Test
    fun `either GameNative or DroidDeck satisfies the Steam launcher requirement`() {
        assertTrue(hasSteamLauncher(SteamSettingsState(gnInstalled = true)))
        assertTrue(hasSteamLauncher(SteamSettingsState(droidDeckInstalled = true)))
        assertFalse(hasSteamLauncher(SteamSettingsState()))
    }

    @Test
    fun `DroidDeck alone shows no GameNative setup warnings`() {
        val items = buildSteamItems(loggedIn.copy(droidDeckInstalled = true))
        assertFalse(items.any { it == SteamItem.GnStatus || it == SteamItem.GnInstall || it == SteamItem.GnStorageWarning })
    }

    @Test
    fun `GameNative installed keeps its setup status`() {
        val items = buildSteamItems(loggedIn.copy(gnInstalled = true, droidDeckInstalled = true))
        assertTrue(SteamItem.GnStatus in items)
    }

    @Test
    fun `neither launcher still offers the GameNative install`() {
        val items = buildSteamItems(loggedIn)
        assertTrue(SteamItem.GnInstall in items)
    }
}
