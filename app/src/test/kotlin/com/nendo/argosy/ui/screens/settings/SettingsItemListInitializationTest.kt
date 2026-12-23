package com.nendo.argosy.ui.screens.settings

import com.nendo.argosy.libretro.ui.InGameControlsItem
import com.nendo.argosy.ui.components.QuickSettingsItem
import com.nendo.argosy.ui.screens.settings.sections.PlatformDetailItem
import com.nendo.argosy.ui.screens.settings.sections.StorageCachesItem
import com.nendo.argosy.ui.screens.settings.sections.StorageItem
import com.nendo.argosy.ui.screens.settings.sections.aboutSettings
import com.nendo.argosy.ui.screens.settings.sections.ambientLedSettings
import com.nendo.argosy.ui.screens.settings.sections.audioCustomizeSoundsRow
import com.nendo.argosy.ui.screens.settings.sections.audioMusicLocationRow
import com.nendo.argosy.ui.screens.settings.sections.audioMusicToggleRow
import com.nendo.argosy.ui.screens.settings.sections.audioSettings
import com.nendo.argosy.ui.screens.settings.sections.boxArtSettings
import com.nendo.argosy.ui.screens.settings.sections.builtinControlsSettings
import com.nendo.argosy.ui.screens.settings.sections.builtinCoreOptionsRow
import com.nendo.argosy.ui.screens.settings.sections.builtinEmulatorSettings
import com.nendo.argosy.ui.screens.settings.sections.builtinSavesSettings
import com.nendo.argosy.ui.screens.settings.sections.controllerSettings
import com.nendo.argosy.ui.screens.settings.sections.customizeSoundsSettings
import com.nendo.argosy.ui.screens.settings.sections.displaysAmbientLedRow
import com.nendo.argosy.ui.screens.settings.sections.displaysSettings
import com.nendo.argosy.ui.screens.settings.sections.homeScreenSettings
import com.nendo.argosy.ui.screens.settings.sections.interfaceOverlayEditorRow
import com.nendo.argosy.ui.screens.settings.sections.interfaceSettings
import com.nendo.argosy.ui.screens.settings.sections.jellyfinSettings
import com.nendo.argosy.ui.screens.settings.sections.librarySettings
import com.nendo.argosy.ui.screens.settings.sections.metadataProvidersSettings
import com.nendo.argosy.ui.screens.settings.sections.navidromeSettings
import com.nendo.argosy.ui.screens.settings.sections.navigationControlsRow
import com.nendo.argosy.ui.screens.settings.sections.navigationSettings
import com.nendo.argosy.ui.screens.settings.sections.presentationBoxArtRow
import com.nendo.argosy.ui.screens.settings.sections.presentationPagesSettings
import com.nendo.argosy.ui.screens.settings.sections.raProxyToggleRow
import com.nendo.argosy.ui.screens.settings.sections.raSettings
import com.nendo.argosy.ui.screens.settings.sections.raWebApiKeyRow
import com.nendo.argosy.ui.screens.settings.sections.rommSettings
import com.nendo.argosy.ui.screens.settings.sections.rommSyncLibraryRow
import com.nendo.argosy.ui.screens.settings.sections.rommSyncSettingsRow
import com.nendo.argosy.ui.screens.settings.sections.savesSettings
import com.nendo.argosy.ui.screens.settings.sections.shortcutsSettings
import com.nendo.argosy.ui.screens.settings.sections.socialSettings
import com.nendo.argosy.ui.screens.settings.sections.syncSettingsList
import com.nendo.argosy.ui.screens.settings.sections.themeBackdropSettings
import com.nendo.argosy.ui.screens.settings.sections.themeFontsRow
import com.nendo.argosy.ui.screens.settings.sections.themeFontsSettings
import com.nendo.argosy.ui.screens.settings.sections.themeSettings
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the class-initialization trap behind every sealed settings item hierarchy: a stored
 * `ALL` list is a static of the sealed class, so it is built while that class initializes.
 * Touching one item object first makes the JVM begin that object's initialization, then its
 * superclass's, and the list captures the still-unassigned object as null - after which every
 * lookup through the list hands a null item to a non-null parameter. Each case here reproduces
 * that order deliberately: item literal first, list second. A getter-backed list is immune, a
 * stored one is not, so do not "simplify" the order away.
 */
