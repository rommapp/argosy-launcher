package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationSplitTest {

    private val rowsBeforeTheSplit = listOf(
        "virtualControllers", "virtualControllersCloseGame", "virtualControllersStatus", "emulatorBindings",
        "restoreEmulatorControls", "layout", "buttonIcons", "swapAB", "swapXY", "swapStartSelect",
        "forgetController", "checkButtons", "ignoreControllerTouchpad", "haptic", "vibration", "controls",
        "gameButtons", "menuWrap", "drawerPages", "selectLCombo", "selectRCombo", "selectSwap", "quickNavigation",
        "navBarAutoHide", "navBarPages", "openNavigationKey", "openQuickPanelKey", "systemHotkeysAccess",
        "homeButtonInGames", "quickPanelInEmulators", "systemHotkeys", "systemHomeCombo", "systemBackCombo",
        "systemScreenshotCombo"
    )
    private val rowsAddedSince = listOf("systemQuickPanelCombo", "systemResumeCombo")

    @Test
    fun `every row of the old navigation page is on exactly one of the three pages`() {
        val rowsNow = listOf(controllerSettings, navigationSettings, shortcutsSettings)
            .flatMap { it.layout.allItems }
            .filterIsInstance<SettingsRow>()
            .map { it.key }

        assertEquals((rowsBeforeTheSplit + rowsAddedSince).sorted(), rowsNow.sorted())
    }
}
