package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.data.preferences.DownloadDefaults
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.ConnectionStatus
import com.nendo.argosy.ui.screens.settings.ServerState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.SyncSettingsState
import com.nendo.argosy.ui.screens.settings.delegates.SyncSettingsDelegate
import com.nendo.argosy.ui.screens.settings.routeShowPlatformFiltersModal
import com.nendo.argosy.ui.screens.settings.routeShowRegionPriority
import com.nendo.argosy.ui.screens.settings.routeShowSyncFiltersModal
import com.nendo.argosy.ui.screens.settings.routeToggleBoxArtCache
import com.nendo.argosy.ui.screens.settings.routeToggleSyncScreenshots
import com.nendo.argosy.ui.screens.settings.routeToggleUploadScreenshots
import com.nendo.argosy.ui.screens.settings.search.SettingsSearchTarget
import com.nendo.argosy.ui.screens.settings.search.buildSettingsSearchIndex
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

private const val GENERAL_ROUTER_KT = "com.nendo.argosy.ui.screens.settings.SettingsGeneralRouterKt"

class SyncSettingsSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val filterKeys = listOf("platformFilters", "metadataFilters", "regionPriority")
    private val mediaKeys = listOf("cacheScreenshots", "cacheBoxArt", "uploadScreenshots", "imageCacheLocation")
    private val categoryKeys = DownloadDefaults.CONFIGURABLE_KEYS.map { "dl_$it" }
    private val rows = filterKeys + mediaKeys + categoryKeys

    private fun ui(sync: SyncSettingsState = SyncSettingsState(), uploads: Boolean = true) = SettingsUiState(
        server = ServerState(connectionStatus = ConnectionStatus.ONLINE, screenshotUploadSupported = uploads),
        syncSettings = sync
    )

    private class Row(val harness: SectionListHarness, val sync: SyncSettingsDelegate)

    private fun row(key: String, ui: SettingsUiState = ui()): Row {
        val sync = mockk<SyncSettingsDelegate>(relaxed = true)
        val harness = SectionListHarness(
            SettingsSection.SYNC_SETTINGS,
            syncSettingsList,
            key,
            ui,
            parent = SettingsSection.ROMM
        )
        every { harness.vm.syncDelegate } returns sync
        return Row(harness, sync)
    }

    private fun withRouter(block: () -> Unit) = withStaticMock(GENERAL_ROUTER_KT) {
        every { routeShowPlatformFiltersModal(any()) } returns Unit
        every { routeShowSyncFiltersModal(any()) } returns Unit
        every { routeShowRegionPriority(any()) } returns Unit
        every { routeToggleSyncScreenshots(any()) } returns Unit
        every { routeToggleBoxArtCache(any()) } returns Unit
        every { routeToggleUploadScreenshots(any()) } returns Unit
        block()
    }

    @Test
    fun `rows keep their order whatever the server supports`() {
        val expected = filterKeys + "mediaSpacer" + "mediaHeader" + mediaKeys +
            "downloadsSpacer" + "downloadsHeader" + categoryKeys

        assertEquals(expected, syncSettingsList.visibleKeys(ui()))
        assertEquals(expected, syncSettingsList.visibleKeys(ui(uploads = false)))
        assertEquals("mediaHeader", syncSettingsList.headingAbove("cacheScreenshots"))
        assertEquals("downloadsHeader", syncSettingsList.headingAbove(categoryKeys.first()))
    }

    @Test
    fun `every focusable row is covered here and found by search`() {
        assertEquals(rows, syncSettingsList.focusableKeys(ui()))
        val found = buildSettingsSearchIndex(ui()).mapNotNull { it.target as? SettingsSearchTarget.Row }
            .filter { it.section == SettingsSection.SYNC_SETTINGS }
            .map { it.key }
        assertEquals(rows, found)
    }

    @Test
    fun `filter rows open their popup on A`() = withRouter {
        val opens = mapOf<String, (SettingsViewModel) -> Unit>(
            "platformFilters" to { routeShowPlatformFiltersModal(it) },
            "metadataFilters" to { routeShowSyncFiltersModal(it) },
            "regionPriority" to { routeShowRegionPriority(it) }
        )
        opens.forEach { (key, open) ->
            row(key).harness.confirms(InputResult.HANDLED) { verify(exactly = 1) { open(vm) } }
        }
    }

    @Test
    fun `media switches flip on A and an unsupported upload switch stays as it is`() = withRouter {
        row("cacheScreenshots").harness.confirms(toggleResult) {
            verify(exactly = 1) { routeToggleSyncScreenshots(vm) }
        }
        row("cacheBoxArt").harness.confirms(toggleResult) { verify(exactly = 1) { routeToggleBoxArtCache(vm) } }
        row("uploadScreenshots").harness.confirms(toggleResult) {
            verify(exactly = 1) { routeToggleUploadScreenshots(vm) }
        }
        row("uploadScreenshots", ui(uploads = false)).harness.confirms(InputResult.HANDLED) {
            verify(exactly = 0) { routeToggleUploadScreenshots(vm) }
        }
    }

    @Test
    fun `the image cache row runs the button in focus unless files are moving`() {
        val change = row("imageCacheLocation")
        change.harness.confirms(InputResult.HANDLED) {
            verify(exactly = 1) { change.sync.openImageCachePicker(settingsTestScope) }
        }
        val reset = row("imageCacheLocation", ui(SyncSettingsState(imageCachePath = "/a", imageCacheActionIndex = 1)))
        reset.harness.confirms(InputResult.HANDLED) {
            verify(exactly = 1) { reset.sync.resetImageCacheToDefault(settingsTestScope) }
        }
        val moving = row("imageCacheLocation", ui(SyncSettingsState(isImageCacheMigrating = true)))
        moving.harness.confirms(InputResult.HANDLED) { confirmVerified(moving.sync) }
    }

    @Test
    fun `Left and Right move between the image cache buttons`() {
        val pressed = row("imageCacheLocation")

        assertEquals(InputResult.HANDLED, pressed.harness.handler.onRight())
        assertEquals(InputResult.HANDLED, pressed.harness.handler.onLeft())

        verify(exactly = 1) { pressed.sync.moveImageCacheActionFocus(1) }
        verify(exactly = 1) { pressed.sync.moveImageCacheActionFocus(-1) }
        assertEquals(SettingsSection.SYNC_SETTINGS, pressed.harness.state.value.currentSection)
    }

    @Test
    fun `download categories flip the stored value, or the factory one while nothing is stored`() {
        DownloadDefaults.CONFIGURABLE_KEYS.forEach { category ->
            val factory = DownloadDefaults.FACTORY[category] ?: false
            val unset = row("dl_$category")
            unset.harness.confirms(toggleResult) {
                verify(exactly = 1) {
                    unset.sync.setDownloadCategoryDefault(settingsTestScope, category, !factory)
                }
            }
            val stored = row("dl_$category", ui(SyncSettingsState(downloadDefaults = mapOf(category to !factory))))
            stored.harness.confirms(toggleResult) {
                verify(exactly = 1) {
                    stored.sync.setDownloadCategoryDefault(settingsTestScope, category, factory)
                }
            }
        }
    }

    @Test
    fun `X opens the metadata filters from any row and Y does nothing`() = withRouter {
        rows.forEach { key ->
            val pressed = row(key).harness
            assertEquals(key, InputResult.HANDLED, pressed.handler.onContextMenu())
            verify(exactly = 1) { routeShowSyncFiltersModal(pressed.vm) }
            assertEquals(key, InputResult.UNHANDLED, row(key).harness.handler.onSecondaryAction())
        }
    }

    @Test
    fun `only the image cache row takes Right`() {
        (rows - "imageCacheLocation").forEach { key ->
            assertEquals(key, InputResult.UNHANDLED, row(key).harness.handler.onRight())
        }
    }

    @Test
    fun `shoulders do nothing on this page`() {
        val pressed = row("platformFilters").harness
        pressed.state.value = pressed.state.value.let {
            it.copy(controls = it.controls.copy(quickNavigation = false))
        }

        assertEquals(InputResult.HANDLED, pressed.handler.onNextSection())
        assertEquals(InputResult.HANDLED, pressed.handler.onPrevSection())

        verify(exactly = 0) { pressed.vm.jumpToNextSection(any()) }
        verify(exactly = 0) { pressed.vm.jumpToPrevSection(any()) }
    }
}