class SettingsItemListInitializationTest {

    @Test
    fun `about item list survives an item-first class init`() {
        touchItemFirst(aboutSettings)
        assertUsableList("aboutSettings", aboutSettings.layout.allItems)
    }

    @Test
    fun `ambient led item list survives an item-first class init`() {
        touchItemFirst(ambientLedSettings)
        assertUsableList("ambientLedSettings", ambientLedSettings.layout.allItems)
    }

    @Test
    fun `audio item list survives an item-first class init`() {
        val rows = listOf(audioCustomizeSoundsRow, audioMusicToggleRow, audioMusicLocationRow)
        rows.forEach(::touchItemFirst)
        assertUsableList("audioSettings", audioSettings.layout.allItems)
        assertTrue(audioSettings.layout.allItems.containsAll(rows))
    }

    @Test
    fun `box art item list survives an item-first class init`() {
        touchItemFirst(boxArtSettings)
        assertUsableList("boxArtSettings", boxArtSettings.layout.allItems)
    }

    @Test
    fun `builtin controls item list survives an item-first class init`() {
        touchItemFirst(builtinControlsSettings)
        assertUsableList("builtinControlsSettings", builtinControlsSettings.layout.allItems)
    }

    @Test
    fun `builtin emulator item list survives an item-first class init`() {
        touchItemFirst(builtinCoreOptionsRow)
        assertUsableList("builtinEmulatorSettings", builtinEmulatorSettings.layout.allItems)
        assertTrue(builtinEmulatorSettings.layout.allItems.contains(builtinCoreOptionsRow))
    }

    @Test
    fun `builtin saves item list survives an item-first class init`() {
        touchItemFirst(builtinSavesSettings)
        assertUsableList("builtinSavesSettings", builtinSavesSettings.layout.allItems)
    }

    @Test
    fun `sync settings item list survives an item-first class init`() {
        touchItemFirst(syncSettingsList)
        assertUsableList("syncSettingsList", syncSettingsList.layout.allItems)
    }

    @Test
    fun `controller item list survives an item-first class init`() {
        touchItemFirst(controllerSettings)
        assertUsableList("controllerSettings", controllerSettings.layout.allItems)
    }

    @Test
    fun `displays item list survives an item-first class init`() {
        touchItemFirst(displaysAmbientLedRow)
        assertUsableList("displaysSettings", displaysSettings.layout.allItems)
        assertTrue(displaysSettings.layout.allItems.contains(displaysAmbientLedRow))
    }

    @Test
    fun `home screen item list survives an item-first class init`() {
        touchItemFirst(homeScreenSettings)
        assertUsableList("homeScreenSettings", homeScreenSettings.layout.allItems)
    }

    @Test
    fun `in game controls item list survives an item-first class init`() {
        touchItemFirst(InGameControlsItem.GameSpecificControls)
        assertUsableList("InGameControlsItem", InGameControlsItem.ALL)
    }

    @Test
    fun `interface item list survives an item-first class init`() {
        touchItemFirst(interfaceOverlayEditorRow)
        assertUsableList("interfaceSettings", interfaceSettings.layout.allItems)
        assertTrue(interfaceSettings.layout.allItems.contains(interfaceOverlayEditorRow))
    }

    @Test
    fun `presentation pages item list survives an item-first class init`() {
        touchItemFirst(presentationBoxArtRow)
        assertUsableList("presentationPagesSettings", presentationPagesSettings.layout.allItems)
        assertTrue(presentationPagesSettings.layout.allItems.contains(presentationBoxArtRow))
    }

    @Test
    fun `library item list survives an item-first class init`() {
        touchItemFirst(librarySettings)
        assertUsableList("librarySettings", librarySettings.layout.allItems)
    }

