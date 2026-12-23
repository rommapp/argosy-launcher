package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.data.local.entity.MissingLocalGame
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.IgdbConnectionStatus
import com.nendo.argosy.ui.screens.settings.IgdbCredentialField
import com.nendo.argosy.ui.screens.settings.MetadataProvidersState
import com.nendo.argosy.ui.screens.settings.MissingRomsState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.delegates.MetadataProvidersSettingsDelegate
import com.nendo.argosy.ui.screens.settings.delegates.RASettingsDelegate
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MetadataProvidersSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val connected = MetadataProvidersState(
        igdbClientId = "client",
        hasIgdbSecret = true,
        igdbStatus = IgdbConnectionStatus.CONNECTED,
        romFolderSet = true
    )
    private val rows = listOf(
        "igdbClientId", "igdbSecret", "igdbStatus", "metadataRaWebApiKey",
        "hasheous", "libretroThumbnails", "refreshMetadata", "scanForGames", "missingRoms"
    )

    private class Row(
        val harness: SectionListHarness,
        val providers: MetadataProvidersSettingsDelegate,
        val ra: RASettingsDelegate
    )

    private fun ui(providers: MetadataProvidersState = connected, missing: Int = 1) = SettingsUiState(
        metadataProviders = providers,
        missingRoms = MissingRomsState(games = List(missing) { mockk<MissingLocalGame>() })
    )

    private fun row(key: String, ui: SettingsUiState = ui()): Row {
        val providers = mockk<MetadataProvidersSettingsDelegate>(relaxed = true)
        val ra = mockk<RASettingsDelegate>(relaxed = true)
        val harness = SectionListHarness(
            SettingsSection.METADATA_PROVIDERS,
            metadataProvidersSettings,
            key,
            ui,
            parent = SettingsSection.MAIN
        )
        every { harness.vm.metadataProvidersDelegate } returns providers
        every { harness.vm.raDelegate } returns ra
        return Row(harness, providers, ra)
    }

    @Test
    fun `the missing games row shows only while games are missing`() {
        val always = listOf("igdbHeader", "igdbClientId", "igdbSecret", "igdbStatus") +
            listOf("raSpacer", "raHeader", "metadataRaWebApiKey") +
            listOf("freeSpacer", "freeHeader", "hasheous", "libretroThumbnails") +
            listOf("librarySpacer", "libraryHeader", "refreshMetadata", "scanForGames")

        assertEquals(always, metadataProvidersSettings.visibleKeys(SettingsUiState()))
        assertEquals(always + "missingRoms", metadataProvidersSettings.visibleKeys(ui()))
        assertEquals(rows, metadataProvidersSettings.focusableKeys(ui()))
    }

    @Test
    fun `credential rows open their editor on A`() {
        val clientId = row("igdbClientId")
        clientId.harness.confirms(openListResult) {
            verify(exactly = 1) { clientId.providers.openEditor(IgdbCredentialField.CLIENT_ID) }
        }
        val secret = row("igdbSecret")
        secret.harness.confirms(openListResult) {
            verify(exactly = 1) { secret.providers.openEditor(IgdbCredentialField.SECRET) }
        }
        val webApiKey = row("metadataRaWebApiKey")
        webApiKey.harness.confirms(openListResult) { verify(exactly = 1) { webApiKey.ra.openWebApiKeyEditor() } }
    }

    @Test
    fun `the status row checks the stored credentials unless there are none or a check is running`() {
        val ready = row("igdbStatus")
        ready.harness.confirms(InputResult.HANDLED) {
            verify(exactly = 1) { ready.providers.verifyStored(settingsTestScope) }
        }
        listOf(
            connected.copy(igdbStatus = IgdbConnectionStatus.CHECKING),
            connected.copy(hasIgdbSecret = false)
        ).forEach { state ->
            val disabled = row("igdbStatus", ui(state))
            disabled.harness.confirms(silentResult) { confirmVerified(disabled.providers) }
        }
    }

    @Test
    fun `source switches flip both ways on A`() {
        listOf(true, false).forEach { on ->
            val state = ui(connected.copy(hasheousEnabled = on, libretroThumbnailsEnabled = on))
            val hasheous = row("hasheous", state)
            hasheous.harness.confirms(InputResult.toggled(!on)) {
                verify(exactly = 1) { hasheous.providers.setHasheousEnabled(settingsTestScope, !on) }
            }
            val thumbnails = row("libretroThumbnails", state)
            thumbnails.harness.confirms(InputResult.toggled(!on)) {
                verify(exactly = 1) { thumbnails.providers.setLibretroThumbnailsEnabled(settingsTestScope, !on) }
            }
        }
    }

    @Test
    fun `library jobs start on A and wait for each other`() {
        val refresh = row("refreshMetadata")
        refresh.harness.confirms(InputResult.HANDLED) { verify(exactly = 1) { refresh.providers.refresh() } }
        val scan = row("scanForGames")
        scan.harness.confirms(openListResult) { verify(exactly = 1) { scan.providers.openScanChooser() } }

        listOf(connected.copy(refreshRunning = true), connected.copy(rescanRunning = true)).forEach { busy ->
            listOf("refreshMetadata", "scanForGames").forEach { key ->
                val disabled = row(key, ui(busy))
                disabled.harness.confirms(silentResult) { confirmVerified(disabled.providers) }
            }
        }
        val noFolder = row("scanForGames", ui(connected.copy(romFolderSet = false)))
        noFolder.harness.confirms(silentResult) { confirmVerified(noFolder.providers) }
    }

    @Test
    fun `the missing games row opens its page`() {
        row("missingRoms").harness.confirms(InputResult.HANDLED) {
            verify(exactly = 1) { vm.navigateToSection(SettingsSection.MISSING_ROMS) }
        }
    }

    @Test
    fun `no row takes Right, X or Y`() {
        rows.forEach { key ->
            assertEquals(key, InputResult.UNHANDLED, row(key).harness.handler.onRight())
            assertEquals(key, InputResult.UNHANDLED, row(key).harness.handler.onContextMenu())
            assertEquals(key, InputResult.UNHANDLED, row(key).harness.handler.onSecondaryAction())
        }
    }

    @Test
    fun `a group jump past the ends is swallowed`() {
        row("igdbClientId").harness.swallowsGroupJumpsPastTheEnds()
    }
}
