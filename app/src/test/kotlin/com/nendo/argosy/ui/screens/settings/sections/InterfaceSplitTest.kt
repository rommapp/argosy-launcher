package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.ui.screens.settings.menu.SettingsItem
import org.junit.Assert.assertEquals
import org.junit.Test

class InterfaceSplitTest {

    private val presentation = listOf("homeScreen", "libraryView", "boxArt")

    private val displays = listOf(
        "screenOrientation", "controllerGrip", "hideSystemNavigationBar", "hideSystemStatusBar", "presentation"
    )

    private val interfacePage = listOf(
        "language", "uiScale", "keyboardSize", "reducedMotion", "filePicker", "homeApp", "homeAppLocked",
        "lockScreenArt", "lockScreenStyle", "argosyKeyboard", "statusClock", "statusBattery", "statusNetwork",
        "compactStatusBar", "notifications", "noticeCorner", "notifyDownloadsFinished", "notifyBattery",
        "notifyCharging", "notifyControllers", "preLaunchRecaps", "monthlyRecap", "overlayEnabled", "overlayEditor"
    )

    private val rowsBeforeTheSplit = listOf(
        "language", "reducedMotion", "uiScale", "hideSystemNavigationBar", "hideSystemStatusBar", "controllerGrip",
        "screenOrientation", "filePicker", "homeScreen", "libraryView", "boxArt", "presentation", "lockScreenArt",
        "lockScreenStyle", "homeApp", "homeAppLocked", "argosyKeyboard", "keyboardSize", "statusClock",
        "statusBattery", "statusNetwork", "compactStatusBar", "preLaunchRecaps", "monthlyRecap", "notifications",
        "noticeCorner", "notifyDownloadsFinished", "notifyBattery", "notifyCharging", "notifyControllers",
        "overlayEnabled", "overlayEditor"
    )

    private fun rowsOf(items: List<SettingsItem>) =
        items.filterNot { it is SettingsItem.Header || it is SettingsItem.GroupSpacer }.map { it.key }

    @Test
    fun `every row of the old interface page is on exactly one page`() {
        val rowsNow = listOf(presentationPagesSettings, interfaceSettings, displaysSettings)
            .flatMap { rowsOf(it.layout.allItems) }

        rowsBeforeTheSplit.forEach { key -> assertEquals(key, 1, rowsNow.count { it == key }) }
    }

    @Test
    fun `each old row is on the page it belongs to`() {
        val old = rowsBeforeTheSplit.toSet()

        assertEquals(presentation, rowsOf(presentationPagesSettings.layout.allItems).filter { it in old })
        assertEquals(interfacePage, rowsOf(interfaceSettings.layout.allItems))
        assertEquals(displays, rowsOf(displaysSettings.layout.allItems).filter { it in old })
        assertEquals(rowsBeforeTheSplit.sorted(), (presentation + displays + interfacePage).sorted())
    }
}
