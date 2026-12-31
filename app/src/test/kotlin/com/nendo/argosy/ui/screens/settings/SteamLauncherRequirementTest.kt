package com.nendo.argosy.ui.screens.settings

import com.nendo.argosy.data.launcher.DroidDeckLauncher
import com.nendo.argosy.data.launcher.GameNativeLauncher
import com.nendo.argosy.data.steam.SteamConnectionState
import com.nendo.argosy.ui.screens.settings.sections.SteamItem
import com.nendo.argosy.ui.screens.settings.sections.buildSteamItems
import com.nendo.argosy.ui.screens.settings.sections.hasSteamLauncher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SteamLauncherRequirementTest {

    private val loggedIn = SteamSettingsState(connectionState = SteamConnectionState.LOGGED_IN)

    private fun installed(vararg packages: String) =
        packages.map { InstalledSteamLauncher(packageName = it, displayName = it) }

    private val gameNative = GameNativeLauncher.packageName
    private val droidDeck = DroidDeckLauncher.packageName

    @Test
    fun `either GameNative or DroidDeck satisfies the Steam launcher requirement`() {
        assertTrue(hasSteamLauncher(SteamSettingsState(installedLaunchers = installed(gameNative))))
        assertTrue(hasSteamLauncher(SteamSettingsState(installedLaunchers = installed(droidDeck))))
        assertFalse(hasSteamLauncher(SteamSettingsState()))
    }

    @Test
    fun `another Steam launcher alone does not count as GameNative or DroidDeck`() {
        val other = SteamSettingsState(installedLaunchers = installed("com.example.launcher"))
        assertFalse(other.gnInstalled)
        assertFalse(other.droidDeckInstalled)
    }

    @Test
    fun `DroidDeck alone shows no GameNative setup warnings`() {
        val items = buildSteamItems(loggedIn.copy(installedLaunchers = installed(droidDeck)))
        assertFalse(items.any { it == SteamItem.GnStatus || it == SteamItem.GnInstall || it == SteamItem.GnStorageWarning })
    }

    @Test
    fun `GameNative installed keeps its setup status`() {
        val items = buildSteamItems(loggedIn.copy(installedLaunchers = installed(gameNative, droidDeck)))
        assertTrue(SteamItem.GnStatus in items)
    }

    @Test
    fun `neither launcher still offers the GameNative install`() {
        val items = buildSteamItems(loggedIn)
        assertTrue(SteamItem.GnInstall in items)
    }
}