    @Test
    fun `navigation item list survives an item-first class init`() {
        touchItemFirst(navigationControlsRow)
        assertUsableList("navigationSettings", navigationSettings.layout.allItems)
        assertTrue(navigationSettings.layout.allItems.contains(navigationControlsRow))
    }

    @Test
    fun `platform detail item list survives an item-first class init`() {
        touchItemFirst(PlatformDetailItem.Emulator)
        assertUsableList("PlatformDetailItem", PlatformDetailItem.ALL)
    }

    @Test
    fun `quick settings item list survives an item-first class init`() {
        touchItemFirst(QuickSettingsItem.Performance)
        assertUsableList("QuickSettingsItem", QuickSettingsItem.ALL)
    }

    @Test
    fun `saves item list survives an item-first class init`() {
        touchItemFirst(savesSettings)
        assertUsableList("savesSettings", savesSettings.layout.allItems)
    }

    @Test
    fun `shortcuts item list survives an item-first class init`() {
        touchItemFirst(shortcutsSettings)
        assertUsableList("shortcutsSettings", shortcutsSettings.layout.allItems)
    }

    @Test
    fun `social item list survives an item-first class init`() {
        touchItemFirst(socialSettings)
        assertUsableList("socialSettings", socialSettings.layout.allItems)
    }

    @Test
    fun `romm item list survives an item-first class init`() {
        val rows = listOf(rommSyncSettingsRow, rommSyncLibraryRow)
        rows.forEach(::touchItemFirst)
        assertUsableList("rommSettings", rommSettings.layout.allItems)
        assertTrue(rommSettings.layout.allItems.containsAll(rows))
    }

    @Test
    fun `retroachievements item list survives an item-first class init`() {
        val rows = listOf(raWebApiKeyRow, raProxyToggleRow)
        rows.forEach(::touchItemFirst)
        assertUsableList("raSettings", raSettings.layout.allItems)
        assertTrue(raSettings.layout.allItems.containsAll(rows))
    }

    @Test
    fun `media, music and metadata item lists survive an item-first class init`() {
        listOf(
            "jellyfinSettings" to jellyfinSettings,
            "navidromeSettings" to navidromeSettings,
            "metadataProvidersSettings" to metadataProvidersSettings
        ).forEach { (name, list) ->
            touchItemFirst(list)
            assertUsableList(name, list.layout.allItems)
        }
    }

    @Test
    fun `storage item list survives an item-first class init`() {
        touchItemFirst(StorageItem.VolumeHero)
        assertUsableList("StorageItem", StorageItem.ALL)
    }

    @Test
    fun `storage caches item list survives an item-first class init`() {
        touchItemFirst(StorageCachesItem.PendingUploads)
        assertUsableList("StorageCachesItem", StorageCachesItem.ALL)
    }

    @Test
    fun `theme item list survives an item-first class init`() {
        touchItemFirst(themeFontsRow)
        assertUsableList("themeSettings", themeSettings.layout.allItems)
        assertTrue(themeSettings.layout.allItems.contains(themeFontsRow))
    }

    @Test
    fun `theme backdrop item list survives an item-first class init`() {
        touchItemFirst(themeBackdropSettings)
        assertUsableList("themeBackdropSettings", themeBackdropSettings.layout.allItems)
    }

    @Test
    fun `theme fonts item list survives an item-first class init`() {
        touchItemFirst(themeFontsSettings)
        assertUsableList("themeFontsSettings", themeFontsSettings.layout.allItems)
    }

    @Test
    fun `customize sounds item list survives an item-first class init`() {
        touchItemFirst(customizeSoundsSettings)
        assertUsableList("customizeSoundsSettings", customizeSoundsSettings.layout.allItems)
    }

    private fun touchItemFirst(item: Any) {
        assertNotNull("item object read before its list is null", item)
    }

    private fun assertUsableList(name: String, items: List<Any?>) {
        assertTrue("$name.ALL is empty", items.isNotEmpty())
        items.forEachIndexed { index, item ->
            assertNotNull("$name.ALL[$index] is null after an item-first class init", item)
        }
    }
}
